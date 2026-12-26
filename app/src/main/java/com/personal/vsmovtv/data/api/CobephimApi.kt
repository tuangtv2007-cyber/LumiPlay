package com.personal.vsmovtv.data.api

import com.google.gson.annotations.SerializedName
import com.personal.vsmovtv.data.model.EpisodeItem
import com.personal.vsmovtv.data.model.EpisodeServer
import com.personal.vsmovtv.data.model.MovieDetail
import com.personal.vsmovtv.data.model.MovieItem
import com.personal.vsmovtv.data.model.TaxonomyItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.Query

data class CobephimHotResponse(
    val status: Boolean = false,
    val result: List<CobephimMovie> = emptyList()
)

data class CobephimTopicsResponse(
    val status: Boolean = false,
    val result: CobephimTopicsResult? = null
)

data class CobephimTopicsResult(
    val items: List<CobephimTopic> = emptyList()
)

data class CobephimTopic(
    val id: Int = 0,
    val name: String = "",
    val slug: String = "",
    val color: String? = null
)

data class CobephimMovie(
    val id: Long = 0,
    val name: String = "",
    @SerializedName("origin_name") val originName: String = "",
    val slug: String = "",
    val description: String? = null,
    val thumbnail: String? = null,
    val poster: String? = null,
    val type: String? = null,
    val year: Int? = null,
    val quality: String? = null,
    val language: String? = null,
    @SerializedName("episode_current") val episodeCurrent: String? = null,
    @SerializedName("imdb_rating") val imdbRating: String? = null
) {
    fun toMovieItem(): MovieItem = MovieItem(
        id = id,
        name = name,
        originName = originName,
        slug = slug,
        posterUrl = poster.orEmpty().ifBlank { thumbnail.orEmpty() },
        thumbUrl = thumbnail.orEmpty().ifBlank { poster.orEmpty() },
        year = year ?: 0,
        quality = quality,
        lang = language,
        episodeCurrent = episodeCurrent,
        source = "cobephim",
        description = description?.replace(Regex("<[^>]*>"), "")?.trim()
    )
}

interface CobephimApi {

    @GET("movies/hot")
    suspend fun getHotMovies(): CobephimHotResponse

    @GET("topics/homepageTopics")
    suspend fun getHomepageTopics(): CobephimTopicsResponse

    @GET("movies/search")
    suspend fun searchMovies(@Query("q") query: String): CobephimHotResponse

    companion object {
        @Volatile
        var WEB_BASE_URL: String = "https://cobephim.help/"
            private set

        @Volatile
        var API_BASE_URL: String = "https://egluy2hhb21vaw5ndw9pbmhl.darkbytes.xyz/api/v1/"
            private set

        @Volatile
        private var cachedApi: CobephimApi? = null

        val instance: CobephimApi
            get() = cachedApi ?: synchronized(this) {
                cachedApi ?: buildApi(API_BASE_URL).also { cachedApi = it }
            }

        fun updateWebUrl(url: String) {
            synchronized(this) {
                WEB_BASE_URL = url
            }
        }

        private fun buildApi(url: String): CobephimApi {
            return Retrofit.Builder()
                .baseUrl(url)
                .client(VsmovApi.okHttpClient)
                .addConverterFactory(GsonConverterFactory.create())
                .build()
                .create(CobephimApi::class.java)
        }

        /**
         * Fetches movie detail and episode embed URLs from cobephim.help SSR watch page.
         */
        suspend fun fetchDetailAndEpisodes(slug: String): Pair<MovieDetail?, List<EpisodeServer>> =
            withContext(Dispatchers.IO) {
                try {
                    val watchUrl = "${WEB_BASE_URL.trimEnd('/')}/phim/$slug/tap-latest"
                    val req = Request.Builder()
                        .url(watchUrl)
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
                        .find(html)?.groupValues?.get(1)?.trim().orEmpty()

                    val embedUrl = Regex("""id="embed-player"[^>]*src="([^"]+)"""")
                        .find(html)?.groupValues?.get(1)
                        ?: Regex("""https?://[^"'\s<>]+/embed/\d+[^"'\s<>]*""").find(html)?.value

                    // Parse episode links like /phim/{slug}/tap-1
                    val epMatches = Regex("""href="/phim/${Regex.escape(slug)}/(tap-[^"/?#]+)"""")
                        .findAll(html)
                        .map { it.groupValues[1] }
                        .distinct()
                        .filterNot { it == "tap-latest" }
                        .toList()

                    val episodes = if (epMatches.isNotEmpty()) {
                        epMatches.map { epSlug ->
                            val epLabel = epSlug.removePrefix("tap-").replace("-", " ")
                            EpisodeItem(
                                name = epLabel,
                                slug = epSlug,
                                linkEmbed = "${WEB_BASE_URL.trimEnd('/')}/phim/$slug/$epSlug"
                            )
                        }
                    } else if (!embedUrl.isNullOrBlank()) {
                        listOf(
                            EpisodeItem(
                                name = "Full",
                                slug = "tap-latest",
                                linkEmbed = embedUrl
                            )
                        )
                    } else {
                        emptyList()
                    }

                    val movie = MovieDetail(
                        name = title,
                        originName = "Nguồn: Cobephim",
                        slug = slug,
                        content = desc,
                        posterUrl = image,
                        thumbUrl = image,
                        quality = "HD",
                        lang = "Vietsub",
                        category = listOf(TaxonomyItem(name = "Cobephim", slug = "cobephim"))
                    )

                    val servers = if (episodes.isNotEmpty()) {
                        listOf(EpisodeServer(serverName = "Cobephim #1", serverData = episodes))
                    } else {
                        emptyList()
                    }

                    movie to servers
                } catch (_: Exception) {
                    null to emptyList()
                }
            }
    }
}
