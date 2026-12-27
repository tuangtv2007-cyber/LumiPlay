package com.personal.vsmovtv.data.model

import com.google.gson.annotations.SerializedName

data class MovieListResponse(
    val status: Boolean = false,
    val items: List<MovieItem> = emptyList(),
    val pathImage: String? = null,
    val pagination: Pagination? = null
)

data class Pagination(
    val totalItems: Int = 0,
    val totalItemsPerPage: Int = 24,
    val currentPage: Int = 1,
    val totalPages: Int = 1
)

data class TmdbInfo(
    val type: String? = null,
    val id: String? = null,
    @SerializedName("vote_average") val voteAverage: String? = null,
    @SerializedName("vote_count") val voteCount: Int? = null
)

data class MovieItem(
    @SerializedName("_id") val id: Long = 0,
    val name: String = "",
    @SerializedName("origin_name") val originName: String = "",
    val slug: String = "",
    @SerializedName("poster_url") val posterUrl: String = "",
    @SerializedName("thumb_url") val thumbUrl: String = "",
    val year: Int = 0,
    val tmdb: TmdbInfo? = null,
    val quality: String? = null,
    val lang: String? = null,
    @SerializedName("episode_current") val episodeCurrent: String? = null,
    val source: String = "vsmov",
    val description: String? = null,
    val hasMultipleSources: Boolean = false
) {
    fun fullPosterUrl(): String = normalizeImageUrl(posterUrl.ifBlank { thumbUrl })
    fun fullThumbUrl(): String = normalizeImageUrl(thumbUrl.ifBlank { posterUrl })
}

fun normalizeImageUrl(url: String): String {
    val clean = url.trim()
    if (clean.isBlank()) return ""
    val driveMatch = Regex("""drive\.google\.com/file/d/([^/?#]+)""", RegexOption.IGNORE_CASE).find(clean)
    if (driveMatch != null) {
        return "https://lh3.googleusercontent.com/d/${driveMatch.groupValues[1]}=w500"
    }
    return if (clean.startsWith("http://") || clean.startsWith("https://")) {
        clean
    } else if (clean.startsWith("//")) {
        "https:$clean"
    } else {
        "https://team.vsmov.com/storage/images/${clean.trimStart('/')}"
    }
}

data class MovieDetailResponse(
    val status: Boolean = false,
    val msg: String? = null,
    val movie: MovieDetail? = null,
    val episodes: List<EpisodeServer> = emptyList()
)

data class MovieDetail(
    @SerializedName("_id") val id: Long = 0,
    val name: String = "",
    @SerializedName("origin_name") val originName: String = "",
    val slug: String = "",
    val content: String = "",
    val type: String = "",
    val status: String = "",
    @SerializedName("poster_url") val posterUrl: String = "",
    @SerializedName("thumb_url") val thumbUrl: String = "",
    @SerializedName("trailer_url") val trailerUrl: String? = null,
    val time: String? = null,
    @SerializedName("episode_current") val episodeCurrent: String? = null,
    @SerializedName("episode_total") val episodeTotal: String? = null,
    val quality: String? = null,
    val lang: String? = null,
    val year: Int = 0,
    val view: Long = 0,
    val tmdb: TmdbInfo? = null,
    val actor: List<String> = emptyList(),
    val director: List<String> = emptyList(),
    val category: List<TaxonomyItem> = emptyList(),
    val country: List<TaxonomyItem> = emptyList()
) {
    fun fullPosterUrl(): String = normalizeImageUrl(posterUrl)
    fun fullThumbUrl(): String = normalizeImageUrl(thumbUrl.ifBlank { posterUrl })
}

data class TaxonomyItem(
    val id: Int = 0,
    @SerializedName("_id") val underscoreId: Int = 0,
    val name: String = "",
    val slug: String = ""
)

data class TaxonomyListResponse(
    val status: String = "",
    val message: String? = null,
    val data: TaxonomyData? = null
)

data class TaxonomyData(
    val items: List<TaxonomyItem> = emptyList()
)

data class EpisodeServer(
    @SerializedName("server_name") val serverName: String = "",
    @SerializedName("server_data") val serverData: List<EpisodeItem> = emptyList()
) {
    fun cleanServerName(): String = serverName.replace(Regex("\\s+"), " ").trim()
}

data class EpisodeItem(
    val name: String = "",
    val slug: String = "",
    val filename: String? = null,
    @SerializedName("link_embed") val linkEmbed: String? = null,
    @SerializedName("link_m3u8") val linkM3u8: String? = null
)

data class SubtitleTrack(
    val name: String,
    val code: String,
    val url: String
)

data class ResolvedStream(
    val m3u8Url: String?,
    val embedUrl: String,
    val referer: String,
    val subtitles: List<SubtitleTrack> = emptyList()
)

data class WatchHistoryItem(
    val slug: String,
    val name: String,
    val originName: String,
    val posterUrl: String,
    val thumbUrl: String,
    val episodeSlug: String,
    val episodeName: String,
    val serverIndex: Int,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAt: Long,
    val source: String = "vsmov"
)

data class FavoriteItem(
    val slug: String,
    val name: String,
    val originName: String,
    val posterUrl: String,
    val thumbUrl: String,
    val year: Int,
    val addedAt: Long,
    val source: String = "vsmov"
)

data class ApiSourceConfig(
    val id: String,
    val name: String,
    val url: String,
    val type: String = "vsmov", // "vsmov" or "cobephim"
    val enabled: Boolean = true
)
