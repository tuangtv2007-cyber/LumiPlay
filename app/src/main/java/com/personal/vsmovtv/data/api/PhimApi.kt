package com.personal.vsmovtv.data.api

import com.google.gson.JsonParser
import com.personal.vsmovtv.data.model.EpisodeItem
import com.personal.vsmovtv.data.model.EpisodeServer
import com.personal.vsmovtv.data.model.MovieDetail
import com.personal.vsmovtv.data.model.MovieItem
import com.personal.vsmovtv.data.model.TaxonomyItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.net.URLEncoder

/**
 * Clean JSON API client for phimapi.com (CineStream / KKPhim backend).
 * Returns direct .m3u8 streams with zero web ads.
 */
object PhimApi {

    @Volatile
    var BASE_URL: String = "https://phimapi.com/"
        private set

    private const val IMG_CDN = "https://phimimg.com/"

    fun updateBaseUrl(url: String) {
        synchronized(this) {
            BASE_URL = if (url.endsWith("/")) url else "$url/"
        }
    }

    private fun fullImg(raw: String?): String {
        val s = raw?.trim().orEmpty()
        if (s.isBlank()) return ""
        return if (s.startsWith("http://") || s.startsWith("https://")) s else "$IMG_CDN${s.trimStart('/')}"
    }

    suspend fun getLatestMovies(page: Int = 1): List<MovieItem> = withContext(Dispatchers.IO) {
        try {
            val url = "${BASE_URL.trimEnd('/')}/danh-sach/phim-moi-cap-nhat?page=$page"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", VsmovApi.USER_AGENT)
                .build()
            val body = VsmovApi.okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) "" else resp.body?.string().orEmpty()
            }
            if (body.isBlank()) return@withContext emptyList()

