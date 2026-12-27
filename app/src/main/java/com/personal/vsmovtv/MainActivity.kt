package com.personal.vsmovtv

import android.app.Activity
import android.content.pm.ActivityInfo
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.vsmovtv.data.api.AppUpdater
import com.personal.vsmovtv.data.api.RemoteSourceSync
import com.personal.vsmovtv.data.api.UpdateInfo
import com.personal.vsmovtv.data.api.VsmovApi
import com.personal.vsmovtv.data.local.LocalStore
import com.personal.vsmovtv.data.model.EpisodeServer
import com.personal.vsmovtv.data.model.MovieDetail
import com.personal.vsmovtv.data.model.WatchHistoryItem
import com.personal.vsmovtv.ui.screens.*
import com.personal.vsmovtv.ui.theme.*
import kotlinx.coroutines.launch

enum class NavTab(val label: String, val icon: ImageVector) {
    HOME("Trang chủ", Icons.Default.Home),
    SERIES("Phim bộ", Icons.Default.Tv),
    MOVIES("Phim lẻ", Icons.Default.Movie),
    CATEGORIES("Thể loại", Icons.Default.Category),
    SEARCH("Tìm kiếm", Icons.Default.Search),
    LIBRARY("Cá nhân", Icons.Default.Bookmarks),
    SETTINGS("Cài đặt", Icons.Default.Settings)
}

private val MobileBottomTabs = listOf(
    NavTab.HOME,
    NavTab.CATEGORIES,
    NavTab.SEARCH,
    NavTab.LIBRARY,
    NavTab.SETTINGS
)

sealed interface AppScreen {
    data class Main(val tab: NavTab) : AppScreen
    data class Section(val title: String, val sectionKey: String, val returnTab: NavTab) : AppScreen
    data class Detail(val slug: String, val source: String, val returnTab: NavTab) : AppScreen
    data class Player(
        val movie: MovieDetail,
        val servers: List<EpisodeServer>,
        val serverIndex: Int,
        val episodeIndex: Int,
        val startPositionMs: Long,
        val returnSlug: String,
        val returnSource: String,
        val returnTab: NavTab
    ) : AppScreen
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        volumeControlStream = android.media.AudioManager.STREAM_MUSIC
        val localStore = LocalStore(applicationContext)
        localStore.applyActiveSourcesToClients()
        val tvMode = isAndroidTv(applicationContext)

        if (tvMode) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }

        setContent {
            CompositionLocalProvider(LocalIsTv provides tvMode) {
                VSMovTVTheme {
                    VSMovTvApp(localStore = localStore)
                }
            }
        }
    }
}

