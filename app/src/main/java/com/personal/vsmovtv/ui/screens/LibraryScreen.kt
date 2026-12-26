package com.personal.vsmovtv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.vsmovtv.data.local.LocalStore
import com.personal.vsmovtv.data.model.MovieItem
import com.personal.vsmovtv.data.model.WatchHistoryItem
import com.personal.vsmovtv.ui.components.ContinueWatchingCard
import com.personal.vsmovtv.ui.components.MoviePosterCard
import com.personal.vsmovtv.ui.theme.AccentGold
import com.personal.vsmovtv.ui.theme.BgDark
import com.personal.vsmovtv.ui.theme.LocalIsTv
import com.personal.vsmovtv.ui.theme.TextPrimary
import com.personal.vsmovtv.ui.theme.TextSecondary

@Composable
fun LibraryScreen(
    localStore: LocalStore,
    onMovieClick: (String) -> Unit,
    onContinueClick: (WatchHistoryItem) -> Unit
) {
    val isTv = LocalIsTv.current
    val history by localStore.history.collectAsState()
    val favorites by localStore.favorites.collectAsState()
    val hPad = if (isTv) 28.dp else 16.dp

    if (history.isEmpty() && favorites.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(BgDark)
                .statusBarsPadding()
                .padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = Icons.Default.Bookmarks,
                    contentDescription = null,
                    tint = AccentGold.copy(alpha = 0.6f),
                    modifier = Modifier.size(48.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "Thư viện cá nhân trống",
                    color = TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Các phim bạn đang xem dở hoặc bấm Yêu thích sẽ xuất hiện tại đây.",
                    color = TextSecondary,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center
                )
            }
        }
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark)
            .statusBarsPadding(),
        contentPadding = PaddingValues(vertical = 20.dp)
    ) {
        if (history.isNotEmpty()) {
            item {
                Text(
                    text = "Lịch Sử Xem",
                    color = TextPrimary,
                    fontSize = if (isTv) 20.sp else 16.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = hPad, vertical = 8.dp)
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
                Spacer(modifier = Modifier.height(22.dp))
            }
        }

        if (favorites.isNotEmpty()) {
            item {
                Text(
                    text = "Phim Yêu Thích",
                    color = TextPrimary,
                    fontSize = if (isTv) 20.sp else 16.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = hPad, vertical = 8.dp)
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = hPad),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(favorites, key = { it.slug }) { fav ->
                        MoviePosterCard(
                            movie = MovieItem(
                                name = fav.name,
                                originName = fav.originName,
                                slug = fav.slug,
                                posterUrl = fav.posterUrl,
                                thumbUrl = fav.thumbUrl,
                                year = fav.year,
                                source = fav.source
                            ),
                            onClick = { onMovieClick(fav.slug) }
                        )
                    }
                }
            }
        }
    }
}
