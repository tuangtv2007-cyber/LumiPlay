package com.personal.vsmovtv.ui.screens

import android.app.Activity
import android.content.Context
import android.media.AudioManager
import android.net.Uri
import android.view.KeyEvent
import android.view.ViewGroup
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
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.source.SingleSampleMediaSource
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.PlayerView
import com.personal.vsmovtv.data.api.StreamResolver
import com.personal.vsmovtv.data.api.VsmovApi
import com.personal.vsmovtv.data.local.LocalStore
import com.personal.vsmovtv.data.model.EpisodeServer
import com.personal.vsmovtv.data.model.MovieDetail
import com.personal.vsmovtv.data.model.ResolvedStream
import com.personal.vsmovtv.data.model.SubtitleTrack
import com.personal.vsmovtv.data.model.WatchHistoryItem
import com.personal.vsmovtv.player.PngStrippingDataSource
import com.personal.vsmovtv.player.SubtitleCue
import com.personal.vsmovtv.player.VttParser
import com.personal.vsmovtv.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
    val isTv = LocalIsTv.current
    val context = LocalContext.current
    val activity = context as? Activity
    var activeServers by remember { mutableStateOf(servers) }
    var serverIndex by remember { mutableIntStateOf(initialServerIndex) }
    var episodeIndex by remember { mutableIntStateOf(initialEpisodeIndex) }
    var pendingSeekMs by remember { mutableLongStateOf(initialPositionMs) }
    val cachedSources = remember(movie.slug) { MovieSourceCache.get(movie.slug) }

    val currentEpisodes = activeServers.getOrNull(serverIndex)?.serverData.orEmpty()
    val currentEpisode = currentEpisodes.getOrNull(episodeIndex)

    var resolvedStream by remember { mutableStateOf<ResolvedStream?>(null) }
    var isResolving by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var retryNonce by remember { mutableIntStateOf(0) }

    var showControls by remember { mutableStateOf(true) }
    var isPlaying by remember { mutableStateOf(true) }
    var currentPosMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var isDraggingSlider by remember { mutableStateOf(false) }
    var sliderDragPosMs by remember { mutableLongStateOf(0L) }
    var availableSubtitles by remember { mutableStateOf<List<SubtitleTrack>>(emptyList()) }
    var subtitleCues by remember { mutableStateOf<List<SubtitleCue>>(emptyList()) }
    var isFetchingCrossSubs by remember { mutableStateOf(false) }
    var subtitlesEnabled by remember { mutableStateOf(true) }
    var selectedSubIndex by remember { mutableIntStateOf(0) } // -1 = Off, 0..N = track index
    var subtitleColorIndex by remember { mutableIntStateOf(0) } // 0=White, 1=Gold, 2=Cyan
    var subtitleSizeIndex by remember { mutableIntStateOf(1) } // 0=Nhỏ, 1=Vừa, 2=Lớn, 3=Rất lớn
    var showSubtitleBg by remember { mutableStateOf(true) }
    var showSettingsMenu by remember { mutableStateOf(false) }
    var showEpisodePicker by remember { mutableStateOf(false) }
    var autoNextEnabled by remember(movie.slug) { mutableStateOf(localStore.isAutoNextEnabled(movie.slug)) }
    var showNextEpisodePrompt by remember { mutableStateOf(false) }
    var nextCountdownSec by remember { mutableIntStateOf(5) }
    var resizeMode by remember { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    var cinemaMode by remember { mutableStateOf(false) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    val coroutineScope = rememberCoroutineScope()

    // Gesture HUD state (double-tap seek, brightness, volume)
    var seekFeedbackText by remember { mutableStateOf<String?>(null) }
    var gestureHudText by remember { mutableStateOf<String?>(null) }
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }
    val maxStreamVol = remember { audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var volumeFraction by remember {
        mutableFloatStateOf(
            audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxStreamVol.toFloat()
        )
    }
    var currentBrightness by remember {
        mutableFloatStateOf(
            activity?.window?.attributes?.screenBrightness?.takeIf { it in 0.05f..1f } ?: 0.65f
        )
    }

    LaunchedEffect(seekFeedbackText) {
        if (seekFeedbackText != null) {
            delay(750L)
            seekFeedbackText = null
        }
    }

    LaunchedEffect(gestureHudText) {
        if (gestureHudText != null) {
            delay(900L)
            gestureHudText = null
        }
    }

    val playPauseFocus = remember { FocusRequester() }

    // Immersive Fullscreen: hide status bar & navigation bar while watching video
    DisposableEffect(activity) {
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        controller?.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    val exoPlayer = remember {
        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(25_000, 60_000, 1_500, 3_000)
            .build()
        ExoPlayer.Builder(context)
            .setLoadControl(loadControl)
            .build()
            .apply {
                setSeekParameters(SeekParameters.CLOSEST_SYNC)
            }
    }

    // Auto-pause video & audio immediately when user exits app / presses Home
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, exoPlayer) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                exoPlayer.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            exoPlayer.release()
        }
    }

    // Helper to build native ExoPlayer MediaSource with merged external subtitles
    fun prepareNativePlayer(
        stream: ResolvedStream,
        subtitles: List<SubtitleTrack>,
        seekToMs: Long,
        autoPlay: Boolean
    ) {
        val m3u8 = stream.m3u8Url ?: return
        val dsFactory = PngStrippingDataSource.Factory(
            client = VsmovApi.okHttpClient,
            userAgent = VsmovApi.USER_AGENT,
            referer = stream.referer
        )
        val mediaItem = MediaItem.Builder()
            .setUri(m3u8)
            .build()
        val videoSource: MediaSource = if (m3u8.contains(".mp4", ignoreCase = true) && !m3u8.contains(".m3u8", ignoreCase = true)) {
            ProgressiveMediaSource.Factory(dsFactory).createMediaSource(mediaItem)
        } else {
            HlsMediaSource.Factory(dsFactory)
                .setAllowChunklessPreparation(false)
                .createMediaSource(mediaItem)
        }

        exoPlayer.setMediaSource(videoSource)
        exoPlayer.prepare()
        if (seekToMs > 2000L) {
            exoPlayer.seekTo(seekToMs)
        }
        exoPlayer.playWhenReady = autoPlay
    }

    // Download & parse selected .vtt/.srt subtitle track independently (never crashes ExoPlayer!)
    LaunchedEffect(availableSubtitles, selectedSubIndex, subtitlesEnabled, resolvedStream) {
        val stream = resolvedStream
        if (!subtitlesEnabled || stream == null || selectedSubIndex !in availableSubtitles.indices) {
            subtitleCues = emptyList()
            return@LaunchedEffect
        }
        subtitleCues = VttParser.fetchAndParse(availableSubtitles[selectedSubIndex].url, stream.referer)
    }

    // Resolve stream whenever episode or retry changes (100% Native ExoPlayer, never WebView UI)
    LaunchedEffect(serverIndex, episodeIndex, retryNonce) {
        val ep = currentEpisode ?: return@LaunchedEffect
        isResolving = true
        errorMessage = null
        availableSubtitles = emptyList()
        exoPlayer.stop()
        try {
            val stream = StreamResolver.resolve(ep, context)
            resolvedStream = stream
            if (stream.m3u8Url == null) {
                errorMessage = "Không tìm thấy luồng phát trực tiếp từ nguồn này. Hãy thử đổi server hoặc thử lại."
            } else {
                availableSubtitles = stream.subtitles
                selectedSubIndex = if (stream.subtitles.isNotEmpty()) 0 else -1
                subtitlesEnabled = stream.subtitles.isNotEmpty()
                val seekTarget = pendingSeekMs
                pendingSeekMs = 0L
                prepareNativePlayer(stream, stream.subtitles, seekTarget, autoPlay = true)

                // Auto-search cross-source Vietnamese subtitles in background if current stream lacks Vietsub
                val hasViSub = stream.subtitles.any {
                    it.code.startsWith("vi", ignoreCase = true) || it.name.contains("Việt", ignoreCase = true)
                }
                if (!hasViSub) {
                    isFetchingCrossSubs = true
                    val mergedSubs = StreamResolver.fetchCrossSourceSubtitles(
                        movie = movie,
                        episodeName = ep.name,
                        existingSubtitles = stream.subtitles,
                        context = null
                    )
                    isFetchingCrossSubs = false
                    if (mergedSubs.size > stream.subtitles.size) {
                        val resumePos = exoPlayer.currentPosition.coerceAtLeast(0L)
                        val wasPlaying = exoPlayer.playWhenReady
                        availableSubtitles = mergedSubs
                        selectedSubIndex = 0
                        subtitlesEnabled = true
                        prepareNativePlayer(stream, mergedSubs, resumePos, autoPlay = wasPlaying)
                        gestureHudText = "Đã tải phụ đề từ 3 nguồn (${mergedSubs.first().name})"
                    }
                }
            }
        } catch (e: Exception) {
            errorMessage = "Lỗi tải video: ${e.localizedMessage}"
        } finally {
            isResolving = false
        }
    }

    DisposableEffect(exoPlayer, serverIndex, episodeIndex) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_ENDED) {
                    if (episodeIndex + 1 < currentEpisodes.size) {
                        nextCountdownSec = 5
                        showNextEpisodePrompt = true
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                errorMessage = "Lỗi phát video (${error.errorCodeName}). Bấm Thử lại hoặc đổi server."
            }
        }
        exoPlayer.addListener(listener)
        onDispose { exoPlayer.removeListener(listener) }
    }

    // Poll progress & save watch history every 4s
    LaunchedEffect(exoPlayer, currentEpisode) {
        var tick = 0
        while (true) {
            if (!isDraggingSlider) {
                currentPosMs = exoPlayer.currentPosition.coerceAtLeast(0L)
            }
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
            tick++
            delay(500L)
        }
    }

    // Countdown for auto-next episode when episode ends
    LaunchedEffect(showNextEpisodePrompt, autoNextEnabled) {
        if (showNextEpisodePrompt && autoNextEnabled) {
            while (nextCountdownSec > 0) {
                delay(1000L)
                nextCountdownSec -= 1
            }
            if (showNextEpisodePrompt && episodeIndex + 1 < currentEpisodes.size) {
                showNextEpisodePrompt = false
                pendingSeekMs = 0L
                episodeIndex += 1
            }
        }
    }

    // Auto-hide controls after 5s when playing & not dragging slider or in popup menus
    LaunchedEffect(showControls, isPlaying, isDraggingSlider, showSettingsMenu, showEpisodePicker) {
        if (showControls && isPlaying && !isDraggingSlider && !showSettingsMenu && !showEpisodePicker) {
            delay(5000L)
            showControls = false
        }
    }

    val rootFocus = remember { FocusRequester() }
    val firstSettingFocus = remember { FocusRequester() }

    LaunchedEffect(showControls, showSettingsMenu) {
        if (showSettingsMenu) {
            delay(80L)
            runCatching { firstSettingFocus.requestFocus() }
        } else if (showControls) {
            delay(80L)
            runCatching { playPauseFocus.requestFocus() }
        } else {
            runCatching { rootFocus.requestFocus() }
        }
    }

    BackHandler {
        when {
            showSettingsMenu -> showSettingsMenu = false
            showEpisodePicker -> showEpisodePicker = false
            showControls -> showControls = false
            else -> onBack()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .focusRequester(rootFocus)
            .focusable()
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { showControls = !showControls },
                    onDoubleTap = { offset ->
                        val isLeft = offset.x < size.width / 2f
                        if (isLeft) {
                            val target = (exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)
                            exoPlayer.seekTo(target)
                            seekFeedbackText = "« -10s"
                        } else {
                            val maxDur = exoPlayer.duration.coerceAtLeast(0L)
                            val target = exoPlayer.currentPosition + 10_000L
                            exoPlayer.seekTo(if (maxDur > 0) target.coerceAtMost(maxDur) else target)
                            seekFeedbackText = "+10s »"
                        }
                    }
                )
            }
            .pointerInput(Unit) {
                var isLeftSide = true
                detectVerticalDragGestures(
                    onDragStart = { startOffset ->
                        isLeftSide = startOffset.x < size.width / 2f
                    },
                    onVerticalDrag = { _, dragAmount ->
                        val delta = -dragAmount / (size.height.coerceAtLeast(1) * 0.7f)
                        if (isLeftSide) {
                            // Adjust screen brightness
                            currentBrightness = (currentBrightness + delta).coerceIn(0.05f, 1f)
                            activity?.window?.let { win ->
                                val lp = win.attributes
                                lp.screenBrightness = currentBrightness
                                win.attributes = lp
                            }
                            gestureHudText = "Độ sáng: ${(currentBrightness * 100).toInt()}%"
                        } else {
                            // Adjust media volume
                            val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                            val curVol = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                            if (delta > 0.03f && curVol < maxVol) {
                                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, curVol + 1, 0)
                            } else if (delta < -0.03f && curVol > 0) {
                                audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, curVol - 1, 0)
                            }
                            val newPct = (audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) * 100) / maxVol
                            gestureHudText = "Âm lượng: $newPct%"
                        }
                    }
                )
            }
            .onPreviewKeyEvent { keyEvent ->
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
                val fgColor = when (subtitleColorIndex) {
                    1 -> android.graphics.Color.parseColor("#FFD875") // Gold
                    2 -> android.graphics.Color.parseColor("#38BDF8") // Cyan
                    else -> android.graphics.Color.WHITE
                }
                view.subtitleView?.setStyle(
                    CaptionStyleCompat(
                        fgColor,
                        android.graphics.Color.parseColor("#88000000"),
                        android.graphics.Color.TRANSPARENT,
                        CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW,
                        android.graphics.Color.BLACK,
                        null
                    )
                )
            },
            modifier = Modifier.fillMaxSize()
        )

        if (isResolving) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = AccentGold)
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("Đang tải luồng phim native...", color = Color.White, fontSize = 13.sp)
                }
            }
        }

        // Native error overlay with Retry & Server Switch (never falls back to WebView)
        if (!isResolving && errorMessage != null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.82f)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(24.dp)
                ) {
                    Text(
                        text = errorMessage ?: "Lỗi phát video",
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CompactPlayerPill(
                            icon = Icons.Default.Refresh,
                            label = "Thử lại",
                            onClick = { retryNonce++ }
                        )
                        if (servers.size > 1) {
                            CompactPlayerPill(
                                icon = Icons.Default.SwapHoriz,
                                label = "Đổi server",
                                onClick = {
                                    serverIndex = (serverIndex + 1) % servers.size
                                    episodeIndex = 0
                                }
                            )
                        }
                        CompactPlayerPill(
                            icon = Icons.AutoMirrored.Filled.ArrowBack,
                            label = "Quay lại",
                            onClick = { onBack() }
                        )
                    }
                }
            }
        }

        // Native LumiPlay Subtitle Overlay (supports dark box OR clean text-only with shadow)
        if (subtitlesEnabled && subtitleCues.isNotEmpty()) {
            val activeCue = VttParser.findActiveText(subtitleCues, currentPosMs)
            if (!activeCue.isNullOrBlank()) {
                val subColor = when (subtitleColorIndex) {
                    1 -> AccentGold
                    2 -> Color(0xFF38BDF8)
                    else -> Color.White
                }
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(
                            bottom = if (showControls) 82.dp else 20.dp,
                            start = 24.dp,
                            end = 24.dp
                        )
                        .then(
                            if (showSubtitleBg) {
                                Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color.Black.copy(alpha = 0.68f))
                                    .padding(horizontal = 12.dp, vertical = 5.dp)
                            } else {
                                Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            }
                        )
                ) {
                    val subFontSp = if (isTv) {
                        when (subtitleSizeIndex) {
                            0 -> 17.sp
                            2 -> 24.sp
                            3 -> 28.sp
                            else -> 20.sp
                        }
                    } else {
                        when (subtitleSizeIndex) {
                            0 -> 12.sp
                            2 -> 18.sp
                            3 -> 22.sp
                            else -> 15.sp
                        }
                    }
                    Text(
                        text = activeCue,
                        color = subColor,
                        fontSize = subFontSp,
                        lineHeight = (subFontSp.value + 5f).sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        style = androidx.compose.ui.text.TextStyle(
                            shadow = androidx.compose.ui.graphics.Shadow(
                                color = Color.Black,
                                offset = androidx.compose.ui.geometry.Offset(2f, 2f),
                                blurRadius = 6f
                            )
                        )
                    )
                }
            }
        }

        // Cinema Mode subtle theater vignette overlay
        if (cinemaMode) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f)),
                            radius = 1200f
                        )
                    )
            )
        }

        // Double-tap seek feedback pill
        seekFeedbackText?.let { text ->
            val isLeft = text.startsWith("«")
            Box(
                modifier = Modifier
                    .align(if (isLeft) Alignment.CenterStart else Alignment.CenterEnd)
                    .padding(horizontal = 48.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color.Black.copy(alpha = 0.72f))
                    .border(1.dp, AccentGold.copy(alpha = 0.7f), RoundedCornerShape(24.dp))
                    .padding(horizontal = 18.dp, vertical = 10.dp)
            ) {
                Text(text = text, color = AccentGold, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold)
            }
        }

        // Brightness / Volume swipe HUD pill
        gestureHudText?.let { text ->
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 24.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.Black.copy(alpha = 0.75f))
                    .border(1.dp, Color.White.copy(alpha = 0.2f), RoundedCornerShape(20.dp))
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(text = text, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }

        // Netflix / YouTube style Player Overlay
        AnimatedVisibility(
            visible = showControls,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.72f),
                                Color.Black.copy(alpha = 0.25f),
                                Color.Black.copy(alpha = 0.85f)
                            )
                        )
                    )
            ) {
                // Top Bar
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.5f))
                            .clickable { onBack() }
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Quay lại",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = movie.name,
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        currentEpisode?.let { ep ->
                            val svName = activeServers.getOrNull(serverIndex)?.cleanServerName().orEmpty()
                            val emb = ep.linkEmbed.orEmpty()
                            val m3 = ep.linkM3u8.orEmpty()
                            val srcLabel = when {
                                emb.contains("motphim", ignoreCase = true) -> "N4"
                                emb.contains("cobephim", ignoreCase = true) -> "N5"
                                emb.contains("mephim", ignoreCase = true) -> "N6"
                                svName.contains("NguonC", ignoreCase = true) || emb.contains("streamc", ignoreCase = true) -> "N3"
                                m3.contains("phim", ignoreCase = true) || emb.contains("phimapi", ignoreCase = true) -> "N2"
                                else -> "N1"
                            }
                            Text(
                                text = "Tập ${ep.name}  •  $svName  •  $srcLabel",
                                color = AccentGold,
                                fontSize = 12.sp,
                                maxLines = 1
                            )
                        }
                    }
                    if (cachedSources.size > 1) {
                        val activeCode = currentEpisode?.let { ep ->
                            val svName = activeServers.getOrNull(serverIndex)?.cleanServerName().orEmpty()
                            val emb = ep.linkEmbed.orEmpty()
                            val m3 = ep.linkM3u8.orEmpty()
                            when {
                                emb.contains("motphim", ignoreCase = true) -> "N4"
                                emb.contains("cobephim", ignoreCase = true) -> "N5"
                                emb.contains("mephim", ignoreCase = true) -> "N6"
                                svName.contains("NguonC", ignoreCase = true) || emb.contains("streamc", ignoreCase = true) -> "N3"
                                m3.contains("phim", ignoreCase = true) || emb.contains("phimapi", ignoreCase = true) -> "N2"
                                else -> "N1"
                            }
                        } ?: "N1"
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(Color.Black.copy(alpha = 0.55f))
                                .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(20.dp))
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            listOf("N1", "N2", "N3", "N4", "N5", "N6").forEach { code ->
                                val svList = cachedSources[code]
                                if (!svList.isNullOrEmpty()) {
                                    val isSelected = code == activeCode
                                    var chipFocused by remember { mutableStateOf(false) }
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(if (isSelected) AccentGold else if (chipFocused) Color.White.copy(alpha = 0.25f) else Color.Transparent)
                                            .border(
                                                width = if (chipFocused) 1.5.dp else 0.dp,
                                                color = if (chipFocused) Color.White else Color.Transparent,
                                                shape = RoundedCornerShape(14.dp)
                                            )
                                            .onFocusChanged { chipFocused = it.isFocused }
                                            .clickable {
                                                if (!isSelected) {
                                                    pendingSeekMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                                                    activeServers = svList
                                                    serverIndex = 0
                                                    val maxEp = (svList.firstOrNull()?.serverData?.size ?: 1) - 1
                                                    episodeIndex = episodeIndex.coerceIn(0, maxEp.coerceAtLeast(0))
                                                    gestureHudText = "Đã chuyển sang nguồn $code"
                                                }
                                            }
                                            .padding(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = code,
                                            color = if (isSelected) Color(0xFF0A0A14) else Color.White,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Center Netflix/YouTube Transport Controls (-10s | Play/Pause | +10s)
                Row(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(32.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CenterTransportButton(
                        icon = Icons.Default.Replay10,
                        size = 48.dp,
                        iconSize = 26.dp,
                        onClick = { exoPlayer.seekTo((exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)) }
                    )
                    CenterTransportButton(
                        icon = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        size = 64.dp,
                        iconSize = 36.dp,
                        isPrimary = true,
                        modifier = Modifier.focusRequester(playPauseFocus),
                        onClick = { if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play() }
                    )
                    CenterTransportButton(
                        icon = Icons.Default.Forward10,
                        size = 48.dp,
                        iconSize = 26.dp,
                        onClick = { exoPlayer.seekTo(exoPlayer.currentPosition + 10_000L) }
                    )
                }

                // Bottom Draggable Slider + Compact Action Pills
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                ) {
                    val displayPos = if (isDraggingSlider) sliderDragPosMs else currentPosMs
                    val maxDur = durationMs.coerceAtLeast(1L)

                    var sliderFocused by remember { mutableStateOf(false) }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (sliderFocused) Color.White.copy(alpha = 0.12f) else Color.Transparent)
                            .border(
                                width = if (sliderFocused) 1.5.dp else 0.dp,
                                color = if (sliderFocused) AccentGold else Color.Transparent,
                                shape = RoundedCornerShape(10.dp)
                            )
                            .onFocusChanged { sliderFocused = it.isFocused }
                            .focusable()
                            .onPreviewKeyEvent { keyEvent ->
                                if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                                    when (keyEvent.nativeKeyEvent.keyCode) {
                                        KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_MEDIA_REWIND -> {
                                            val target = (exoPlayer.currentPosition - 10_000L).coerceAtLeast(0L)
                                            exoPlayer.seekTo(target)
                                            currentPosMs = target
                                            seekFeedbackText = "« -10s (${formatTime(target)})"
                                            return@onPreviewKeyEvent true
                                        }
                                        KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> {
                                            val target = (exoPlayer.currentPosition + 10_000L).coerceAtMost(maxDur)
                                            exoPlayer.seekTo(target)
                                            currentPosMs = target
                                            seekFeedbackText = "+10s » (${formatTime(target)})"
                                            return@onPreviewKeyEvent true
                                        }
                                        KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                                            if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                                            return@onPreviewKeyEvent true
                                        }
                                    }
                                }
                                false
                            }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(formatTime(displayPos), color = if (sliderFocused) AccentGold else Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        Spacer(modifier = Modifier.width(8.dp))
                        Slider(
                            value = (displayPos.toFloat() / maxDur.toFloat()).coerceIn(0f, 1f),
                            onValueChange = { frac ->
                                isDraggingSlider = true
                                sliderDragPosMs = (frac * maxDur).toLong()
                            },
                            onValueChangeFinished = {
                                exoPlayer.seekTo(sliderDragPosMs)
                                currentPosMs = sliderDragPosMs
                                isDraggingSlider = false
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = if (sliderFocused) Color.White else AccentGold,
                                activeTrackColor = AccentGold,
                                inactiveTrackColor = Color.White.copy(alpha = 0.28f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(28.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(formatTime(durationMs), color = TextSecondary, fontSize = 12.sp)
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    // YouTube-style compact icon bar
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Volume Slider (Touch + Android TV D-Pad Left/Right)
                            var volFocused by remember { mutableStateOf(false) }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (volFocused) Color.White.copy(alpha = 0.14f) else Color.Transparent)
                                    .border(
                                        width = if (volFocused) 1.5.dp else 0.dp,
                                        color = if (volFocused) AccentGold else Color.Transparent,
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .onFocusChanged { volFocused = it.isFocused }
                                    .focusable()
                                    .onPreviewKeyEvent { keyEvent ->
                                        if (keyEvent.nativeKeyEvent.action == KeyEvent.ACTION_DOWN) {
                                            when (keyEvent.nativeKeyEvent.keyCode) {
                                                KeyEvent.KEYCODE_DPAD_LEFT -> {
                                                    val next = (volumeFraction - 0.08f).coerceIn(0f, 1f)
                                                    volumeFraction = next
                                                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, (next * maxStreamVol).toInt(), 0)
                                                    gestureHudText = "Âm lượng: ${(next * 100).toInt()}%"
                                                    return@onPreviewKeyEvent true
                                                }
                                                KeyEvent.KEYCODE_DPAD_RIGHT -> {
                                                    val next = (volumeFraction + 0.08f).coerceIn(0f, 1f)
                                                    volumeFraction = next
                                                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, (next * maxStreamVol).toInt(), 0)
                                                    gestureHudText = "Âm lượng: ${(next * 100).toInt()}%"
                                                    return@onPreviewKeyEvent true
                                                }
                                            }
                                        }
                                        false
                                    }
                                    .padding(horizontal = 4.dp)
                            ) {
                                Icon(
                                    imageVector = if (volumeFraction <= 0.01f) Icons.Default.VolumeOff else Icons.Default.VolumeUp,
                                    contentDescription = "Âm lượng",
                                    tint = if (volFocused) AccentGold else Color.White,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clickable {
                                            val next = if (volumeFraction > 0.01f) 0f else 0.7f
                                            volumeFraction = next
                                            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, (next * maxStreamVol).toInt(), 0)
                                        }
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Slider(
                                    value = volumeFraction,
                                    onValueChange = { frac ->
                                        volumeFraction = frac
                                        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, (frac * maxStreamVol).toInt(), 0)
                                    },
                                    colors = SliderDefaults.colors(
                                        thumbColor = if (volFocused) Color.White else AccentGold,
                                        activeTrackColor = AccentGold,
                                        inactiveTrackColor = Color.White.copy(alpha = 0.28f)
                                    ),
                                    modifier = Modifier
                                        .width(if (isTv) 110.dp else 90.dp)
                                        .height(24.dp)
                                )
                                Text(
                                    text = "${(volumeFraction * 100).toInt()}%",
                                    color = Color.White.copy(alpha = 0.8f),
                                    fontSize = 11.sp
                                )
                            }

                            if (episodeIndex > 0) {
                                YtIconButton(
                                    icon = Icons.Default.SkipPrevious,
                                    contentDesc = "Tập trước",
                                    onClick = {
                                        pendingSeekMs = 0L
                                        episodeIndex -= 1
                                    }
                                )
                            }
                            if (episodeIndex + 1 < currentEpisodes.size) {
                                YtIconButton(
                                    icon = Icons.Default.SkipNext,
                                    contentDesc = "Tập sau",
                                    onClick = {
                                        pendingSeekMs = 0L
                                        episodeIndex += 1
                                    }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.weight(1f))

                        // Right-side YouTube icon cluster: Episodes | CC | Settings | Aspect Ratio
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (currentEpisodes.size > 1) {
                                YtIconButton(
                                    icon = Icons.Default.PlaylistPlay,
                                    contentDesc = "Chọn tập",
                                    active = showEpisodePicker,
                                    onClick = {
                                        showEpisodePicker = !showEpisodePicker
                                        if (showEpisodePicker) showSettingsMenu = false
                                    }
                                )
                            }
                            YtIconButton(
                                icon = Icons.Default.Subtitles,
                                contentDesc = "Phụ đề",
                                active = subtitlesEnabled,
                                onClick = {
                                    subtitlesEnabled = !subtitlesEnabled
                                    if (subtitlesEnabled && selectedSubIndex < 0 && availableSubtitles.isNotEmpty()) {
                                        selectedSubIndex = 0
                                    }
                                    gestureHudText = if (subtitlesEnabled) "Phụ đề: Bật" else "Phụ đề: Tắt"
                                }
                            )
                            YtIconButton(
                                icon = Icons.Default.Settings,
                                contentDesc = "Cài đặt",
                                active = showSettingsMenu,
                                onClick = {
                                    showSettingsMenu = !showSettingsMenu
                                    if (showSettingsMenu) showEpisodePicker = false
                                }
                            )
                            YtIconButton(
                                icon = Icons.Default.OpenInFull,
                                contentDesc = "Khung hình",
                                onClick = {
                                    resizeMode = when (resizeMode) {
                                        AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                                        else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                                    }
                                    gestureHudText = when (resizeMode) {
                                        AspectRatioFrameLayout.RESIZE_MODE_FILL -> "Khung hình: Lấp đầy"
                                        AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> "Khung hình: Phóng to"
                                        else -> "Khung hình: Vừa khung"
                                    }
                                }
                            )
                        }
                    }
                }

                // Compact YouTube-style Floating Settings Popup (Subtitle Bg, Language, Color, Speed, Cinema)
                AnimatedVisibility(
                    visible = showSettingsMenu,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 20.dp, bottom = 74.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .width(230.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xEE141722))
                            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val subs = availableSubtitles
                        val langLabel = when {
                            !subtitlesEnabled || selectedSubIndex < 0 -> "Tắt"
                            selectedSubIndex in subs.indices -> subs[selectedSubIndex].name
                            else -> "Bật"
                        }
                        PlayerSettingRow(
                            label = "Ngôn ngữ phụ đề",
                            value = langLabel,
                            modifier = Modifier.focusRequester(firstSettingFocus),
                            onClick = {
                                if (subs.isNotEmpty()) {
                                    val nextIdx = if (!subtitlesEnabled) 0 else if (selectedSubIndex + 1 < subs.size) selectedSubIndex + 1 else -1
                                    selectedSubIndex = nextIdx
                                    subtitlesEnabled = nextIdx >= 0
                                } else {
                                    subtitlesEnabled = !subtitlesEnabled
                                }
                            }
                        )
                        PlayerSettingRow(
                            label = "Nền đen phụ đề",
                            value = if (showSubtitleBg) "Bật" else "Chỉ chữ",
                            onClick = { showSubtitleBg = !showSubtitleBg }
                        )
                        PlayerSettingRow(
                            label = "Màu phụ đề",
                            value = when (subtitleColorIndex) {
                                1 -> "Vàng"
                                2 -> "Xanh"
                                else -> "Trắng"
                            },
                            onClick = { subtitleColorIndex = (subtitleColorIndex + 1) % 3 }
                        )
                        PlayerSettingRow(
                            label = "Cỡ chữ phụ đề",
                            value = when (subtitleSizeIndex) {
                                0 -> "Nhỏ"
                                2 -> "Lớn"
                                3 -> "Rất lớn"
                                else -> "Vừa"
                            },
                            onClick = { subtitleSizeIndex = (subtitleSizeIndex + 1) % 4 }
                        )
                        PlayerSettingRow(
                            label = "Tốc độ phát",
                            value = "${playbackSpeed}x",
                            onClick = {
                                playbackSpeed = when (playbackSpeed) {
                                    0.75f -> 1.0f
                                    1.0f -> 1.25f
                                    1.25f -> 1.5f
                                    1.5f -> 2.0f
                                    else -> 0.75f
                                }
                                exoPlayer.setPlaybackSpeed(playbackSpeed)
                            }
                        )
                        PlayerSettingRow(
                            label = "Tự chuyển tập",
                            value = if (autoNextEnabled) "Bật" else "Tắt",
                            onClick = {
                                autoNextEnabled = !autoNextEnabled
                                localStore.setAutoNextEnabled(movie.slug, autoNextEnabled)
                            }
                        )
                        PlayerSettingRow(
                            label = "Chế độ Rạp phim",
                            value = if (cinemaMode) "Bật" else "Tắt",
                            onClick = {
                                cinemaMode = !cinemaMode
                                if (cinemaMode) {
                                    currentBrightness = 0.45f
                                    activity?.window?.let { win ->
                                        val lp = win.attributes
                                        lp.screenBrightness = currentBrightness
                                        win.attributes = lp
                                    }
                                    showSettingsMenu = false
                                    showControls = false
                                }
                            }
                        )
                    }
                }

                // Floating In-Player Episode Picker Panel
                AnimatedVisibility(
                    visible = showEpisodePicker && currentEpisodes.size > 1,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 20.dp, bottom = 74.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .width(270.dp)
                            .heightIn(max = 220.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xEE141722))
                            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(12.dp))
                            .padding(10.dp)
                    ) {
                        Text(
                            text = "Chọn tập (${currentEpisodes.size})",
                            color = AccentGold,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(4),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            itemsIndexed(currentEpisodes) { idx, ep ->
                                val isCurrent = idx == episodeIndex
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (isCurrent) AccentGold else SurfaceElevated)
                                        .clickable {
                                            showEpisodePicker = false
                                            showNextEpisodePrompt = false
                                            pendingSeekMs = 0L
                                            episodeIndex = idx
                                        }
                                        .padding(vertical = 7.dp)
                                ) {
                                    Text(
                                        text = ep.name,
                                        color = if (isCurrent) BgDark else Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = if (isCurrent) FontWeight.ExtraBold else FontWeight.Medium,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Next Episode Countdown / Suggestion Card (shown when episode finishes)
        val nextEp = currentEpisodes.getOrNull(episodeIndex + 1)
        AnimatedVisibility(
            visible = showNextEpisodePrompt && nextEp != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 24.dp, bottom = 28.dp)
        ) {
            if (nextEp != null) {
                Column(
                    modifier = Modifier
                        .width(240.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xEE141722))
                        .border(1.dp, AccentGold.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = if (autoNextEnabled) {
                            "Tự chuyển Tập ${nextEp.name} sau ${nextCountdownSec}s"
                        } else {
                            "Đề xuất: Tập ${nextEp.name}"
                        },
                        color = TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(AccentGold)
                                .clickable {
                                    showNextEpisodePrompt = false
                                    pendingSeekMs = 0L
                                    episodeIndex += 1
                                }
                                .padding(vertical = 8.dp)
                        ) {
                            Text("Xem ngay", color = BgDark, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(SurfaceElevated)
                                .clickable { showNextEpisodePrompt = false }
                                .padding(vertical = 8.dp)
                        ) {
                            Text(if (autoNextEnabled) "Hủy" else "Đóng", color = Color.White, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun YtIconButton(
    icon: ImageVector,
    contentDesc: String,
    active: Boolean = false,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(
                when {
                    focused -> AccentGold
                    active -> Color.White.copy(alpha = 0.18f)
                    else -> Color.Transparent
                }
            )
            .border(
                width = if (focused) 1.5.dp else 0.dp,
                color = if (focused) Color.White else Color.Transparent,
                shape = CircleShape
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDesc,
            tint = when {
                focused -> BgDark
                active -> AccentGold
                else -> Color.White
            },
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun PlayerSettingRow(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (focused) AccentGold.copy(alpha = 0.22f) else Color.Transparent)
            .border(
                width = if (focused) 1.5.dp else 0.dp,
                color = if (focused) AccentGold else Color.Transparent,
                shape = RoundedCornerShape(8.dp)
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 7.dp)
    ) {
        Text(text = label, color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        Text(text = value, color = AccentGold, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun CenterTransportButton(
    icon: ImageVector,
    size: androidx.compose.ui.unit.Dp,
    iconSize: androidx.compose.ui.unit.Dp,
    isPrimary: Boolean = false,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(
                when {
                    focused -> AccentGold
                    isPrimary -> AccentGold.copy(alpha = 0.92f)
                    else -> Color.Black.copy(alpha = 0.55f)
                }
            )
            .border(
                BorderStroke(
                    width = if (focused) 2.5.dp else 1.dp,
                    color = if (focused) Color.White else Color.White.copy(alpha = 0.25f)
                ),
                CircleShape
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (isPrimary || focused) BgDark else Color.White,
            modifier = Modifier.size(iconSize)
        )
    }
}

@Composable
private fun CompactPlayerPill(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(if (focused) AccentGold else SurfaceElevated.copy(alpha = 0.85f))
            .border(
                BorderStroke(if (focused) 2.dp else 1.dp, if (focused) Color.White else Color.White.copy(alpha = 0.16f)),
                RoundedCornerShape(18.dp)
            )
            .onFocusChanged { focused = it.isFocused }
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 7.dp)
    ) {
        Icon(icon, contentDescription = label, tint = if (focused) BgDark else Color.White, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            color = if (focused) BgDark else Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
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