@Composable
fun VSMovTvApp(localStore: LocalStore) {
    val scope = rememberCoroutineScope()
    val isTv = LocalIsTv.current
    val activity = LocalContext.current as? Activity
    var showIntro by remember { mutableStateOf(true) }
    var currentTab by remember { mutableStateOf(NavTab.HOME) }
    var currentScreen by remember { mutableStateOf<AppScreen>(AppScreen.Main(NavTab.HOME)) }

    if (showIntro) {
        IntroScreen(onFinished = { showIntro = false })
        return
    }

    // Auto-check GitHub Releases for newer LumiPlay APK
    val context = LocalContext.current
    var availableUpdate by remember { mutableStateOf<UpdateInfo?>(null) }
    var isDownloadingUpdate by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableIntStateOf(0) }
    var updateError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        RemoteSourceSync.syncFromRemote(localStore)
        val currentVer = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "1.0.0"
        }.getOrDefault("1.0.0")
        availableUpdate = AppUpdater.checkLatestRelease(currentVer)
    }

    availableUpdate?.let { upd ->
        androidx.compose.ui.window.Dialog(onDismissRequest = { if (!isDownloadingUpdate) availableUpdate = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(SurfaceDark)
                    .border(1.dp, AccentGold.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Đã có bản cập nhật mới!", color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                Text("Phiên bản ${upd.versionName} đã sẵn sàng.", color = AccentGold, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                if (upd.releaseNotes.isNotBlank()) {
                    Text(upd.releaseNotes, color = TextSecondary, fontSize = 12.sp, maxLines = 4)
                }
                if (isDownloadingUpdate) {
                    LinearProgressIndicator(
                        progress = { downloadProgress / 100f },
                        color = AccentGold,
                        trackColor = SurfaceElevated,
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp))
                    )
                    Text("Đang tải xuống: $downloadProgress%", color = TextPrimary, fontSize = 12.sp)
                }
                updateError?.let { err ->
                    Text("Lỗi tải: $err", color = Color(0xFFFF6B6B), fontSize = 12.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    if (!isDownloadingUpdate) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(SurfaceElevated)
                                .clickable { availableUpdate = null }
                                .padding(vertical = 11.dp)
                        ) {
                            Text("Để sau", color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(AccentGold)
                            .clickable(enabled = !isDownloadingUpdate) {
                                isDownloadingUpdate = true
                                updateError = null
                                downloadProgress = 0
                                scope.launch {
                                    val res = AppUpdater.downloadAndInstall(context, upd.apkUrl) { pct ->
                                        downloadProgress = pct
                                    }
                                    isDownloadingUpdate = false
                                    if (res.isFailure) {
                                        updateError = res.exceptionOrNull()?.localizedMessage ?: "Không thể tải APK"
                                    } else {
                                        availableUpdate = null
                                    }
                                }
                            }
                            .padding(vertical = 11.dp)
                    ) {
                        Text(
                            if (isDownloadingUpdate) "Đang tải..." else "Cập nhật ngay",
                            color = BgDark,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }
            }
        }
    }

    // On Mobile, lock landscape while playing video, restore sensor when leaving player
    LaunchedEffect(currentScreen) {
        if (!isTv && activity != null) {
            activity.requestedOrientation = if (currentScreen is AppScreen.Player) {
                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            } else {
                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }

    fun openMovie(slug: String, source: String = "vsmov") {
        currentScreen = AppScreen.Detail(slug = slug, source = source, returnTab = currentTab)
    }

    fun resumeHistory(item: WatchHistoryItem) {
        scope.launch {
            try {
                val resp = VsmovApi.instance.getMovieDetail(item.slug)
                val movie = resp.movie ?: return@launch
                val servers = resp.episodes
                val srvIdx = item.serverIndex.takeIf { it in servers.indices } ?: 0
                val eps = servers.getOrNull(srvIdx)?.serverData.orEmpty()
                val epIdx = eps.indexOfFirst { it.slug == item.episodeSlug }.takeIf { it >= 0 } ?: 0
                currentScreen = AppScreen.Player(
                    movie = movie,
                    servers = servers,
                    serverIndex = srvIdx,
                    episodeIndex = epIdx,
                    startPositionMs = item.positionMs,
                    returnSlug = item.slug,
                    returnSource = item.source,
                    returnTab = currentTab
                )
            } catch (_: Exception) {
                openMovie(item.slug, item.source)
            }
        }
    }

    when (val screen = currentScreen) {
        is AppScreen.Player -> {
            PlayerScreen(
                movie = screen.movie,
                servers = screen.servers,
                initialServerIndex = screen.serverIndex,
                initialEpisodeIndex = screen.episodeIndex,
                initialPositionMs = screen.startPositionMs,
                localStore = localStore,
                onBack = {
                    currentScreen = AppScreen.Detail(
                        slug = screen.returnSlug,
                        source = screen.returnSource,
                        returnTab = screen.returnTab
                    )
                }
            )
        }

        is AppScreen.Detail -> {
            BackHandler {
                currentScreen = AppScreen.Main(screen.returnTab)
            }
            DetailScreen(
                slug = screen.slug,
                source = screen.source,
                localStore = localStore,
                onBack = {
                    currentScreen = AppScreen.Main(screen.returnTab)
                },
                onPlayEpisode = { movie, servers, srvIdx, epIdx, startPos ->
                    currentScreen = AppScreen.Player(
                        movie = movie,
                        servers = servers,
                        serverIndex = srvIdx,
                        episodeIndex = epIdx,
                        startPositionMs = startPos,
                        returnSlug = screen.slug,
                        returnSource = screen.source,
                        returnTab = screen.returnTab
                    )
                }
            )
        }

        is AppScreen.Section -> {
            BackHandler {
                currentScreen = AppScreen.Main(screen.returnTab)
            }
            SectionDetailScreen(
                title = screen.title,
                sectionKey = screen.sectionKey,
                onBack = { currentScreen = AppScreen.Main(screen.returnTab) },
                onMovieClick = { slug, source -> openMovie(slug, source) }
            )
        }

        is AppScreen.Main -> {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .background(BgDark)
            ) {
                val useFullRail = isTv || maxWidth >= 900.dp
                val useCompactRail = !useFullRail && maxWidth >= 600.dp

                if (useFullRail || useCompactRail) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(BgDark)
                    ) {
                        TvNavigationRail(
                            selectedTab = currentTab,
                            compact = useCompactRail,
                            onSelectTab = { tab ->
                                currentTab = tab
                                currentScreen = AppScreen.Main(tab)
                            }
                        )
                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            MainTabContent(
                                currentTab = currentTab,
                                localStore = localStore,
                                onMovieClick = ::openMovie,
                                onContinueClick = ::resumeHistory,
                                onSeeAllSection = { title, key ->
                                    currentScreen = AppScreen.Section(title, key, currentTab)
                                }
                            )
                        }
                    }
                } else {
                    Scaffold(
                        containerColor = BgDark,
                        bottomBar = {
                            NavigationBar(
                                containerColor = SurfaceDark,
                                contentColor = TextPrimary,
                                tonalElevation = 0.dp
                            ) {
                                MobileBottomTabs.forEach { tab ->
                                    val selected = currentTab == tab ||
                                        (tab == NavTab.CATEGORIES && (currentTab == NavTab.SERIES || currentTab == NavTab.MOVIES))
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = {
                                            currentTab = tab
                                            currentScreen = AppScreen.Main(tab)
                                        },
                                        icon = {
                                            Icon(
                                                imageVector = tab.icon,
                                                contentDescription = tab.label,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = if (tab == NavTab.CATEGORIES) "Khám phá" else tab.label,
                                                fontSize = 11.sp,
                                                maxLines = 1
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = AccentGold,
                                            selectedTextColor = AccentGold,
                                            unselectedIconColor = TextSecondary,
                                            unselectedTextColor = TextSecondary,
                                            indicatorColor = SurfaceElevated
                                        )
                                    )
                                }
                            }
                        }
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            MainTabContent(
                                currentTab = currentTab,
                                localStore = localStore,
                                onMovieClick = ::openMovie,
                                onContinueClick = ::resumeHistory,
                                onSeeAllSection = { title, key ->
                                    currentScreen = AppScreen.Section(title, key, currentTab)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MainTabContent(
    currentTab: NavTab,
    localStore: LocalStore,
    onMovieClick: (String, String) -> Unit,
    onContinueClick: (WatchHistoryItem) -> Unit,
    onSeeAllSection: (String, String) -> Unit
) {
    when (currentTab) {
        NavTab.HOME -> HomeScreen(
            localStore = localStore,
            onMovieClick = onMovieClick,
            onContinueClick = onContinueClick,
            onSeeAllSection = onSeeAllSection
        )
        NavTab.SERIES -> BrowseScreen(
            mode = BrowseMode.SERIES,
            onMovieClick = { slug -> onMovieClick(slug, "vsmov") }
        )
        NavTab.MOVIES -> BrowseScreen(
            mode = BrowseMode.MOVIES,
            onMovieClick = { slug -> onMovieClick(slug, "vsmov") }
        )
        NavTab.CATEGORIES -> BrowseScreen(
            mode = BrowseMode.ALL,
            onMovieClick = { slug -> onMovieClick(slug, "vsmov") }
        )
        NavTab.SEARCH -> SearchScreen(
            localStore = localStore,
            onMovieClick = onMovieClick
        )
        NavTab.LIBRARY -> LibraryScreen(
            localStore = localStore,
            onMovieClick = { slug -> onMovieClick(slug, "vsmov") },
            onContinueClick = onContinueClick
        )
        NavTab.SETTINGS -> SettingsScreen(
            localStore = localStore
        )
    }
}

@Composable
private fun TvNavigationRail(
    selectedTab: NavTab,
    compact: Boolean = false,
    onSelectTab: (NavTab) -> Unit
) {
    Column(
        modifier = Modifier
            .width(if (compact) 72.dp else 192.dp)
            .fillMaxHeight()
            .background(SurfaceDark)
            .verticalScroll(rememberScrollState())
            .padding(vertical = 20.dp, horizontal = if (compact) 8.dp else 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        horizontalAlignment = if (compact) Alignment.CenterHorizontally else Alignment.Start
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = if (compact) 0.dp else 10.dp, vertical = 8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(AccentGold)
            )
            if (!compact) {
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "LUMIPLAY",
                    color = TextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.8.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        NavTab.entries.forEach { tab ->
            var focused by remember { mutableStateOf(false) }
            val isSelected = tab == selectedTab

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (compact) Arrangement.Center else Arrangement.Start,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        when {
                            focused -> AccentGold
                            isSelected -> SurfaceElevated
                            else -> Color.Transparent
                        }
                    )
                    .border(
                        BorderStroke(
                            width = if (focused) 2.dp else 0.dp,
                            color = if (focused) Color.White else Color.Transparent
                        ),
                        RoundedCornerShape(10.dp)
                    )
                    .onFocusChanged { focused = it.isFocused }
                    .focusable()
                    .clickable { onSelectTab(tab) }
                    .padding(horizontal = if (compact) 0.dp else 14.dp, vertical = 10.dp)
            ) {
                Icon(
                    imageVector = tab.icon,
                    contentDescription = tab.label,
                    tint = when {
                        focused -> BgDark
                        isSelected -> AccentGold
                        else -> TextSecondary
                    },
                    modifier = Modifier.size(20.dp)
                )
                if (!compact) {
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = tab.label,
                        color = when {
                            focused -> BgDark
                            isSelected -> Color.White
                            else -> TextSecondary
                        },
                        fontSize = 14.sp,
                        fontWeight = if (focused || isSelected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }
    }
}
