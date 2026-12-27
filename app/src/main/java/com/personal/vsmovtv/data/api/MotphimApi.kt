package com.personal.vsmovtv.data.api

import com.personal.vsmovtv.data.model.EpisodeItem
import com.personal.vsmovtv.data.model.EpisodeServer
import com.personal.vsmovtv.data.model.MovieDetail
import com.personal.vsmovtv.data.model.MovieItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.net.URLEncoder

/**
 * Client for MotPhim (motphime.com) — WordPress OPhim theme.
 * Provides direct .m3u8 HLS streams (OPhim/KVP + VSMOV servers) without Cloudflare blocking.
 */
object MotphimApi {

    @Volatile
    var WEB_BASE_URL: String = "https://motphime.com/"
        private set

    fun updateWebUrl(url: String) {
        synchronized(this) {
            WEB_BASE_URL = if (url.endsWith("/")) url else "$url/"
        }
    }

    private fun resolveImg(raw: String): String {
        val clean = raw.trim()
        return when {
            clean.isBlank() -> ""
            clean.startsWith("http://") || clean.startsWith("https://") -> clean
            clean.startsWith("//") -> "https:$clean"
            clean.startsWith("/") -> "${WEB_BASE_URL.trimEnd('/')}$clean"
            else -> "${WEB_BASE_URL.trimEnd('/')}/$clean"
        }
    }

    private fun decodeHtml(text: String): String {
        return text
            .replace("&#8211;", "–")
            .replace("&#8212;", "—")
            .replace("&#8217;", "'")
            .replace("&#038;", "&")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#039;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .trim()
    }

    private fun parseMovieCards(html: String, limit: Int): List<MovieItem> {
        val seen = HashSet<String>()
        val results = mutableListOf<MovieItem>()

        // Match anchor blocks containing /phim/<slug>/ and nearby img data-original or src
        val cardRegex = Regex(
            """href="https?://[^"]*/phim/([a-z0-9-]+)/?"[^>]*title="([^"]{2,150})"[\s\S]{0,600}?(?:data-original|src)="([^"]+\.(?:webp|jpg|jpeg|png)[^"]*)" """,
            RegexOption.IGNORE_CASE
        )
        val fallbackRegex = Regex(
            """href="https?://[^"]*/phim/([a-z0-9-]+)/?"[^>]*title="([^"]{2,150})" """,
            RegexOption.IGNORE_CASE
        )

        // First pass: capture slug + title + image
        val imgCardRegex = Regex(
            """href="https?://[^"]*/phim/([a-z0-9-]+)/?"[^>]*title="([^"]{2,150})"[\s\S]{0,600}?(?:data-original|src)="([^"]+\.(?:webp|jpg|jpeg|png)[^"]*)"""",
            RegexOption.IGNORE_CASE
        )
        for (m in imgCardRegex.findAll(html)) {
            val slug = m.groupValues[1].trim()
            val title = decodeHtml(m.groupValues[2])
            val img = resolveImg(m.groupValues[3])
            if (slug.isBlank() || title.isBlank() || !seen.add(slug)) continue
            results.add(
                MovieItem(
                    name = title,
                    originName = "",
                    slug = slug,
                    posterUrl = img,
                    thumbUrl = img,
                    quality = "HD",
                    source = "motphim"
                )
            )
            if (results.size >= limit) return results
        }

        // Second pass fallback without image
        val simpleRegex = Regex(
            """href="https?://[^"]*/phim/([a-z0-9-]+)/?"[^>]*title="([^"]{2,150})"""",
            RegexOption.IGNORE_CASE
        )
        for (m in simpleRegex.findAll(html)) {
            val slug = m.groupValues[1].trim()
            val title = decodeHtml(m.groupValues[2])
            if (slug.isBlank() || title.isBlank() || !seen.add(slug)) continue
            results.add(
                MovieItem(
                    name = title,
                    originName = "",
                    slug = slug,
                    posterUrl = "",
                    thumbUrl = "",
                    quality = "HD",
                    source = "motphim"
                )
            )
            if (results.size >= limit) break
        }
        return results
    }

