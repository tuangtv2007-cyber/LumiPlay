package com.personal.vsmovtv.data.api

import com.google.gson.JsonParser
import com.personal.vsmovtv.data.model.EpisodeItem
import com.personal.vsmovtv.data.model.EpisodeServer
import com.personal.vsmovtv.data.model.MovieDetail
import com.personal.vsmovtv.data.model.MovieItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.net.URLEncoder

/**
 * Clean JSON API client for NguonC (phim.nguonc.com) — 33,000+ movies.
 */
object NguoncApi {

    @Volatile
    var BASE_URL: String = "https://phim.nguonc.com/"
        private set

    fun updateBaseUrl(url: String) {
        synchronized(this) {
            BASE_URL = if (url.endsWith("/")) url else "$url/"
        }
    }

    suspend fun searchMovies(keyword: String): List<MovieItem> = withContext(Dispatchers.IO) {
        try {
            val encoded = URLEncoder.encode(keyword.trim(), "UTF-8")
            val url = "${BASE_URL.trimEnd('/')}/api/films/search?keyword=$encoded"
            val req = Request.Builder().url(url).header("User-Agent", VsmovApi.USER_AGENT).build()
            val body = VsmovApi.okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) "" else resp.body?.string().orEmpty()
            }
            if (body.isBlank()) return@withContext emptyList()
            val root = JsonParser.parseString(body).asJsonObject
            val arr = root.getAsJsonArray("items") ?: return@withContext emptyList()
            val out = mutableListOf<MovieItem>()
            for (el in arr) {
                val obj = el.asJsonObject
                val slug = obj.get("slug")?.asString.orEmpty()
                if (slug.isBlank()) continue
                out.add(
                    MovieItem(
                        name = obj.get("name")?.asString.orEmpty(),
                        originName = obj.get("original_name")?.asString.orEmpty(),
                        slug = slug,
                        posterUrl = obj.get("poster_url")?.asString.orEmpty().ifBlank { obj.get("thumb_url")?.asString.orEmpty() },
                        thumbUrl = obj.get("thumb_url")?.asString.orEmpty().ifBlank { obj.get("poster_url")?.asString.orEmpty() },
                        quality = obj.get("quality")?.asString ?: "HD",
                        episodeCurrent = obj.get("current_episode")?.asString.orEmpty(),
                        source = "nguonc"
                    )
                )
            }
            out
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun fetchDetailAndEpisodes(slug: String): Pair<MovieDetail?, List<EpisodeServer>> =
        withContext(Dispatchers.IO) {
            try {
                val url = "${BASE_URL.trimEnd('/')}/api/film/$slug"
                val req = Request.Builder().url(url).header("User-Agent", VsmovApi.USER_AGENT).build()
                val body = VsmovApi.okHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) "" else resp.body?.string().orEmpty()
                }
                if (body.isBlank()) return@withContext null to emptyList()
                val m = JsonParser.parseString(body).asJsonObject.getAsJsonObject("movie")
                    ?: return@withContext null to emptyList()

                val detail = MovieDetail(
                    name = m.get("name")?.asString ?: slug,
                    originName = m.get("original_name")?.asString.orEmpty(),
                    slug = m.get("slug")?.asString ?: slug,
                    content = m.get("description")?.asString.orEmpty().replace(Regex("<[^>]+>"), "").trim(),
                    posterUrl = m.get("poster_url")?.asString.orEmpty(),
                    thumbUrl = m.get("thumb_url")?.asString.orEmpty(),
                    quality = m.get("quality")?.asString ?: "HD",
                    lang = m.get("language")?.asString ?: "Vietsub",
                    time = m.get("time")?.asString.orEmpty(),
                    episodeCurrent = m.get("current_episode")?.asString.orEmpty()
                )

                val servers = mutableListOf<EpisodeServer>()
                val epsArr = m.getAsJsonArray("episodes")
                if (epsArr != null) {
                    for (svEl in epsArr) {
                        val svObj = svEl.asJsonObject
                        val svName = svObj.get("server_name")?.asString ?: "NguonC"
                        val itemsArr = svObj.getAsJsonArray("items") ?: continue
                        val eps = mutableListOf<EpisodeItem>()
                        for (epEl in itemsArr) {
                            val epObj = epEl.asJsonObject
                            eps.add(
                                EpisodeItem(
                                    name = epObj.get("name")?.asString ?: "Full",
                                    slug = epObj.get("slug")?.asString ?: "full",
                                    linkEmbed = epObj.get("embed")?.asString.orEmpty(),
                                    linkM3u8 = epObj.get("m3u8")?.asString.orEmpty()
                                )
                            )
                        }
                        if (eps.isNotEmpty()) {
                            servers.add(EpisodeServer(serverName = "$svName (NguonC)", serverData = eps))
                        }
                    }
                }
                detail to servers
            } catch (_: Exception) {
                null to emptyList()
            }
        }
}
