package com.personal.vsmovtv.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import coil.compose.AsyncImage
import com.personal.vsmovtv.BuildConfig
import com.personal.vsmovtv.data.api.CobephimApi
import com.personal.vsmovtv.data.api.VsmovApi
import com.personal.vsmovtv.data.local.LocalStore
import com.personal.vsmovtv.data.model.MovieItem
import com.personal.vsmovtv.data.model.WatchHistoryItem
import com.personal.vsmovtv.ui.components.ContinueWatchingCard
import com.personal.vsmovtv.ui.components.MoviePosterCard
import com.personal.vsmovtv.ui.theme.*
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

data class HomeSection(
    val title: String,
    val items: List<MovieItem>,
    val showSourceBadge: Boolean = false
)

data class TopicCardData(
    val title: String,
    val subtitle: String,
    val startColor: Color,
    val endColor: Color,
    val categorySlug: String
)

private val HomeTopics = listOf(
    TopicCardData("Phim Bộ Hot", "Cập nhật mỗi ngày", Color(0xFF3B82F6), Color(0xFF1D4ED8), "phim-bo"),
    TopicCardData("Chiếu Rạp", "Bom tấn màn ảnh", Color(0xFF8B5CF6), Color(0xFF5B21B6), "chieu-rap"),
    TopicCardData("Thuyết Minh", "Dễ xem trên TV", Color(0xFF14B8A6), Color(0xFF0F766E), "thuyet-minh"),
    TopicCardData("Hành Động", "Kịch tính mãn nhãn", Color(0xFFEF4444), Color(0xFF991B1B), "hanh-dong"),
    TopicCardData("Hoạt Hình", "Anime & Gia đình", Color(0xFFF59E0B), Color(0xFFB45309), "hoat-hinh"),
    TopicCardData("Viễn Tưởng", "Thế giới tương lai", Color(0xFFEC4899), Color(0xFF9D174D), "vien-tuong")
)

