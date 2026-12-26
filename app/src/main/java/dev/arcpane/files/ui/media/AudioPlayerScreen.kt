package dev.arcpane.files.ui.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Forward10
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Replay10
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import dev.arcpane.files.data.ExternalOpenBridge
import dev.arcpane.files.media.AudioRepeatMode
import dev.arcpane.files.media.MediaPlaybackLogic
import dev.arcpane.files.ui.explorer.ExplorerLogic
import dev.arcpane.files.ui.i18n.LocalArcStrings
import dev.arcpane.files.ui.theme.ArcCyan
import dev.arcpane.files.ui.theme.ArcStorageGradientDark
import dev.arcpane.files.ui.theme.ArcTeal
import dev.arcpane.files.vfs.FileNode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.random.Random

private data class AudioTrackMeta(
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val artwork: Bitmap? = null,
    val mimeLabel: String? = null
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioPlayerScreen(
    playlist: List<FileNode>,
    initialIndex: Int,
    externalOpenBridge: ExternalOpenBridge,
    onOpenExternal: (FileNode) -> Unit,
    onClose: () -> Unit
) {
    val strings = LocalArcStrings.current
    val context = LocalContext.current
    val safeList = remember(playlist) { playlist.ifEmpty { emptyList() } }
    if (safeList.isEmpty()) {
        LaunchedEffect(Unit) { onClose() }
        return
    }

    var currentIndex by remember { mutableIntStateOf(initialIndex.coerceIn(0, safeList.lastIndex)) }
    val currentNode = safeList[currentIndex.coerceIn(0, safeList.lastIndex)]

    var isStaging by remember { mutableStateOf(true) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPositionMs by remember { mutableLongStateOf(0L) }

    var repeatMode by remember { mutableStateOf(AudioRepeatMode.LIST) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var showSpeedMenu by remember { mutableStateOf(false) }
    var showPlaylistSheet by remember { mutableStateOf(false) }
    var trackMeta by remember(currentNode.uri) { mutableStateOf(AudioTrackMeta()) }

    val exoPlayer = remember(context) {
        ExoPlayer.Builder(context)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .setUsage(C.USAGE_MEDIA)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .build()
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    durationMs = exoPlayer.duration.coerceAtLeast(0L)
                } else if (playbackState == Player.STATE_ENDED) {
                    if (repeatMode == AudioRepeatMode.REPEAT_ONE) {
                        exoPlayer.seekTo(0L)
                        exoPlayer.play()
                    } else if (safeList.size > 1) {
                        currentIndex = MediaPlaybackLogic.pickNextAudioIndex(
                            currentIndex = currentIndex,
                            size = safeList.size,
                            repeatMode = repeatMode,
                            randomSeed = Random.nextInt()
                        )
                    } else {
                        exoPlayer.seekTo(0L)
                        exoPlayer.pause()
                    }
                }
            }

            override fun onMediaMetadataChanged(mediaMetadata: MediaMetadata) {
                val artBytes = mediaMetadata.artworkData
                val artBitmap = if (trackMeta.artwork == null && artBytes != null && artBytes.isNotEmpty()) {
                    runCatching { BitmapFactory.decodeByteArray(artBytes, 0, artBytes.size) }.getOrNull()
                } else {
                    trackMeta.artwork
                }
                trackMeta = trackMeta.copy(
                    title = trackMeta.title ?: mediaMetadata.title?.toString()?.takeIf { it.isNotBlank() },
                    artist = trackMeta.artist ?: mediaMetadata.artist?.toString()?.takeIf { it.isNotBlank() },
                    album = trackMeta.album ?: mediaMetadata.albumTitle?.toString()?.takeIf { it.isNotBlank() },
                    artwork = artBitmap
                )
            }

            override fun onPlayerError(error: PlaybackException) {
                loadError = error.localizedMessage ?: error.errorCodeName
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(currentNode.uri) {
        isStaging = true
        loadError = null
        positionMs = 0L
        durationMs = 0L
        try {
            val file = externalOpenBridge.resolveLocalMediaFile(currentNode)
            trackMeta = extractAudioMetadata(file, currentNode.extension.uppercase())
            exoPlayer.setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
            exoPlayer.setPlaybackSpeed(playbackSpeed)
            exoPlayer.prepare()
            exoPlayer.playWhenReady = true
            isStaging = false
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            isStaging = false
            loadError = t.message ?: t.javaClass.simpleName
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

    BackHandler(onBack = onClose)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Color(0xFF0E1726), Color(0xFF0D1119), Color(0xFF090D14))
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onClose) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.back, tint = Color.White)
                }
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = strings.audioNowPlaying,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFFE2E8F0)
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
                IconButton(onClick = { showPlaylistSheet = true }) {
                    Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = strings.audioPlaylistTitle(safeList.size), tint = Color.White)
                }
                IconButton(onClick = { onOpenExternal(currentNode) }) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = strings.mediaOpenExternal, tint = Color.White)
                }
            }

            Spacer(modifier = Modifier.weight(0.6f))

            // Album Art Card with Midnight Steel border & soft glow
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color(0xFF151D2B),
                border = BorderStroke(1.dp, Color(0xFF253348)),
                shadowElevation = 18.dp,
                modifier = Modifier
                    .widthIn(max = 280.dp)
                    .fillMaxWidth(0.76f)
                    .aspectRatio(1f)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.radialGradient(
                                colors = listOf(ArcCyan.copy(alpha = 0.22f), ArcTeal.copy(alpha = 0.08f), Color(0xFF111824))
                            )
                        )
                ) {
                    val bmp = trackMeta.artwork
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = currentNode.name,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else if (isStaging) {
                        CircularProgressIndicator(color = ArcCyan)
                    } else {
                        Icon(
                            imageVector = if (isPlaying) Icons.Filled.GraphicEq else Icons.Filled.AudioFile,
                            contentDescription = null,
                            tint = ArcCyan,
                            modifier = Modifier.size(84.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(26.dp))

            // Title, Artist, Album & Format chip
            Text(
                text = trackMeta.title ?: currentNode.name,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = trackMeta.artist ?: strings.audioUnknownArtist,
                fontSize = 13.5.sp,
                color = ArcCyan,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = trackMeta.album ?: strings.audioUnknownAlbum,
                fontSize = 11.5.sp,
                color = Color(0xFF94A3B8),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(50),
                color = Color(0xFF151D2B),
                border = BorderStroke(0.8.dp, Color(0xFF253348))
            ) {
                val fmt = currentNode.extension.uppercase().ifBlank { "AUDIO" }
                Text(
                    text = "$fmt · ${ExplorerLogic.formatSize(currentNode.size)}",
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    color = Color(0xFF94A3B8),
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }

            if (loadError != null) {
                Spacer(modifier = Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF2A1418),
                    border = BorderStroke(0.8.dp, Color(0xFFEF4444).copy(alpha = 0.6f))
                ) {
                    Text(
                        text = strings.mediaLoadFailed(loadError.orEmpty()),
                        color = Color(0xFFFCA5A5),
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.weight(0.7f))

            // Seek Slider Card
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF151D2B),
                border = BorderStroke(0.9.dp, Color(0xFF253348)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val shownPos = if (isScrubbing) scrubPositionMs else positionMs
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
                            inactiveTrackColor = Color(0xFF253348)
                        )
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            MediaPlaybackLogic.formatDuration(shownPos),
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = Color(0xFFCBD5E1)
                        )
                        Text(
                            MediaPlaybackLogic.formatDuration(durationMs),
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            color = Color(0xFF94A3B8)
                        )
                    }

                    // Transport Controls
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                currentIndex = MediaPlaybackLogic.prevIndex(currentIndex, safeList.size)
                            },
                            enabled = safeList.size > 1
                        ) {
                            Icon(
                                Icons.Filled.SkipPrevious,
                                contentDescription = strings.videoPrev,
                                tint = if (safeList.size > 1) Color.White else Color.White.copy(alpha = 0.35f),
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                val target = (exoPlayer.currentPosition - MediaPlaybackLogic.SEEK_STEP_MS).coerceAtLeast(0L)
                                exoPlayer.seekTo(target)
                                positionMs = target
                            }
                        ) {
                            Icon(Icons.Filled.Replay10, contentDescription = strings.videoSeekBack, tint = Color(0xFFCBD5E1), modifier = Modifier.size(26.dp))
                        }
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(62.dp)
                                .clip(CircleShape)
                                .background(Brush.linearGradient(ArcStorageGradientDark))
                                .clickable {
                                    if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                                }
                        ) {
                            Icon(
                                if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                                contentDescription = if (isPlaying) strings.videoPause else strings.videoPlay,
                                tint = Color(0xFF082F49),
                                modifier = Modifier.size(34.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                val maxDur = durationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
                                val target = (exoPlayer.currentPosition + MediaPlaybackLogic.SEEK_STEP_MS).coerceAtMost(maxDur)
                                exoPlayer.seekTo(target)
                                positionMs = target
                            }
                        ) {
                            Icon(Icons.Filled.Forward10, contentDescription = strings.videoSeekForward, tint = Color(0xFFCBD5E1), modifier = Modifier.size(26.dp))
                        }
                        IconButton(
                            onClick = {
                                currentIndex = if (repeatMode == AudioRepeatMode.SHUFFLE && safeList.size > 1) {
                                    MediaPlaybackLogic.pickNextAudioIndex(currentIndex, safeList.size, AudioRepeatMode.SHUFFLE, Random.nextInt())
                                } else {
                                    MediaPlaybackLogic.nextIndex(currentIndex, safeList.size)
                                }
                            },
                            enabled = safeList.size > 1
                        ) {
                            Icon(
                                Icons.Filled.SkipNext,
                                contentDescription = strings.videoNext,
                                tint = if (safeList.size > 1) Color.White else Color.White.copy(alpha = 0.35f),
                                modifier = Modifier.size(28.dp)
                            )
                        }
                    }

                    // Bottom secondary row: Repeat mode + Speed + Playlist chip
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val (modeIcon, modeLabel) = when (repeatMode) {
                            AudioRepeatMode.LIST -> Icons.Filled.Repeat to strings.audioRepeatList
                            AudioRepeatMode.REPEAT_ONE -> Icons.Filled.RepeatOne to strings.audioRepeatOne
                            AudioRepeatMode.SHUFFLE -> Icons.Filled.Shuffle to strings.audioShuffle
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color(0xFF1B2434),
                            border = BorderStroke(0.8.dp, if (repeatMode != AudioRepeatMode.LIST) ArcCyan.copy(alpha = 0.6f) else Color(0xFF253348)),
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .clickable {
                                    repeatMode = when (repeatMode) {
                                        AudioRepeatMode.LIST -> AudioRepeatMode.REPEAT_ONE
                                        AudioRepeatMode.REPEAT_ONE -> AudioRepeatMode.SHUFFLE
                                        AudioRepeatMode.SHUFFLE -> AudioRepeatMode.LIST
                                    }
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(modeIcon, contentDescription = null, tint = ArcCyan, modifier = Modifier.size(15.dp))
                                Text(modeLabel, fontSize = 11.sp, color = Color(0xFFE2E8F0))
                            }
                        }

                        Box {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color(0xFF1B2434),
                                border = BorderStroke(0.8.dp, if (playbackSpeed != 1f) ArcCyan.copy(alpha = 0.6f) else Color(0xFF253348)),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable { showSpeedMenu = true }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(Icons.Filled.Speed, contentDescription = null, tint = ArcCyan, modifier = Modifier.size(15.dp))
                                    Text(
                                        MediaPlaybackLogic.formatSpeed(playbackSpeed),
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = Color(0xFFE2E8F0)
                                    )
                                }
                            }
                            DropdownMenu(
                                expanded = showSpeedMenu,
                                onDismissRequest = { showSpeedMenu = false }
                            ) {
                                MediaPlaybackLogic.AUDIO_SPEED_PRESETS.forEach { sp ->
                                    DropdownMenuItem(
                                        text = {
                                            val mark = if (abs(playbackSpeed - sp) < 0.01f) "● " else ""
                                            Text("$mark${MediaPlaybackLogic.formatSpeed(sp)}")
                                        },
                                        onClick = {
                                            playbackSpeed = sp
                                            exoPlayer.setPlaybackSpeed(sp)
                                            showSpeedMenu = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
    }

    if (showPlaylistSheet) {
        ModalBottomSheet(
            onDismissRequest = { showPlaylistSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = strings.audioPlaylistTitle(safeList.size),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(320.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(safeList, key = { _, item -> item.uri }) { idx, item ->
                        val active = idx == currentIndex
                        Surface(
                            shape = RoundedCornerShape(11.dp),
                            color = if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.5f),
                            border = BorderStroke(
                                0.9.dp,
                                if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f) else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(11.dp))
                                .clickable {
                                    currentIndex = idx
                                    showPlaylistSheet = false
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = if (active) Icons.Filled.GraphicEq else Icons.Filled.MusicNote,
                                    contentDescription = null,
                                    tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.name,
                                        fontSize = 12.5.sp,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${item.extension.uppercase()} · ${ExplorerLogic.formatSize(item.size)}",
                                        fontSize = 10.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

private suspend fun extractAudioMetadata(file: File, extFallback: String): AudioTrackMeta = withContext(Dispatchers.IO) {
    val retriever = MediaMetadataRetriever()
    try {
        retriever.setDataSource(file.absolutePath)
        val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() }
        val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.takeIf { it.isNotBlank() }
        val album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.takeIf { it.isNotBlank() }
        val picture = retriever.embeddedPicture
        val bitmap = picture?.let { bytes ->
            runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
        }
        AudioTrackMeta(
            title = title,
            artist = artist,
            album = album,
            artwork = bitmap,
            mimeLabel = extFallback
        )
    } catch (_: Throwable) {
        AudioTrackMeta(mimeLabel = extFallback)
    } finally {
        runCatching { retriever.release() }
    }
}
