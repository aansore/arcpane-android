package dev.arcpane.files.ui.terminal

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.arcpane.files.terminal.AnsiParser

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TerminalScreen(
    initialDir: String,
    startAsRoot: Boolean,
    rootAvailable: Boolean,
    onClose: () -> Unit,
    viewModel: TerminalViewModel
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current
    val listState = rememberLazyListState()

    var commandInput by remember { mutableStateOf("") }
    var historyCursor by remember { mutableIntStateOf(-1) }
    var showOverflow by remember { mutableStateOf(false) }

    val activeTab = state.activeTab

    LaunchedEffect(initialDir, startAsRoot) {
        viewModel.ensureInitialTab(initialDir, startAsRoot && rootAvailable)
    }

    LaunchedEffect(activeTab?.lines?.size) {
        val count = activeTab?.lines?.size ?: 0
        if (count > 0) {
            listState.scrollToItem(count - 1)
        }
    }

    fun submitCurrent() {
        val cmd = commandInput
        if (cmd.isNotEmpty()) {
            viewModel.sendCommand(cmd)
            commandInput = ""
            historyCursor = -1
        }
    }

    val consoleBg = Color(0xFF0A0F1A)
    val consoleBar = Color(0xFF111827)

    Scaffold(
        containerColor = consoleBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = consoleBar,
                    titleContentColor = Color(0xFFE2E8F0),
                    navigationIconContentColor = Color(0xFFE2E8F0),
                    actionIconContentColor = Color(0xFF94A3B8)
                ),
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Terminal", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            if (activeTab?.isRoot == true) {
                                Surface(
                                    color = Color(0xFFEF4444).copy(alpha = 0.2f),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        "ROOT",
                                        fontSize = 9.sp,
                                        fontFamily = FontFamily.Monospace,
                                        color = Color(0xFFFCA5A5),
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = activeTab?.cwd ?: initialDir,
                            fontSize = 10.5.sp,
                            fontFamily = FontFamily.Monospace,
                            color = Color(0xFF38BDF8),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.openTab(activeTab?.cwd ?: initialDir, startAsRoot = false) }) {
                        Icon(Icons.Filled.Add, contentDescription = "New sh tab")
                    }
                    if (rootAvailable) {
                        IconButton(onClick = { viewModel.openTab(activeTab?.cwd ?: initialDir, startAsRoot = true) }) {
                            Icon(Icons.Filled.Security, contentDescription = "New root tab", tint = Color(0xFFFCA5A5))
                        }
                    }
                    IconButton(onClick = {
                        clipboard.setText(AnnotatedString(viewModel.activePlainOutput()))
                    }) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = "Copy output")
                    }
                    Box {
                        IconButton(onClick = { showOverflow = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "More")
                        }
                        DropdownMenu(expanded = showOverflow, onDismissRequest = { showOverflow = false }) {
                            DropdownMenuItem(
                                text = { Text("Clear screen") },
                                leadingIcon = { Icon(Icons.Filled.DeleteSweep, contentDescription = null) },
                                onClick = { showOverflow = false; viewModel.clearActive() }
                            )
                            DropdownMenuItem(
                                text = { Text("Restart shell") },
                                leadingIcon = { Icon(Icons.Filled.Refresh, contentDescription = null) },
                                onClick = { showOverflow = false; viewModel.restartActive() }
                            )
                            DropdownMenuItem(
                                text = { Text("Font size +") },
                                onClick = { viewModel.adjustFontSize(1f) }
                            )
                            DropdownMenuItem(
                                text = { Text("Font size -") },
                                onClick = { viewModel.adjustFontSize(-1f) }
                            )
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .background(consoleBg)
        ) {
            // Session tab strip
            if (state.tabs.size > 1) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0F172A))
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    state.tabs.forEachIndexed { idx, tab ->
                        val selected = tab.id == activeTab?.id
                        Surface(
                            color = if (selected) Color(0xFF1E293B) else Color(0xFF0B1120),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { viewModel.selectTab(tab.id) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "${tab.title} #${idx + 1}",
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = if (tab.isRoot) Color(0xFFFCA5A5) else Color(0xFF86EFAC)
                                )
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = "Close tab",
                                    tint = Color(0xFF94A3B8),
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clickable {
                                            viewModel.closeTab(tab.id)
                                            if (state.tabs.size <= 1) onClose()
                                        }
                                )
                            }
                        }
                    }
                }
                HorizontalDivider(color = Color(0xFF1E293B))
            }

            // Console output
            SelectionContainer(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    items(
                        items = activeTab?.lines.orEmpty(),
                        key = { it.id }
                    ) { line ->
                        val styled = remember(line.raw) { buildAnsiAnnotatedString(line.raw) }
                        Text(
                            text = styled,
                            fontFamily = FontFamily.Monospace,
                            fontSize = state.fontSizeSp.sp,
                            lineHeight = (state.fontSizeSp * 1.38f).sp,
                            color = Color(0xFFE2E8F0)
                        )
                    }
                }
            }

            // Tab completion suggestions
            if (state.completions.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(consoleBar)
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    state.completions.forEach { candidate ->
                        AssistChip(
                            onClick = {
                                val lastSpace = commandInput.lastIndexOf(' ')
                                commandInput = if (lastSpace >= 0) {
                                    commandInput.substring(0, lastSpace + 1) + candidate
                                } else {
                                    candidate
                                }
                                viewModel.clearCompletions()
                            },
                            label = { Text(candidate, fontFamily = FontFamily.Monospace, fontSize = 11.sp) }
                        )
                    }
                }
            }

            HorizontalDivider(color = Color(0xFF1E293B))

            // Extra-keys toolbar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(consoleBar)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                ExtraKey("Ctrl+C", accent = true) { viewModel.sendInterrupt() }
                ExtraKey("TAB") { viewModel.requestCompletions(commandInput) }
                ExtraKey("↑") {
                    val hist = activeTab?.history.orEmpty()
                    if (hist.isNotEmpty()) {
                        val next = if (historyCursor < 0) hist.lastIndex else (historyCursor - 1).coerceAtLeast(0)
                        historyCursor = next
                        commandInput = hist[next]
                    }
                }
                ExtraKey("↓") {
                    val hist = activeTab?.history.orEmpty()
                    if (historyCursor >= 0) {
                        val next = historyCursor + 1
                        if (next >= hist.size) {
                            historyCursor = -1
                            commandInput = ""
                        } else {
                            historyCursor = next
                            commandInput = hist[next]
                        }
                    }
                }
                ExtraKey("/") { commandInput += "/" }
                ExtraKey("-") { commandInput += "-" }
                ExtraKey("|") { commandInput += " | " }
                ExtraKey("~") { commandInput += "~" }
                ExtraKey("ls -la") { viewModel.sendCommand("ls -la") }
                ExtraKey("pwd") { viewModel.sendCommand("pwd") }
                ExtraKey("clear") { viewModel.clearActive() }
            }

            // Command prompt input bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0F172A))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (activeTab?.isRoot == true) "#" else "$",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = if (activeTab?.isRoot == true) Color(0xFFF87171) else Color(0xFF4ADE80)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (commandInput.isEmpty()) {
                        Text(
                            text = "Enter shell command...",
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.5.sp,
                            color = Color(0xFF64748B)
                        )
                    }
                    BasicTextField(
                        value = commandInput,
                        onValueChange = { commandInput = it },
                        singleLine = true,
                        textStyle = TextStyle(
                            color = Color(0xFFF8FAFC),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.5.sp
                        ),
                        cursorBrush = SolidColor(Color(0xFF38BDF8)),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(onSend = { submitCurrent() }),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                IconButton(onClick = { submitCurrent() }, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.AutoMirrored.Filled.Send,
                        contentDescription = "Run",
                        tint = Color(0xFF38BDF8),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ExtraKey(label: String, accent: Boolean = false, onClick: () -> Unit) {
    Surface(
        color = if (accent) Color(0xFFEF4444).copy(alpha = 0.22f) else Color(0xFF1E293B),
        shape = RoundedCornerShape(7.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(7.dp))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = if (accent) Color(0xFFFCA5A5) else Color(0xFFCBD5E1),
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
        )
    }
}

private fun buildAnsiAnnotatedString(raw: String): AnnotatedString {
    val spans = AnsiParser.parse(raw)
    if (spans.isEmpty()) return AnnotatedString("")
    return buildAnnotatedString {
        for (span in spans) {
            val start = length
            append(span.text)
            val style = SpanStyle(
                color = span.fgColorHex?.let { Color(it) } ?: Color.Unspecified,
                background = span.bgColorHex?.let { Color(it) } ?: Color.Unspecified,
                fontWeight = if (span.bold) FontWeight.Bold else null,
                textDecoration = if (span.underline) TextDecoration.Underline else null
            )
            addStyle(style, start, length)
        }
    }
}
