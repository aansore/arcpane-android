package dev.arcpane.files.ui.media

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.ImageLoader
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import coil.decode.GifDecoder
import coil.decode.ImageDecoderDecoder
import coil.decode.SvgDecoder
import coil.request.ImageRequest
import coil.size.Size
import dev.arcpane.files.data.ExternalOpenBridge
import dev.arcpane.files.ui.explorer.ExplorerLogic
import dev.arcpane.files.ui.i18n.LocalArcStrings
import dev.arcpane.files.vfs.FileNode
import kotlinx.coroutines.CancellationException
import java.io.File

@Composable
fun ImageViewerScreen(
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
    val clampedInitial = initialIndex.coerceIn(0, safeList.lastIndex)
    val pagerState = rememberPagerState(initialPage = clampedInitial) { safeList.size }

    var showHud by remember { mutableStateOf(true) }
    var showInfo by remember { mutableStateOf(false) }
    var isCurrentZoomed by remember { mutableStateOf(false) }
    var rotationDegrees by remember { mutableFloatStateOf(0f) }
    var activeDimensions by remember { mutableStateOf<String?>(null) }

    val currentNode = safeList[pagerState.currentPage.coerceIn(0, safeList.lastIndex)]

    LaunchedEffect(pagerState.currentPage) {
        rotationDegrees = 0f
        isCurrentZoomed = false
        activeDimensions = null
    }

    val imageLoader = remember(context) {
        ImageLoader.Builder(context)
            .components {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    add(ImageDecoderDecoder.Factory())
                } else {
                    add(GifDecoder.Factory())
                }
                add(SvgDecoder.Factory())
            }
            .crossfade(true)
            .build()
    }

    DisposableEffect(imageLoader) {
        onDispose { imageLoader.shutdown() }
    }

    BackHandler(onBack = onClose)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF070A10))
    ) {
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = !isCurrentZoomed,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val node = safeList[page]
            val isActivePage = pagerState.currentPage == page
            ZoomableImagePage(
                node = node,
                imageLoader = imageLoader,
                externalOpenBridge = externalOpenBridge,
                rotationDegrees = if (isActivePage) rotationDegrees else 0f,
                isActivePage = isActivePage,
                onZoomChanged = { zoomed ->
                    if (isActivePage) isCurrentZoomed = zoomed
                },
                onDimensionsResolved = { dims ->
                    if (isActivePage) activeDimensions = dims
                },
                onToggleHud = { showHud = !showHud }
            )
        }

        // Top HUD bar
        AnimatedVisibility(
            visible = showHud,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Surface(
                color = Color(0xCC0D1119),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onClose) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = strings.back,
                            tint = Color.White
                        )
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
                                text = strings.mediaImageCounter(pagerState.currentPage + 1, safeList.size),
                                fontSize = 10.5.sp,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    IconButton(onClick = { rotationDegrees = (rotationDegrees + 90f) % 360f }) {
                        Icon(
                            Icons.Filled.RotateRight,
                            contentDescription = strings.mediaRotate,
                            tint = Color.White
                        )
                    }
                    IconButton(onClick = { showInfo = !showInfo }) {
                        Icon(
                            Icons.Filled.Info,
                            contentDescription = strings.mediaInfo,
                            tint = if (showInfo) MaterialTheme.colorScheme.primary else Color.White
                        )
                    }
                    IconButton(onClick = { onOpenExternal(currentNode) }) {
                        Icon(
                            Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = strings.mediaOpenExternal,
                            tint = Color.White
                        )
                    }
                }
            }
        }

        // Bottom Info / Hint overlay
        AnimatedVisibility(
            visible = showHud,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(14.dp)
        ) {
            if (showInfo) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xDD111824),
                    border = BorderStroke(0.9.dp, Color(0xFF253348)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        activeDimensions?.let { dims ->
                            InfoLine(strings.mediaDimensions, dims)
                        }
                        InfoLine(strings.mediaFileSize, ExplorerLogic.formatSize(currentNode.size))
                        InfoLine(strings.mediaMimeType, currentNode.mimeType)
                        InfoLine(strings.mediaPath, currentNode.path)
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color(0xAA111824),
                    border = BorderStroke(0.8.dp, Color(0xFF253348))
                ) {
                    Text(
                        text = strings.mediaZoomHint,
                        fontSize = 11.sp,
                        color = Color(0xFFD1D5DB),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.width(84.dp)
        )
        Text(
            text = value,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            color = Color(0xFFE5E7EB),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun ZoomableImagePage(
    node: FileNode,
    imageLoader: ImageLoader,
    externalOpenBridge: ExternalOpenBridge,
    rotationDegrees: Float,
    isActivePage: Boolean,
    onZoomChanged: (Boolean) -> Unit,
    onDimensionsResolved: (String) -> Unit,
    onToggleHud: () -> Unit
) {
    val strings = LocalArcStrings.current
    val context = LocalContext.current

    var localFile by remember(node.uri) { mutableStateOf<File?>(null) }
    var stageError by remember(node.uri) { mutableStateOf<String?>(null) }
    var scale by remember(node.uri) { mutableFloatStateOf(1f) }
    var offset by remember(node.uri) { mutableStateOf(Offset.Zero) }

    val currentScale by rememberUpdatedState(scale)
    val currentOffset by rememberUpdatedState(offset)
    val currentOnZoomChanged by rememberUpdatedState(onZoomChanged)
    val currentOnToggleHud by rememberUpdatedState(onToggleHud)

    LaunchedEffect(isActivePage) {
        if (!isActivePage) {
            scale = 1f
            offset = Offset.Zero
        }
    }

    LaunchedEffect(node.uri) {
        stageError = null
        try {
            localFile = externalOpenBridge.resolveLocalMediaFile(node)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            stageError = t.message ?: t.javaClass.simpleName
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(node.uri) {
                detectTapGestures(
                    onTap = { currentOnToggleHud() },
                    onDoubleTap = {
                        if (currentScale > 1.05f) {
                            scale = 1f
                            offset = Offset.Zero
                            currentOnZoomChanged(false)
                        } else {
                            scale = 2.5f
                            offset = Offset.Zero
                            currentOnZoomChanged(true)
                        }
                    }
                )
            }
            .pointerInput(node.uri) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val pointerCount = event.changes.size
                        if (pointerCount >= 2 || currentScale > 1.02f) {
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            val nextScale = (currentScale * zoomChange).coerceIn(1f, 5f)
                            val nextOffset = if (nextScale <= 1.02f) {
                                Offset.Zero
                            } else {
                                val maxPanX = (size.width * (nextScale - 1f)) / 2f
                                val maxPanY = (size.height * (nextScale - 1f)) / 2f
                                Offset(
                                    x = (currentOffset.x + panChange.x).coerceIn(-maxPanX, maxPanX),
                                    y = (currentOffset.y + panChange.y).coerceIn(-maxPanY, maxPanY)
                                )
                            }
                            if (pointerCount >= 2 || zoomChange != 1f || panChange != Offset.Zero) {
                                scale = nextScale
                                offset = nextOffset
                                currentOnZoomChanged(nextScale > 1.02f)
                                event.changes.forEach { change ->
                                    if (change.positionChanged()) change.consume()
                                }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
        contentAlignment = Alignment.Center
    ) {
        val file = localFile
        when {
            stageError != null -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(24.dp)
                ) {
                    Icon(
                        Icons.Filled.BrokenImage,
                        contentDescription = null,
                        tint = Color(0xFF94A3B8),
                        modifier = Modifier.size(44.dp)
                    )
                    Text(
                        text = strings.mediaLoadFailed(stageError.orEmpty()),
                        color = Color(0xFFFCA5A5),
                        fontSize = 13.sp
                    )
                }
            }
            file == null -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                    Text(strings.mediaLoading, color = Color(0xFF94A3B8), fontSize = 12.sp)
                }
            }
            else -> {
                val request = remember(file.absolutePath, file.length(), file.lastModified()) {
                    ImageRequest.Builder(context)
                        .data(file)
                        .size(Size.ORIGINAL)
                        .build()
                }
                val painter = rememberAsyncImagePainter(
                    model = request,
                    imageLoader = imageLoader
                )
                val painterState = painter.state
                LaunchedEffect(painterState) {
                    if (painterState is AsyncImagePainter.State.Success) {
                        val d = painterState.result.drawable
                        if (d.intrinsicWidth > 0 && d.intrinsicHeight > 0) {
                            onDimensionsResolved("${d.intrinsicWidth} × ${d.intrinsicHeight}")
                        }
                    }
                }
                Image(
                    painter = painter,
                    contentDescription = node.name,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offset.x
                            translationY = offset.y
                            rotationZ = rotationDegrees
                        }
                )
                if (painterState is AsyncImagePainter.State.Loading) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                } else if (painterState is AsyncImagePainter.State.Error) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(24.dp)
                    ) {
                        Icon(
                            Icons.Filled.BrokenImage,
                            contentDescription = null,
                            tint = Color(0xFF94A3B8),
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = strings.mediaLoadFailed(painterState.result.throwable.message ?: node.name),
                            color = Color(0xFFFCA5A5),
                            fontSize = 13.sp
                        )
                    }
                }
            }
        }
    }
}
