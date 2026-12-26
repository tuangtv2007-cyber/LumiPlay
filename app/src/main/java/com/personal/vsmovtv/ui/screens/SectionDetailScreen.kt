package com.personal.vsmovtv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.vsmovtv.data.api.CobephimApi
import com.personal.vsmovtv.data.api.VsmovApi
import com.personal.vsmovtv.data.model.MovieItem
import com.personal.vsmovtv.ui.components.MoviePosterCard
import com.personal.vsmovtv.ui.theme.*

@Composable
fun SectionDetailScreen(
    title: String,
    sectionKey: String,
    onBack: () -> Unit,
    onMovieClick: (slug: String, source: String) -> Unit
) {
    val isTv = LocalIsTv.current
    var movies by remember(sectionKey) { mutableStateOf<List<MovieItem>>(emptyList()) }
    var currentPage by remember(sectionKey) { mutableIntStateOf(1) }
    var totalPages by remember(sectionKey) { mutableIntStateOf(1) }
    var isLoading by remember(sectionKey) { mutableStateOf(true) }
    var isLoadingMore by remember(sectionKey) { mutableStateOf(false) }

    suspend fun loadPage(page: Int): Pair<List<MovieItem>, Int> {
        return when {
            sectionKey == "cobephim-hot" -> {
                val list = runCatching { CobephimApi.instance.getHotMovies().result.map { it.toMovieItem() } }
                    .getOrDefault(emptyList())
                list to 1
            }
            sectionKey.startsWith("list:") -> {
                val slug = sectionKey.removePrefix("list:")
                val resp = VsmovApi.instance.getMovieList(slug, page)
                resp.items to (resp.pagination?.totalPages ?: 1)
            }
            sectionKey.startsWith("cat:") -> {
                val slug = sectionKey.removePrefix("cat:")
                val resp = VsmovApi.instance.getMoviesByCategory(slug, page)
                resp.items to (resp.pagination?.totalPages ?: 1)
            }
            else -> emptyList<MovieItem>() to 1
        }
    }

    LaunchedEffect(sectionKey) {
        isLoading = true
        currentPage = 1
        try {
            val (items, pages) = loadPage(1)
            movies = items
            totalPages = pages
        } catch (_: Exception) {
            movies = emptyList()
        } finally {
            isLoading = false
        }
    }

    LaunchedEffect(currentPage) {
        if (currentPage <= 1) return@LaunchedEffect
        isLoadingMore = true
        try {
            val (items, _) = loadPage(currentPage)
            val existing = movies.map { "${it.source}_${it.slug}" }.toHashSet()
            movies = movies + items.filterNot { "${it.source}_${it.slug}" in existing }
        } catch (_: Exception) {
        } finally {
            isLoadingMore = false
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (isTv) 28.dp else 14.dp, vertical = 12.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(SurfaceElevated)
                    .border(1.dp, Color.White.copy(alpha = 0.14f), CircleShape)
                    .clickable { onBack() }
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Quay lại",
                    tint = Color.White,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = title,
                color = TextPrimary,
                fontSize = if (isTv) 22.sp else 17.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = AccentGold)
            }
        } else {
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
                    itemsIndexed(movies, key = { _, m -> "${m.source}_${m.slug}" }) { index, movie ->
                        if (index >= movies.size - 6 && currentPage < totalPages && !isLoadingMore) {
                            LaunchedEffect(currentPage) {
                                currentPage += 1
                            }
                        }
                        MoviePosterCard(
                            movie = movie,
                            showSourceBadge = sectionKey == "cobephim-hot",
                            fillWidth = true,
                            onClick = { onMovieClick(movie.slug, movie.source) }
                        )
                    }
                }
            }
        }
    }
}
