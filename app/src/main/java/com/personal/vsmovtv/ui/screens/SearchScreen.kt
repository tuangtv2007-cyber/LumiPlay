package com.personal.vsmovtv.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.vsmovtv.data.api.CobephimApi
import com.personal.vsmovtv.data.api.MephimApi
import com.personal.vsmovtv.data.api.VsmovApi
import com.personal.vsmovtv.data.local.LocalStore
import com.personal.vsmovtv.data.model.MovieItem
import com.personal.vsmovtv.ui.components.MoviePosterCard
import com.personal.vsmovtv.ui.theme.*
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun SearchScreen(
    localStore: LocalStore,
    onMovieClick: (slug: String, source: String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val recentSearches by localStore.recentSearches.collectAsState()
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<MovieItem>>(emptyList()) }
    var trendingMovies by remember { mutableStateOf<List<MovieItem>>(emptyList()) }
    var isSearching by remember { mutableStateOf(false) }
    var hasSearched by remember { mutableStateOf(false) }
    var btnFocused by remember { mutableStateOf(false) }

    suspend fun runSearchQuery(kw: String, saveHistory: Boolean) {
        val trimmed = kw.trim()
        if (trimmed.isBlank()) {
            results = emptyList()
            hasSearched = false
            return
        }
        if (saveHistory) localStore.addSearchKeyword(trimmed)
        isSearching = true
        hasSearched = true
        try {
            coroutineScope {
                val vsmovDeferred = async {
                    runCatching { VsmovApi.instance.searchMovies(trimmed, 1).items }
                        .getOrDefault(emptyList())
                }
                val cobephimDeferred = async {
                    runCatching { CobephimApi.instance.searchMovies(trimmed).result.map { it.toMovieItem() } }
                        .getOrDefault(emptyList())
                }
                val mephimDeferred = async {
                    runCatching { MephimApi.searchMovies(trimmed) }
                        .getOrDefault(emptyList())
                }
                val vsmovList = vsmovDeferred.await()
                val cobeList = cobephimDeferred.await()
                val mephimList = mephimDeferred.await()

                val allSecondaryKeys = (cobeList + mephimList)
                    .map { it.name.lowercase().replace(Regex("[^a-z0-9]"), "") }
                    .toHashSet()
                val mergedVsmov = vsmovList.map { m ->
                    val k = m.name.lowercase().replace(Regex("[^a-z0-9]"), "")
                    if (k.isNotBlank() && k in allSecondaryKeys) m.copy(hasMultipleSources = true) else m
                }
                val seenKeys = vsmovList.map { it.name.lowercase().replace(Regex("[^a-z0-9]"), "") }.toMutableSet()
                val uniqueCobe = cobeList.filter { c ->
                    val k = c.name.lowercase().replace(Regex("[^a-z0-9]"), "")
                    k.isBlank() || seenKeys.add(k)
                }
                val uniqueMephim = mephimList.filter { m ->
                    val k = m.name.lowercase().replace(Regex("[^a-z0-9]"), "")
                    k.isBlank() || seenKeys.add(k)
                }
                results = mergedVsmov + uniqueCobe + uniqueMephim
            }
        } catch (_: Exception) {
            results = emptyList()
        } finally {
            isSearching = false
        }
    }

    // Load trending recommendations when opening Search screen
    LaunchedEffect(Unit) {
        try {
            coroutineScope {
                val hot = async {
                    runCatching { CobephimApi.instance.getHotMovies().result.map { it.toMovieItem() } }
                        .getOrDefault(emptyList())
                }
                val latest = async {
                    runCatching { VsmovApi.instance.getMovieList("phim-moi-cap-nhat", 1).items }
                        .getOrDefault(emptyList())
                }
                trendingMovies = (hot.await().take(9) + latest.await().take(12))
                    .distinctBy { it.name.lowercase().trim() }
            }
        } catch (_: Exception) {
        }
    }

    // Live instant search as user types (>= 2 characters, 350ms debounce)
    LaunchedEffect(query) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            results = emptyList()
            hasSearched = false
            isSearching = false
            return@LaunchedEffect
        }
        if (trimmed.length >= 2) {
            delay(350L)
            runSearchQuery(trimmed, saveHistory = false)
        }
    }

    fun performSearch(kw: String) {
        query = kw.trim()
        scope.launch { runSearchQuery(query, saveHistory = true) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
            .statusBarsPadding()
            .padding(top = 14.dp)
    ) {
        Text(
            text = "Tìm Kiếm Phim",
            color = TextPrimary,
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 16.dp)
        )

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Gõ vài chữ để gợi ý ngay...", color = TextSecondary, fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = AccentGold, modifier = Modifier.size(18.dp)) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Default.Close, contentDescription = "Xóa", tint = TextSecondary, modifier = Modifier.size(18.dp))
                        }
                    }
                },
                singleLine = true,
                textStyle = LocalTextStyle.current.copy(fontSize = 14.sp),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { performSearch(query) }),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = AccentGold,
                    unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
                    focusedTextColor = TextPrimary,
                    unfocusedTextColor = TextPrimary,
                    focusedContainerColor = SurfaceDark,
                    unfocusedContainerColor = SurfaceDark
                ),
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (btnFocused) Color.White else AccentGold)
                    .border(
                        BorderStroke(if (btnFocused) 2.dp else 0.dp, AccentGold),
                        RoundedCornerShape(10.dp)
                    )
                    .onFocusChanged { btnFocused = it.isFocused }
                    .focusable()
                    .clickable { performSearch(query) }
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Text("Tìm", color = BgDark, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            }
        }

        if (recentSearches.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(recentSearches) { kw ->
                    FilterChipItem(
                        label = kw,
                        selected = false,
                        onClick = { performSearch(kw) }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        val displayList = if (query.trim().length >= 2 || hasSearched) results else trendingMovies
        val sectionLabel = when {
            isSearching -> "Đang tìm gợi ý cho \"${query.trim()}\"..."
            query.trim().length >= 2 || hasSearched -> "Kết quả gợi ý (${results.size})"
            else -> "Phim Đề Xuất Đang Hot"
        }

        Text(
            text = sectionLabel,
            color = AccentGold,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
        )

        when {
            isSearching && displayList.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = AccentGold)
                }
            }
            (query.trim().length >= 2 || hasSearched) && !isSearching && results.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Không tìm thấy phim nào cho \"$query\"", color = TextSecondary, fontSize = 14.sp)
                }
            }
            else -> {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val cols = gridColumnsFor(maxWidth)
                    val hPad = if (maxWidth < 600.dp) 12.dp else 24.dp
                    val spacing = if (maxWidth < 600.dp) 10.dp else 16.dp
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(cols),
                        contentPadding = PaddingValues(horizontal = hPad, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(spacing),
                        verticalArrangement = Arrangement.spacedBy(spacing),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(displayList, key = { "${it.source}_${it.slug}" }) { movie ->
                            MoviePosterCard(
                                movie = movie,
                                showSourceBadge = true,
                                fillWidth = true,
                                onClick = {
                                    if (query.trim().length >= 2) localStore.addSearchKeyword(query.trim())
                                    onMovieClick(movie.slug, movie.source)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}
