package com.personal.vsmovtv.data.local

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.personal.vsmovtv.data.api.CobephimApi
import com.personal.vsmovtv.data.api.MephimApi
import com.personal.vsmovtv.data.api.MotphimApi
import com.personal.vsmovtv.data.api.NguoncApi
import com.personal.vsmovtv.data.api.PhimApi
import com.personal.vsmovtv.data.api.VsmovApi
import com.personal.vsmovtv.data.model.ApiSourceConfig
import com.personal.vsmovtv.data.model.FavoriteItem
import com.personal.vsmovtv.data.model.MovieItem
import com.personal.vsmovtv.data.model.WatchHistoryItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class CachedHomeSection(
    val title: String,
    val sectionKey: String,
    val items: List<MovieItem>
)

data class CachedHomeData(
    val featured: List<MovieItem> = emptyList(),
    val sections: List<CachedHomeSection> = emptyList(),
    val totalMoviesCount: Int = 0,
    val savedAt: Long = 0L
)

class LocalStore(context: Context) {

    private val prefs = context.getSharedPreferences("vsmov_tv_store", Context.MODE_PRIVATE)
    private val gson = Gson()

    private val _history = MutableStateFlow<List<WatchHistoryItem>>(loadHistory())
    val history: StateFlow<List<WatchHistoryItem>> = _history.asStateFlow()

    private val _favorites = MutableStateFlow<List<FavoriteItem>>(loadFavorites())
    val favorites: StateFlow<List<FavoriteItem>> = _favorites.asStateFlow()

    private val _recentSearches = MutableStateFlow<List<String>>(loadRecentSearches())
    val recentSearches: StateFlow<List<String>> = _recentSearches.asStateFlow()

    private val _baseUrl = MutableStateFlow(loadBaseUrl())
    val baseUrl: StateFlow<String> = _baseUrl.asStateFlow()

    private val _apiSources = MutableStateFlow(loadApiSources())
    val apiSources: StateFlow<List<ApiSourceConfig>> = _apiSources.asStateFlow()

    private val _manualRefreshToken = MutableStateFlow(0)
    val manualRefreshToken: StateFlow<Int> = _manualRefreshToken.asStateFlow()

    private val _lastSyncTime = MutableStateFlow(prefs.getString(KEY_LAST_SYNC_TEXT, "") ?: "")
    val lastSyncTime: StateFlow<String> = _lastSyncTime.asStateFlow()

    private val _dohEnabled = MutableStateFlow(prefs.getBoolean(KEY_DOH_ENABLED, true))
    val dohEnabled: StateFlow<Boolean> = _dohEnabled.asStateFlow()

    fun setDohEnabled(enabled: Boolean) {
        _dohEnabled.value = enabled
        VsmovApi.dohEnabled = enabled
        prefs.edit().putBoolean(KEY_DOH_ENABLED, enabled).apply()
    }

