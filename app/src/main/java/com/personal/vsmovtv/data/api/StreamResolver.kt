package com.personal.vsmovtv.data.api

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.google.gson.JsonParser
import com.personal.vsmovtv.data.model.EpisodeItem
import com.personal.vsmovtv.data.model.MovieDetail
import com.personal.vsmovtv.data.model.ResolvedStream
import com.personal.vsmovtv.data.model.SubtitleTrack
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.Request
import java.util.concurrent.CopyOnWriteArrayList

object StreamResolver {

    private val client = VsmovApi.okHttpClient

    suspend fun resolve(episode: EpisodeItem, context: Context? = null): ResolvedStream =
        withContext(Dispatchers.IO) {
            val directM3u8 = episode.linkM3u8?.takeIf { it.isNotBlank() }
            val rawEmbedUrl = episode.linkEmbed?.takeIf { it.isNotBlank() } ?: ""

            if (directM3u8 != null) {
                return@withContext ResolvedStream(
                    m3u8Url = directM3u8,
                    embedUrl = rawEmbedUrl.ifBlank { directM3u8 },
                    referer = VsmovApi.BASE_URL
                )
            }

            if (rawEmbedUrl.isBlank()) {
                return@withContext ResolvedStream(
                    m3u8Url = null,
                    embedUrl = "",
                    referer = VsmovApi.BASE_URL
                )
            }

            var targetEmbedUrl = rawEmbedUrl
            var targetReferer = extractOrigin(rawEmbedUrl)

            // If this is a MotPhim watch page (/xem-phim/...), extract direct .m3u8 + subtitle directly
            if (rawEmbedUrl.contains("/xem-phim/")) {
                val (m3u8, subUrl) = MotphimApi.resolveWatchPage(rawEmbedUrl)
                if (!m3u8.isNullOrBlank()) {
                    val subs = if (!subUrl.isNullOrBlank()) {
                        listOf(SubtitleTrack(name = "Tiếng Việt", url = subUrl, code = "vi"))
                    } else {
                        emptyList()
                    }
                    return@withContext ResolvedStream(
                        m3u8Url = m3u8,
                        embedUrl = rawEmbedUrl,
                        referer = targetReferer,
                        subtitles = subs
                    )
                }
            }

            // If this is a cobephim.help episode page (/phim/{slug}/tap-...), extract its iframe#embed-player URL first
            if (rawEmbedUrl.contains("/phim/") && rawEmbedUrl.contains("/tap-")) {
                try {
                    val pageReq = Request.Builder()
                        .url(rawEmbedUrl)
                        .header("User-Agent", VsmovApi.USER_AGENT)
                        .header("Referer", targetReferer)
                        .build()
                    val pageHtml = client.newCall(pageReq).execute().use { resp ->
                        if (!resp.isSuccessful) "" else resp.body?.string().orEmpty()
                    }
                    val iframeUrl = Regex("""id="embed-player"[^>]*src="([^"]+)"""")
                        .find(pageHtml)?.groupValues?.get(1)
                        ?: Regex("""https?://[^"'\s<>]+/embed/\d+[^"'\s<>]*""").find(pageHtml)?.value
                    if (!iframeUrl.isNullOrBlank()) {
                        targetEmbedUrl = iframeUrl
                        targetReferer = extractOrigin(rawEmbedUrl)
                    }
                } catch (_: Exception) {
                }
            }

            // 1. Try fast static HTML extraction
            val staticResult = tryResolveFromHtml(targetEmbedUrl, targetReferer)
            if (staticResult.m3u8Url != null) {
                return@withContext staticResult
            }

            // 2. Fallback: Headless offscreen WebView network sniffer (NEVER shown to user)
            // Extracts the real .m3u8/.mp4 and .vtt/.srt URLs from JS-rendered embed players
            if (context != null) {
                val sniffed = sniffStreamHeadlessly(context, targetEmbedUrl, targetReferer)
                if (sniffed != null && sniffed.m3u8Url != null) {
                    val mergedSubs = (staticResult.subtitles + sniffed.subtitles)
                        .distinctBy { it.url }
                    return@withContext sniffed.copy(subtitles = mergedSubs)
                }
            }

            staticResult
        }

    private fun extractOrigin(url: String): String {
        val parsedUri = Uri.parse(url)
        val scheme = parsedUri.scheme ?: "https"
        val host = parsedUri.host ?: return VsmovApi.BASE_URL
        return "$scheme://$host/"
    }

    private fun tryResolveFromHtml(embedUrl: String, referer: String): ResolvedStream {
        val origin = extractOrigin(embedUrl)
        try {
            val req = Request.Builder()
                .url(embedUrl)
                .header("Referer", referer)
                .header("User-Agent", VsmovApi.USER_AGENT)
                .build()

            val html = client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) "" else resp.body?.string().orEmpty()
            }

            if (html.isNotBlank()) {
                val baseUrl = Regex("""const\s+baseUrl\s*=\s*["']([^"']+)["']""")
                    .find(html)?.groupValues?.get(1)?.trimEnd('/') ?: origin.trimEnd('/')
                val videoHash = Regex("""const\s+videoHash\s*=\s*["']([^"']+)["']""")
                    .find(html)?.groupValues?.get(1)
                val enableSigned = Regex("""enableSignedUrl\s*:\s*(true|false)""")
                    .find(html)?.groupValues?.get(1) == "true"
                val signedMasterUrl = Regex("""signedMasterUrl\s*:\s*["']([^"']*)["']""")
                    .find(html)?.groupValues?.get(1)?.takeIf { it.isNotBlank() }

                val m3u8Url = when {
                    enableSigned && signedMasterUrl != null -> signedMasterUrl
                    videoHash != null -> "$baseUrl/stream/$videoHash/master.m3u8"
                    else -> Regex("""https?://[^"'\s<>\\]+\.m3u8[^"'\s<>\\]*""")
                        .find(html)?.value?.replace("\\/", "/")
                        ?: Regex("""https?://[^"'\s<>\\]+\.mp4[^"'\s<>\\]*""")
                            .find(html)?.value?.replace("\\/", "/")
                }

                val subtitles = parseSubtitles(html, baseUrl)

                return ResolvedStream(
                    m3u8Url = m3u8Url,
                    embedUrl = embedUrl,
                    referer = origin,
                    subtitles = subtitles
                )
            }
        } catch (_: Exception) {
        }

