package com.personal.vsmovtv.ui.screens

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import coil.compose.AsyncImage
import com.personal.vsmovtv.data.api.CobephimApi
import com.personal.vsmovtv.data.api.MephimApi
import com.personal.vsmovtv.data.api.MotphimApi
import com.personal.vsmovtv.data.api.PhimApi
import com.personal.vsmovtv.data.api.VsmovApi
import com.personal.vsmovtv.data.local.CachedHomeSection
import com.personal.vsmovtv.data.local.LocalStore
import com.personal.vsmovtv.data.model.MovieItem
import com.personal.vsmovtv.data.model.WatchHistoryItem
import com.personal.vsmovtv.ui.components.ContinueWatchingCard
import com.personal.vsmovtv.ui.components.MoviePosterCard
import com.personal.vsmovtv.ui.theme.*
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

data class HomeSection(
    val title: String,
    val sectionKey: String,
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
    TopicCardData("Phim Bộ Hot", "Cập nhật mỗi ngày", Color(0xFF3B82F6), Color(0xFF1D4ED8), "list:phim-bo"),
    TopicCardData("Chiếu Rạp", "Bom tấn màn ảnh", Color(0xFF8B5CF6), Color(0xFF5B21B6), "list:chieu-rap"),
    TopicCardData("Thuyết Minh", "Dễ xem trên TV", Color(0xFF14B8A6), Color(0xFF0F766E), "list:thuyet-minh"),
    TopicCardData("Hành Động", "Kịch tính mãn nhãn", Color(0xFFEF4444), Color(0xFF991B1B), "cat:hanh-dong"),
    TopicCardData("Hoạt Hình", "Anime & Gia đình", Color(0xFFF59E0B), Color(0xFFB45309), "cat:hoat-hinh"),
    TopicCardData("Viễn Tưởng", "Thế giới tương lai", Color(0xFFEC4899), Color(0xFF9D174D), "cat:vien-tuong")
)

