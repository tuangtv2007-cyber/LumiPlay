package com.personal.vsmovtv.data.api

import com.personal.vsmovtv.data.model.EpisodeItem
import com.personal.vsmovtv.data.model.EpisodeServer
import com.personal.vsmovtv.data.model.MovieDetail
import com.personal.vsmovtv.data.model.MovieItem
import com.personal.vsmovtv.data.model.TaxonomyItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.net.URLEncoder

object MephimApi {

    @Volatile
    var WEB_BASE_URL: String = "https://mephim.cc/"
        private set

    fun updateWebUrl(url: String) {
        synchronized(this) {
            WEB_BASE_URL = url
        }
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
            val slugRegex = Regex("""href="/phim/([a-z0-9-]+)"[^>]*>([^<]{2,120})<""")
            val seen = HashSet<String>()
            val results = mutableListOf<MovieItem>()
            for (m in slugRegex.findAll(html)) {
                val slug = m.groupValues[1]
                val rawTitle = m.groupValues[2].trim()
                if (slug.isBlank() || rawTitle.isBlank() || !seen.add(slug)) continue
                results.add(
                    MovieItem(
                        name = rawTitle,
                        originName = "",
                        slug = slug,
                        posterUrl = "https://cdn.phimsrv.com/$slug/poster_300.webp",
                        thumbUrl = "https://cdn.phimsrv.com/$slug/thumb_original.webp",
                        quality = "HD",
                        source = "mephim"
                    )
                )
                if (results.size >= 16) break
            }
            results
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun searchMovies(query: String): List<MovieItem> = withContext(Dispatchers.IO) {
        try {
            val encoded = URLEncoder.encode(query.trim(), "UTF-8")
            val url = "${WEB_BASE_URL.trimEnd('/')}/tim-kiem?q=$encoded"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", VsmovApi.USER_AGENT)
                .header("Referer", WEB_BASE_URL)
                .build()

            val html = VsmovApi.okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) "" else resp.body?.string().orEmpty()
            }
            if (html.isBlank()) return@withContext emptyList()

            // Match both <a href="/phim/slug"> and JSON "/phim/slug" paths
            val slugRegex = Regex("""/phim/([a-z0-9-]+)""")
            val seen = HashSet<String>()
            val results = mutableListOf<MovieItem>()

            for (m in slugRegex.findAll(html)) {
                val slug = m.groupValues[1]
                if (slug.isBlank() || slug.length < 3 || !seen.add(slug)) continue
                val displayTitle = slug.split("-").joinToString(" ") { part ->
                    part.replaceFirstChar { it.uppercase() }
                }
                results.add(
                    MovieItem(
                        name = displayTitle,
                        originName = "MePhim",
                        slug = slug,
                        posterUrl = "https://cdn.phimsrv.com/$slug/poster_300.webp",
                        thumbUrl = "https://cdn.phimsrv.com/$slug/thumb_original.webp",
                        quality = "HD",
                        source = "mephim"
                    )
                )
                if (results.size >= 20) break
            }
            results
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun fetchDetailAndEpisodes(slug: String): Pair<MovieDetail?, List<EpisodeServer>> =
        withContext(Dispatchers.IO) {
            try {
                val pageUrl = "${WEB_BASE_URL.trimEnd('/')}/phim/$slug"
                val req = Request.Builder()
                    .url(pageUrl)
                    .header("User-Agent", VsmovApi.USER_AGENT)
                    .header("Referer", WEB_BASE_URL)
                    .build()

                val html = VsmovApi.okHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) "" else resp.body?.string().orEmpty()
                }
                if (html.isBlank()) return@withContext null to emptyList()

                val title = Regex("""<meta\s+property="og:title"\s+content="([^"]+)"""")
                    .find(html)?.groupValues?.get(1)
                    ?.replace("Xem phim ", "", ignoreCase = true)
                    ?.substringBefore(" - ")
                    ?.trim()
                    ?: slug

                val desc = Regex("""<meta\s+property="og:description"\s+content="([^"]+)"""")
                    .find(html)?.groupValues?.get(1)?.trim().orEmpty()

                val image = Regex("""<meta\s+property="og:image"\s+content="([^"]+)"""")
                    .find(html)?.groupValues?.get(1)?.trim()
                    ?: "https://cdn.phimsrv.com/$slug/poster_300.webp"

                val embedUrls = Regex("""https?://embed[0-9]*\.streamc\.xyz/embed\.php\?hash=[a-zA-Z0-9]+""")
                    .findAll(html)
                    .map { it.value }
                    .distinct()
                    .toList()

                val episodes = embedUrls.mapIndexed { idx, embedUrl ->
                    EpisodeItem(
                        name = if (embedUrls.size == 1) "Full" else "${idx + 1}",
                        slug = "tap-${idx + 1}",
                        linkEmbed = embedUrl
                    )
                }

                val movie = MovieDetail(
                    name = title,
                    originName = "Nguồn: MePhim",
                    slug = slug,
                    content = desc,
                    posterUrl = "https://cdn.phimsrv.com/$slug/poster_300.webp",
                    thumbUrl = image,
                    quality = "HD",
                    lang = "Vietsub",
                    category = listOf(TaxonomyItem(name = "MePhim", slug = "mephim"))
                )

                val servers = if (episodes.isNotEmpty()) {
                    listOf(EpisodeServer(serverName = "MePhim #1", serverData = episodes))
                } else {
                    emptyList()
                }

                movie to servers
            } catch (_: Exception) {
                null to emptyList()
            }
        }
}
