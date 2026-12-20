package dev.arcpane.files.ui.terminal

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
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
    val clipboard = LocalClipboardManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val focusRequester = remember { FocusRequester() }

    var showNewTabMenu by remember { mutableStateOf(false) }
    var showOverflow by remember { mutableStateOf(false) }
    var ctrlActive by remember { mutableStateOf(false) }
    var scrollOffsetLines by remember { mutableIntStateOf(0) }
    var dragRemainderPx by remember { mutableFloatStateOf(0f) }
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    var imeValue by remember {
        mutableStateOf(TextFieldValue(IME_SENTINEL, TextRange(IME_SENTINEL.length)))
    }

    val activeTab = state.activeTab
    val snapshot = activeTab?.snapshot

    fun handleClose() {
        keyboardController?.hide()
        onClose()
    }

    BackHandler { handleClose() }

    val consoleBg = Color(0xFF0A0F1A)
    val consoleBar = Color(0xFF101724)
    val defaultFg = Color(0xFFE2E8F0)
    val accentCyan = Color(0xFF38BDF8)
    val accentGreen = Color(0xFF4ADE80)
    val tabTextMuted = Color(0xFF94A3B8)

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

    val horizontalPadPx = with(density) { 6.dp.toPx() }
    val verticalPadPx = with(density) { 4.dp.toPx() }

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
        runCatching { focusRequester.requestFocus() }
        keyboardController?.show()
    }

    fun resetIme() {
        imeValue = TextFieldValue(IME_SENTINEL, TextRange(IME_SENTINEL.length))
    }

    fun handleHardwareKey(event: androidx.compose.ui.input.key.KeyEvent): Boolean {
        if (event.type != KeyEventType.KeyDown) return false
        if (event.isCtrlPressed) {
            val ch = when (event.key) {
                Key.A -> 'a'
                Key.B -> 'b'
                Key.C -> 'c'
                Key.D -> 'd'
                Key.E -> 'e'
                Key.F -> 'f'
                Key.G -> 'g'
                Key.H -> 'h'
                Key.K -> 'k'
                Key.L -> 'l'
                Key.N -> 'n'
                Key.P -> 'p'
                Key.R -> 'r'
                Key.U -> 'u'
                Key.V -> 'v'
                Key.W -> 'w'
                Key.X -> 'x'
                Key.Z -> 'z'
                else -> null
            }
            if (ch != null) {
                if (ch == 'v') {
                    val clipText = clipboard.getText()?.text
                    if (!clipText.isNullOrEmpty()) viewModel.pasteText(clipText)
                } else {
                    viewModel.sendCtrl(ch)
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
        // Compact top bar (no standalone red icon or red ROOT badge)
        Surface(color = consoleBar) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(44.dp)
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { handleClose() }, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = defaultFg,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp)
                ) {
                    Text(
                        text = "Terminal",
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = defaultFg,
                        maxLines = 1
                    )
                    val modeTag = if (activeTab?.isRoot == true) "root#" else "sh$"
                    val modeColor = if (activeTab?.isRoot == true) accentCyan else accentGreen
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
                            contentDescription = "New tab",
                            tint = tabTextMuted,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = showNewTabMenu,
                        onDismissRequest = { showNewTabMenu = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("New Shell (sh)") },
                            onClick = {
                                showNewTabMenu = false
                                viewModel.openTab(activeTab?.cwd ?: initialDir, startAsRoot = false)
                            }
                        )
                        if (rootAvailable) {
                            DropdownMenuItem(
                                text = { Text("New Root Shell (su)") },
                                onClick = {
                                    showNewTabMenu = false
                                    viewModel.openTab(activeTab?.cwd ?: initialDir, startAsRoot = true)
                                }
                            )
                        }
                    }
                }
                IconButton(
                    onClick = { clipboard.setText(AnnotatedString(viewModel.activePlainOutput())) },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.ContentCopy,
                        contentDescription = "Copy output",
                        tint = tabTextMuted,
                        modifier = Modifier.size(17.dp)
                    )
                }
                Box {
                    IconButton(onClick = { showOverflow = true }, modifier = Modifier.size(34.dp)) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = "More",
                            tint = tabTextMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    DropdownMenu(expanded = showOverflow, onDismissRequest = { showOverflow = false }) {
                        DropdownMenuItem(
                            text = { Text("Clear screen") },
                            leadingIcon = { Icon(Icons.Filled.DeleteSweep, contentDescription = null) },
                            onClick = { showOverflow = false; viewModel.clearActive(); scrollOffsetLines = 0 }
                        )
                        DropdownMenuItem(
                            text = { Text("Restart shell") },
                            leadingIcon = { Icon(Icons.Filled.Refresh, contentDescription = null) },
                            onClick = { showOverflow = false; viewModel.restartActive(); scrollOffsetLines = 0 }
                        )
                        DropdownMenuItem(
                            text = { Text("Font size +") },
                            onClick = { viewModel.adjustFontSize(1f) }
                        )
                        DropdownMenuItem(
                            text = { Text("Font size -") },
                            onClick = { viewModel.adjustFontSize(-1f) }
                        )
                        DropdownMenuItem(
                            text = { Text("Force Kill (SIGKILL)") },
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
                    .background(Color(0xFF0D1422))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                state.tabs.forEachIndexed { idx, tab ->
                    val selected = tab.id == activeTab?.id
                    Surface(
                        color = if (selected) Color(0xFF1E293B) else Color(0xFF0B1120),
                        shape = RoundedCornerShape(7.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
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
                                color = if (selected) accentCyan else tabTextMuted
                            )
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Close tab",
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
            HorizontalDivider(thickness = 0.5.dp, color = Color(0xFF1E293B))
        }

        // Main interactive VT100 terminal viewport + bottom IME/extra-keys dock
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
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = {
                                runCatching { focusRequester.requestFocus() }
                                keyboardController?.show()
                            }
                        )
                    }
                    .pointerInput(snapshot?.lines?.size, snapshot?.rows, lineHeightPx) {
                        detectVerticalDragGestures(
                            onVerticalDrag = { _, dragAmount ->
                                val snap = snapshot ?: return@detectVerticalDragGestures
                                val maxScroll = (snap.lines.size - snap.rows).coerceAtLeast(0)
                                dragRemainderPx += dragAmount
                                val stepLines = (dragRemainderPx / lineHeightPx).roundToInt()
                                if (stepLines != 0) {
                                    dragRemainderPx -= stepLines * lineHeightPx
                                    scrollOffsetLines = (scrollOffsetLines + stepLines).coerceIn(0, maxScroll)
                                }
                            },
                            onDragEnd = { dragRemainderPx = 0f },
                            onDragCancel = { dragRemainderPx = 0f }
                        )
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

                        // Draw live cursor block relative to visible window
                        if (window.effectiveScroll == 0 && snap.cursorVisible && activeTab?.isAlive == true) {
                            val cursorLineIdx = snap.scrollbackCount + snap.cursorRow
                            val cursorScreenRow = cursorLineIdx - window.startLineIdx
                            if (cursorScreenRow in 0 until window.drawableRows) {
                                val cx = horizontalPadPx + snap.cursorCol * charWidthPx
                                val cy = verticalPadPx + cursorScreenRow * lineHeightPx
                                if (cx in 0f..size.width && cy in 0f..size.height) {
                                    drawRect(
                                        color = accentCyan.copy(alpha = 0.55f),
                                        topLeft = Offset(cx, cy),
                                        size = Size(charWidthPx, lineHeightPx)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider(thickness = 0.5.dp, color = Color(0xFF1E293B))

            // Compact extra-keys toolbar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(consoleBar)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 5.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ExtraKey("ESC") { viewModel.sendKey(TerminalKey.ESCAPE); scrollOffsetLines = 0 }
                ExtraKey("TAB") { viewModel.sendKey(TerminalKey.TAB); scrollOffsetLines = 0 }
                ExtraKey("CTRL", active = ctrlActive) { ctrlActive = !ctrlActive }
                ExtraKey("Ctrl+C") { viewModel.sendCtrl('c'); ctrlActive = false; scrollOffsetLines = 0 }
                ExtraKey("Ctrl+D") { viewModel.sendCtrl('d'); ctrlActive = false; scrollOffsetLines = 0 }
                ExtraKey("↑") { viewModel.sendKey(TerminalKey.UP); scrollOffsetLines = 0 }
                ExtraKey("↓") { viewModel.sendKey(TerminalKey.DOWN); scrollOffsetLines = 0 }
                ExtraKey("←") { viewModel.sendKey(TerminalKey.LEFT); scrollOffsetLines = 0 }
                ExtraKey("→") { viewModel.sendKey(TerminalKey.RIGHT); scrollOffsetLines = 0 }
                ExtraKey("HOME") { viewModel.sendKey(TerminalKey.HOME); scrollOffsetLines = 0 }
                ExtraKey("END") { viewModel.sendKey(TerminalKey.END); scrollOffsetLines = 0 }
                ExtraKey("/") { viewModel.writeText("/"); scrollOffsetLines = 0 }
                ExtraKey("-") { viewModel.writeText("-"); scrollOffsetLines = 0 }
                ExtraKey("|") { viewModel.writeText("|"); scrollOffsetLines = 0 }
                ExtraKey("~") { viewModel.writeText("~"); scrollOffsetLines = 0 }
                ExtraKey("PASTE") {
                    val clip = clipboard.getText()?.text
                    if (!clip.isNullOrEmpty()) {
                        viewModel.pasteText(clip)
                        scrollOffsetLines = 0
                    }
                }
            }
        }
    }
}

@Composable
private fun ExtraKey(label: String, active: Boolean = false, onClick: () -> Unit) {
    Surface(
        color = if (active) Color(0xFF0284C7) else Color(0xFF1E293B),
        shape = RoundedCornerShape(6.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            color = if (active) Color.White else Color(0xFFCBD5E1),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}