    fun todayDateKey(): String {
        return java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault())
            .format(java.util.Date())
    }

    fun needsDailySync(): Boolean {
        val lastDate = prefs.getString(KEY_LAST_SYNC_DATE, "") ?: ""
        return lastDate != todayDateKey()
    }

    fun markSyncedNow() {
        val now = java.util.Date()
        val dateKey = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault()).format(now)
        val display = java.text.SimpleDateFormat("HH:mm dd/MM/yyyy", java.util.Locale.getDefault()).format(now)
        _lastSyncTime.value = display
        prefs.edit()
            .putString(KEY_LAST_SYNC_DATE, dateKey)
            .putString(KEY_LAST_SYNC_TEXT, display)
            .apply()
    }

    fun triggerManualRefresh() {
        _manualRefreshToken.value += 1
    }

    fun applyActiveSourcesToClients() {
        VsmovApi.dohEnabled = _dohEnabled.value
        val sources = _apiSources.value
        val vsmov = sources.firstOrNull { it.type == "vsmov" && it.enabled }
            ?: sources.firstOrNull { it.type == "vsmov" }
        val cobe = sources.firstOrNull { it.type == "cobephim" && it.enabled }
            ?: sources.firstOrNull { it.type == "cobephim" }
        val mephim = sources.firstOrNull { it.type == "mephim" && it.enabled }
            ?: sources.firstOrNull { it.type == "mephim" }
        val kkphim = sources.firstOrNull { it.type == "kkphim" && it.enabled }
            ?: sources.firstOrNull { it.type == "kkphim" }
        val motphim = sources.firstOrNull { it.type == "motphim" && it.enabled }
            ?: sources.firstOrNull { it.type == "motphim" }
        val nguonc = sources.firstOrNull { it.type == "nguonc" && it.enabled }
            ?: sources.firstOrNull { it.type == "nguonc" }
        if (vsmov != null) {
            _baseUrl.value = vsmov.url
            VsmovApi.updateBaseUrl(vsmov.url)
        }
        if (cobe != null) {
            CobephimApi.updateWebUrl(cobe.url)
        }
        if (mephim != null) {
            MephimApi.updateWebUrl(mephim.url)
        }
        if (kkphim != null) {
            PhimApi.updateBaseUrl(kkphim.url)
        }
        if (motphim != null) {
            MotphimApi.updateWebUrl(motphim.url)
        }
        if (nguonc != null) {
            NguoncApi.updateBaseUrl(nguonc.url)
        }
    }

    fun addApiSource(name: String, rawUrl: String, type: String = "vsmov") {
        val cleanName = name.trim().ifBlank { "Nguồn tùy chỉnh" }
        val normalized = normalizeBaseUrl(rawUrl)
        val newItem = ApiSourceConfig(
            id = "src_${System.currentTimeMillis()}",
            name = cleanName,
            url = normalized,
            type = type,
            enabled = true
        )
        val updated = _apiSources.value + newItem
        saveApiSources(updated)
    }

    fun updateApiSourceUrl(id: String, rawUrl: String) {
        val normalized = normalizeBaseUrl(rawUrl)
        val updated = _apiSources.value.map {
            if (it.id == id) it.copy(url = normalized) else it
        }
        saveApiSources(updated)
    }

    fun toggleApiSource(id: String) {
        val updated = _apiSources.value.map {
            if (it.id == id) it.copy(enabled = !it.enabled) else it
        }
        saveApiSources(updated)
    }

    fun removeApiSource(id: String) {
        if (id == "vsmov_default" || id == "cobephim_default" || id == "mephim_default" || id == "kkphim_default" || id == "motphim_default" || id == "nguonc_default") return
        val updated = _apiSources.value.filterNot { it.id == id }
        saveApiSources(updated)
    }

    fun resetDefaultSources() {
        saveApiSources(defaultApiSources())
    }

    private fun saveApiSources(list: List<ApiSourceConfig>) {
        _apiSources.value = list
        prefs.edit().putString(KEY_API_SOURCES, gson.toJson(list)).apply()
        applyActiveSourcesToClients()
    }

    private fun loadApiSources(): List<ApiSourceConfig> {
        val json = prefs.getString(KEY_API_SOURCES, null) ?: return defaultApiSources()
        return try {
            val type = object : TypeToken<List<ApiSourceConfig>>() {}.type
            val parsed: List<ApiSourceConfig>? = gson.fromJson(json, type)
            if (parsed.isNullOrEmpty()) {
                defaultApiSources()
            } else {
                var list = parsed
                if (list.none { it.id == "mephim_default" }) {
                    list = list + ApiSourceConfig("mephim_default", "MePhim", DEFAULT_MEPHIM_URL, "mephim", true)
                }
                if (list.none { it.id == "kkphim_default" }) {
                    list = list + ApiSourceConfig("kkphim_default", "CineStream (KKPhim)", DEFAULT_KKPHIM_URL, "kkphim", true)
                }
                if (list.none { it.id == "motphim_default" }) {
                    list = list + ApiSourceConfig("motphim_default", "MotPhim", DEFAULT_MOTPHIM_URL, "motphim", true)
                }
                if (list.none { it.id == "nguonc_default" }) {
                    list = list + ApiSourceConfig("nguonc_default", "NguonC", DEFAULT_NGUONC_URL, "nguonc", true)
                }
                list
            }
        } catch (_: Exception) {
            defaultApiSources()
        }
    }

    private fun defaultApiSources(): List<ApiSourceConfig> = listOf(
        ApiSourceConfig(
            id = "vsmov_default",
            name = "VSMOV (Chính)",
            url = DEFAULT_BASE_URL,
            type = "vsmov",
            enabled = true
        ),
        ApiSourceConfig(
            id = "cobephim_default",
            name = "Cobephim",
            url = DEFAULT_COBEPHIM_URL,
            type = "cobephim",
            enabled = true
        ),
        ApiSourceConfig(
            id = "mephim_default",
            name = "MePhim",
            url = DEFAULT_MEPHIM_URL,
            type = "mephim",
            enabled = true
        ),
        ApiSourceConfig(
            id = "kkphim_default",
            name = "CineStream (KKPhim)",
            url = DEFAULT_KKPHIM_URL,
            type = "kkphim",
            enabled = true
        ),
        ApiSourceConfig(
            id = "motphim_default",
            name = "MotPhim",
            url = DEFAULT_MOTPHIM_URL,
            type = "motphim",
            enabled = true
        ),
        ApiSourceConfig(
            id = "nguonc_default",
            name = "NguonC",
            url = DEFAULT_NGUONC_URL,
            type = "nguonc",
            enabled = true
        )
    )

    fun setBaseUrl(rawUrl: String): String {
        val normalized = normalizeBaseUrl(rawUrl)
        _baseUrl.value = normalized
        prefs.edit().putString(KEY_BASE_URL, normalized).apply()
        return normalized
    }

    fun resetBaseUrl(): String = setBaseUrl(DEFAULT_BASE_URL)

    fun clearHistory() {
        _history.value = emptyList()
        prefs.edit().remove(KEY_HISTORY).apply()
    }

    private fun loadBaseUrl(): String {
        return prefs.getString(KEY_BASE_URL, DEFAULT_BASE_URL) ?: DEFAULT_BASE_URL
    }

    fun saveWatchProgress(item: WatchHistoryItem) {
        val current = _history.value.toMutableList()
        current.removeAll { it.slug == item.slug }
        current.add(0, item)
        val trimmed = current.take(50)
        _history.value = trimmed
        prefs.edit().putString(KEY_HISTORY, gson.toJson(trimmed)).apply()
    }

    fun getMovieProgress(slug: String): WatchHistoryItem? {
        return _history.value.firstOrNull { it.slug == slug }
    }

    fun removeHistoryItem(slug: String) {
        val updated = _history.value.filterNot { it.slug == slug }
        _history.value = updated
        prefs.edit().putString(KEY_HISTORY, gson.toJson(updated)).apply()
    }

    fun isFavorite(slug: String): Boolean {
        return _favorites.value.any { it.slug == slug }
    }

    fun isAutoNextEnabled(slug: String): Boolean {
        return prefs.getBoolean("auto_next_$slug", true)
    }

    fun setAutoNextEnabled(slug: String, enabled: Boolean) {
        prefs.edit().putBoolean("auto_next_$slug", enabled).apply()
    }

    fun toggleFavorite(item: FavoriteItem): Boolean {
        val current = _favorites.value.toMutableList()
        val exists = current.any { it.slug == item.slug }
        if (exists) {
            current.removeAll { it.slug == item.slug }
        } else {
            current.add(0, item)
        }
        _favorites.value = current
        prefs.edit().putString(KEY_FAVORITES, gson.toJson(current)).apply()
        return !exists
    }

    fun addSearchKeyword(keyword: String) {
        val clean = keyword.trim()
        if (clean.isBlank()) return
        val current = _recentSearches.value.toMutableList()
        current.removeAll { it.equals(clean, ignoreCase = true) }
        current.add(0, clean)
        val trimmed = current.take(12)
        _recentSearches.value = trimmed
        prefs.edit().putString(KEY_SEARCHES, gson.toJson(trimmed)).apply()
    }

    private fun loadHistory(): List<WatchHistoryItem> {
        val json = prefs.getString(KEY_HISTORY, null) ?: return emptyList()
        return try {
            val type = object : TypeToken<List<WatchHistoryItem>>() {}.type
            gson.fromJson(json, type) ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun loadFavorites(): List<FavoriteItem> {
        val json = prefs.getString(KEY_FAVORITES, null) ?: return emptyList()
        return try {
            val type = object : TypeToken<List<FavoriteItem>>() {}.type
            gson.fromJson(json, type) ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun loadRecentSearches(): List<String> {
        val json = prefs.getString(KEY_SEARCHES, null) ?: return emptyList()
        return try {
            val type = object : TypeToken<List<String>>() {}.type
            gson.fromJson(json, type) ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveHomeCache(featured: List<MovieItem>, sections: List<CachedHomeSection>, totalMoviesCount: Int) {
        try {
            val data = CachedHomeData(
                featured = featured.take(8),
                sections = sections.map { it.copy(items = it.items.take(16)) },
                totalMoviesCount = totalMoviesCount,
                savedAt = System.currentTimeMillis()
            )
            prefs.edit().putString(KEY_HOME_CACHE, gson.toJson(data)).apply()
        } catch (_: Exception) {
        }
    }

    fun loadHomeCache(): CachedHomeData? {
        val json = prefs.getString(KEY_HOME_CACHE, null) ?: return null
        return try {
            gson.fromJson(json, CachedHomeData::class.java)
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        const val DEFAULT_BASE_URL = "https://vsmov.com/"
        const val DEFAULT_COBEPHIM_URL = "https://cobephim.help/"
        const val DEFAULT_MEPHIM_URL = "https://mephim.cc/"
        const val DEFAULT_KKPHIM_URL = "https://phimapi.com/"
        const val DEFAULT_MOTPHIM_URL = "https://motphime.com/"
        const val DEFAULT_NGUONC_URL = "https://phim.nguonc.com/"
        private const val KEY_HISTORY = "watch_history"
        private const val KEY_FAVORITES = "favorites"
        private const val KEY_SEARCHES = "recent_searches"
        private const val KEY_BASE_URL = "api_base_url"
        private const val KEY_API_SOURCES = "api_sources_list"
        private const val KEY_LAST_SYNC_DATE = "last_sync_date"
        private const val KEY_LAST_SYNC_TEXT = "last_sync_text"
        private const val KEY_DOH_ENABLED = "doh_cloudflare_enabled"
        private const val KEY_HOME_CACHE = "home_movies_cache_v1"

        fun normalizeBaseUrl(raw: String): String {
            var url = raw.trim()
            if (url.isBlank()) return DEFAULT_BASE_URL
            if (!url.startsWith("http://") && !url.startsWith("https://")) {
                url = "https://$url"
            }
            if (!url.endsWith("/")) {
                url = "$url/"
            }
            return url
        }
    }
}
