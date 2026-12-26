package com.personal.vsmovtv.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.personal.vsmovtv.data.api.CobephimApi
import com.personal.vsmovtv.data.api.VsmovApi
import com.personal.vsmovtv.data.local.LocalStore
import com.personal.vsmovtv.data.model.EpisodeServer
import com.personal.vsmovtv.data.model.FavoriteItem
import com.personal.vsmovtv.data.model.MovieDetail
import com.personal.vsmovtv.ui.theme.*

@Composable
fun DetailScreen(
    slug: String,
    source: String = "vsmov",
    localStore: LocalStore,
    onPlayEpisode: (MovieDetail, List<EpisodeServer>, Int, Int, Long) -> Unit
) {
    var detail by remember { mutableStateOf<MovieDetail?>(null) }
    var servers by remember { mutableStateOf<List<EpisodeServer>>(emptyList()) }
    var selectedServer by remember { mutableIntStateOf(0) }
    var isLoading by remember { mutableStateOf(true) }
    var isFav by remember { mutableStateOf(localStore.isFavorite(slug)) }
    val savedProgress = remember(slug) { localStore.getMovieProgress(slug) }

    LaunchedEffect(slug, source) {
        isLoading = true
        try {
            if (source == "cobephim") {
                val (m, eps) = CobephimApi.fetchDetailAndEpisodes(slug)
                detail = m
                servers = eps
            } else {
                val resp = VsmovApi.instance.getMovieDetail(slug)
                detail = resp.movie
                servers = resp.episodes
            }
            if (savedProgress != null && savedProgress.serverIndex in servers.indices) {
                selectedServer = savedProgress.serverIndex
            }
        } catch (_: Exception) {
        } finally {
            isLoading = false
        }
    }

    if (isLoading) {
        Box(modifier = Modifier.fillMaxSize().background(BgDark), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = AccentOrange)
        }
        return
    }

    val movie = detail
    if (movie == null) {
        Box(modifier = Modifier.fillMaxSize().background(BgDark), contentAlignment = Alignment.Center) {
            Text("Không tải được thông tin phim.", color = TextPrimary, fontSize = 16.sp)
        }
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize().background(BgDark)) {
        val isCompact = maxWidth < 600.dp
        val hPad = if (isCompact) 16.dp else 36.dp
        val posterWidth = if (isCompact) 118.dp else 175.dp
        val posterHeight = if (isCompact) 174.dp else 256.dp
        val epCols = if (isCompact) 4 else 7

        AsyncImage(
            model = movie.fullThumbUrl(),
            contentDescription = movie.name,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxWidth()
                .height(if (isCompact) 280.dp else 420.dp)
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(BgDark.copy(alpha = 0.45f), BgDark.copy(alpha = 0.92f), BgDark),
                        startY = 0f,
                        endY = 760f
                    )
                )
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = hPad, vertical = if (isCompact) 18.dp else 28.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(if (isCompact) 14.dp else 24.dp)
                ) {
                    AsyncImage(
                        model = movie.fullPosterUrl(),
                        contentDescription = movie.name,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .width(posterWidth)
                            .height(posterHeight)
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(12.dp))
                    )

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = movie.name,
                            color = TextPrimary,
                            fontSize = if (isCompact) 20.sp else 28.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        if (movie.originName.isNotBlank()) {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = movie.originName,
                                color = TextSecondary,
                                fontSize = 16.sp
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        val metaParts = buildList {
                            if (movie.year > 0) add(movie.year.toString())
                            movie.quality?.takeIf { it.isNotBlank() }?.let { add(it) }
                            movie.lang?.takeIf { it.isNotBlank() }?.let { add(it) }
                            movie.time?.takeIf { it.isNotBlank() }?.let { add(it) }
                            movie.episodeCurrent?.takeIf { it.isNotBlank() }?.let { add(it) }
                        }
                        Text(
                            text = metaParts.joinToString("  •  "),
                            color = AccentOrangeLight,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )

                        if (movie.category.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Thể loại: ${movie.category.joinToString(", ") { it.name }}",
                                color = TextSecondary,
                                fontSize = 13.sp
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))
                        val cleanContent = movie.content.replace(Regex("<[^>]*>"), "").trim()
                        Text(
                            text = cleanContent,
                            color = TextPrimary.copy(alpha = 0.88f),
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )

                        Spacer(modifier = Modifier.height(18.dp))

                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            val currentEps = servers.getOrNull(selectedServer)?.serverData.orEmpty()
                            if (currentEps.isNotEmpty()) {
                                val resumeEpIndex = savedProgress?.let { prog ->
                                    currentEps.indexOfFirst { it.slug == prog.episodeSlug }.takeIf { it >= 0 }
                                } ?: 0
                                val playLabel = if (savedProgress != null) {
                                    "Tiếp tục Tập ${currentEps[resumeEpIndex].name}"
                                } else {
                                    "Xem Ngay"
                                }
                                var playFocused by remember { mutableStateOf(false) }
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (playFocused) AccentOrangeLight else AccentOrange)
                                        .border(
                                            BorderStroke(if (playFocused) 2.5.dp else 0.dp, Color.White),
                                            RoundedCornerShape(8.dp)
                                        )
                                        .onFocusChanged { playFocused = it.isFocused }
                                        .focusable()
                                        .clickable {
                                            val startPos = if (savedProgress?.episodeSlug == currentEps[resumeEpIndex].slug) {
                                                savedProgress.positionMs
                                            } else 0L
                                            onPlayEpisode(movie, servers, selectedServer, resumeEpIndex, startPos)
                                        }
                                        .padding(horizontal = 22.dp, vertical = 12.dp)
                                ) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.White)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(playLabel, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                                }
                            }

                            var favFocused by remember { mutableStateOf(false) }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(SurfaceElevated)
                                    .border(
                                        BorderStroke(if (favFocused) 2.5.dp else 1.dp, if (favFocused) AccentOrange else Color.White.copy(alpha = 0.2f)),
                                        RoundedCornerShape(8.dp)
                                    )
                                    .onFocusChanged { favFocused = it.isFocused }
                                    .focusable()
                                    .clickable {
                                        isFav = localStore.toggleFavorite(
                                            FavoriteItem(
                                                slug = movie.slug,
                                                name = movie.name,
                                                originName = movie.originName,
                                                posterUrl = movie.fullPosterUrl(),
                                                thumbUrl = movie.fullThumbUrl(),
                                                year = movie.year,
                                                addedAt = System.currentTimeMillis()
                                            )
                                        )
                                    }
                                    .padding(horizontal = 18.dp, vertical = 12.dp)
                            ) {
                                Icon(
                                    imageVector = if (isFav) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                    contentDescription = null,
                                    tint = if (isFav) AccentOrange else Color.White
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isFav) "Đã Thích" else "Yêu Thích",
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 15.sp
                                )
                            }
                        }
                    }
                }
            }

            if (servers.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(26.dp))
                    Text(
                        text = "Chọn Server",
                        color = TextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        itemsIndexed(servers) { idx, srv ->
                            FilterChipItem(
                                label = srv.cleanServerName(),
                                selected = idx == selectedServer,
                                onClick = { selectedServer = idx }
                            )
                        }
                    }
                }

                val eps = servers.getOrNull(selectedServer)?.serverData.orEmpty()
                if (eps.isNotEmpty()) {
                    item {
                        Spacer(modifier = Modifier.height(22.dp))
                        Text(
                            text = "Danh Sách Tập (${eps.size})",
                            color = TextPrimary,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                    }

                    val chunked = eps.withIndex().chunked(epCols)
                    items(chunked.size) { rowIdx ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(bottom = 10.dp)
                        ) {
                            chunked[rowIdx].forEach { (epIdx, ep) ->
                                val isWatchedEp = savedProgress?.episodeSlug == ep.slug
                                EpisodeButton(
                                    label = if (ep.name.all { it.isDigit() }) "Tập ${ep.name}" else ep.name,
                                    isCurrent = isWatchedEp,
                                    onClick = {
                                        val startPos = if (isWatchedEp) savedProgress?.positionMs ?: 0L else 0L
                                        onPlayEpisode(movie, servers, selectedServer, epIdx, startPos)
                                    }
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
private fun EpisodeButton(
    label: String,
    isCurrent: Boolean,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .widthIn(min = 92.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(
                when {
                    focused -> AccentOrange
                    isCurrent -> AccentOrange.copy(alpha = 0.28f)
                    else -> SurfaceElevated
                }
            )
            .border(
                BorderStroke(
                    width = if (focused) 2.5.dp else 1.dp,
                    color = when {
                        focused -> Color.White
                        isCurrent -> AccentOrange
                        else -> Color.White.copy(alpha = 0.12f)
                    }
                ),
                RoundedCornerShape(8.dp)
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = if (focused || isCurrent) FontWeight.Bold else FontWeight.Medium
        )
    }
}
