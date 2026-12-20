package dev.arcpane.files.ui.editor

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.arcpane.files.editor.text.LineEnding
import dev.arcpane.files.editor.text.SupportedEncoding
import dev.arcpane.files.editor.text.SyntaxHighlighter
import dev.arcpane.files.editor.text.SyntaxLanguage
import dev.arcpane.files.editor.text.TextMatch
import dev.arcpane.files.editor.text.TokenType
import org.koin.androidx.compose.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TextEditorScreen(
    fileUri: String,
    forceReadOnly: Boolean,
    initialFontSize: Float,
    initialWordWrap: Boolean,
    onFontSizeChanged: (Float) -> Unit,
    onWordWrapChanged: (Boolean) -> Unit,
    onClose: () -> Unit,
    viewModel: TextEditorViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    val horizontalScroll = rememberScrollState()

    var showOverflow by remember { mutableStateOf(false) }
    var showEncodingDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showGoToLineDialog by remember { mutableStateOf(false) }
    var showUnsavedDialog by remember { mutableStateOf(false) }

    val dark = isSystemInDarkTheme() || MaterialTheme.colorScheme.background.red < 0.2f

    LaunchedEffect(fileUri) {
        viewModel.openFile(fileUri, forceReadOnly, initialFontSize, initialWordWrap)
    }

    LaunchedEffect(state.message, state.error) {
        val msg = state.error ?: state.message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearMessage()
    }

    LaunchedEffect(state.scrollToLineRequest) {
        val target = state.scrollToLineRequest ?: return@LaunchedEffect
        if (target in state.lines.indices) {
            listState.animateScrollToItem(target)
        }
        viewModel.clearScrollRequest()
    }

    val handleBack = {
        if (state.isDirty) showUnsavedDialog = true else onClose()
    }

    BackHandler { handleBack() }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = handleBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = state.fileName.ifEmpty { "Text Editor" },
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1
                            )
                            if (state.isDirty) {
                                Text(
                                    text = " *",
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (state.isReadOnly) {
                                Text(
                                    text = " [RO]",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        Text(
                            text = "${state.schemeLabel} • ${state.encoding.charsetName} • ${state.lineEnding.label} • ${state.language.label}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.undo() }, enabled = state.canUndo && !state.isReadOnly) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "Undo")
                    }
                    IconButton(onClick = { viewModel.redo() }, enabled = state.canRedo && !state.isReadOnly) {
                        Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "Redo")
                    }
                    IconButton(onClick = { viewModel.toggleSearchBar() }) {
                        Icon(Icons.Filled.Search, contentDescription = "Find & Replace")
                    }
                    IconButton(
                        onClick = { viewModel.save() },
                        enabled = !state.isReadOnly && !state.isSaving
                    ) {
                        Icon(Icons.Filled.Save, contentDescription = "Save")
                    }
                    Box {
                        IconButton(onClick = { showOverflow = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "More")
                        }
                        DropdownMenu(expanded = showOverflow, onDismissRequest = { showOverflow = false }) {
                            DropdownMenuItem(
                                text = { Text("Go to line...") },
                                onClick = { showOverflow = false; showGoToLineDialog = true }
                            )
                            DropdownMenuItem(
                                text = { Text("Encoding (${state.encoding.charsetName})") },
                                onClick = { showOverflow = false; showEncodingDialog = true }
                            )
                            DropdownMenuItem(
                                text = {
                                    val next = if (state.lineEnding == LineEnding.LF) LineEnding.CRLF else LineEnding.LF
                                    Text("Switch line ending to ${next.label}")
                                },
                                onClick = {
                                    showOverflow = false
                                    val next = if (state.lineEnding == LineEnding.LF) LineEnding.CRLF else LineEnding.LF
                                    viewModel.changeLineEnding(next)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Syntax (${state.language.label})") },
                                onClick = { showOverflow = false; showLanguageDialog = true }
                            )
                            DropdownMenuItem(
                                text = { Text(if (state.wordWrap) "Word Wrap: ON" else "Word Wrap: OFF") },
                                onClick = {
                                    showOverflow = false
                                    val next = !state.wordWrap
                                    viewModel.toggleWordWrap()
                                    onWordWrapChanged(next)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Font size +") },
                                onClick = {
                                    viewModel.adjustFontSize(1f)
                                    onFontSizeChanged((state.fontSizeSp + 1f).coerceIn(9f, 26f))
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Font size -") },
                                onClick = {
                                    viewModel.adjustFontSize(-1f)
                                    onFontSizeChanged((state.fontSizeSp - 1f).coerceIn(9f, 26f))
                                }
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
        ) {
            AnimatedVisibility(visible = state.showSearchBar) {
                SearchReplaceBar(
                    query = state.searchQuery,
                    replace = state.replaceQuery,
                    caseSensitive = state.caseSensitive,
                    useRegex = state.useRegex,
                    matchCount = state.matches.size,
                    currentMatch = state.currentMatchIdx,
                    isReadOnly = state.isReadOnly,
                    onQueryChange = { viewModel.updateSearchParams(query = it) },
                    onReplaceChange = { viewModel.updateSearchParams(replace = it) },
                    onToggleCase = { viewModel.updateSearchParams(caseSensitive = !state.caseSensitive) },
                    onToggleRegex = { viewModel.updateSearchParams(useRegex = !state.useRegex) },
                    onPrev = { viewModel.jumpPrevMatch() },
                    onNext = { viewModel.jumpNextMatch() },
                    onReplaceOne = { viewModel.replaceCurrent() },
                    onReplaceAll = { viewModel.replaceAll() },
                    onClose = { viewModel.toggleSearchBar() }
                )
            }

            if (state.isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                val matchesByLine = remember(state.matches) {
                    state.matches.groupBy { it.lineIndex }
                }
                val gutterWidthDp = remember(state.lines.size) {
                    val digits = state.lines.size.coerceAtLeast(1).toString().length
                    (digits * 9 + 18).dp
                }
                val editorContentModifier = if (state.wordWrap) {
                    Modifier.fillMaxSize()
                } else {
                    Modifier
                        .fillMaxSize()
                        .horizontalScroll(horizontalScroll)
                }

                val monoStyle = TextStyle(
                    fontFamily = FontFamily.Monospace,
                    fontSize = state.fontSizeSp.sp,
                    lineHeight = (state.fontSizeSp * 1.45f).sp,
                    color = MaterialTheme.colorScheme.onSurface
                )

                LazyColumn(
                    state = listState,
                    modifier = editorContentModifier
                ) {
                    itemsIndexed(
                        items = state.lines,
                        key = { idx, _ -> idx }
                    ) { lineIdx, lineText ->
                        val isActive = state.activeLineIndex == lineIdx && !state.isReadOnly
                        val lineMatches = matchesByLine[lineIdx].orEmpty()
                        val rowBg = when {
                            isActive -> MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
                            lineMatches.isNotEmpty() -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.10f)
                            else -> Color.Transparent
                        }

                        Row(
                            modifier = Modifier
                                .then(if (state.wordWrap) Modifier.fillMaxWidth() else Modifier.widthIn(min = 900.dp))
                                .background(rowBg)
                                .clickable(enabled = !state.isReadOnly) { viewModel.selectLine(lineIdx) }
                                .padding(vertical = 1.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                text = "${lineIdx + 1}",
                                modifier = Modifier
                                    .width(gutterWidthDp)
                                    .padding(end = 8.dp),
                                textAlign = TextAlign.End,
                                style = monoStyle.copy(
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                    fontSize = (state.fontSizeSp - 1.5f).coerceAtLeast(9f).sp
                                )
                            )

                            if (isActive) {
                                BasicTextField(
                                    value = lineText,
                                    onValueChange = { viewModel.updateLine(lineIdx, it) },
                                    textStyle = monoStyle,
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    modifier = Modifier.weight(1f, fill = state.wordWrap)
                                )
                                IconButton(
                                    onClick = { viewModel.insertLineBelow(lineIdx) },
                                    modifier = Modifier.size(22.dp)
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = "Insert line", modifier = Modifier.size(16.dp))
                                }
                                IconButton(
                                    onClick = { viewModel.deleteLine(lineIdx) },
                                    modifier = Modifier.size(22.dp)
                                ) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = "Delete line", modifier = Modifier.size(16.dp))
                                }
                            } else {
                                val highlighted = remember(lineText, state.language, lineMatches, dark) {
                                    buildHighlightedLine(lineText, state.language, lineMatches, dark)
                                }
                                Text(
                                    text = if (lineText.isEmpty()) AnnotatedString(" ") else highlighted,
                                    style = monoStyle,
                                    softWrap = state.wordWrap,
                                    modifier = Modifier.padding(end = 16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEncodingDialog) {
        AlertDialog(
            onDismissRequest = { showEncodingDialog = false },
            title = { Text("Select Encoding") },
            text = {
                Column {
                    SupportedEncoding.entries.forEach { enc ->
                        TextButton(
                            onClick = {
                                viewModel.changeEncoding(enc)
                                showEncodingDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (enc == state.encoding) "• ${enc.displayName}" else enc.displayName,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showEncodingDialog = false }) { Text("Close") }
            }
        )
    }

    if (showLanguageDialog) {
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            title = { Text("Syntax Highlighting") },
            text = {
                Column {
                    SyntaxLanguage.entries.forEach { lang ->
                        TextButton(
                            onClick = {
                                viewModel.changeLanguage(lang)
                                showLanguageDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (lang == state.language) "• ${lang.label}" else lang.label,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLanguageDialog = false }) { Text("Close") }
            }
        )
    }

    if (showGoToLineDialog) {
        var input by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showGoToLineDialog = false },
            title = { Text("Go to line (1–${state.lines.size})") },
            text = {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it.filter(Char::isDigit) },
                    label = { Text("Line number") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    input.toIntOrNull()?.let { viewModel.requestGoToLine(it) }
                    showGoToLineDialog = false
                }) { Text("Jump") }
            },
            dismissButton = {
                TextButton(onClick = { showGoToLineDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showUnsavedDialog) {
        AlertDialog(
            onDismissRequest = { showUnsavedDialog = false },
            title = { Text("Unsaved changes") },
            text = { Text("Discard unsaved edits to ${state.fileName}?") },
            confirmButton = {
                TextButton(onClick = { showUnsavedDialog = false; onClose() }) { Text("Discard") }
            },
            dismissButton = {
                TextButton(onClick = { showUnsavedDialog = false }) { Text("Keep Editing") }
            }
        )
    }
}

@Composable
private fun SearchReplaceBar(
    query: String,
    replace: String,
    caseSensitive: Boolean,
    useRegex: Boolean,
    matchCount: Int,
    currentMatch: Int,
    isReadOnly: Boolean,
    onQueryChange: (String) -> Unit,
    onReplaceChange: (String) -> Unit,
    onToggleCase: () -> Unit,
    onToggleRegex: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onReplaceOne: () -> Unit,
    onReplaceAll: () -> Unit,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                placeholder = { Text("Find") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = if (matchCount == 0) "0/0" else "${currentMatch + 1}/$matchCount",
                style = MaterialTheme.typography.labelSmall
            )
            IconButton(onClick = onPrev, enabled = matchCount > 0, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Previous")
            }
            IconButton(onClick = onNext, enabled = matchCount > 0, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Next")
            }
            IconButton(onClick = onClose, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Filled.Close, contentDescription = "Close")
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(
                value = replace,
                onValueChange = onReplaceChange,
                placeholder = { Text("Replace") },
                singleLine = true,
                enabled = !isReadOnly,
                modifier = Modifier.weight(1f)
            )
            FilterChip(selected = caseSensitive, onClick = onToggleCase, label = { Text("Aa") })
            FilterChip(selected = useRegex, onClick = onToggleRegex, label = { Text(".*") })
            Spacer(modifier = Modifier.width(2.dp))
            TextButton(onClick = onReplaceOne, enabled = !isReadOnly && matchCount > 0) { Text("One") }
            TextButton(onClick = onReplaceAll, enabled = !isReadOnly && matchCount > 0) { Text("All") }
        }
        HorizontalDivider()
    }
}

private fun buildHighlightedLine(
    line: String,
    language: SyntaxLanguage,
    matches: List<TextMatch>,
    darkTheme: Boolean
): AnnotatedString {
    val spans = SyntaxHighlighter.tokenizeLine(line, language)
    if (spans.isEmpty() && matches.isEmpty()) return AnnotatedString(line)
    return buildAnnotatedString {
        append(line)
        for (span in spans) {
            val s = span.start.coerceIn(0, line.length)
            val e = span.end.coerceIn(s, line.length)
            if (e <= s) continue
            val color = when (span.type) {
                TokenType.KEYWORD -> if (darkTheme) Color(0xFF38BDF8) else Color(0xFF0369A1)
                TokenType.STRING -> if (darkTheme) Color(0xFF86EFAC) else Color(0xFF15803D)
                TokenType.NUMBER -> if (darkTheme) Color(0xFFFBBF24) else Color(0xFFB45309)
                TokenType.COMMENT -> if (darkTheme) Color(0xFF64748B) else Color(0xFF6B7280)
                TokenType.TAG -> if (darkTheme) Color(0xFF2DD4BF) else Color(0xFF0F766E)
                TokenType.KEY -> if (darkTheme) Color(0xFFC084FC) else Color(0xFF7E22CE)
                TokenType.VARIABLE -> if (darkTheme) Color(0xFFFB923C) else Color(0xFFC2410C)
                TokenType.HEADING -> if (darkTheme) Color(0xFF60A5FA) else Color(0xFF1D4ED8)
            }
            addStyle(SpanStyle(color = color), s, e)
        }
        for (m in matches) {
            val s = m.startCol.coerceIn(0, line.length)
            val e = m.endCol.coerceIn(s, line.length)
            if (e > s) {
                addStyle(
                    SpanStyle(
                        background = Color(0xFFF59E0B).copy(alpha = 0.45f),
                        color = Color.Black
                    ),
                    s,
                    e
                )
            }
        }
    }
}
