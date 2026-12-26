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
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.vsmovtv.BuildConfig
import com.personal.vsmovtv.data.api.VsmovApi
import com.personal.vsmovtv.data.model.MovieItem
import com.personal.vsmovtv.data.model.TaxonomyItem
import com.personal.vsmovtv.ui.components.MoviePosterCard
import com.personal.vsmovtv.ui.theme.*

enum class BrowseMode {
    SERIES, MOVIES, CATEGORIES
}

@Composable
fun BrowseScreen(
    mode: BrowseMode,
    onMovieClick: (String) -> Unit
) {
    var activeMode by remember(mode) { mutableStateOf(mode) }
    var categories by remember { mutableStateOf<List<TaxonomyItem>>(emptyList()) }
    var selectedSlug by remember(activeMode) {
        mutableStateOf(
            when (activeMode) {
                BrowseMode.SERIES -> "phim-bo"
                BrowseMode.MOVIES -> "phim-le"
                BrowseMode.CATEGORIES -> "hanh-dong"
            }
        )
    }
    var movies by remember { mutableStateOf<List<MovieItem>>(emptyList()) }
    var currentPage by remember { mutableIntStateOf(1) }
    var totalPages by remember { mutableIntStateOf(1) }
    var isLoading by remember { mutableStateOf(true) }
    var isLoadingMore by remember { mutableStateOf(false) }

    LaunchedEffect(activeMode) {
        if (activeMode == BrowseMode.CATEGORIES && categories.isEmpty()) {
            try {
                categories = VsmovApi.instance.getCategories().data?.items.orEmpty()
                if (categories.isNotEmpty() && categories.none { it.slug == selectedSlug }) {
                    selectedSlug = categories.first().slug
                }
            } catch (_: Exception) {
            }
        }
    }

    LaunchedEffect(activeMode, selectedSlug) {
        isLoading = true
        currentPage = 1
        try {
            val resp = when (activeMode) {
                BrowseMode.SERIES, BrowseMode.MOVIES -> VsmovApi.instance.getMovieList(selectedSlug, 1)
                BrowseMode.CATEGORIES -> VsmovApi.instance.getMoviesByCategory(selectedSlug, 1)
            }
            movies = resp.items
            totalPages = resp.pagination?.totalPages ?: 1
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
            val resp = when (activeMode) {
                BrowseMode.SERIES, BrowseMode.MOVIES -> VsmovApi.instance.getMovieList(selectedSlug, currentPage)
                BrowseMode.CATEGORIES -> VsmovApi.instance.getMoviesByCategory(selectedSlug, currentPage)
            }
            val existingSlugs = movies.map { it.slug }.toHashSet()
            movies = movies + resp.items.filterNot { it.slug in existingSlugs }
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
            .padding(top = 16.dp)
    ) {
        val headerTitle = when (activeMode) {
            BrowseMode.SERIES -> "Phim Bộ"
            BrowseMode.MOVIES -> "Phim Lẻ"
            BrowseMode.CATEGORIES -> "Thể Loại"
        }

        Text(
            text = if (BuildConfig.IS_TV) headerTitle else "Khám Phá",
            color = TextPrimary,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = if (BuildConfig.IS_TV) 28.dp else 16.dp)
        )

        if (!BuildConfig.IS_TV) {
            Spacer(modifier = Modifier.height(10.dp))
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val modes = listOf(
                    BrowseMode.SERIES to "Phim Bộ",
                    BrowseMode.MOVIES to "Phim Lẻ",
                    BrowseMode.CATEGORIES to "Thể Loại"
                )
                items(modes) { (m, label) ->
                    FilterChipItem(
                        label = label,
                        selected = activeMode == m,
                        onClick = { activeMode = m }
                    )
                }
            }
        }

        if (activeMode == BrowseMode.CATEGORIES && categories.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            LazyRow(
                contentPadding = PaddingValues(horizontal = if (BuildConfig.IS_TV) 28.dp else 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(categories, key = { it.slug }) { cat ->
                    FilterChipItem(
                        label = cat.name,
                        selected = cat.slug == selectedSlug,
                        onClick = { selectedSlug = cat.slug }
                    )
                }
            }
        } else if (activeMode != BrowseMode.CATEGORIES) {
            val quickTabs = if (activeMode == BrowseMode.SERIES) {
                listOf("phim-bo" to "Tất cả Phim Bộ", "hoat-hinh" to "Hoạt Hình", "dang-chieu" to "Đang Chiếu")
            } else {
                listOf("phim-le" to "Tất cả Phim Lẻ", "chieu-rap" to "Chiếu Rạp", "thuyet-minh" to "Thuyết Minh")
            }
            Spacer(modifier = Modifier.height(12.dp))
            LazyRow(
                contentPadding = PaddingValues(horizontal = if (BuildConfig.IS_TV) 28.dp else 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(quickTabs) { (slug, label) ->
                    FilterChipItem(
                        label = label,
                        selected = slug == selectedSlug,
                        onClick = { selectedSlug = slug }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        if (isLoading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = AccentOrange)
            }
        } else {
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
                    itemsIndexed(movies, key = { _, m -> m.slug }) { index, movie ->
                        if (index >= movies.size - 6 && currentPage < totalPages && !isLoadingMore) {
                            LaunchedEffect(currentPage) {
                                currentPage += 1
                            }
                        }
                        MoviePosterCard(
                            movie = movie,
                            fillWidth = true,
                            onClick = { onMovieClick(movie.slug) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun FilterChipItem(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val isTv = BuildConfig.IS_TV
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(
                when {
                    selected -> AccentGold
                    focused -> SurfaceElevated
                    else -> SurfaceDark
                }
            )
            .border(
                BorderStroke(
                    width = if (focused) 2.dp else 1.dp,
                    color = if (focused) Color.White else Color.White.copy(alpha = 0.12f)
                ),
                RoundedCornerShape(16.dp)
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onClick() }
            .padding(
                horizontal = if (isTv) 14.dp else 10.dp,
                vertical = if (isTv) 7.dp else 5.dp
            )
    ) {
        Text(
            text = label,
            color = when {
                selected -> BgDark
                focused -> Color.White
                else -> TextSecondary
            },
            fontSize = if (isTv) 12.sp else 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}
