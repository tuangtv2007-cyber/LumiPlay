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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.personal.vsmovtv.data.local.LocalStore
import com.personal.vsmovtv.data.model.MovieItem
import com.personal.vsmovtv.data.model.WatchHistoryItem
import com.personal.vsmovtv.ui.components.MoviePosterCard
import com.personal.vsmovtv.ui.theme.*

@Composable
fun LibraryScreen(
    localStore: LocalStore,
    onMovieClick: (String) -> Unit,
    onContinueClick: (WatchHistoryItem) -> Unit
) {
    val isTv = LocalIsTv.current
    val history by localStore.history.collectAsState()
    val favorites by localStore.favorites.collectAsState()
    var filterQuery by remember { mutableStateOf("") }
    val hPad = if (isTv) 28.dp else 16.dp

    val filteredHistory = remember(history, filterQuery) {
        val q = filterQuery.trim().lowercase()
        if (q.isBlank()) history else history.filter {
            it.name.lowercase().contains(q) || it.originName.lowercase().contains(q)
        }
    }
    val filteredFavorites = remember(favorites, filterQuery) {
        val q = filterQuery.trim().lowercase()
        if (q.isBlank()) favorites else favorites.filter {
            it.name.lowercase().contains(q) || it.originName.lowercase().contains(q)
        }
    }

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
        contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp)
    ) {
        // Header + Compact 40dp Search Bar in Library/History
        item {
            Text(
                text = "Cá Nhân",
                color = TextPrimary,
                fontSize = if (isTv) 22.sp else 18.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = hPad)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = hPad)
                    .height(40.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(SurfaceDark)
                    .border(1.dp, AccentGold.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp)
            ) {
                Icon(Icons.Default.Search, contentDescription = null, tint = AccentGold, modifier = Modifier.size(17.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (filterQuery.isEmpty()) {
                        Text("Tìm trong lịch sử & yêu thích...", color = TextSecondary, fontSize = 12.sp, maxLines = 1)
                    }
                    BasicTextField(
                        value = filterQuery,
                        onValueChange = { filterQuery = it },
                        singleLine = true,
                        textStyle = TextStyle(color = TextPrimary, fontSize = 13.sp),
                        cursorBrush = SolidColor(AccentGold),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (filterQuery.isNotEmpty()) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Xóa",
                        tint = TextSecondary,
                        modifier = Modifier
                            .size(18.dp)
                            .clickable { filterQuery = "" }
                    )
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
        }

        // Vertical Watch History List
        if (filteredHistory.isNotEmpty()) {
            item {
                Text(
                    text = "Lịch Sử Xem (${filteredHistory.size})",
                    color = AccentGold,
                    fontSize = if (isTv) 18.sp else 14.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = hPad, vertical = 6.dp)
                )
            }
            items(filteredHistory, key = { "hist_${it.slug}" }) { item ->
                VerticalHistoryRow(
                    item = item,
                    onClick = { onContinueClick(item) },
                    onRemove = { localStore.removeHistoryItem(item.slug) },
                    modifier = Modifier.padding(horizontal = hPad, vertical = 5.dp)
                )
            }
            item { Spacer(modifier = Modifier.height(18.dp)) }
        }

        if (filteredFavorites.isNotEmpty()) {
            item {
                Text(
                    text = "Phim Yêu Thích (${filteredFavorites.size})",
                    color = AccentGold,
                    fontSize = if (isTv) 18.sp else 14.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = hPad, vertical = 6.dp)
                )
                LazyRow(
                    contentPadding = PaddingValues(horizontal = hPad),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredFavorites, key = { "fav_${it.slug}" }) { fav ->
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

@Composable
private fun VerticalHistoryRow(
    item: WatchHistoryItem,
    onClick: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    var focused by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    val thumbUrl = item.thumbUrl.ifBlank { item.posterUrl }
    val thumbReq = remember(thumbUrl) {
        ImageRequest.Builder(ctx)
            .data(thumbUrl)
            .size(320, 180)
            .crossfade(150)
            .build()
    }
    val progress = if (item.durationMs > 0) {
        (item.positionMs.toFloat() / item.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (focused) SurfaceElevated else SurfaceDark)
            .border(
                BorderStroke(
                    width = if (focused) 2.dp else 1.dp,
                    color = if (focused) AccentGold else Color.White.copy(alpha = 0.08f)
                ),
                RoundedCornerShape(10.dp)
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onClick() }
            .padding(8.dp)
    ) {
        Box(
            modifier = Modifier
                .width(116.dp)
                .height(66.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(BgDark)
        ) {
            AsyncImage(
                model = thumbReq,
                contentDescription = item.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(3.dp),
                color = AccentGold,
                trackColor = Color.Black.copy(alpha = 0.6f)
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.name,
                color = if (focused) AccentGold else TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "Đang xem: Tập ${item.episodeName}",
                color = AccentGold.copy(alpha = 0.9f),
                fontSize = 11.sp,
                maxLines = 1
            )
            if (item.durationMs > 0) {
                val pct = (progress * 100).toInt()
                Text(
                    text = "Đã xem $pct%",
                    color = TextSecondary,
                    fontSize = 10.sp
                )
            }
        }
        Icon(
            imageVector = Icons.Default.Delete,
            contentDescription = "Xóa",
            tint = TextSecondary,
            modifier = Modifier
                .size(20.dp)
                .clickable { onRemove() }
        )
    }
}