        return ResolvedStream(
            m3u8Url = null,
            embedUrl = embedUrl,
            referer = origin
        )
    }

    /**
     * Loads the embed URL in a detached, invisible WebView solely to intercept
     * the underlying .m3u8/.mp4 media stream and .vtt/.srt subtitle requests.
     * The WebView is never added to the UI and is immediately destroyed after sniffing.
     */
    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun sniffStreamHeadlessly(
        context: Context,
        embedUrl: String,
        referer: String
    ): ResolvedStream? {
        val foundStreamDeferred = CompletableDeferred<String?>()
        val foundSubtitles = CopyOnWriteArrayList<SubtitleTrack>()
        var webView: WebView? = null

        return try {
            withContext(Dispatchers.Main) {
                val wv = WebView(context.applicationContext)
                webView = wv
                wv.settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    mediaPlaybackRequiresUserGesture = false
                    mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                    userAgentString = VsmovApi.USER_AGENT
                }
                wv.webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(
                        view: WebView?,
                        request: WebResourceRequest?
                    ): WebResourceResponse? {
                        val reqUrl = request?.url?.toString().orEmpty()
                        val lower = reqUrl.lowercase()
                        if (lower.contains(".m3u8") || lower.contains(".mp4")) {
                            if (!foundStreamDeferred.isCompleted) {
                                foundStreamDeferred.complete(reqUrl)
                            }
                        } else if (lower.contains(".vtt") || lower.contains(".srt")) {
                            if (foundSubtitles.none { it.url == reqUrl }) {
                                val isVi = lower.contains("vi") || lower.contains("viet")
                                val isEn = lower.contains("en") || lower.contains("eng")
                                foundSubtitles.add(
                                    SubtitleTrack(
                                        name = when {
                                            isVi -> "Tiếng Việt"
                                            isEn -> "English"
                                            else -> "Phụ đề ${foundSubtitles.size + 1}"
                                        },
                                        code = if (isVi) "vi" else if (isEn) "en" else "und",
                                        url = reqUrl
                                    )
                                )
                            }
                        }
                        return super.shouldInterceptRequest(view, request)
                    }
                }
                wv.loadUrl(embedUrl, mapOf("Referer" to referer))
            }

            val streamUrl = withTimeoutOrNull(10_000L) {
                foundStreamDeferred.await()
            }
            if (streamUrl != null) {
                ResolvedStream(
                    m3u8Url = streamUrl,
                    embedUrl = embedUrl,
                    referer = extractOrigin(embedUrl),
                    subtitles = foundSubtitles.toList()
                )
            } else {
                null
            }
        } catch (_: Exception) {
            null
        } finally {
            withContext(Dispatchers.Main) {
                runCatching {
                    webView?.stopLoading()
                    webView?.destroy()
                }
            }
        }
    }

    /**
     * Cross-source subtitle aggregator: searches VSMOV, MePhim, and Cobephim
     * for the same movie & episode to pull available subtitle tracks (prioritizing Vietnamese).
     */
    suspend fun fetchCrossSourceSubtitles(
        movie: MovieDetail,
        episodeName: String,
        existingSubtitles: List<SubtitleTrack>,
        context: Context? = null
    ): List<SubtitleTrack> = withContext(Dispatchers.IO) {
        val collected = mutableListOf<SubtitleTrack>()
        collected.addAll(existingSubtitles)
        val seenUrls = existingSubtitles.map { it.url }.toMutableSet()

        val query = movie.name.trim().ifBlank { movie.originName.trim() }
        if (query.isBlank()) return@withContext collected

        fun addTracks(tracks: List<SubtitleTrack>, sourceTag: String) {
            for (t in tracks) {
                if (seenUrls.add(t.url)) {
                    val taggedName = if (t.name.contains("(")) t.name else "${t.name} ($sourceTag)"
                    collected.add(t.copy(name = taggedName))
                }
            }
        }

        fun pickEpisode(episodes: List<EpisodeItem>): EpisodeItem? {
            if (episodes.isEmpty()) return null
            val normTarget = episodeName.lowercase().replace("tập", "").trim()
            return episodes.firstOrNull { ep ->
                val normEp = ep.name.lowercase().replace("tập", "").trim()
                normEp == normTarget || ep.slug.equals(episodeName, ignoreCase = true)
            } ?: episodes.firstOrNull()
        }

        // 1. Source: VSMOV
        runCatching {
            val res = VsmovApi.instance.searchMovies(keyword = query)
            val match = res.items.firstOrNull()
            if (match != null) {
                val detail = VsmovApi.instance.getMovieDetail(match.slug)
                val ep = pickEpisode(detail.episodes.firstOrNull()?.serverData.orEmpty())
                if (ep != null) {
                    val stream = resolve(ep, context = null)
                    addTracks(stream.subtitles, "VSMOV")
                }
            }
        }

        // 2. Source: MePhim
        runCatching {
            val items = MephimApi.searchMovies(query)
            val match = items.firstOrNull()
            if (match != null) {
                val (_, servers) = MephimApi.fetchDetailAndEpisodes(match.slug)
                val ep = pickEpisode(servers.firstOrNull()?.serverData.orEmpty())
                if (ep != null) {
                    val stream = resolve(ep, context = null)
                    addTracks(stream.subtitles, "MePhim")
                }
            }
        }

        // 3. Source: Cobephim
        runCatching {
            val res = CobephimApi.instance.searchMovies(query)
            val match = res.result.firstOrNull()
            if (match != null) {
                val (_, servers) = CobephimApi.fetchDetailAndEpisodes(match.slug)
                val ep = pickEpisode(servers.firstOrNull()?.serverData.orEmpty())
                if (ep != null) {
                    val stream = resolve(ep, context = null)
                    addTracks(stream.subtitles, "Cobephim")
                }
            }
        }

        // Prioritize Vietnamese subtitles first
        collected.sortedByDescending { it.code.startsWith("vi", ignoreCase = true) || it.name.contains("Việt", ignoreCase = true) }
    }

    private fun parseSubtitles(html: String, baseUrl: String): List<SubtitleTrack> {
        val result = mutableListOf<SubtitleTrack>()
        val seen = mutableSetOf<String>()

        // Pattern 1: subtitles: [ { url, name, code }, ... ]
        val match = Regex("""subtitles\s*:\s*(\[[\s\S]*?])""").find(html)
        if (match != null) {
            runCatching {
                val array = JsonParser.parseString(match.groupValues[1]).asJsonArray
                array.forEach { el ->
                    val obj = el.asJsonObject
                    val rawUrl = obj.get("url")?.asString ?: obj.get("file")?.asString ?: return@forEach
                    val fullUrl = if (rawUrl.startsWith("http")) rawUrl else "$baseUrl$rawUrl"
                    if (seen.add(fullUrl)) {
                        val name = obj.get("name")?.asString ?: obj.get("label")?.asString ?: "Phụ đề"
                        val code = obj.get("code")?.asString ?: obj.get("lang")?.asString ?: "vi"
                        val displayName = when {
                            code.startsWith("vi", ignoreCase = true) -> "Tiếng Việt"
                            code.startsWith("en", ignoreCase = true) -> "English"
                            else -> name
                        }
                        result.add(SubtitleTrack(name = displayName, code = code, url = fullUrl))
                    }
                }
            }
        }

        // Pattern 2: Direct .vtt / .srt URLs in HTML
        Regex("""https?://[^"'\s<>\\]+\.(?:vtt|srt)[^"'\s<>\\]*""").findAll(html).forEach { m ->
            val url = m.value.replace("\\/", "/")
            if (seen.add(url)) {
                val lower = url.lowercase()
                val isVi = lower.contains("vi") || lower.contains("viet")
                val isEn = lower.contains("en") || lower.contains("eng")
                result.add(
                    SubtitleTrack(
                        name = when {
                            isVi -> "Tiếng Việt"
                            isEn -> "English"
                            else -> "Phụ đề ${result.size + 1}"
                        },
                        code = if (isVi) "vi" else if (isEn) "en" else "und",
                        url = url
                    )
                )
            }
        }

        return result
    }
}
