package dev.arcpane.files.ui.media

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.net.Uri
import android.view.TextureView
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import dev.arcpane.files.data.ExternalOpenBridge
import dev.arcpane.files.media.MediaPlaybackLogic
import dev.arcpane.files.media.VideoAspectMode
import dev.arcpane.files.ui.i18n.LocalArcStrings
import dev.arcpane.files.ui.theme.ArcCyan
import dev.arcpane.files.vfs.FileNode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class DragMode {
    NONE,
    SEEK,
    BRIGHTNESS,
    VOLUME
}

@Composable
fun VideoPlayerScreen(
    playlist: List<FileNode>,
    initialIndex: Int,
    externalOpenBridge: ExternalOpenBridge,
    onOpenExternal: (FileNode) -> Unit,
    onClose: () -> Unit
) {
    val strings = LocalArcStrings.current
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    }

    val safeList = remember(playlist) { playlist.ifEmpty { emptyList() } }
    if (safeList.isEmpty()) {
        LaunchedEffect(Unit) { onClose() }
        return
    }

    var currentIndex by remember { mutableIntStateOf(initialIndex.coerceIn(0, safeList.lastIndex)) }
    val currentNode = safeList[currentIndex.coerceIn(0, safeList.lastIndex)]

    var showHud by remember { mutableStateOf(true) }
    var isLocked by remember { mutableStateOf(false) }
    var isStaging by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }

    var isPlaying by remember { mutableStateOf(false) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPositionMs by remember { mutableLongStateOf(0L) }

    var videoWidth by remember { mutableIntStateOf(0) }
    var videoHeight by remember { mutableIntStateOf(0) }
    var pixelRatio by remember { mutableFloatStateOf(1f) }
    var aspectMode by remember { mutableStateOf(VideoAspectMode.FIT) }

    var baseSpeed by remember { mutableFloatStateOf(1.0f) }
    var boostSpeed by remember { mutableFloatStateOf(MediaPlaybackLogic.DEFAULT_LONG_PRESS_BOOST_SPEED) }
    var isBoosting by remember { mutableStateOf(false) }
    var loopEnabled by remember { mutableStateOf(false) }
    var showSpeedMenu by remember { mutableStateOf(false) }
    var isLandscape by remember { mutableStateOf(false) }

    var gestureOverlayText by remember { mutableStateOf<String?>(null) }
    var gestureOverlayIsBrightness by remember { mutableStateOf(false) }
    var doubleTapFlashText by remember { mutableStateOf<String?>(null) }
    var lastTapTimeMs by remember { mutableLongStateOf(0L) }
    var pendingSingleTapJob by remember { mutableStateOf<Job?>(null) }

    val exoPlayer = remember(context) {
        ExoPlayer.Builder(context)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .build()
    }

    val textureView = remember(context) { TextureView(context) }

    DisposableEffect(exoPlayer, textureView) {
        exoPlayer.setVideoTextureView(textureView)
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                isBuffering = playbackState == Player.STATE_BUFFERING
                if (playbackState == Player.STATE_READY) {
                    durationMs = exoPlayer.duration.coerceAtLeast(0L)
                } else if (playbackState == Player.STATE_ENDED && !loopEnabled) {
                    if (currentIndex < safeList.lastIndex) {
                        currentIndex += 1
                    }
                }
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                videoWidth = videoSize.width
                videoHeight = videoSize.height
                pixelRatio = videoSize.pixelWidthHeightRatio
            }

            override fun onPlayerError(error: PlaybackException) {
                loadError = error.localizedMessage ?: error.errorCodeName
            }
        }
        exoPlayer.addListener(listener)

        val originalOrientation = activity?.requestedOrientation ?: ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        val originalBrightness = activity?.window?.attributes?.screenBrightness ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                exoPlayer.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            exoPlayer.removeListener(listener)
            exoPlayer.clearVideoTextureView(textureView)
            exoPlayer.release()
            activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            activity?.requestedOrientation = originalOrientation
            activity?.window?.let { win ->
                val attrs = win.attributes
                attrs.screenBrightness = originalBrightness
                win.attributes = attrs
            }
        }
    }

    LaunchedEffect(loopEnabled) {
        exoPlayer.repeatMode = if (loopEnabled) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
    }

    LaunchedEffect(currentNode.uri) {
        isStaging = true
        loadError = null
        positionMs = 0L
        durationMs = 0L
        videoWidth = 0
        videoHeight = 0
        isBoosting = false
        try {
            val file = externalOpenBridge.resolveLocalMediaFile(currentNode)
            exoPlayer.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
            exoPlayer.setPlaybackSpeed(baseSpeed)
            exoPlayer.prepare()
            exoPlayer.playWhenReady = true
            isStaging = false
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            isStaging = false
            loadError = t.message ?: strings.videoEmptySource
        }
    }

    LaunchedEffect(isPlaying, isScrubbing) {
        while (true) {
            if (!isScrubbing) {
                positionMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                val dur = exoPlayer.duration
                if (dur > 0L) durationMs = dur
            }
            delay(if (isPlaying) 250L else 600L)
        }
    }

    LaunchedEffect(showHud, isPlaying, showSpeedMenu, isLocked, isBoosting) {
        if (showHud && isPlaying && !showSpeedMenu && !isLocked && !isBoosting) {
            delay(3500L)
            showHud = false
        }
    }

    LaunchedEffect(doubleTapFlashText) {
        if (doubleTapFlashText != null) {
            delay(700L)
            doubleTapFlashText = null
        }
    }

    val currentBaseSpeed by rememberUpdatedState(baseSpeed)
    val currentBoostSpeed by rememberUpdatedState(boostSpeed)
    val currentDurationMs by rememberUpdatedState(durationMs)
    val currentIsLocked by rememberUpdatedState(isLocked)
    val currentShowHud by rememberUpdatedState(showHud)

    BackHandler(onBack = onClose)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        // Video Surface sized accurately for Fit / Fill / Stretch
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            val density = LocalDensity.current
            val cwPx = with(density) { maxWidth.roundToPx() }
            val chPx = with(density) { maxHeight.roundToPx() }
            val renderSize = MediaPlaybackLogic.computeVideoRenderSize(
                containerWidth = cwPx,
                containerHeight = chPx,
                videoWidth = videoWidth,
                videoHeight = videoHeight,
                pixelWidthHeightRatio = pixelRatio,
                mode = aspectMode
            )
            val widthDp = with(density) { renderSize.widthPx.toDp() }
            val heightDp = with(density) { renderSize.heightPx.toDp() }

            AndroidView(
                factory = { textureView },
                modifier = Modifier.size(widthDp, heightDp)
            )
        }

        // Gesture layer: Long-press speed boost (2.0x default), double-tap seek/play, horizontal scrub, brightness/volume drags
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    val slop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val width = size.width.toFloat().coerceAtLeast(1f)
                        val height = size.height.toFloat().coerceAtLeast(1f)
                        val startX = down.position.x
                        val startY = down.position.y
                        var dragMode = DragMode.NONE
                        var totalDx = 0f
                        var totalDy = 0f
                        var startPosMs = 0L
                        var startBrightness = 0.5f
                        var startVolume = 0
                        val maxVolume = audioManager?.getStreamMaxVolume(AudioManager.STREAM_MUSIC)?.coerceAtLeast(1) ?: 15
                        var boostActivated = false

                        val boostJob: Job? = if (!currentIsLocked) {
                            scope.launch {
                                delay(250L)
                                if (dragMode == DragMode.NONE) {
                                    boostActivated = true
                                    isBoosting = true
                                    exoPlayer.setPlaybackSpeed(currentBoostSpeed)
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                            }
                        } else {
                            null
                        }

                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                                if (change == null || !change.pressed) break
                                if (currentIsLocked || boostActivated) continue

                                val delta = change.positionChange()
                                totalDx += delta.x
                                totalDy += delta.y

                                if (dragMode == DragMode.NONE && (abs(totalDx) > slop || abs(totalDy) > slop)) {
                                    boostJob?.cancel()
                                    if (abs(totalDx) > abs(totalDy) && currentDurationMs > 0L) {
                                        dragMode = DragMode.SEEK
                                        isScrubbing = true
                                        startPosMs = exoPlayer.currentPosition.coerceAtLeast(0L)
                                        scrubPositionMs = startPosMs
                                    } else if (startX < width * 0.5f) {
                                        dragMode = DragMode.BRIGHTNESS
                                        val cur = activity?.window?.attributes?.screenBrightness ?: -1f
                                        startBrightness = if (cur in 0f..1f) cur else 0.5f
                                    } else {
                                        dragMode = DragMode.VOLUME
                                        startVolume = audioManager?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0
                                    }
                                }

                                when (dragMode) {
                                    DragMode.SEEK -> {
                                        change.consume()
                                        val deltaMs = ((totalDx / width) * 90_000f).toLong()
                                        scrubPositionMs = (startPosMs + deltaMs).coerceIn(0L, currentDurationMs)
                                        gestureOverlayText = "${MediaPlaybackLogic.formatDuration(scrubPositionMs)} / ${MediaPlaybackLogic.formatDuration(currentDurationMs)}"
                                        gestureOverlayIsBrightness = false
                                    }
                                    DragMode.BRIGHTNESS -> {
                                        change.consume()
                                        val nextB = (startBrightness - (totalDy / height) * 1.4f).coerceIn(0.02f, 1f)
                                        activity?.window?.let { win ->
                                            val attrs = win.attributes
                                            attrs.screenBrightness = nextB
                                            win.attributes = attrs
                                        }
                                        gestureOverlayText = strings.videoBrightness((nextB * 100f).roundToInt())
                                        gestureOverlayIsBrightness = true
                                    }
                                    DragMode.VOLUME -> {
                                        change.consume()
                                        val nextVol = (startVolume - (totalDy / height) * maxVolume * 1.4f)
                                            .roundToInt()
                                            .coerceIn(0, maxVolume)
                                        audioManager?.setStreamVolume(AudioManager.STREAM_MUSIC, nextVol, 0)
                                        gestureOverlayText = strings.videoVolume(((nextVol.toFloat() / maxVolume) * 100f).roundToInt())
                                        gestureOverlayIsBrightness = false
                                    }
                                    DragMode.NONE -> Unit
                                }
                            }
                        } finally {
                            boostJob?.cancel()
                            if (boostActivated) {
                                isBoosting = false
                                exoPlayer.setPlaybackSpeed(currentBaseSpeed)
                            } else if (dragMode == DragMode.SEEK) {
                                exoPlayer.seekTo(scrubPositionMs)
                                positionMs = scrubPositionMs
                                isScrubbing = false
                                gestureOverlayText = null
                            } else if (dragMode != DragMode.NONE) {
                                gestureOverlayText = null
                            } else {
                                // Pure tap
                                if (currentIsLocked) {
                                    showHud = !currentShowHud
                                } else {
                                    val now = System.currentTimeMillis()
                                    if (now - lastTapTimeMs < 280L) {
                                        pendingSingleTapJob?.cancel()
                                        lastTapTimeMs = 0L
                                        when {
                                            startX < width * 0.33f -> {
                                                val target = (exoPlayer.currentPosition - MediaPlaybackLogic.SEEK_STEP_MS).coerceAtLeast(0L)
                                                exoPlayer.seekTo(target)
                                                positionMs = target
                                                doubleTapFlashText = strings.videoSeekBack
                                            }
                                            startX > width * 0.67f -> {
                                                val maxDur = currentDurationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
                                                val target = (exoPlayer.currentPosition + MediaPlaybackLogic.SEEK_STEP_MS).coerceAtMost(maxDur)
                                                exoPlayer.seekTo(target)
                                                positionMs = target
                                                doubleTapFlashText = strings.videoSeekForward
                                            }
                                            else -> {
                                                val wasPlaying = exoPlayer.isPlaying
                                                if (wasPlaying) exoPlayer.pause() else exoPlayer.play()
                                                doubleTapFlashText = if (wasPlaying) strings.videoPause else strings.videoPlay
                                            }
                                        }
                                    } else {
                                        lastTapTimeMs = now
                                        pendingSingleTapJob?.cancel()
                                        pendingSingleTapJob = scope.launch {
                                            delay(280L)
                                            showHud = !currentShowHud
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
        )

        // Active Long-Press Speed Boost Glowing Pill (top center)
        AnimatedVisibility(
            visible = isBoosting,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 18.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = Color(0xCC0D1829),
                border = BorderStroke(1.2.dp, ArcCyan.copy(alpha = 0.85f)),
                shadowElevation = 8.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        Icons.Filled.FastForward,
                        contentDescription = null,
                        tint = ArcCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = strings.videoSpeedBoostActive(MediaPlaybackLogic.formatSpeed(boostSpeed)),
                        color = ArcCyan,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Loading / Buffering / Error indicator
        if (loadError != null) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xDD111824),
                border = BorderStroke(0.9.dp, Color(0xFFEF4444).copy(alpha = 0.55f)),
                modifier = Modifier.align(Alignment.Center).padding(24.dp)
            ) {
                Text(
                    text = strings.mediaLoadFailed(loadError.orEmpty()),
                    color = Color(0xFFFCA5A5),
                    fontSize = 13.sp,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                )
            }
        } else if (isStaging || isBuffering) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.align(Alignment.Center)
            ) {
                CircularProgressIndicator(color = ArcCyan)
                if (isStaging) {
                    Text(strings.mediaLoading, color = Color.White, fontSize = 12.sp)
                }
            }
        }

        // Center gesture HUD (Seek / Brightness / Volume / Double-tap flash)
        val overlayMsg = gestureOverlayText ?: doubleTapFlashText
        if (overlayMsg != null && !isBoosting) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xCC0D1119),
                border = BorderStroke(0.9.dp, Color(0xFF253348)),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (gestureOverlayText != null) {
                        val icon = when {
                            gestureOverlayIsBrightness -> Icons.Filled.Brightness6
                            overlayMsg.contains("/") -> Icons.Filled.FastForward
                            else -> Icons.AutoMirrored.Filled.VolumeUp
                        }
                        Icon(icon, contentDescription = null, tint = ArcCyan, modifier = Modifier.size(18.dp))
                    }
                    Text(
                        text = overlayMsg,
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }

        // Locked floating pill
        AnimatedVisibility(
            visible = isLocked && showHud,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 18.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = Color(0xCC111824),
                border = BorderStroke(1.dp, ArcCyan.copy(alpha = 0.65f)),
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable { isLocked = false }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Filled.Lock, contentDescription = null, tint = ArcCyan, modifier = Modifier.size(18.dp))
                    Text(strings.videoUnlockControls, color = Color.White, fontSize = 12.sp)
                }
            }
        }

        // Top Control Bar
        AnimatedVisibility(
            visible = showHud && !isLocked && !isBoosting,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color(0xDD080B10), Color.Transparent)))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 6.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.back, tint = Color.White)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = currentNode.name,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (safeList.size > 1) {
                            Text(
                                text = strings.mediaImageCounter(currentIndex + 1, safeList.size),
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                color = ArcCyan
                            )
                        }
                    }
                    IconButton(onClick = { onOpenExternal(currentNode) }) {
                        Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = strings.mediaOpenExternal, tint = Color.White)
                    }
                    IconButton(
                        onClick = {
                            isLandscape = !isLandscape
                            activity?.requestedOrientation = if (isLandscape) {
                                ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                            } else {
                                ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                            }
                        }
                    ) {
                        Icon(Icons.Filled.ScreenRotation, contentDescription = strings.videoRotateScreen, tint = Color.White)
                    }
                    IconButton(onClick = { isLocked = true; showHud = true }) {
                        Icon(Icons.Filled.LockOpen, contentDescription = strings.videoLockControls, tint = Color.White)
                    }
                }
            }
        }

        // Bottom Control Dock
        AnimatedVisibility(
            visible = showHud && !isLocked && !isBoosting,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xEE080B10))))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // Seek bar + times
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val shownPos = if (isScrubbing) scrubPositionMs else positionMs
                        Text(
                            text = MediaPlaybackLogic.formatDuration(shownPos),
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = Color(0xFFE2E8F0)
                        )
                        Slider(
                            value = if (durationMs > 0L) (shownPos.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f,
                            onValueChange = { frac ->
                                isScrubbing = true
                                scrubPositionMs = (frac * durationMs).toLong()
                            },
                            onValueChangeFinished = {
                                exoPlayer.seekTo(scrubPositionMs)
                                positionMs = scrubPositionMs
                                isScrubbing = false
                            },
                            colors = SliderDefaults.colors(
                                thumbColor = ArcCyan,
                                activeTrackColor = ArcCyan,
                                inactiveTrackColor = Color(0xFF334155)
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = MediaPlaybackLogic.formatDuration(durationMs),
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = Color(0xFF94A3B8)
                        )
                    }

                    // Primary transport buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Left tools: Speed & Long-press boost config
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = Color(0xAA151D2B),
                                    border = BorderStroke(0.8.dp, if (baseSpeed != 1f) ArcCyan else Color(0xFF253348)),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(50))
                                        .clickable { showSpeedMenu = true }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(Icons.Filled.Speed, contentDescription = strings.videoPlaybackSpeed, tint = ArcCyan, modifier = Modifier.size(14.dp))
                                        Text(
                                            text = MediaPlaybackLogic.formatSpeed(baseSpeed),
                                            color = Color.White,
                                            fontSize = 11.sp,
                                            fontFamily = FontFamily.Monospace
                                        )
                                    }
                                }
                                DropdownMenu(
                                    expanded = showSpeedMenu,
                                    onDismissRequest = { showSpeedMenu = false }
                                ) {
                                    Text(
                                        text = strings.videoPlaybackSpeed,
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                    )
                                    MediaPlaybackLogic.SPEED_PRESETS.forEach { sp ->
                                        DropdownMenuItem(
                                            text = {
                                                val mark = if (abs(baseSpeed - sp) < 0.01f) "● " else ""
                                                Text("$mark${MediaPlaybackLogic.formatSpeed(sp)}")
                                            },
                                            onClick = {
                                                baseSpeed = sp
                                                exoPlayer.setPlaybackSpeed(sp)
                                                showSpeedMenu = false
                                            }
                                        )
                                    }
                                    HorizontalDivider()
                                    Text(
                                        text = strings.videoLongPressBoostSpeed,
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                    )
                                    MediaPlaybackLogic.LONG_PRESS_BOOST_PRESETS.forEach { bsp ->
                                        DropdownMenuItem(
                                            text = {
                                                val mark = if (abs(boostSpeed - bsp) < 0.01f) "● " else ""
                                                Text("$mark${MediaPlaybackLogic.formatSpeed(bsp)}")
                                            },
                                            onClick = {
                                                boostSpeed = bsp
                                                showSpeedMenu = false
                                            }
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            IconButton(
                                onClick = { loopEnabled = !loopEnabled },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    if (loopEnabled) Icons.Filled.RepeatOne else Icons.Filled.Repeat,
                                    contentDescription = if (loopEnabled) strings.videoLoopOn else strings.videoLoopOff,
                                    tint = if (loopEnabled) ArcCyan else Color(0xFF94A3B8),
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }

                        // Center playback transport
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            IconButton(
                                onClick = { currentIndex = MediaPlaybackLogic.prevIndex(currentIndex, safeList.size) },
                                enabled = safeList.size > 1,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    Icons.Filled.SkipPrevious,
                                    contentDescription = strings.videoPrev,
                                    tint = if (safeList.size > 1) Color.White else Color.White.copy(alpha = 0.35f),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    val target = (exoPlayer.currentPosition - MediaPlaybackLogic.SEEK_STEP_MS).coerceAtLeast(0L)
                                    exoPlayer.seekTo(target)
                                    positionMs = target
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.Filled.Replay10, contentDescription = strings.videoSeekBack, tint = Color.White, modifier = Modifier.size(22.dp))
                            }
                            Surface(
                                shape = CircleShape,
                                color = ArcCyan,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                        contentDescription = if (isPlaying) strings.videoPause else strings.videoPlay,
                                        tint = Color(0xFF082F49),
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    val maxDur = durationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
                                    val target = (exoPlayer.currentPosition + MediaPlaybackLogic.SEEK_STEP_MS).coerceAtMost(maxDur)
                                    exoPlayer.seekTo(target)
                                    positionMs = target
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.Filled.Forward10, contentDescription = strings.videoSeekForward, tint = Color.White, modifier = Modifier.size(22.dp))
                            }
                            IconButton(
                                onClick = { currentIndex = MediaPlaybackLogic.nextIndex(currentIndex, safeList.size) },
                                enabled = safeList.size > 1,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    Icons.Filled.SkipNext,
                                    contentDescription = strings.videoNext,
                                    tint = if (safeList.size > 1) Color.White else Color.White.copy(alpha = 0.35f),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        // Right tool: Aspect Ratio toggle
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color(0xAA151D2B),
                            border = BorderStroke(0.8.dp, Color(0xFF253348)),
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable {
                                    aspectMode = when (aspectMode) {
                                        VideoAspectMode.FIT -> VideoAspectMode.FILL
                                        VideoAspectMode.FILL -> VideoAspectMode.STRETCH
                                        VideoAspectMode.STRETCH -> VideoAspectMode.FIT
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(Icons.Filled.AspectRatio, contentDescription = null, tint = ArcCyan, modifier = Modifier.size(14.dp))
                                val modeLabel = when (aspectMode) {
                                    VideoAspectMode.FIT -> strings.videoAspectFit
                                    VideoAspectMode.FILL -> strings.videoAspectFill
                                    VideoAspectMode.STRETCH -> strings.videoAspectStretch
                                }
                                Text(modeLabel, color = Color.White, fontSize = 11.sp)
                            }
                        }
                    }

                    Text(
                        text = strings.videoLongPressHint(MediaPlaybackLogic.formatSpeed(boostSpeed)),
                        fontSize = 10.sp,
                        color = Color(0xFF94A3B8),
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                }
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
