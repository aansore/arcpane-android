package dev.arcpane.files.ui.terminal

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.arcpane.files.terminal.TerminalKey
import dev.arcpane.files.terminal.TerminalSession
import dev.arcpane.files.terminal.TerminalViewportMetrics
import dev.arcpane.files.terminal.TermStyleFlags
import dev.arcpane.files.terminal.VtTerminalEmulator
import dev.arcpane.files.ui.i18n.LocalArcStrings
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

private const val IME_SENTINEL = "\u200B"

@Composable
fun TerminalScreen(
    initialDir: String,
    startAsRoot: Boolean,
    openNewTab: Boolean,
    requestId: Long,
    rootAvailable: Boolean,
    onClose: () -> Unit,
    viewModel: TerminalViewModel
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val strings = LocalArcStrings.current
    val clipboard = LocalClipboardManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val focusRequester = remember { FocusRequester() }

    var showNewTabMenu by remember { mutableStateOf(false) }
    var showOverflow by remember { mutableStateOf(false) }
    var ctrlActive by remember { mutableStateOf(false) }
    var altActive by remember { mutableStateOf(false) }
    var scrollOffsetLines by remember { mutableIntStateOf(0) }
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    var imeValue by remember {
        mutableStateOf(TextFieldValue(IME_SENTINEL, TextRange(IME_SENTINEL.length)))
    }
    var cursorBlinkOn by remember { mutableStateOf(true) }

    val activeTab = state.activeTab
    val snapshot = activeTab?.snapshot

    val currentSnapshot by rememberUpdatedState(snapshot)
    val currentFontSizeSp by rememberUpdatedState(state.fontSizeSp)

    fun handleClose() {
        keyboardController?.hide()
        onClose()
    }

    BackHandler { handleClose() }

    // Authentic Termux OLED color scheme
    val consoleBg = Color(0xFF000000)
    val consoleBar = Color(0xFF11141A)
    val dockBg = Color(0xFF14171E)
    val keyBg = Color(0xFF222732)
    val defaultFg = Color(0xFFE5E7EB)
    val accentCyan = Color(0xFF38BDF8)
    val accentGreen = Color(0xFF4ADE80)
    val cursorColor = if (activeTab?.isRoot == true) accentGreen else Color(0xFFD4D4D8)
    val tabTextMuted = Color(0xFF9CA3AF)

    val textStyle = remember(state.fontSizeSp) {
        TextStyle(
            fontFamily = FontFamily.Monospace,
            fontSize = state.fontSizeSp.sp,
            color = defaultFg
        )
    }
    val cellMetrics = remember(textStyle, density) {
        val measured = textMeasurer.measure("M", style = textStyle)
        val charW = measured.size.width.toFloat().coerceAtLeast(1f)
        val lineH = (measured.size.height.toFloat() * 1.15f).coerceAtLeast(1f)
        charW to lineH
    }
    val charWidthPx = cellMetrics.first
    val lineHeightPx = cellMetrics.second

    val horizontalPadPx = with(density) { 4.dp.toPx() }
    val verticalPadPx = with(density) { 3.dp.toPx() }
    val barCursorWidthPx = with(density) { 2.5.dp.toPx() }
    val outlineStrokePx = with(density) { 1.2.dp.toPx() }
    val touchSlopPx = with(density) { 8.dp.toPx() }

    LaunchedEffect(requestId) {
        viewModel.openOrFocusTab(initialDir, startAsRoot && rootAvailable, openNewTab)
        scrollOffsetLines = 0
    }

    LaunchedEffect(viewportSize, charWidthPx, lineHeightPx, activeTab?.id) {
        val grid = TerminalViewportMetrics.computeGrid(
            viewportWidthPx = viewportSize.width.toFloat(),
            viewportHeightPx = viewportSize.height.toFloat(),
            horizontalPadPx = horizontalPadPx,
            verticalPadPx = verticalPadPx,
            charWidthPx = charWidthPx,
            lineHeightPx = lineHeightPx
        ) ?: return@LaunchedEffect
        viewModel.resizeActive(grid.rows, grid.cols)
    }

    LaunchedEffect(activeTab?.id) {
        scrollOffsetLines = 0
        delay(80L)
        runCatching { focusRequester.requestFocus() }
        keyboardController?.show()
    }

    // Classic Termux/xterm cursor blink: stays SOLID during typing/output, blinks at ~1 Hz while idle.
    LaunchedEffect(activeTab?.id, snapshot?.revision, activeTab?.isAlive) {
        cursorBlinkOn = true
        while (activeTab?.isAlive == true) {
            delay(530L)
            cursorBlinkOn = !cursorBlinkOn
        }
    }

    fun resetIme() {
        imeValue = TextFieldValue(IME_SENTINEL, TextRange(IME_SENTINEL.length))
    }

    fun focusTerminalIme() {
        runCatching { focusRequester.requestFocus() }
        keyboardController?.show()
    }

    fun handleHardwareKey(event: androidx.compose.ui.input.key.KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyDown) return false
        val effectiveCtrl = event.isCtrlPressed || ctrlActive
        val effectiveAlt = event.isAltPressed || altActive
        if (effectiveCtrl || effectiveAlt) {
            val ch = when (event.key) {
                Key.A -> 'a'
                Key.B -> 'b'
                Key.C -> 'c'
                Key.D -> 'd'
                Key.E -> 'e'
                Key.F -> 'f'
                Key.G -> 'g'
                Key.H -> 'h'
                Key.I -> 'i'
                Key.J -> 'j'
                Key.K -> 'k'
                Key.L -> 'l'
                Key.M -> 'm'
                Key.N -> 'n'
                Key.O -> 'o'
                Key.P -> 'p'
                Key.Q -> 'q'
                Key.R -> 'r'
                Key.S -> 's'
                Key.T -> 't'
                Key.U -> 'u'
                Key.V -> 'v'
                Key.W -> 'w'
                Key.X -> 'x'
                Key.Y -> 'y'
                Key.Z -> 'z'
                else -> null
            }
            if (ch != null) {
                if (effectiveCtrl) {
                    if (ch == 'v') {
                        val clipText = clipboard.getText()?.text
                        if (!clipText.isNullOrEmpty()) viewModel.pasteText(clipText)
                    } else {
                        viewModel.sendCtrl(ch)
                    }
                    ctrlActive = false
                    altActive = false
                } else {
                    viewModel.sendAlt(ch)
                    altActive = false
                }
                scrollOffsetLines = 0
                return true
            }
        }
        val mapped = when (event.key) {
            Key.Enter, Key.NumPadEnter -> TerminalKey.ENTER
            Key.Backspace -> TerminalKey.BACKSPACE
            Key.Delete -> TerminalKey.DELETE
            Key.Tab -> TerminalKey.TAB
            Key.Escape -> TerminalKey.ESCAPE
            Key.DirectionUp -> TerminalKey.UP
            Key.DirectionDown -> TerminalKey.DOWN
            Key.DirectionLeft -> TerminalKey.LEFT
            Key.DirectionRight -> TerminalKey.RIGHT
            Key.MoveHome -> TerminalKey.HOME
            Key.MoveEnd -> TerminalKey.END
            Key.PageUp -> TerminalKey.PAGE_UP
            Key.PageDown -> TerminalKey.PAGE_DOWN
            else -> null
        } ?: return false
        viewModel.sendKey(mapped)
        scrollOffsetLines = 0
        return true
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(consoleBg)
    ) {
        // Minimal 40dp Termux-inspired top bar (no standalone red icons)
        Surface(color = consoleBar) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(40.dp)
                    .padding(horizontal = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { handleClose() }, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = strings.back,
                        tint = defaultFg,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp)
                ) {
                    Text(
                        text = strings.terminalTitle,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = defaultFg,
                        maxLines = 1
                    )
                    val modeTag = if (activeTab?.isRoot == true) "root#" else "sh$"
                    val modeColor = if (activeTab?.isRoot == true) accentGreen else accentCyan
                    Text(
                        text = "$modeTag · ${activeTab?.cwd ?: initialDir}",
                        fontSize = 9.5.sp,
                        fontFamily = FontFamily.Monospace,
                        color = modeColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Box {
                    IconButton(onClick = { showNewTabMenu = true }, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = strings.newTab,
                            tint = tabTextMuted,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = showNewTabMenu,
                        onDismissRequest = { showNewTabMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text(strings.newShellSh) },
                            onClick = {
                                showNewTabMenu = false
                                viewModel.openTab(activeTab?.cwd ?: initialDir, startAsRoot = false)
                            }
                        )
                        if (rootAvailable) {
                            DropdownMenuItem(
                                text = { Text(strings.newRootShellSu) },
                                onClick = {
                                    showNewTabMenu = false
                                    viewModel.openTab(activeTab?.cwd ?: initialDir, startAsRoot = true)
                                }
                            )
                        }
                    }
                }
                IconButton(
                    onClick = {
                        val clip = clipboard.getText()?.text
                        if (!clip.isNullOrEmpty()) {
                            viewModel.pasteText(clip)
                            scrollOffsetLines = 0
                        }
                    },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.ContentPaste,
                        contentDescription = strings.pasteClipboard,
                        tint = tabTextMuted,
                        modifier = Modifier.size(17.dp)
                    )
                }
                Box {
                    IconButton(onClick = { showOverflow = true }, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = strings.more,
                            tint = tabTextMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    DropdownMenu(expanded = showOverflow, onDismissRequest = { showOverflow = false }) {
                        DropdownMenuItem(
                            text = { Text(strings.copyOutput) },
                            leadingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = null) },
                            onClick = {
                                showOverflow = false
                                clipboard.setText(AnnotatedString(viewModel.activePlainOutput()))
                            }
                        )
                        DropdownMenuItem(
                            text = { Text(strings.clearScreen) },
                            leadingIcon = { Icon(Icons.Filled.DeleteSweep, contentDescription = null) },
                            onClick = { showOverflow = false; viewModel.clearActive(); scrollOffsetLines = 0 }
                        )
                        DropdownMenuItem(
                            text = { Text(strings.restartShell) },
                            leadingIcon = { Icon(Icons.Filled.Refresh, contentDescription = null) },
                            onClick = { showOverflow = false; viewModel.restartActive(); scrollOffsetLines = 0 }
                        )
                        HorizontalDivider()
                        TerminalCursorStyle.entries.forEach { style ->
                            val label = when (style) {
                                TerminalCursorStyle.BLOCK -> strings.cursorBlock
                                TerminalCursorStyle.UNDERLINE -> strings.cursorUnderline
                                TerminalCursorStyle.BAR -> strings.cursorBar
                            }
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        "${if (state.cursorStyle == style) "● " else ""}${strings.cursorStyleLabel}: $label"
                                    )
                                },
                                onClick = {
                                    showOverflow = false
                                    viewModel.setCursorStyle(style)
                                }
                            )
                        }
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text(strings.fontSizePlus) },
                            onClick = { viewModel.adjustFontSize(1f) }
                        )
                        DropdownMenuItem(
                            text = { Text(strings.fontSizeMinus) },
                            onClick = { viewModel.adjustFontSize(-1f) }
                        )
                        DropdownMenuItem(
                            text = { Text(strings.sendCtrlC) },
                            onClick = { showOverflow = false; viewModel.sendCtrl('c'); ctrlActive = false; scrollOffsetLines = 0 }
                        )
                        DropdownMenuItem(
                            text = { Text(strings.forceKill) },
                            onClick = { showOverflow = false; viewModel.sendSignal(TerminalSession.SIGKILL) }
                        )
                    }
                }
            }
        }

        // Compact session tab strip
        if (state.tabs.size > 1) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0A0D12))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 5.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                state.tabs.forEachIndexed { idx, tab ->
                    val selected = tab.id == activeTab?.id
                    Surface(
                        color = if (selected) Color(0xFF1F2937) else Color(0xFF11141A),
                        shape = RoundedCornerShape(6.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { viewModel.selectTab(tab.id) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = "${if (tab.isRoot) "root#" else "sh$"} #${idx + 1}",
                                fontSize = 10.sp,
                                fontFamily = FontFamily.Monospace,
                                color = if (selected) (if (tab.isRoot) accentGreen else accentCyan) else tabTextMuted
                            )
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = strings.closeTab,
                                tint = tabTextMuted,
                                modifier = Modifier
                                    .size(12.dp)
                                    .clickable {
                                        viewModel.closeTab(tab.id)
                                        if (state.tabs.size <= 1) handleClose()
                                    }
                            )
                        }
                    }
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = Color(0xFF1F2937))
        }

        // Full-bleed VT100 terminal viewport + Termux 2x7 extra-keys dock
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .imePadding()
                .navigationBarsPadding()
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(consoleBg)
                    .onSizeChanged { viewportSize = it }
                    .pointerInput(lineHeightPx, touchSlopPx) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            var isPinching = false
                            var isDragging = false
                            var totalDragY = 0f
                            var dragRemainderPx = 0f
                            var baseFont = currentFontSizeSp
                            var cumulativeZoom = 1f

                            while (true) {
                                val event = awaitPointerEvent()
                                val pressed = event.changes.filter { it.pressed }
                                if (pressed.isEmpty()) break

                                if (pressed.size >= 2) {
                                    if (!isPinching) {
                                        isPinching = true
                                        isDragging = false
                                        baseFont = currentFontSizeSp
                                        cumulativeZoom = 1f
                                    }
                                    val zoom = event.calculateZoom()
                                    if (zoom != 1f && zoom.isFinite()) {
                                        cumulativeZoom *= zoom
                                        viewModel.setFontSizeSp((baseFont * cumulativeZoom).coerceIn(8f, 22f))
                                    }
                                    event.changes.forEach { it.consume() }
                                } else if (!isPinching) {
                                    val change = pressed.first()
                                    val dy = change.positionChange().y
                                    totalDragY += dy
                                    if (!isDragging && abs(totalDragY) > touchSlopPx) {
                                        isDragging = true
                                        dragRemainderPx = totalDragY
                                    } else if (isDragging) {
                                        dragRemainderPx += dy
                                    }
                                    if (isDragging) {
                                        val snap = currentSnapshot
                                        if (snap != null) {
                                            val maxScroll = (snap.lines.size - snap.rows).coerceAtLeast(0)
                                            val stepLines = (dragRemainderPx / lineHeightPx).roundToInt()
                                            if (stepLines != 0) {
                                                dragRemainderPx -= stepLines * lineHeightPx
                                                scrollOffsetLines = (scrollOffsetLines + stepLines).coerceIn(0, maxScroll)
                                            }
                                        }
                                        change.consume()
                                    }
                                }
                            }

                            if (!isPinching && !isDragging) {
                                focusTerminalIme()
                            }
                        }
                    }
            ) {
                // Hidden 1dp IME sink capturing soft keyboard & hardware key events cleanly
                BasicTextField(
                    value = imeValue,
                    onValueChange = { next ->
                        val txt = next.text
                        if (txt.isEmpty()) {
                            if (ctrlActive) {
                                viewModel.sendCtrl('h')
                                ctrlActive = false
                            } else {
                                viewModel.sendKey(TerminalKey.BACKSPACE)
                            }
                            scrollOffsetLines = 0
                            resetIme()
                            return@BasicTextField
                        }
                        val suffix = if (txt.startsWith(IME_SENTINEL)) txt.substring(IME_SENTINEL.length) else txt
                        if (suffix.isEmpty()) {
                            imeValue = next
                            return@BasicTextField
                        }
                        val hasNewline = suffix.contains('\n') || suffix.contains('\r')
                        val allAscii = suffix.all { it.code in 0x09..0x7E }
                        if (hasNewline || allAscii || next.composition == null) {
                            if (ctrlActive && suffix.length == 1 && !hasNewline) {
                                viewModel.sendCtrl(suffix[0])
                                ctrlActive = false
                                altActive = false
                            } else if (altActive && suffix.length == 1 && !hasNewline) {
                                viewModel.sendAlt(suffix[0])
                                altActive = false
                            } else {
                                val normalized = suffix.replace("\r\n", "\r").replace('\n', '\r')
                                viewModel.writeText(normalized)
                            }
                            scrollOffsetLines = 0
                            resetIme()
                        } else {
                            // Hold active CJK/IME composition until committed
                            imeValue = next
                        }
                    },
                    keyboardOptions = KeyboardOptions(
                        autoCorrectEnabled = false,
                        keyboardType = KeyboardType.Ascii,
                        imeAction = ImeAction.Default
                    ),
                    modifier = Modifier
                        .size(1.dp)
                        .alpha(0.01f)
                        .focusRequester(focusRequester)
                        .onPreviewKeyEvent(::handleHardwareKey)
                )

                Canvas(modifier = Modifier.fillMaxSize()) {
                    val snap = snapshot ?: return@Canvas
                    if (size.width <= 1f || size.height <= 1f) return@Canvas

                    val totalLines = snap.lines.size
                    val window = TerminalViewportMetrics.computeVisibleWindow(
                        totalLines = totalLines,
                        snapRows = snap.rows,
                        viewportHeightPx = size.height,
                        verticalPadPx = verticalPadPx,
                        lineHeightPx = lineHeightPx,
                        cursorRow = snap.cursorRow,
                        isAltScreen = snap.isAltScreen,
                        scrollOffsetLines = scrollOffsetLines
                    )
                    if (window.drawableRows <= 0) return@Canvas

                    clipRect {
                        for (screenRow in 0 until window.drawableRows) {
                            val lineIdx = window.startLineIdx + screenRow
                            if (lineIdx !in 0 until totalLines) continue
                            val row = snap.lines[lineIdx]
                            val y = verticalPadPx + screenRow * lineHeightPx
                            if (y < -lineHeightPx || y >= size.height) continue

                            for (span in row.spans) {
                                val inverse = (span.flags and TermStyleFlags.INVERSE) != 0
                                val rawFg = if (span.fgArgb == VtTerminalEmulator.COLOR_DEFAULT) defaultFg else Color(span.fgArgb)
                                val rawBg = if (span.bgArgb == VtTerminalEmulator.COLOR_DEFAULT) consoleBg else Color(span.bgArgb)
                                val fg = if (inverse) rawBg else rawFg
                                val bg = if (inverse) rawFg else rawBg
                                val x = horizontalPadPx + span.startCol * charWidthPx
                                if (x >= size.width) continue

                                if (bg != consoleBg) {
                                    drawRect(
                                        color = bg,
                                        topLeft = Offset(x, y),
                                        size = Size(span.cellCount.coerceAtLeast(1) * charWidthPx, lineHeightPx)
                                    )
                                }

                                if (span.text.any { it != ' ' }) {
                                    val spanStyle = textStyle.copy(
                                        color = if ((span.flags and TermStyleFlags.DIM) != 0) fg.copy(alpha = 0.65f) else fg,
                                        fontWeight = if ((span.flags and TermStyleFlags.BOLD) != 0) FontWeight.Bold else FontWeight.Normal,
                                        fontStyle = if ((span.flags and TermStyleFlags.ITALIC) != 0) FontStyle.Italic else FontStyle.Normal,
                                        textDecoration = if ((span.flags and TermStyleFlags.UNDERLINE) != 0) TextDecoration.Underline else TextDecoration.None
                                    )
                                    // Measure with unbounded constraints first so drawText never throws negative maxHeight/maxWidth
                                    val layoutResult = textMeasurer.measure(
                                        text = span.text,
                                        style = spanStyle,
                                        softWrap = false,
                                        maxLines = 1
                                    )
                                    drawText(
                                        textLayoutResult = layoutResult,
                                        topLeft = Offset(x, y)
                                    )
                                }
                            }
                        }

                        // Guaranteed Termux-style visible cursor (always shown at live bottom; hollow outline when inactive)
                        if (window.effectiveScroll == 0 && snap.cursorVisible) {
                            val cursorLineIdx = snap.scrollbackCount + snap.cursorRow
                            val cursorScreenRow = cursorLineIdx - window.startLineIdx
                            val drawCol = snap.cursorCol.coerceIn(0, (snap.cols - 1).coerceAtLeast(0))
                            if (cursorScreenRow in 0 until window.drawableRows) {
                                val cx = horizontalPadPx + drawCol * charWidthPx
                                val cy = verticalPadPx + cursorScreenRow * lineHeightPx
                                if (cx in 0f..size.width && cy in 0f..size.height) {
                                    if (activeTab?.isAlive != true) {
                                        drawRect(
                                            color = cursorColor.copy(alpha = 0.78f),
                                            topLeft = Offset(cx, cy),
                                            size = Size(charWidthPx, lineHeightPx),
                                            style = Stroke(width = outlineStrokePx)
                                        )
                                    } else if (cursorBlinkOn) {
                                        when (state.cursorStyle) {
                                            TerminalCursorStyle.BLOCK -> {
                                                drawRect(
                                                    color = cursorColor,
                                                    topLeft = Offset(cx, cy),
                                                    size = Size(charWidthPx, lineHeightPx)
                                                )
                                                if (snap.cursorChar.isNotBlank()) {
                                                    val invLayout = textMeasurer.measure(
                                                        text = snap.cursorChar,
                                                        style = textStyle.copy(color = Color.Black),
                                                        softWrap = false,
                                                        maxLines = 1
                                                    )
                                                    drawText(
                                                        textLayoutResult = invLayout,
                                                        topLeft = Offset(cx, cy)
                                                    )
                                                }
                                            }
                                            TerminalCursorStyle.UNDERLINE -> {
                                                val barH = (lineHeightPx * 0.16f).coerceAtLeast(2.5f)
                                                drawRect(
                                                    color = cursorColor,
                                                    topLeft = Offset(cx, cy + lineHeightPx - barH),
                                                    size = Size(charWidthPx, barH)
                                                )
                                            }
                                            TerminalCursorStyle.BAR -> {
                                                drawRect(
                                                    color = cursorColor,
                                                    topLeft = Offset(cx, cy),
                                                    size = Size(barCursorWidthPx, lineHeightPx)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Floating scrollback jump pill
                if (scrollOffsetLines > 0) {
                    Surface(
                        color = Color(0xCC1E293B),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(end = 10.dp, bottom = 10.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { scrollOffsetLines = 0 }
                    ) {
                        Text(
                            text = strings.scrollbackLinesPill(scrollOffsetLines),
                            fontSize = 10.sp,
                            fontFamily = FontFamily.Monospace,
                            color = Color(0xFFF8FAFC),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }

            HorizontalDivider(thickness = 0.5.dp, color = Color(0xFF1F2937))

            // Authentic Termux 2x7 full-width extra-keys grid
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(dockBg)
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    ExtraKeyCell("ESC", keyBg, Modifier.weight(1f)) { viewModel.sendKey(TerminalKey.ESCAPE); scrollOffsetLines = 0 }
                    ExtraKeyCell("/", keyBg, Modifier.weight(1f)) { viewModel.writeText("/"); scrollOffsetLines = 0 }
                    ExtraKeyCell("-", keyBg, Modifier.weight(1f)) { viewModel.writeText("-"); scrollOffsetLines = 0 }
                    ExtraKeyCell("HOME", keyBg, Modifier.weight(1f)) { viewModel.sendKey(TerminalKey.HOME); scrollOffsetLines = 0 }
                    ExtraKeyCell("↑", keyBg, Modifier.weight(1f)) { viewModel.sendKey(TerminalKey.UP); scrollOffsetLines = 0 }
                    ExtraKeyCell("END", keyBg, Modifier.weight(1f)) { viewModel.sendKey(TerminalKey.END); scrollOffsetLines = 0 }
                    ExtraKeyCell("PGUP", keyBg, Modifier.weight(1f)) { viewModel.sendKey(TerminalKey.PAGE_UP); scrollOffsetLines = 0 }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    ExtraKeyCell("TAB", keyBg, Modifier.weight(1f)) { viewModel.sendKey(TerminalKey.TAB); scrollOffsetLines = 0 }
                    ExtraKeyCell(
                        label = "CTRL",
                        bgColor = keyBg,
                        modifier = Modifier.weight(1f),
                        active = ctrlActive,
                        activeColor = Color(0xFF0284C7),
                        onClick = { ctrlActive = !ctrlActive },
                        onLongClick = { viewModel.sendCtrl('c'); ctrlActive = false; scrollOffsetLines = 0 }
                    )
                    ExtraKeyCell(
                        label = "ALT",
                        bgColor = keyBg,
                        modifier = Modifier.weight(1f),
                        active = altActive,
                        activeColor = Color(0xFF16A34A),
                        onClick = { altActive = !altActive }
                    )
                    ExtraKeyCell("←", keyBg, Modifier.weight(1f)) { viewModel.sendKey(TerminalKey.LEFT); scrollOffsetLines = 0 }
                    ExtraKeyCell("↓", keyBg, Modifier.weight(1f)) { viewModel.sendKey(TerminalKey.DOWN); scrollOffsetLines = 0 }
                    ExtraKeyCell("→", keyBg, Modifier.weight(1f)) { viewModel.sendKey(TerminalKey.RIGHT); scrollOffsetLines = 0 }
                    ExtraKeyCell("PGDN", keyBg, Modifier.weight(1f)) { viewModel.sendKey(TerminalKey.PAGE_DOWN); scrollOffsetLines = 0 }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ExtraKeyCell(
    label: String,
    bgColor: Color,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    activeColor: Color = Color(0xFF0284C7),
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null
) {
    Surface(
        color = if (active) activeColor else bgColor,
        shape = RoundedCornerShape(6.dp),
        modifier = modifier
            .height(32.dp)
            .clip(RoundedCornerShape(6.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                color = if (active) Color.White else Color(0xFFE5E7EB),
                maxLines = 1
            )
        }
    }
}
