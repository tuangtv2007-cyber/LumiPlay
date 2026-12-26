package com.personal.vsmovtv.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.personal.vsmovtv.data.model.MovieItem
import com.personal.vsmovtv.data.model.WatchHistoryItem
import com.personal.vsmovtv.ui.theme.*

@Composable
fun MoviePosterCard(
    movie: MovieItem,
    onClick: () -> Unit,
    showSourceBadge: Boolean = false,
    fillWidth: Boolean = false,
    modifier: Modifier = Modifier
) {
    val isTv = LocalIsTv.current
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.06f else 1f,
        animationSpec = MotionTokens.CardSpring,
        label = "cardScale"
    )

    Column(
        modifier = modifier
            .then(
                if (fillWidth) Modifier.fillMaxWidth()
                else Modifier.width(if (isTv) 148.dp else 110.dp)
            )
            .scale(scale)
            .onFocusChanged { isFocused = it.isFocused }
            .focusable()
            .clickable { onClick() }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .clip(RoundedCornerShape(12.dp))
                .background(SurfaceDark)
                .border(
                    BorderStroke(
                        width = if (isFocused) 3.dp else 1.dp,
                        color = if (isFocused) AccentGold else Color.White.copy(alpha = 0.08f)
                    ),
                    shape = RoundedCornerShape(12.dp)
                )
        ) {
            val ctx = LocalContext.current
            val posterUrl = movie.fullPosterUrl()
            val posterReq = remember(posterUrl) {
                ImageRequest.Builder(ctx)
                    .data(posterUrl)
                    .size(300, 450)
                    .crossfade(150)
                    .build()
            }
            AsyncImage(
                model = posterReq,
                contentDescription = movie.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f)),
                            startY = 260f
                        )
                    )
            )

            if (showSourceBadge || movie.hasMultipleSources) {
                val isDual = movie.hasMultipleSources
                val isCobephim = movie.source == "cobephim"
                val isMephim = movie.source == "mephim"
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .background(
                            when {
                                isDual -> AccentTeal
                                isCobephim -> AccentGold
                                isMephim -> Color(0xFFA855F7)
                                else -> AccentOrange
                            },
                            RoundedCornerShape(5.dp)
                        )
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = when {
                            isDual -> "ĐA NGUỒN"
                            isCobephim -> "COBEPHIM"
                            isMephim -> "MEPHIM"
                            else -> "VSMOV"
                        },
                        color = if (isDual || isCobephim) BgDark else Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                }
            }

            if (movie.year > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .background(Color.Black.copy(alpha = 0.72f), RoundedCornerShape(5.dp))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = movie.year.toString(),
                        color = TextPrimary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            val bottomTag = movie.episodeCurrent?.takeIf { it.isNotBlank() }
                ?: movie.quality?.takeIf { it.isNotBlank() }
            bottomTag?.let { tag ->
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(7.dp)
                        .background(Color(0xFF282D3E).copy(alpha = 0.92f), RoundedCornerShape(5.dp))
                        .border(0.5.dp, AccentGold.copy(alpha = 0.5f), RoundedCornerShape(5.dp))
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = tag,
                        color = AccentGold,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(5.dp))

        Text(
            text = movie.name,
            color = if (isFocused) AccentGold else TextPrimary,
            fontSize = if (isTv) 13.sp else 11.sp,
            fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )

        if (movie.originName.isNotBlank()) {
            Text(
                text = movie.originName,
                color = TextSecondary,
                fontSize = if (isTv) 11.sp else 10.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun ContinueWatchingCard(
    item: WatchHistoryItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isTv = LocalIsTv.current
    var isFocused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (isFocused) 1.05f else 1f,
        animationSpec = MotionTokens.CardSpring,
        label = "cwScale"
    )
    val progress = if (item.durationMs > 0) {
        (item.positionMs.toFloat() / item.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Column(
        modifier = modifier
            .width(if (isTv) 240.dp else 184.dp)
            .scale(scale)
            .onFocusChanged { isFocused = it.isFocused }
            .focusable()
            .clickable { onClick() }
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(if (isTv) 136.dp else 104.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(SurfaceDark)
                .border(
                    BorderStroke(
                        width = if (isFocused) 3.dp else 1.dp,
                        color = if (isFocused) AccentGold else Color.White.copy(alpha = 0.08f)
                    ),
                    shape = RoundedCornerShape(12.dp)
                )
        ) {
            val ctx = LocalContext.current
            val thumbUrl = item.thumbUrl.ifBlank { item.posterUrl }
            val thumbReq = remember(thumbUrl) {
                ImageRequest.Builder(ctx)
                    .data(thumbUrl)
                    .size(480, 270)
                    .crossfade(150)
                    .build()
            }
            AsyncImage(
                model = thumbReq,
                contentDescription = item.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.88f)),
                            startY = 120f
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(10.dp)
            ) {
                Text(
                    text = "Tập ${item.episodeName}",
                    color = AccentGold,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = item.name,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp)),
                    color = AccentGold,
                    trackColor = Color.White.copy(alpha = 0.25f)
                )
            }
        }
    }
}