@Composable
fun HomeScreen(
    localStore: LocalStore,
    onMovieClick: (slug: String, source: String) -> Unit,
    onContinueClick: (WatchHistoryItem) -> Unit,
    onSeeAllSection: (title: String, sectionKey: String) -> Unit
) {
    val isTv = LocalIsTv.current
    val history by localStore.history.collectAsState()
    val currentBaseUrl by localStore.baseUrl.collectAsState()
    val manualRefreshToken by localStore.manualRefreshToken.collectAsState()
    val initialCache = remember { localStore.loadHomeCache() }
    var sections by remember {
        mutableStateOf(
            initialCache?.sections?.map { HomeSection(it.title, it.sectionKey, it.items) }.orEmpty()
        )
    }
    var featuredMovies by remember { mutableStateOf(initialCache?.featured.orEmpty()) }
    var totalMoviesCount by remember { mutableIntStateOf(initialCache?.totalMoviesCount ?: 0) }
    var heroIndex by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(sections.isEmpty()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var refreshTrigger by remember { mutableIntStateOf(0) }
    var lastLoadedAt by remember { mutableLongStateOf(0L) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && lastLoadedAt > 0L) {
                // Auto-sync whenever a new calendar day starts OR >30 minutes elapsed
                if (localStore.needsDailySync() || System.currentTimeMillis() - lastLoadedAt > 30 * 60 * 1000L) {
                    refreshTrigger += 1
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Auto-slide Hero Banner every 6 seconds
    LaunchedEffect(featuredMovies.size) {
        if (featuredMovies.size <= 1) return@LaunchedEffect
        while (true) {
            delay(6000L)
            heroIndex = (heroIndex + 1) % featuredMovies.size
        }
    }

    LaunchedEffect(currentBaseUrl, refreshTrigger, manualRefreshToken) {
        if (sections.isEmpty()) {
            isLoading = true
        }
        errorMsg = null
        val enabledTypes = localStore.apiSources.value.filter { it.enabled }.map { it.type }.toSet()
        try {
            val loaded = withTimeoutOrNull(10000L) {
                coroutineScope {
                    val cobephimHotDeferred = async {
                        if ("cobephim" !in enabledTypes) return@async emptyList<MovieItem>()
                        withTimeoutOrNull(6500L) {
                            runCatching { CobephimApi.instance.getHotMovies().result.map { it.toMovieItem() } }
                                .getOrDefault(emptyList())
                        }.orEmpty()
                    }
                    val latestDeferred = async {
                        if ("vsmov" !in enabledTypes) return@async emptyList<MovieItem>()
                        withTimeoutOrNull(6500L) {
                            runCatching {
                                val resp = VsmovApi.instance.getMovieList("phim-moi-cap-nhat", 1)
                                val vTotal = resp.pagination?.totalItems ?: 0
                                if (vTotal > 0) totalMoviesCount = vTotal
                                resp.items
                            }.getOrDefault(emptyList())
                        }.orEmpty()
                    }
                    val extraCountDeferred = async(kotlinx.coroutines.Dispatchers.IO) {
                        withTimeoutOrNull(5000L) {
                            var extra = 0
                            runCatching {
                                val req1 = okhttp3.Request.Builder().url("https://phimapi.com/danh-sach/phim-moi-cap-nhat?page=1").build()
                                VsmovApi.okHttpClient.newCall(req1).execute().use { r ->
                                    val b = r.body?.string().orEmpty()
                                    extra += Regex(""""totalItems"\s*:\s*(\d+)""").find(b)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                                }
                            }
                            runCatching {
                                val req2 = okhttp3.Request.Builder().url("https://phim.nguonc.com/api/films/phim-moi-cap-nhat?page=1").build()
                                VsmovApi.okHttpClient.newCall(req2).execute().use { r ->
                                    val b = r.body?.string().orEmpty()
                                    extra += Regex(""""total_items"\s*:\s*(\d+)""").find(b)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
                                }
                            }
                            extra
                        } ?: 0
                    }
                    val mephimLatestDeferred = async {
                        if ("mephim" !in enabledTypes) return@async emptyList<MovieItem>()
                        withTimeoutOrNull(6500L) {
                            runCatching { MephimApi.fetchHomepageLatest() }.getOrDefault(emptyList())
                        }.orEmpty()
                    }
                    val phimApiLatestDeferred = async {
                        if ("kkphim" !in enabledTypes) return@async emptyList<MovieItem>()
                        withTimeoutOrNull(6500L) {
                            runCatching { PhimApi.getLatestMovies(1) }.getOrDefault(emptyList())
                        }.orEmpty()
                    }
                    val motphimLatestDeferred = async {
                        if ("motphim" !in enabledTypes) return@async emptyList<MovieItem>()
                        withTimeoutOrNull(6500L) {
                            runCatching { MotphimApi.fetchHomepageLatest() }.getOrDefault(emptyList())
                        }.orEmpty()
                    }
                    val trendingDeferred = async {
                        if ("vsmov" !in enabledTypes) return@async emptyList<MovieItem>()
                        withTimeoutOrNull(6500L) {
                            runCatching { VsmovApi.instance.getMovieList("thinh-hanh", 1).items }.getOrDefault(emptyList())
                        }.orEmpty()
                    }
                    val seriesDeferred = async {
                        if ("vsmov" !in enabledTypes) return@async emptyList<MovieItem>()
                        withTimeoutOrNull(6500L) {
                            runCatching { VsmovApi.instance.getMovieList("phim-bo", 1).items }.getOrDefault(emptyList())
                        }.orEmpty()
                    }
                    val moviesDeferred = async {
                        if ("vsmov" !in enabledTypes) return@async emptyList<MovieItem>()
                        withTimeoutOrNull(6500L) {
                            runCatching { VsmovApi.instance.getMovieList("phim-le", 1).items }.getOrDefault(emptyList())
                        }.orEmpty()
                    }
                    val animeDeferred = async {
                        if ("vsmov" !in enabledTypes) return@async emptyList<MovieItem>()
                        withTimeoutOrNull(6500L) {
                            runCatching { VsmovApi.instance.getMoviesByCategory("hoat-hinh", 1).items }.getOrDefault(emptyList())
                        }.orEmpty()
                    }
                    val actionDeferred = async {
                        if ("vsmov" !in enabledTypes) return@async emptyList<MovieItem>()
                        withTimeoutOrNull(6500L) {
                            runCatching { VsmovApi.instance.getMoviesByCategory("hanh-dong", 1).items }.getOrDefault(emptyList())
                        }.orEmpty()
                    }

                    val cobephimHot = cobephimHotDeferred.await()
                    val latestVsmov = latestDeferred.await()
                    val extraCount = extraCountDeferred.await()
                    if (extraCount > 0) totalMoviesCount += extraCount
                    val latestMephim = mephimLatestDeferred.await()
                    val latestPhimApi = phimApiLatestDeferred.await()
                    val latestMotphim = motphimLatestDeferred.await()
                    val trending = trendingDeferred.await()
                    val series = seriesDeferred.await()
                    val movies = moviesDeferred.await()
                    val anime = animeDeferred.await()
                    val action = actionDeferred.await()

                    // Merge & deduplicate newly updated movies from VSMOV + CineStream (PhimAPI) + MotPhim + MePhim
                    val seenLatest = HashSet<String>()
                    val mergedLatest = (latestVsmov + latestPhimApi + latestMotphim + latestMephim).filter {
                        val key = it.name.lowercase().replace(Regex("[^a-z0-9]"), "")
                        key.isBlank() || seenLatest.add(key)
                    }

                    // Interleave top hot movies from ALL sources for the auto-sliding banner
                    val mixed = mutableListOf<MovieItem>()
                    val cTop = cobephimHot.take(3)
                    val vTop = latestVsmov.take(3)
                    val pTop = latestPhimApi.take(2)
                    val mTop = latestMephim.take(2)
                    for (i in 0 until 3) {
                        if (i < cTop.size) mixed.add(cTop[i])
                        if (i < vTop.size) mixed.add(vTop[i])
                        if (i < pTop.size) mixed.add(pTop[i])
                        if (i < mTop.size) mixed.add(mTop[i])
                    }
                    val newFeatured = mixed.distinctBy { it.name.lowercase().trim() }
                    val newSections = listOf(
                        HomeSection("Phim Đang Hot", "cobephim-hot", cobephimHot),
                        HomeSection("Phim Mới Cập Nhật", "list:phim-moi-cap-nhat", mergedLatest),
                        HomeSection("CineStream Mới (Không QC)", "list:phim-moi-cap-nhat", latestPhimApi),
                        HomeSection("Thịnh Hành", "list:thinh-hanh", trending),
                        HomeSection("Phim Bộ Đang Hot", "list:phim-bo", series),
                        HomeSection("Phim Lẻ Chọn Lọc", "list:phim-le", movies),
                        HomeSection("Hoạt Hình", "cat:hoat-hinh", anime),
                        HomeSection("Hành Động", "cat:hanh-dong", action)
                    ).filter { it.items.isNotEmpty() }

                    if (newSections.isNotEmpty()) {
                        featuredMovies = newFeatured
                        sections = newSections
                        localStore.saveHomeCache(
                            featured = newFeatured,
                            sections = newSections.map { CachedHomeSection(it.title, it.sectionKey, it.items) },
                            totalMoviesCount = totalMoviesCount
                        )
                        localStore.markSyncedNow()
                        true
                    } else {
                        false
                    }
                }
            }

            if (loaded != true && sections.isEmpty()) {
                errorMsg = "Không tải được dữ liệu, kiểm tra mạng hoặc bật/tắt DNS 1.1.1.1 trong Cài đặt."
            }
            lastLoadedAt = System.currentTimeMillis()
        } catch (e: Exception) {
            if (sections.isEmpty()) {
                errorMsg = "Không tải được dữ liệu, kiểm tra mạng (${e.localizedMessage ?: "Lỗi kết nối"})"
            }
        } finally {
            isLoading = false
        }
    }

    if (isLoading && sections.isEmpty()) {
        // Skeleton loading placeholder (never a bare spinner on black screen)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(BgDark)
                .statusBarsPadding()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(220.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(SurfaceDark),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = AccentGold, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
            }
            repeat(2) {
                Box(
                    modifier = Modifier
                        .width(140.dp)
                        .height(16.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(SurfaceElevated)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    repeat(3) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .aspectRatio(2f / 3f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(SurfaceDark)
                        )
                    }
                }
            }
        }
        return
    }

    if (errorMsg != null && sections.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(BgDark)
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = errorMsg!!,
                    color = TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium
                )
                Button(
                    onClick = { refreshTrigger += 1 },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AccentGold,
                        contentColor = BgDark
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Thử lại", fontWeight = FontWeight.Bold)
                }
            }
        }
        return
    }

    val hPad = if (isTv) 28.dp else 16.dp
    val sectionTitleSize = if (isTv) 19.sp else 15.sp

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark),
        contentPadding = PaddingValues(bottom = 40.dp)
    ) {
        if (featuredMovies.isNotEmpty()) {
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                    CobephimStyleHeroBanner(
                        movies = featuredMovies,
                        selectedIndex = heroIndex % featuredMovies.size,
                        onSelectIndex = { heroIndex = it },
                        onWatchClick = { m -> onMovieClick(m.slug, m.source) },
                        onRefresh = { refreshTrigger += 1 }
                    )
                    if (totalMoviesCount > 0) {
                        val formatted = remember(totalMoviesCount) {
                            java.text.NumberFormat.getNumberInstance(java.util.Locale("vi", "VN")).format(totalMoviesCount)
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .statusBarsPadding()
                                .padding(top = 12.dp, end = 16.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(Color.Black.copy(alpha = 0.65f))
                                .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(20.dp))
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF34D399))
                            )
                            Text(
                                text = "$formatted phim",
                                color = AccentGold,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        // Cobephim-style Topic Cards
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
                        TopicCard(
                            topic = topic,
                            onClick = { onSeeAllSection(topic.title, topic.categorySlug) }
                        )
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = hPad, vertical = 6.dp)
                ) {
                    Text(
                        text = section.title,
                        color = TextPrimary,
                        fontSize = sectionTitleSize,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    var seeAllFocused by remember { mutableStateOf(false) }
                    Text(
                        text = "Xem tất cả ›",
                        color = if (seeAllFocused) Color.White else AccentGold,
                        fontSize = if (isTv) 13.sp else 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (seeAllFocused) AccentGold.copy(alpha = 0.25f) else Color.Transparent)
                            .onFocusChanged { seeAllFocused = it.isFocused }
                            .focusable()
                            .clickable { onSeeAllSection(section.title, section.sectionKey) }
                            .padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                }
                LazyRow(
                    contentPadding = PaddingValues(horizontal = hPad),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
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
    val isTv = LocalIsTv.current
    val movie = movies[selectedIndex]
    var watchFocused by remember { mutableStateOf(false) }
    var refreshFocused by remember { mutableStateOf(false) }

    var totalDragX by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(if (isTv) 390.dp else 320.dp)
            .pointerInput(movies.size, selectedIndex) {
                if (isTv || movies.size <= 1) return@pointerInput
                detectHorizontalDragGestures(
                    onDragStart = { totalDragX = 0f },
                    onHorizontalDrag = { _, dragAmount -> totalDragX += dragAmount },
                    onDragEnd = {
                        if (totalDragX < -55f) {
                            onSelectIndex((selectedIndex + 1) % movies.size)
                        } else if (totalDragX > 55f) {
                            onSelectIndex((selectedIndex - 1 + movies.size) % movies.size)
                        }
                        totalDragX = 0f
                    }
                )
            }
    ) {
        Crossfade(
            targetState = movie,
            animationSpec = MotionTokens.HeroCrossfade,
            label = "heroBackdrop"
        ) { current ->
            AsyncImage(
                model = current.fullThumbUrl(),
                contentDescription = current.name,
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                modifier = Modifier.fillMaxSize()
            )
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            BgDark.copy(alpha = 0.94f),
                            BgDark.copy(alpha = 0.55f),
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
                        colors = listOf(BgDark.copy(alpha = 0.25f), Color.Transparent, BgDark),
                        startY = 0f
                    )
                )
        )

        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(
                    start = if (isTv) 28.dp else 16.dp,
                    bottom = if (isTv) 22.dp else 18.dp,
                    end = if (isTv) 28.dp else 16.dp
                )
                .fillMaxWidth(if (isTv) 0.56f else 1f)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .background(AccentGold, RoundedCornerShape(5.dp))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = "ĐANG HOT",
                        color = BgDark,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
                if (movie.year > 0) {
                    Box(
                        modifier = Modifier
                            .background(Color.White.copy(alpha = 0.14f), RoundedCornerShape(5.dp))
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text(movie.year.toString(), color = TextPrimary, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                }
                movie.quality?.takeIf { it.isNotBlank() }?.let { q ->
                    Box(
                        modifier = Modifier
                            .background(Color.White.copy(alpha = 0.14f), RoundedCornerShape(5.dp))
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Text(q, color = AccentGold, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = movie.name,
                color = TextPrimary,
                fontSize = if (isTv) 28.sp else 21.sp,
                lineHeight = if (isTv) 34.sp else 26.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            if (movie.originName.isNotBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = movie.originName,
                    color = AccentGold,
                    fontSize = if (isTv) 13.sp else 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            movie.description?.takeIf { it.isNotBlank() }?.let { desc ->
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = desc,
                    color = TextPrimary.copy(alpha = 0.82f),
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (watchFocused) Color.White else AccentGold)
                        .border(
                            BorderStroke(if (watchFocused) 2.dp else 0.dp, AccentGold),
                            RoundedCornerShape(20.dp)
                        )
                        .onFocusChanged { watchFocused = it.isFocused }
                        .clickable { onWatchClick(movie) }
                        .padding(
                            horizontal = if (isTv) 20.dp else 14.dp,
                            vertical = if (isTv) 10.dp else 7.dp
                        )
                ) {
                    Icon(
                        Icons.Default.PlayArrow,
                        contentDescription = null,
                        tint = BgDark,
                        modifier = Modifier.size(if (isTv) 20.dp else 16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        "Xem Ngay",
                        color = BgDark,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = if (isTv) 14.sp else 12.sp,
                        maxLines = 1
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.White.copy(alpha = if (refreshFocused) 0.25f else 0.14f))
                        .border(
                            BorderStroke(if (refreshFocused) 2.dp else 1.dp, if (refreshFocused) AccentGold else Color.White.copy(alpha = 0.25f)),
                            RoundedCornerShape(20.dp)
                        )
                        .onFocusChanged { refreshFocused = it.isFocused }
                        .clickable { onRefresh() }
                        .padding(
                            horizontal = if (isTv) 16.dp else 12.dp,
                            vertical = if (isTv) 10.dp else 7.dp
                        )
                ) {
                    Icon(
                        Icons.Default.Refresh,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(if (isTv) 18.dp else 15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        "Làm Mới",
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = if (isTv) 13.sp else 12.sp,
                        maxLines = 1
                    )
                }

                // Mobile page indicator dots
                if (!isTv && movies.size > 1) {
                    Spacer(modifier = Modifier.weight(1f))
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        movies.indices.forEach { idx ->
                            val active = idx == selectedIndex
                            Box(
                                modifier = Modifier
                                    .size(width = if (active) 14.dp else 6.dp, height = 6.dp)
                                    .clip(CircleShape)
                                    .background(if (active) AccentGold else Color.White.copy(alpha = 0.35f))
                                    .clickable { onSelectIndex(idx) }
                            )
                        }
                    }
                }
            }
        }

        // TV compact left/right circular arrow buttons
        if (isTv && movies.size > 1) {
            var leftFocused by remember { mutableStateOf(false) }
            var rightFocused by remember { mutableStateOf(false) }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 14.dp)
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(if (leftFocused) AccentGold else Color.Black.copy(alpha = 0.48f))
                    .border(1.dp, if (leftFocused) Color.White else Color.White.copy(alpha = 0.25f), CircleShape)
                    .onFocusChanged { leftFocused = it.isFocused }
                    .clickable { onSelectIndex((selectedIndex - 1 + movies.size) % movies.size) }
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = "Phim trước",
                    tint = if (leftFocused) BgDark else Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 14.dp)
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(if (rightFocused) AccentGold else Color.Black.copy(alpha = 0.48f))
                    .border(1.dp, if (rightFocused) Color.White else Color.White.copy(alpha = 0.25f), CircleShape)
                    .onFocusChanged { rightFocused = it.isFocused }
                    .clickable { onSelectIndex((selectedIndex + 1) % movies.size) }
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Phim tiếp",
                    tint = if (rightFocused) BgDark else Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // TV bottom-right thumbnail switcher (constrained width so it NEVER overlaps Xem Ngay button)
        if (isTv) LazyRow(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 24.dp, bottom = 22.dp)
                .widthIn(max = 310.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            itemsIndexed(movies.take(5)) { idx, item ->
                var thumbFocused by remember { mutableStateOf(false) }
                val isSelected = idx == selectedIndex
                Box(
                    modifier = Modifier
                        .width(56.dp)
                        .height(34.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .border(
                            BorderStroke(
                                width = if (thumbFocused || isSelected) 2.dp else 1.dp,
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
                        alignment = Alignment.TopCenter,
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
    val isTv = LocalIsTv.current
    Box(
        modifier = Modifier
            .width(if (isTv) 164.dp else 122.dp)
            .height(if (isTv) 78.dp else 56.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(
                Brush.linearGradient(colors = listOf(topic.startColor, topic.endColor))
            )
            .border(
                BorderStroke(if (focused) 2.5.dp else 0.dp, Color.White),
                RoundedCornerShape(10.dp)
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Column(modifier = Modifier.align(Alignment.BottomStart)) {
            Text(
                text = topic.title,
                color = Color.White,
                fontSize = if (isTv) 14.sp else 12.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1
            )
            Text(
                text = topic.subtitle,
                color = Color.White.copy(alpha = 0.85f),
                fontSize = if (isTv) 11.sp else 9.sp,
                maxLines = 1
            )
        }
    }
}
