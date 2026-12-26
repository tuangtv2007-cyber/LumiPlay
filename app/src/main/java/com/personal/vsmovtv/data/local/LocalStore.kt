package com.personal.vsmovtv.data.local

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.personal.vsmovtv.data.model.FavoriteItem
import com.personal.vsmovtv.data.model.WatchHistoryItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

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

    companion object {
        const val DEFAULT_BASE_URL = "https://vsmov.com/"
        private const val KEY_HISTORY = "watch_history"
        private const val KEY_FAVORITES = "favorites"
        private const val KEY_SEARCHES = "recent_searches"
        private const val KEY_BASE_URL = "api_base_url"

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
