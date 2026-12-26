package com.personal.vsmovtv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

sealed interface AppScreen {
    data class Main(val tab: NavTab) : AppScreen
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
        val localStore = LocalStore(applicationContext)
        VsmovApi.updateBaseUrl(localStore.baseUrl.value)

        setContent {
            VSMovTVTheme {
                VSMovTvApp(localStore = localStore)
            }
        }
    }
}

@Composable
fun VSMovTvApp(localStore: LocalStore) {
    val scope = rememberCoroutineScope()
    var currentTab by remember { mutableStateOf(NavTab.HOME) }
    var currentScreen by remember { mutableStateOf<AppScreen>(AppScreen.Main(NavTab.HOME)) }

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
            androidx.activity.compose.BackHandler {
                currentScreen = AppScreen.Main(screen.returnTab)
            }
            DetailScreen(
                slug = screen.slug,
                source = screen.source,
                localStore = localStore,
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

        is AppScreen.Main -> {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .background(BgDark)
            ) {
                TvNavigationRail(
                    selectedTab = currentTab,
                    onSelectTab = { tab ->
                        currentTab = tab
                        currentScreen = AppScreen.Main(tab)
                    }
                )

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    when (currentTab) {
                        NavTab.HOME -> HomeScreen(
                            localStore = localStore,
                            onMovieClick = { slug, source -> openMovie(slug, source) },
                            onContinueClick = ::resumeHistory,
                            onTopicClick = {
                                currentTab = NavTab.CATEGORIES
                                currentScreen = AppScreen.Main(NavTab.CATEGORIES)
                            }
                        )
                        NavTab.SERIES -> BrowseScreen(
                            mode = BrowseMode.SERIES,
                            onMovieClick = { slug -> openMovie(slug, "vsmov") }
                        )
                        NavTab.MOVIES -> BrowseScreen(
                            mode = BrowseMode.MOVIES,
                            onMovieClick = { slug -> openMovie(slug, "vsmov") }
                        )
                        NavTab.CATEGORIES -> BrowseScreen(
                            mode = BrowseMode.CATEGORIES,
                            onMovieClick = { slug -> openMovie(slug, "vsmov") }
                        )
                        NavTab.SEARCH -> SearchScreen(
                            localStore = localStore,
                            onMovieClick = { slug, source -> openMovie(slug, source) }
                        )
                        NavTab.LIBRARY -> LibraryScreen(
                            localStore = localStore,
                            onMovieClick = { slug -> openMovie(slug, "vsmov") },
                            onContinueClick = ::resumeHistory
                        )
                        NavTab.SETTINGS -> SettingsScreen(
                            localStore = localStore
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TvNavigationRail(
    selectedTab: NavTab,
    onSelectTab: (NavTab) -> Unit
) {
    Column(
        modifier = Modifier
            .width(196.dp)
            .fillMaxHeight()
            .background(SurfaceDark)
            .padding(vertical = 24.dp, horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(10.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(AccentOrange)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "VSMOV TV",
                color = TextPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.8.sp
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        NavTab.entries.forEach { tab ->
            var focused by remember { mutableStateOf(false) }
            val isSelected = tab == selectedTab

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        when {
                            focused -> AccentOrange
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
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Icon(
                    imageVector = tab.icon,
                    contentDescription = tab.label,
                    tint = when {
                        focused -> Color.White
                        isSelected -> AccentOrange
                        else -> TextSecondary
                    },
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    text = tab.label,
                    color = when {
                        focused || isSelected -> Color.White
                        else -> TextSecondary
                    },
                    fontSize = 14.sp,
                    fontWeight = if (focused || isSelected) FontWeight.Bold else FontWeight.Medium
                )
            }
        }
    }
}