            val root = JsonParser.parseString(body).asJsonObject
            val items = root.getAsJsonArray("items") ?: return@withContext emptyList()
            items.mapNotNull { el ->
                runCatching {
                    val obj = el.asJsonObject
                    val slug = obj.get("slug")?.asString.orEmpty()
                    if (slug.isBlank()) return@mapNotNull null
                    MovieItem(
                        name = obj.get("name")?.asString.orEmpty(),
                        originName = obj.get("origin_name")?.asString.orEmpty(),
                        slug = slug,
                        posterUrl = fullImg(obj.get("poster_url")?.asString),
                        thumbUrl = fullImg(obj.get("thumb_url")?.asString),
                        year = obj.get("year")?.asInt ?: 0,
                        quality = obj.get("quality")?.asString ?: "HD",
                        lang = obj.get("lang")?.asString ?: "Vietsub",
                        episodeCurrent = obj.get("episode_current")?.asString,
                        source = "phimapi"
                    )
                }.getOrNull()
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun searchMovies(keyword: String, limit: Int = 20): List<MovieItem> = withContext(Dispatchers.IO) {
        try {
            val encoded = URLEncoder.encode(keyword.trim(), "UTF-8")
            val url = "${BASE_URL.trimEnd('/')}/v1/api/tim-kiem?keyword=$encoded&limit=$limit"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", VsmovApi.USER_AGENT)
                .build()
            val body = VsmovApi.okHttpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) "" else resp.body?.string().orEmpty()
            }
            if (body.isBlank()) return@withContext emptyList()

            val root = JsonParser.parseString(body).asJsonObject
            val data = root.getAsJsonObject("data") ?: return@withContext emptyList()
            val items = data.getAsJsonArray("items") ?: return@withContext emptyList()
            items.mapNotNull { el ->
                runCatching {
                    val obj = el.asJsonObject
                    val slug = obj.get("slug")?.asString.orEmpty()
                    if (slug.isBlank()) return@mapNotNull null
                    MovieItem(
                        name = obj.get("name")?.asString.orEmpty(),
                        originName = obj.get("origin_name")?.asString.orEmpty(),
                        slug = slug,
                        posterUrl = fullImg(obj.get("poster_url")?.asString),
                        thumbUrl = fullImg(obj.get("thumb_url")?.asString),
                        year = obj.get("year")?.asInt ?: 0,
                        quality = obj.get("quality")?.asString ?: "HD",
                        lang = obj.get("lang")?.asString ?: "Vietsub",
                        episodeCurrent = obj.get("episode_current")?.asString,
                        source = "phimapi"
                    )
                }.getOrNull()
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun fetchDetailAndEpisodes(slug: String): Pair<MovieDetail?, List<EpisodeServer>> =
        withContext(Dispatchers.IO) {
            try {
                val url = "${BASE_URL.trimEnd('/')}/phim/$slug"
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", VsmovApi.USER_AGENT)
                    .build()
                val body = VsmovApi.okHttpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) "" else resp.body?.string().orEmpty()
                }
                if (body.isBlank()) return@withContext null to emptyList()

                val root = JsonParser.parseString(body).asJsonObject
                val movieObj = root.getAsJsonObject("movie") ?: return@withContext null to emptyList()

                val categories = movieObj.getAsJsonArray("category")?.mapNotNull { c ->
                    runCatching {
                        val co = c.asJsonObject
                        TaxonomyItem(
                            name = co.get("name")?.asString.orEmpty(),
                            slug = co.get("slug")?.asString.orEmpty()
                        )
                    }.getOrNull()
                }.orEmpty()

                val countries = movieObj.getAsJsonArray("country")?.mapNotNull { c ->
                    runCatching {
                        val co = c.asJsonObject
                        TaxonomyItem(
                            name = co.get("name")?.asString.orEmpty(),
                            slug = co.get("slug")?.asString.orEmpty()
                        )
                    }.getOrNull()
                }.orEmpty()

                val actors = movieObj.getAsJsonArray("actor")?.mapNotNull {
                    runCatching { it.asString }.getOrNull()
                }.orEmpty()

                val directors = movieObj.getAsJsonArray("director")?.mapNotNull {
                    runCatching { it.asString }.getOrNull()
                }.orEmpty()

                val movie = MovieDetail(
                    name = movieObj.get("name")?.asString.orEmpty(),
                    originName = movieObj.get("origin_name")?.asString.orEmpty(),
                    slug = movieObj.get("slug")?.asString.orEmpty().ifBlank { slug },
                    content = movieObj.get("content")?.asString.orEmpty()
                        .replace(Regex("<[^>]*>"), "").trim(),
                    type = movieObj.get("type")?.asString.orEmpty(),
                    status = movieObj.get("status")?.asString.orEmpty(),
                    posterUrl = fullImg(movieObj.get("poster_url")?.asString),
                    thumbUrl = fullImg(movieObj.get("thumb_url")?.asString),
                    trailerUrl = movieObj.get("trailer_url")?.asString,
                    time = movieObj.get("time")?.asString,
                    episodeCurrent = movieObj.get("episode_current")?.asString,
                    episodeTotal = movieObj.get("episode_total")?.asString,
                    quality = movieObj.get("quality")?.asString ?: "HD",
                    lang = movieObj.get("lang")?.asString ?: "Vietsub",
                    year = movieObj.get("year")?.asInt ?: 0,
                    actor = actors,
                    director = directors,
                    category = categories,
                    country = countries
                )

                val servers = root.getAsJsonArray("episodes")?.mapNotNull { sEl ->
                    runCatching {
                        val sObj = sEl.asJsonObject
                        val sName = sObj.get("server_name")?.asString ?: "CineStream"
                        val sData = sObj.getAsJsonArray("server_data")?.mapNotNull { eEl ->
                            runCatching {
                                val eObj = eEl.asJsonObject
                                EpisodeItem(
                                    name = eObj.get("name")?.asString.orEmpty(),
                                    slug = eObj.get("slug")?.asString.orEmpty(),
                                    filename = eObj.get("filename")?.asString,
                                    linkEmbed = eObj.get("link_embed")?.asString,
                                    linkM3u8 = eObj.get("link_m3u8")?.asString
                                )
                            }.getOrNull()
                        }.orEmpty()
                        if (sData.isNotEmpty()) EpisodeServer(serverName = sName, serverData = sData) else null
                    }.getOrNull()
                }.orEmpty()

                movie to servers
            } catch (_: Exception) {
                null to emptyList()
            }
        }
}
