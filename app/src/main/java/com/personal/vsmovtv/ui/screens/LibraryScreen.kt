package com.personal.vsmovtv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.personal.vsmovtv.data.local.LocalStore
import com.personal.vsmovtv.data.model.MovieItem
import com.personal.vsmovtv.data.model.WatchHistoryItem
import com.personal.vsmovtv.ui.components.ContinueWatchingCard
import com.personal.vsmovtv.ui.components.MoviePosterCard
import com.personal.vsmovtv.ui.theme.BgDark
import com.personal.vsmovtv.ui.theme.TextPrimary
import com.personal.vsmovtv.ui.theme.TextSecondary

@Composable
fun LibraryScreen(
    localStore: LocalStore,
    onMovieClick: (String) -> Unit,
    onContinueClick: (WatchHistoryItem) -> Unit
) {
    val history by localStore.history.collectAsState()
    val favorites by localStore.favorites.collectAsState()

    if (history.isEmpty() && favorites.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(BgDark),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Chưa có phim yêu thích hoặc lịch sử xem nào.",
                color = TextSecondary,
                fontSize = 16.sp
            )
        }
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(BgDark),
        contentPadding = PaddingValues(vertical = 28.dp)
    ) {
        if (history.isNotEmpty()) {
            item {
                Text(
                    text = "Lịch Sử Xem",
                    color = TextPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 10.dp)
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 28.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    items(history, key = { it.slug }) { item ->
                        ContinueWatchingCard(
                            item = item,
                            onClick = { onContinueClick(item) }
                        )
                    }
                }
                Spacer(modifier = Modifier.height(26.dp))
            }
        }

        if (favorites.isNotEmpty()) {
            item {
                Text(
                    text = "Phim Yêu Thích",
                    color = TextPrimary,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 10.dp)
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 28.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    items(favorites, key = { it.slug }) { fav ->
                        MoviePosterCard(
                            movie = MovieItem(
                                name = fav.name,
                                originName = fav.originName,
                                slug = fav.slug,
                                posterUrl = fav.posterUrl,
                                thumbUrl = fav.thumbUrl,
                                year = fav.year
                            ),
                            onClick = { onMovieClick(fav.slug) }
                        )
                    }
                }
            }
        }
    }
}
