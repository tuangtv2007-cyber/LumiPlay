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
import com.personal.vsmovtv.data.api.VsmovApi
import com.personal.vsmovtv.data.local.LocalStore
import com.personal.vsmovtv.data.model.MovieItem
import com.personal.vsmovtv.ui.components.MoviePosterCard
import com.personal.vsmovtv.ui.theme.*
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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
    var isSearching by remember { mutableStateOf(false) }
    var hasSearched by remember { mutableStateOf(false) }
    var btnFocused by remember { mutableStateOf(false) }

    fun performSearch(kw: String) {
        val trimmed = kw.trim()
        if (trimmed.isBlank()) return
        query = trimmed
        localStore.addSearchKeyword(trimmed)
        scope.launch {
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
                    val vsmovList = vsmovDeferred.await()
                    val cobeList = cobephimDeferred.await()
                    val cobeKeys = cobeList.map { it.name.lowercase().replace(Regex("[^a-z0-9]"), "") }.toHashSet()
                    val mergedVsmov = vsmovList.map { m ->
                        val k = m.name.lowercase().replace(Regex("[^a-z0-9]"), "")
                        if (k.isNotBlank() && k in cobeKeys) m.copy(hasMultipleSources = true) else m
                    }
                    val vsmovKeys = vsmovList.map { it.name.lowercase().replace(Regex("[^a-z0-9]"), "") }.toHashSet()
                    val uniqueCobe = cobeList.filterNot { c ->
                        val k = c.name.lowercase().replace(Regex("[^a-z0-9]"), "")
                        k.isNotBlank() && k in vsmovKeys
                    }
                    results = mergedVsmov + uniqueCobe
                }
            } catch (_: Exception) {
                results = emptyList()
            } finally {
                isSearching = false
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
            .statusBarsPadding()
            .padding(top = 16.dp)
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
                placeholder = { Text("Nhập tên phim...", color = TextSecondary, fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = AccentGold, modifier = Modifier.size(18.dp)) },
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
            Spacer(modifier = Modifier.width(10.dp))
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
                    .padding(horizontal = 18.dp, vertical = 14.dp)
            ) {
                Text("Tìm", color = BgDark, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }

        if (recentSearches.isNotEmpty()) {
            Spacer(modifier = Modifier.height(14.dp))
            LazyRow(
                contentPadding = PaddingValues(horizontal = 28.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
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

        Spacer(modifier = Modifier.height(18.dp))

        when {
            isSearching -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = AccentGold)
                }
            }
            hasSearched && results.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Không tìm thấy phim nào cho \"$query\"", color = TextSecondary, fontSize = 16.sp)
                }
            }
            else -> {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val cols = when {
                        maxWidth < 460.dp -> 3
                        maxWidth < 720.dp -> 4
                        maxWidth < 1000.dp -> 5
                        else -> 6
                    }
                    val hPad = if (maxWidth < 600.dp) 12.dp else 24.dp
                    val spacing = if (maxWidth < 600.dp) 10.dp else 16.dp
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(cols),
                        contentPadding = PaddingValues(horizontal = hPad, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(spacing),
                        verticalArrangement = Arrangement.spacedBy(spacing),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(results, key = { "${it.source}_${it.slug}" }) { movie ->
                            MoviePosterCard(
                                movie = movie,
                                showSourceBadge = true,
                                fillWidth = true,
                                onClick = { onMovieClick(movie.slug, movie.source) }
                            )
                        }
                    }
                }
            }
        }
    }
}