@Composable
fun HomeScreen(
    localStore: LocalStore,
    onMovieClick: (slug: String, source: String) -> Unit,
    onContinueClick: (WatchHistoryItem) -> Unit,
    onTopicClick: (categorySlug: String) -> Unit = {}
) {
    val history by localStore.history.collectAsState()
    val currentBaseUrl by localStore.baseUrl.collectAsState()
    val manualRefreshToken by localStore.manualRefreshToken.collectAsState()
    var sections by remember { mutableStateOf<List<HomeSection>>(emptyList()) }
    var featuredMovies by remember { mutableStateOf<List<MovieItem>>(emptyList()) }
    var heroIndex by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var refreshTrigger by remember { mutableIntStateOf(0) }
    var lastLoadedAt by remember { mutableLongStateOf(0L) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && lastLoadedAt > 0L) {
                if (System.currentTimeMillis() - lastLoadedAt > 30 * 60 * 1000L) {
                    refreshTrigger += 1
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(currentBaseUrl, refreshTrigger, manualRefreshToken) {
        isLoading = true
        errorMsg = null
        try {
            coroutineScope {
                val cobephimHotDeferred = async {
                    runCatching { CobephimApi.instance.getHotMovies().result.map { it.toMovieItem() } }
                        .getOrDefault(emptyList())
                }
                val latestDeferred = async {
                    runCatching { VsmovApi.instance.getMovieList("phim-moi-cap-nhat", 1).items }
                        .getOrDefault(emptyList())
                }
                val seriesDeferred = async {
                    runCatching { VsmovApi.instance.getMovieList("phim-bo", 1).items }
                        .getOrDefault(emptyList())
                }
                val moviesDeferred = async {
                    runCatching { VsmovApi.instance.getMovieList("phim-le", 1).items }
                        .getOrDefault(emptyList())
                }
                val animeDeferred = async {
                    runCatching { VsmovApi.instance.getMoviesByCategory("hoat-hinh", 1).items }
                        .getOrDefault(emptyList())
                }
                val actionDeferred = async {
                    runCatching { VsmovApi.instance.getMoviesByCategory("hanh-dong", 1).items }
                        .getOrDefault(emptyList())
                }

                val cobephimHot = cobephimHotDeferred.await()
                val latest = latestDeferred.await()
                val series = seriesDeferred.await()
                val movies = moviesDeferred.await()
                val anime = animeDeferred.await()
                val action = actionDeferred.await()

                featuredMovies = (cobephimHot.take(6).ifEmpty { latest.take(6) })
                sections = listOf(
                    HomeSection("Đang Hot Trên Cobephim", cobephimHot, showSourceBadge = true),
                    HomeSection("Phim Mới Cập Nhật (VSMOV)", latest),
                    HomeSection("Phim Bộ Đang Hot", series),
                    HomeSection("Phim Lẻ Chọn Lọc", movies),
                    HomeSection("Hoạt Hình", anime),
                    HomeSection("Hành Động", action)
                ).filter { it.items.isNotEmpty() }

                if (sections.isEmpty()) {
                    errorMsg = "Không thể tải danh sách phim. Hãy kiểm tra mạng hoặc Cài đặt."
                }
                lastLoadedAt = System.currentTimeMillis()
            }
        } catch (e: Exception) {
            errorMsg = "Không thể kết nối: ${e.localizedMessage ?: "Lỗi mạng"}"
        } finally {
            isLoading = false
        }
    }

    if (isLoading) {
        Box(modifier = Modifier.fillMaxSize().background(BgDark), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = AccentGold)
        }
        return
    }

    if (errorMsg != null) {
        Box(modifier = Modifier.fillMaxSize().background(BgDark), contentAlignment = Alignment.Center) {
            Text(text = errorMsg!!, color = TextPrimary, fontSize = 16.sp)
        }
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark),
        contentPadding = PaddingValues(bottom = 48.dp)
    ) {
        if (featuredMovies.isNotEmpty()) {
            item {
                CobephimStyleHeroBanner(
                    movies = featuredMovies,
                    selectedIndex = heroIndex % featuredMovies.size,
                    onSelectIndex = { heroIndex = it },
                    onWatchClick = { m -> onMovieClick(m.slug, m.source) },
                    onRefresh = { refreshTrigger += 1 }
                )
            }
        }

        // Cobephim-style colorful Topic Cards
        val hPad = if (BuildConfig.IS_TV) 28.dp else 16.dp
        val sectionTitleSize = if (BuildConfig.IS_TV) 19.sp else 15.sp

        item {
            Column(modifier = Modifier.padding(top = 14.dp)) {
                Text(
                    text = "Bạn đang quan tâm gì?",
                    color = TextPrimary,
                    fontSize = sectionTitleSize,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = hPad, vertical = 6.dp)
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = hPad),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(HomeTopics) { topic ->
                        TopicCard(topic = topic, onClick = { onTopicClick(topic.categorySlug) })
                    }
                }
            }
        }

        if (history.isNotEmpty()) {
            item {
                Column(modifier = Modifier.padding(top = 18.dp)) {
                    Text(
                        text = "Xem Tiếp",
                        color = TextPrimary,
                        fontSize = sectionTitleSize,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = hPad, vertical = 6.dp)
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = hPad),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(history, key = { it.slug }) { item ->
                            ContinueWatchingCard(
                                item = item,
                                onClick = { onContinueClick(item) }
                            )
                        }
                    }
                }
            }
        }

        items(sections, key = { it.title }) { section ->
            Column(modifier = Modifier.padding(top = 20.dp)) {
                Text(
                    text = section.title,
                    color = TextPrimary,
                    fontSize = sectionTitleSize,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = hPad, vertical = 6.dp)
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = hPad),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(section.items, key = { "${section.title}_${it.source}_${it.slug}" }) { movie ->
                        MoviePosterCard(
                            movie = movie,
                            showSourceBadge = section.showSourceBadge,
                            onClick = { onMovieClick(movie.slug, movie.source) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CobephimStyleHeroBanner(
    movies: List<MovieItem>,
    selectedIndex: Int,
    onSelectIndex: (Int) -> Unit,
    onWatchClick: (MovieItem) -> Unit,
    onRefresh: () -> Unit
) {
    val movie = movies[selectedIndex]
    var watchFocused by remember { mutableStateOf(false) }
    var refreshFocused by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(400.dp)
    ) {
        AsyncImage(
            model = movie.fullThumbUrl(),
            contentDescription = movie.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            BgDark.copy(alpha = 0.96f),
                            BgDark.copy(alpha = 0.62f),
                            Color.Transparent
                        )
                    )
                )
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, BgDark),
                        startY = 440f
                    )
                )
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = if (BuildConfig.IS_TV) 28.dp else 16.dp, bottom = 22.dp, end = if (BuildConfig.IS_TV) 28.dp else 16.dp)
                .fillMaxWidth(if (BuildConfig.IS_TV) 0.56f else 1f)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val isCobephim = movie.source == "cobephim"
                Box(
                    modifier = Modifier
                        .background(if (isCobephim) AccentGold else AccentOrange, RoundedCornerShape(5.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = if (isCobephim) "COBEPHIM HOT" else "VSMOV",
                        color = if (isCobephim) BgDark else Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                if (movie.year > 0) {
                    Box(
                        modifier = Modifier
                            .background(Color.White.copy(alpha = 0.14f), RoundedCornerShape(5.dp))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(movie.year.toString(), color = TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
                movie.quality?.takeIf { it.isNotBlank() }?.let { q ->
                    Box(
                        modifier = Modifier
                            .background(Color.White.copy(alpha = 0.14f), RoundedCornerShape(5.dp))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(q, color = AccentGold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = movie.name,
                color = TextPrimary,
                fontSize = if (BuildConfig.IS_TV) 30.sp else 22.sp,
                lineHeight = if (BuildConfig.IS_TV) 36.sp else 28.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (movie.originName.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = movie.originName,
                    color = AccentGold,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            movie.description?.takeIf { it.isNotBlank() }?.let { desc ->
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = desc,
                    color = TextPrimary.copy(alpha = 0.82f),
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(18.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(24.dp))
                        .background(if (watchFocused) Color.White else AccentGold)
                        .border(
                            BorderStroke(if (watchFocused) 2.5.dp else 0.dp, AccentGold),
                            RoundedCornerShape(24.dp)
                        )
                        .onFocusChanged { watchFocused = it.isFocused }
                        .focusable()
                        .clickable { onWatchClick(movie) }
                        .padding(horizontal = 24.dp, vertical = 12.dp)
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, tint = BgDark)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Xem Ngay", color = BgDark, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(24.dp))
                        .background(Color.White.copy(alpha = if (refreshFocused) 0.25f else 0.14f))
                        .border(
                            BorderStroke(if (refreshFocused) 2.dp else 1.dp, if (refreshFocused) AccentGold else Color.White.copy(alpha = 0.25f)),
                            RoundedCornerShape(24.dp)
                        )
                        .onFocusChanged { refreshFocused = it.isFocused }
                        .focusable()
                        .clickable { onRefresh() }
                        .padding(horizontal = 18.dp, vertical = 12.dp)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Làm Mới", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                }
            }
        }

        // Cobephim-style bottom-right thumbnail switcher (TV only so it doesn't crowd mobile portrait)
        if (BuildConfig.IS_TV) LazyRow(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 28.dp, bottom = 26.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(movies) { idx, item ->
                var thumbFocused by remember { mutableStateOf(false) }
                val isSelected = idx == selectedIndex
                Box(
                    modifier = Modifier
                        .width(74.dp)
                        .height(44.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .border(
                            BorderStroke(
                                width = if (thumbFocused || isSelected) 2.5.dp else 1.dp,
                                color = when {
                                    thumbFocused -> Color.White
                                    isSelected -> AccentGold
                                    else -> Color.White.copy(alpha = 0.25f)
                                }
                            ),
                            RoundedCornerShape(6.dp)
                        )
                        .onFocusChanged {
                            thumbFocused = it.isFocused
                            if (it.isFocused) onSelectIndex(idx)
                        }
                        .focusable()
                        .clickable { onSelectIndex(idx) }
                ) {
                    AsyncImage(
                        model = item.fullThumbUrl(),
                        contentDescription = item.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}

@Composable
private fun TopicCard(
    topic: TopicCardData,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .width(172.dp)
            .height(86.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(
                Brush.linearGradient(colors = listOf(topic.startColor, topic.endColor))
            )
            .border(
                BorderStroke(if (focused) 3.dp else 0.dp, Color.White),
                RoundedCornerShape(12.dp)
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onClick() }
            .padding(14.dp)
    ) {
        Column(modifier = Modifier.align(Alignment.BottomStart)) {
            Text(
                text = topic.title,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = topic.subtitle,
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 11.sp
            )
        }
    }
}