    suspend fun fetchHomepageLatest(): List<MovieItem> = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url(WEB_BASE_URL)
                .header("User-Agent", VsmovApi.USER_AGENT)
                .build()
            val html = VsmovApi.okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) "" else resp.body?.string().orEmpty()
            }
            if (html.isBlank()) return@withContext emptyList()
            parseMovieCards(html, 16)
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun searchMovies(query: String): List<MovieItem> = withContext(Dispatchers.IO) {
        try {
            val encoded = URLEncoder.encode(query.trim(), "UTF-8")
            val url = "${WEB_BASE_URL.trimEnd('/')}/?s=$encoded"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", VsmovApi.USER_AGENT)
                .header("Referer", WEB_BASE_URL)
                .build()
            val html = VsmovApi.okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) "" else resp.body?.string().orEmpty()
            }
            if (html.isBlank()) return@withContext emptyList()
            parseMovieCards(html, 20)
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun fetchDetailAndEpisodes(slug: String): Pair<MovieDetail?, List<EpisodeServer>> =
        withContext(Dispatchers.IO) {
            try {
                val pageUrl = "${WEB_BASE_URL.trimEnd('/')}/phim/$slug/"
                val req = Request.Builder()
                    .url(pageUrl)
                    .header("User-Agent", VsmovApi.USER_AGENT)
                    .header("Referer", WEB_BASE_URL)
                    .build()
                val html = VsmovApi.okHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) "" else resp.body?.string().orEmpty()
                }
                if (html.isBlank()) return@withContext null to emptyList()

                val title = Regex("""<meta property="og:title" content="([^"]+)"""").find(html)
                    ?.groupValues?.getOrNull(1)?.let { decodeHtml(it).substringBefore(" - Motphim").substringBefore(" | ") }
                    ?: slug
                val desc = Regex("""<meta property="og:description" content="([^"]+)"""").find(html)
                    ?.groupValues?.getOrNull(1)?.let { decodeHtml(it) }.orEmpty()
                val poster = Regex("""<meta property="og:image" content="([^"]+)"""").find(html)
                    ?.groupValues?.getOrNull(1)?.let { resolveImg(it) }.orEmpty()

                // Collect episode watch links from detail page (allow newlines/whitespace inside <a>...</a>)
                val epRegex = Regex(
                    """href="(https?://[^"]*/xem-phim/$slug/([^"/]+)/?)"[^>]*>([\s\S]{1,120}?)</a>""",
                    RegexOption.IGNORE_CASE
                )
                val serverMap = linkedMapOf<String, MutableList<EpisodeItem>>()
                val seenUrls = HashSet<String>()

                fun extractEpisodesFromHtml(sourceHtml: String) {
                    for (m in epRegex.findAll(sourceHtml)) {
                        val watchUrl = m.groupValues[1].trim()
                        val epSlug = m.groupValues[2].trim()
                        val rawLabel = decodeHtml(m.groupValues[3].replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ").trim())
                        if (watchUrl.isBlank() || !seenUrls.add(watchUrl)) continue
                        if (rawLabel.equals("Xem phim", ignoreCase = true) || rawLabel.equals("Xem ngay", ignoreCase = true)) continue

                        val svMatch = Regex("""-sv-(\d+)$""").find(epSlug)
                        val svKey = svMatch?.groupValues?.getOrNull(1) ?: "0"
                        val svName = when (svKey) {
                            "0" -> "MotPhim Vietsub"
                            "1" -> "MotPhim Thuyết Minh"
                            else -> "MotPhim #${(svKey.toIntOrNull() ?: 0) + 1}"
                        }
                        val epLabel = rawLabel.ifBlank {
                            epSlug.substringBefore("-sv-").removePrefix("tap-").ifBlank { epSlug }
                        }
                        serverMap.getOrPut(svName) { mutableListOf() }.add(
                            EpisodeItem(
                                name = epLabel,
                                slug = epSlug,
                                linkEmbed = watchUrl,
                                linkM3u8 = ""
                            )
                        )
                    }
                }

                extractEpisodesFromHtml(html)

                // If detail page only had a few or 0 episodes, also fetch the first watch page which lists ALL servers & episodes
                val firstWatchUrl = Regex("""href="(https?://[^"]*/xem-phim/$slug/[^"]+)"""").find(html)
                    ?.groupValues?.getOrNull(1)
                if (firstWatchUrl != null && serverMap.values.sumOf { it.size } <= 1) {
                    val watchReq = Request.Builder()
                        .url(firstWatchUrl)
                        .header("User-Agent", VsmovApi.USER_AGENT)
                        .header("Referer", pageUrl)
                        .build()
                    val watchHtml = VsmovApi.okHttpClient.newCall(watchReq).execute().use { resp ->
                        if (!resp.isSuccessful) "" else resp.body?.string().orEmpty()
                    }
                    if (watchHtml.isNotBlank()) {
                        extractEpisodesFromHtml(watchHtml)
                    }
                }

                val servers = if (serverMap.isNotEmpty()) {
                    serverMap.map { (name, eps) ->
                        EpisodeServer(serverName = name, serverData = eps)
                    }
                } else if (!firstWatchUrl.isNullOrBlank()) {
                    listOf(
                        EpisodeServer(
                            serverName = "MotPhim #1",
                            serverData = listOf(
                                EpisodeItem(name = "Full", slug = "full", linkEmbed = firstWatchUrl, linkM3u8 = "")
                            )
                        )
                    )
                } else {
                    emptyList()
                }

                val detail = MovieDetail(
                    name = title,
                    originName = "",
                    slug = slug,
                    content = desc,
                    posterUrl = poster,
                    thumbUrl = poster,
                    quality = "HD",
                    lang = "Vietsub"
                )
                detail to servers
            } catch (_: Exception) {
                null to emptyList()
            }
        }

    /**
     * Extracts direct .m3u8 URL and optional subtitle URL from a motphime.com/xem-phim/... page.
     */
    suspend fun resolveWatchPage(watchUrl: String): Pair<String?, String?> = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url(watchUrl)
                .header("User-Agent", VsmovApi.USER_AGENT)
                .header("Referer", WEB_BASE_URL)
                .build()
            val html = VsmovApi.okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) "" else resp.body?.string().orEmpty()
            }
            if (html.isBlank()) return@withContext null to null

            // Prefer data-type="m3u8" links (main KVP server first, then vs server)
            val m3u8Matches = Regex("""data-link="(https?://[^"]+\.m3u8[^"]*)"[^>]*data-type="m3u8"""").findAll(html)
                .map { it.groupValues[1] }
                .toList()
            val streamUrl = m3u8Matches.firstOrNull { !it.contains("streamvsmov") }
                ?: m3u8Matches.firstOrNull()
                ?: Regex("""data-link="(https?://[^"]+\.m3u8[^"]*)"""").find(html)?.groupValues?.getOrNull(1)

            val subtitleUrl = Regex("""data-subtitle="(https?://[^"]+)"""").find(html)
                ?.groupValues?.getOrNull(1)

            streamUrl to subtitleUrl
        } catch (_: Exception) {
            null to null
        }
    }
}
