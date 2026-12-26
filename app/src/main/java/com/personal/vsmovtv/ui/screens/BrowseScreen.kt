package com.personal.vsmovtv.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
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
import com.personal.vsmovtv.data.api.VsmovApi
import com.personal.vsmovtv.data.model.MovieItem
import com.personal.vsmovtv.data.model.TaxonomyItem
import com.personal.vsmovtv.ui.components.MoviePosterCard
import com.personal.vsmovtv.ui.theme.*

enum class BrowseMode {
    MOVIES, SERIES, TRENDING, CATEGORIES, ALL
}

@Composable
fun BrowseScreen(
    mode: BrowseMode,
    onMovieClick: (String) -> Unit
) {
    val isTv = LocalIsTv.current
    var activeMode by remember(mode) { mutableStateOf(mode) }
    var categories by remember { mutableStateOf<List<TaxonomyItem>>(emptyList()) }
    var selectedCategorySlug by remember { mutableStateOf("hanh-dong") }
    var movies by remember { mutableStateOf<List<MovieItem>>(emptyList()) }
    var currentPage by remember { mutableIntStateOf(1) }
    var totalPages by remember { mutableIntStateOf(1) }
    val gridState = rememberLazyGridState()
    var isLoading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var retryTick by remember { mutableIntStateOf(0) }

    suspend fun fetchPage(targetMode: BrowseMode, catSlug: String, page: Int): Pair<List<MovieItem>, Int> {
        val resp = when (targetMode) {
            BrowseMode.MOVIES -> VsmovApi.instance.getMovieList("phim-le", page)
            BrowseMode.SERIES -> VsmovApi.instance.getMovieList("phim-bo", page)
            BrowseMode.TRENDING -> VsmovApi.instance.getMovieList("thinh-hanh", page)
            BrowseMode.ALL -> VsmovApi.instance.getMovieList("phim-moi-cap-nhat", page)
            BrowseMode.CATEGORIES -> VsmovApi.instance.getMoviesByCategory(catSlug, page)
        }
        return resp.items.distinctBy { it.slug } to (resp.pagination?.totalPages ?: 1)
    }

    LaunchedEffect(activeMode) {
        if (activeMode == BrowseMode.CATEGORIES && categories.isEmpty()) {
            try {
                categories = VsmovApi.instance.getCategories().data?.items.orEmpty()
                if (categories.isNotEmpty() && categories.none { it.slug == selectedCategorySlug }) {
                    selectedCategorySlug = categories.first().slug
                }
            } catch (_: Exception) {
            }
        }
    }

    // Reset to page 1 when switching mode or category
    LaunchedEffect(activeMode, selectedCategorySlug) {
        currentPage = 1
    }

    LaunchedEffect(activeMode, selectedCategorySlug, currentPage, retryTick) {
        isLoading = true
        errorMsg = null
        try {
            val (items, pages) = kotlinx.coroutines.withTimeout(12_000L) {
                fetchPage(activeMode, selectedCategorySlug, currentPage)
            }
            movies = items
            totalPages = pages.coerceAtLeast(1)
            if (items.isEmpty()) {
                errorMsg = "Không có phim nào trong mục này."
            }
        } catch (e: Exception) {
            movies = emptyList()
            errorMsg = "Lỗi tải phim: ${e.localizedMessage ?: "Hết thời gian kết nối"}"
        } finally {
            isLoading = false
        }
    }

    LaunchedEffect(movies) {
        if (movies.isNotEmpty()) {
            runCatching { gridState.scrollToItem(0) }
        }
    }

    val hPad = if (isTv) 28.dp else 16.dp

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
            .statusBarsPadding()
            .padding(top = 14.dp)
    ) {
        Text(
            text = "Khám Phá",
            color = TextPrimary,
            fontSize = if (isTv) 22.sp else 19.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = hPad)
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Main Browse Tabs matching user's exact request: Phim lẻ | Phim bộ | Thịnh hành | Thể loại | Tất cả
        val mainTabs = listOf(
            BrowseMode.MOVIES to "Phim lẻ",
            BrowseMode.SERIES to "Phim bộ",
            BrowseMode.TRENDING to "Thịnh hành",
            BrowseMode.CATEGORIES to "Thể loại",
            BrowseMode.ALL to "Tất cả"
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = hPad),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(mainTabs) { (m, label) ->
                FilterChipItem(
                    label = label,
                    selected = activeMode == m,
                    onClick = { activeMode = m }
                )
            }
        }

        if (activeMode == BrowseMode.CATEGORIES && categories.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            LazyRow(
                contentPadding = PaddingValues(horizontal = hPad),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(categories, key = { it.slug }) { cat ->
                    FilterChipItem(
                        label = cat.name,
                        selected = cat.slug == selectedCategorySlug,
                        onClick = { selectedCategorySlug = cat.slug }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        when {
            isLoading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = AccentGold)
                }
            }
            errorMsg != null && movies.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(text = errorMsg!!, color = TextSecondary, fontSize = 13.sp)
                        Spacer(modifier = Modifier.height(10.dp))
                        FilterChipItem(
                            label = "Thử lại",
                            selected = true,
                            onClick = { retryTick += 1 }
                        )
                    }
                }
            }
            else -> {
                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val cols = gridColumnsFor(maxWidth)
                    val gridPad = if (maxWidth < 600.dp) 12.dp else 24.dp
                    val spacing = if (maxWidth < 600.dp) 10.dp else 16.dp
                    LazyVerticalGrid(
                        state = gridState,
                        columns = GridCells.Fixed(cols),
                        contentPadding = PaddingValues(horizontal = gridPad, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(spacing),
                        verticalArrangement = Arrangement.spacedBy(spacing),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(movies, key = { idx, m -> "${m.slug}_$idx" }) { _, movie ->
                            MoviePosterCard(
                                movie = movie,
                                fillWidth = true,
                                onClick = { onMovieClick(movie.slug) }
                            )
                        }
                        if (totalPages > 1) {
                            item(span = { GridItemSpan(maxLineSpan) }) {
                                PaginationBar(
                                    currentPage = currentPage,
                                    totalPages = totalPages,
                                    onSelectPage = { page -> currentPage = page }
                                )
                            }
                        }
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
    val isTv = LocalIsTv.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(
                when {
                    selected -> SurfaceElevated
                    focused -> SurfaceElevated
                    else -> SurfaceDark
                }
            )
            .border(
                BorderStroke(
                    width = if (focused) 2.dp else 1.dp,
                    color = when {
                        focused -> Color.White
                        selected -> AccentGold.copy(alpha = 0.7f)
                        else -> Color.White.copy(alpha = 0.14f)
                    }
                ),
                RoundedCornerShape(16.dp)
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onClick() }
            .padding(
                horizontal = if (isTv) 14.dp else 11.dp,
                vertical = if (isTv) 7.dp else 6.dp
            )
    ) {
        Text(
            text = label,
            color = when {
                selected -> AccentGold
                focused -> Color.White
                else -> TextPrimary.copy(alpha = 0.85f)
            },
            fontSize = if (isTv) 12.sp else 11.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
fun PaginationBar(
    currentPage: Int,
    totalPages: Int,
    onSelectPage: (Int) -> Unit
) {
    val pages = buildList {
        val start = (currentPage - 2).coerceAtLeast(1)
        val end = (currentPage + 2).coerceAtMost(totalPages)
        if (start > 1) {
            add(1)
            if (start > 2) add(-1) // ellipsis
        }
        for (p in start..end) add(p)
        if (end < totalPages) {
            if (end < totalPages - 1) add(-1)
            add(totalPages)
        }
    }

    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 14.dp)
    ) {
        if (currentPage > 1) {
            PageNumberBox(
                label = "‹",
                selected = false,
                onClick = { onSelectPage(currentPage - 1) }
            )
        }
        pages.forEach { p ->
            if (p == -1) {
                Text("...", color = TextSecondary, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 2.dp))
            } else {
                PageNumberBox(
                    label = p.toString(),
                    selected = p == currentPage,
                    onClick = { onSelectPage(p) }
                )
            }
        }
        if (currentPage < totalPages) {
            PageNumberBox(
                label = "›",
                selected = false,
                onClick = { onSelectPage(currentPage + 1) }
            )
        }
    }
}

@Composable
private fun PageNumberBox(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .defaultMinSize(minWidth = 34.dp, minHeight = 34.dp)
            .clip(RoundedCornerShape(8.dp))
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
                    color = if (focused) Color.White else Color.White.copy(alpha = 0.14f)
                ),
                RoundedCornerShape(8.dp)
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            color = if (selected) BgDark else Color.White,
            fontSize = 12.sp,
            fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.Medium
        )
    }
}
