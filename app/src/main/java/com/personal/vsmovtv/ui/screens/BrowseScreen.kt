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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.ui.window.Dialog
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
    var countries by remember { mutableStateOf<List<TaxonomyItem>>(emptyList()) }
    var selectedCategorySlug by remember { mutableStateOf("") }
    var selectedCountrySlug by remember { mutableStateOf("") }
    var selectedYear by remember { mutableStateOf("") }
    var selectedStatus by remember { mutableStateOf("") } // "", "ongoing", "completed"
    var selectedSort by remember { mutableStateOf("latest") } // "latest", "year", "name"
    var showFilterPanel by remember { mutableStateOf(false) }
    var movies by remember { mutableStateOf<List<MovieItem>>(emptyList()) }
    var currentPage by remember { mutableIntStateOf(1) }
    var totalPages by remember { mutableIntStateOf(1) }
    val gridState = rememberLazyGridState()
    var isLoading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var retryTick by remember { mutableIntStateOf(0) }

    suspend fun fetchPage(targetMode: BrowseMode, catSlug: String, countrySlug: String, page: Int): Pair<List<MovieItem>, Int> {
        val resp = when {
            catSlug.isNotBlank() -> VsmovApi.instance.getMoviesByCategory(catSlug, page)
            countrySlug.isNotBlank() -> VsmovApi.instance.getMoviesByCountry(countrySlug, page)
            targetMode == BrowseMode.MOVIES -> VsmovApi.instance.getMovieList("phim-le", page)
            targetMode == BrowseMode.SERIES -> VsmovApi.instance.getMovieList("phim-bo", page)
            targetMode == BrowseMode.TRENDING -> VsmovApi.instance.getMovieList("thinh-hanh", page)
            targetMode == BrowseMode.ALL -> VsmovApi.instance.getMovieList("phim-moi-cap-nhat", page)
            else -> VsmovApi.instance.getMoviesByCategory("hanh-dong", page)
        }
        var items = resp.items.distinctBy { it.slug }
        if (selectedYear.isNotBlank()) {
            items = items.filter { it.year?.toString() == selectedYear }
        }
        if (selectedStatus == "completed") {
            items = items.filter { it.episodeCurrent.orEmpty().contains("Full", ignoreCase = true) || it.episodeCurrent.orEmpty().contains("Hoàn", ignoreCase = true) }
        } else if (selectedStatus == "ongoing") {
            items = items.filter { it.episodeCurrent.orEmpty().contains("Tập", ignoreCase = true) && !it.episodeCurrent.orEmpty().contains("Hoàn", ignoreCase = true) }
        }
        items = when (selectedSort) {
            "year" -> items.sortedByDescending { it.year ?: 0 }
            "name" -> items.sortedBy { it.name.lowercase() }
            else -> items
        }
        return items to (resp.pagination?.totalPages ?: 1)
    }

    LaunchedEffect(Unit) {
        if (categories.isEmpty()) {
            runCatching { categories = VsmovApi.instance.getCategories().data?.items.orEmpty() }
        }
        if (countries.isEmpty()) {
            runCatching { countries = VsmovApi.instance.getCountries().data?.items.orEmpty() }
        }
    }

    // Reset to page 1 when switching mode or filters
    LaunchedEffect(activeMode, selectedCategorySlug, selectedCountrySlug, selectedYear, selectedStatus, selectedSort) {
        currentPage = 1
    }

    LaunchedEffect(activeMode, selectedCategorySlug, selectedCountrySlug, selectedYear, selectedStatus, selectedSort, currentPage, retryTick) {
        isLoading = true
        errorMsg = null
        try {
            val (items, pages) = kotlinx.coroutines.withTimeout(12_000L) {
                fetchPage(activeMode, selectedCategorySlug, selectedCountrySlug, currentPage)
            }
            movies = items
            totalPages = pages.coerceAtLeast(1)
            if (items.isEmpty()) {
                errorMsg = "Không có phim nào khớp bộ lọc này."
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
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = hPad)
        ) {
            Text(
                text = "Khám Phá",
                color = TextPrimary,
                fontSize = if (isTv) 22.sp else 19.sp,
                fontWeight = FontWeight.Bold
            )
            val hasFilter = selectedCountrySlug.isNotBlank() || selectedYear.isNotBlank() || selectedStatus.isNotBlank()
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (hasFilter) {
                    FilterChipItem(
                        label = "Xóa lọc",
                        selected = false,
                        onClick = {
                            selectedCountrySlug = ""
                            selectedYear = ""
                            selectedStatus = ""
                        }
                    )
                }
                FilterChipItem(
                    label = if (showFilterPanel) "Ẩn bộ lọc ▲" else "Bộ lọc ▼",
                    selected = showFilterPanel || hasFilter,
                    onClick = { showFilterPanel = !showFilterPanel }
                )
            }
        }

        if (showFilterPanel) {
            var draftCat by remember(showFilterPanel) { mutableStateOf(selectedCategorySlug) }
            var draftCountry by remember(showFilterPanel) { mutableStateOf(selectedCountrySlug) }
            var draftYear by remember(showFilterPanel) { mutableStateOf(selectedYear) }
            var draftStatus by remember(showFilterPanel) { mutableStateOf(selectedStatus) }
            var draftSort by remember(showFilterPanel) { mutableStateOf(selectedSort) }

            val catOptions = remember(categories) { listOf("" to "Tất cả thể loại") + categories.map { it.slug to it.name } }
            val countryOptions = remember(countries) { listOf("" to "Tất cả quốc gia") + countries.map { it.slug to it.name } }
            val yearOptions = remember { listOf("" to "Tất cả năm") + (2026 downTo 1900).map { it.toString() to "Năm $it" } }
            val statusOptions = remember { listOf("" to "Tất cả trạng thái", "ongoing" to "Đang chiếu", "completed" to "Đã hoàn tất") }
            val sortOptions = remember { listOf("latest" to "Mới cập nhật", "year" to "Năm sản xuất", "name" to "Tên A → Z") }

            Dialog(onDismissRequest = { showFilterPanel = false }) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(SurfaceDark)
                        .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(18.dp))
                        .padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Bộ lọc phim", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Lọc phim theo thể loại, quốc gia, năm và trạng thái.", color = TextSecondary, fontSize = 12.sp)

                    FilterDropdownField("THỂ LOẠI", draftCat, catOptions) { draftCat = it }
                    FilterDropdownField("QUỐC GIA", draftCountry, countryOptions) { draftCountry = it }
                    FilterDropdownField("NĂM PHÁT HÀNH", draftYear, yearOptions) { draftYear = it }
                    FilterDropdownField("TRẠNG THÁI", draftStatus, statusOptions) { draftStatus = it }
                    FilterDropdownField("SẮP XẾP", draftSort, sortOptions) { draftSort = it }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(SurfaceElevated)
                                .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
                                .clickable {
                                    selectedCategorySlug = ""
                                    selectedCountrySlug = ""
                                    selectedYear = ""
                                    selectedStatus = ""
                                    selectedSort = "latest"
                                    showFilterPanel = false
                                }
                                .padding(vertical = 11.dp)
                        ) {
                            Text("↺ Xóa lọc", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(AccentGold)
                                .clickable {
                                    selectedCategorySlug = draftCat
                                    selectedCountrySlug = draftCountry
                                    selectedYear = draftYear
                                    selectedStatus = draftStatus
                                    selectedSort = draftSort
                                    showFilterPanel = false
                                }
                                .padding(vertical = 11.dp)
                        ) {
                            Text("✓ Áp dụng", color = BgDark, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold)
                        }
                    }
                }
            }
        }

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

@Composable
private fun FilterDropdownField(
    title: String,
    selectedValue: String,
    options: List<Pair<String, String>>,
    onSelect: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedLabel = options.firstOrNull { it.first == selectedValue }?.second ?: options.firstOrNull()?.second.orEmpty()

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(text = title, color = TextSecondary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Box {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(BgDark)
                    .border(
                        1.dp,
                        if (expanded) AccentGold else Color.White.copy(alpha = 0.14f),
                        RoundedCornerShape(10.dp)
                    )
                    .clickable { expanded = true }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Text(text = selectedLabel, color = TextPrimary, fontSize = 13.sp, maxLines = 1)
                Text(text = "▼", color = AccentGold, fontSize = 11.sp)
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier
                    .background(SurfaceElevated)
                    .heightIn(max = 260.dp)
            ) {
                options.forEach { (value, label) ->
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = label,
                                color = if (value == selectedValue) AccentGold else TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = if (value == selectedValue) FontWeight.Bold else FontWeight.Normal
                            )
                        },
                        onClick = {
                            onSelect(value)
                            expanded = false
                        }
                    )
                }
            }
        }
    }
}
