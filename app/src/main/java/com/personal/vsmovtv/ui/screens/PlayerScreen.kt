package com.personal.vsmovtv.ui.screens

import android.annotation.SuppressLint
import android.net.Uri
import android.view.KeyEvent
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.personal.vsmovtv.BuildConfig
import com.personal.vsmovtv.data.api.StreamResolver
import com.personal.vsmovtv.data.api.VsmovApi
import com.personal.vsmovtv.data.local.LocalStore
import com.personal.vsmovtv.data.model.EpisodeServer
import com.personal.vsmovtv.data.model.MovieDetail
import com.personal.vsmovtv.data.model.ResolvedStream
import com.personal.vsmovtv.data.model.WatchHistoryItem
import com.personal.vsmovtv.player.PngStrippingDataSource
import com.personal.vsmovtv.ui.theme.*
import kotlinx.coroutines.delay

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(
    movie: MovieDetail,
    servers: List<EpisodeServer>,
    initialServerIndex: Int,
    initialEpisodeIndex: Int,
    initialPositionMs: Long,
    localStore: LocalStore,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var serverIndex by remember { mutableIntStateOf(initialServerIndex) }
    var episodeIndex by remember { mutableIntStateOf(initialEpisodeIndex) }
    var pendingSeekMs by remember { mutableLongStateOf(initialPositionMs) }

    val currentEpisodes = servers.getOrNull(serverIndex)?.serverData.orEmpty()
    val currentEpisode = currentEpisodes.getOrNull(episodeIndex)

    var resolvedStream by remember { mutableStateOf<ResolvedStream?>(null) }
    var isResolving by remember { mutableStateOf(true) }
    var useWebView by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var showControls by remember { mutableStateOf(true) }
    var isPlaying by remember { mutableStateOf(true) }
    var currentPosMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var subtitlesEnabled by remember { mutableStateOf(true) }
    var resizeMode by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }

    val playPauseFocus = remember { FocusRequester() }

    val exoPlayer = remember {
        ExoPlayer.Builder(context).build()
    }

    DisposableEffect(Unit) {
        onDispose {
            exoPlayer.release()
        }
    }

    // Resolve stream whenever episode changes
    LaunchedEffect(serverIndex, episodeIndex) {
        val ep = currentEpisode ?: return@LaunchedEffect
        isResolving = true
        errorMessage = null
        useWebView = false
        exoPlayer.stop()
        try {
            val stream = StreamResolver.resolve(ep)
            resolvedStream = stream
            if (stream.m3u8Url == null) {
                useWebView = true
            } else {
                val dsFactory = PngStrippingDataSource.Factory(
                    client = VsmovApi.okHttpClient,
                    userAgent = VsmovApi.USER_AGENT,
                    referer = stream.referer
                )
                val subConfigs = stream.subtitles.mapIndexed { idx, sub ->
                    MediaItem.SubtitleConfiguration.Builder(Uri.parse(sub.url))
                        .setMimeType(MimeTypes.TEXT_VTT)
                        .setLanguage(sub.code)
                        .setLabel(sub.name)
                        .setSelectionFlags(if (idx == 0) C.SELECTION_FLAG_DEFAULT else 0)
                        .build()
                }
                val mediaItem = MediaItem.Builder()
                    .setUri(stream.m3u8Url)
                    .setSubtitleConfigurations(subConfigs)
                    .build()
                val hlsSource = HlsMediaSource.Factory(dsFactory)
                    .setAllowChunklessPreparation(false)
                    .createMediaSource(mediaItem)

                exoPlayer.setMediaSource(hlsSource)
                exoPlayer.prepare()
                if (pendingSeekMs > 2000L) {
                    exoPlayer.seekTo(pendingSeekMs)
                    pendingSeekMs = 0L
                }
                exoPlayer.playWhenReady = true
            }
        } catch (e: Exception) {
            errorMessage = "Lỗi tải video: ${e.localizedMessage}"
        } finally {
            isResolving = false
        }
    }

    // Listen to ExoPlayer events & auto-next episode
    DisposableEffect(exoPlayer, serverIndex, episodeIndex) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) {
                    if (episodeIndex + 1 < currentEpisodes.size) {
                        pendingSeekMs = 0L
                        episodeIndex += 1
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                errorMessage = "ExoPlayer lỗi (${error.errorCodeName}). Đang chuyển WebView..."
                useWebView = true
            }
        }
        exoPlayer.addListener(listener)
        onDispose { exoPlayer.removeListener(listener) }
    }

    // Update progress & save watch history every 4 seconds
    LaunchedEffect(exoPlayer, currentEpisode, useWebView) {
        var tick = 0
        while (true) {
            if (!useWebView) {
                currentPosMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                durationMs = exoPlayer.duration.coerceAtLeast(0L)
                if (tick % 4 == 0 && currentEpisode != null && durationMs > 0L) {
                    localStore.saveWatchProgress(
                        WatchHistoryItem(
                            slug = movie.slug,
                            name = movie.name,
                            originName = movie.originName,
                            posterUrl = movie.fullPosterUrl(),
                            thumbUrl = movie.fullThumbUrl(),
                            episodeSlug = currentEpisode.slug,
                            episodeName = currentEpisode.name,
                            serverIndex = serverIndex,
                            positionMs = currentPosMs,
                            durationMs = durationMs,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }
            }
            tick++
            delay(1000L)
        }
    }

    // Auto-hide controls after 5 seconds when playing
    LaunchedEffect(showControls, isPlaying) {
        if (showControls && isPlaying && !useWebView) {
            delay(5000L)
            showControls = false
        }
    }

    LaunchedEffect(showControls) {
        if (showControls && !useWebView) {
            runCatching { playPauseFocus.requestFocus() }
        }
    }

    BackHandler {
        if (showControls && !useWebView) {
            showControls = false
        } else {
            onBack()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .clickable(enabled = !useWebView) {
                showControls = !showControls
            }
            .onPreviewKeyEvent { keyEvent ->
                if (useWebView) return@onPreviewKeyEvent false
                if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                    when (keyEvent.nativeKeyEvent.keyCode) {
                        KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_MEDIA_REWIND -> {
                            if (!showControls) {
                                exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L))
                                showControls = true
                                return@onPreviewKeyEvent true
                            }
                        }
                        KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                            if (!showControls) {
                                val maxDur = exoPlayer.duration.coerceAtLeast(0L)
                                val target = exoPlayer.currentPosition + 10_000L
                                exoPlayer.seekTo(if (maxDur > 0) target.coerceAtMost(maxDur) else target)
                                showControls = true
                                return@onPreviewKeyEvent true
                            }
                        }
                        KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> {
                            if (!showControls) {
                                if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                                showControls = true
                                return@onPreviewKeyEvent true
                            }
                        }
                        KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN -> {
                            if (!showControls) {
                                showControls = true
                                return@onPreviewKeyEvent true
                            }
                        }
                    }
                }
                false
            }
    ) {
        if (useWebView && resolvedStream?.embedUrl?.isNotBlank() == true) {
            EmbedWebViewPlayer(
                url = resolvedStream!!.embedUrl,
                referer = resolvedStream!!.referer
            )
        } else {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = exoPlayer
                        useController = false
                        keepScreenOn = true
                        this.resizeMode = resizeMode
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    }
                },
                update = { view ->
                    view.resizeMode = resizeMode
                },
                modifier = Modifier.fillMaxSize()
            )
        }

        if (isResolving) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = AccentOrange)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Đang tải luồng phim...", color = Color.White, fontSize = 15.sp)
                }
            }
        }

        AnimatedVisibility(
            visible = showControls && !useWebView,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.78f),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.88f)
                            )
                        )
                    )
            ) {
                // Top bar
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .statusBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 16.dp)
                ) {
                    if (!BuildConfig.IS_TV) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .background(Color.Black.copy(alpha = 0.55f))
                                .clickable { onBack() }
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Quay lại",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                    }
                    Column {
                        Text(
                            text = movie.name,
                            color = Color.White,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                        currentEpisode?.let { ep ->
                            Text(
                                text = "Tập ${ep.name}  •  ${servers.getOrNull(serverIndex)?.cleanServerName().orEmpty()}",
                                color = AccentGold,
                                fontSize = 13.sp
                            )
                        }
                        errorMessage?.let {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(text = it, color = Color(0xFFFCA5A5), fontSize = 13.sp)
                        }
                    }
                }

                // Bottom controls
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 32.dp, vertical = 24.dp)
                ) {
                    val progress = if (durationMs > 0) (currentPosMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(formatTime(currentPosMs), color = Color.White, fontSize = 13.sp)
                        Spacer(modifier = Modifier.width(12.dp))
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .weight(1f)
                                .height(5.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = AccentOrange,
                            trackColor = Color.White.copy(alpha = 0.25f)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(formatTime(durationMs), color = TextSecondary, fontSize = 13.sp)
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    ) {
                        PlayerControlBtn(
                            icon = Icons.Default.Replay10,
                            label = "-10s",
                            onClick = { exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)) }
                        )
                        PlayerControlBtn(
                            icon = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            label = if (isPlaying) "Tạm dừng" else "Phát",
                            modifier = Modifier.focusRequester(playPauseFocus),
                            onClick = { if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play() }
                        )
                        PlayerControlBtn(
                            icon = Icons.Default.Forward10,
                            label = "+10s",
                            onClick = { exoPlayer.seekTo(exoPlayer.currentPosition + 10_000L) }
                        )
                        if (episodeIndex > 0) {
                            PlayerControlBtn(
                                icon = Icons.Default.SkipPrevious,
                                label = "Tập trước",
                                onClick = {
                                    pendingSeekMs = 0L
                                    episodeIndex -= 1
                                }
                            )
                        }
                        if (episodeIndex + 1 < currentEpisodes.size) {
                            PlayerControlBtn(
                                icon = Icons.Default.SkipNext,
                                label = "Tập sau",
                                onClick = {
                                    pendingSeekMs = 0L
                                    episodeIndex += 1
                                }
                            )
                        }
                        PlayerControlBtn(
                            icon = Icons.Default.Subtitles,
                            label = if (subtitlesEnabled) "Phụ đề: Bật" else "Phụ đề: Tắt",
                            onClick = {
                                subtitlesEnabled = !subtitlesEnabled
                                exoPlayer.trackSelectionParameters = exoPlayer.trackSelectionParameters
                                    .buildUpon()
                                    .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, !subtitlesEnabled)
                                    .build()
                            }
                        )
                        PlayerControlBtn(
                            icon = Icons.Default.AspectRatio,
                            label = when (resizeMode) {
                                AspectRatioFrameLayout.RESIZE_MODE_FILL -> "Lấp đầy"
                                AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> "Phóng to"
                                else -> "Vừa khung"
                            },
                            onClick = {
                                resizeMode = when (resizeMode) {
                                    AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                    AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                                    else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                                }
                            }
                        )
                        if (resolvedStream?.embedUrl?.isNotBlank() == true) {
                            PlayerControlBtn(
                                icon = Icons.Default.OpenInBrowser,
                                label = "WebView",
                                onClick = {
                                    exoPlayer.pause()
                                    useWebView = true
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
private fun PlayerControlBtn(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (focused) AccentOrange else SurfaceElevated.copy(alpha = 0.85f))
            .border(
                BorderStroke(if (focused) 2.dp else 1.dp, if (focused) Color.White else Color.White.copy(alpha = 0.18f)),
                RoundedCornerShape(8.dp)
            )
            .onFocusChanged { focused = it.isFocused }
            .focusable()
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun EmbedWebViewPlayer(
    url: String,
    referer: String
) {
    AndroidView(
        factory = { ctx ->
            WebView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    mediaPlaybackRequiresUserGesture = false
                    mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                    userAgentString = VsmovApi.USER_AGENT
                }
                webChromeClient = WebChromeClient()
                webViewClient = WebViewClient()
                loadUrl(url, mapOf("Referer" to referer))
            }
        },
        modifier = Modifier.fillMaxSize()
    )
}

private fun formatTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val hrs = totalSec / 3600
    val mins = (totalSec % 3600) / 60
    val secs = totalSec % 60
    return if (hrs > 0) {
        String.format("%d:%02d:%02d", hrs, mins, secs)
    } else {
        String.format("%02d:%02d", mins, secs)
    }
}
