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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatIndentDecrease
import androidx.compose.material.icons.automirrored.filled.FormatIndentIncrease
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.FileCopy
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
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
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.arcpane.files.editor.text.LineEnding
import dev.arcpane.files.editor.text.SupportedEncoding
import dev.arcpane.files.editor.text.SyntaxHighlighter
import dev.arcpane.files.editor.text.SyntaxLanguage
import dev.arcpane.files.editor.text.TextBlockOperations
import dev.arcpane.files.editor.text.TokenType
import dev.arcpane.files.ui.explorer.ExplorerLogic
import dev.arcpane.files.ui.i18n.LocalArcStrings

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TextEditorScreen(
    fileUri: String?,
    forceReadOnly: Boolean,
    initialFontSize: Float,
    initialWordWrap: Boolean,
    onFontSizeChanged: (Float) -> Unit,
    onWordWrapChanged: (Boolean) -> Unit,
    onClose: () -> Unit,
    viewModel: TextEditorViewModel
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val strings = LocalArcStrings.current
    val tab = state.activeTab
    val snackbarHostState = remember { SnackbarHostState() }
    val clipboard = LocalClipboardManager.current
    val vScroll = rememberScrollState()
    val hScroll = rememberScrollState()

    var showOverflow by remember { mutableStateOf(false) }
    var showEncodingDialog by remember { mutableStateOf(false) }
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showGoToLineDialog by remember { mutableStateOf(false) }
    var pendingCloseTabId by remember { mutableStateOf<String?>(null) }

    val dark = isSystemInDarkTheme() || MaterialTheme.colorScheme.background.red < 0.2f

    LaunchedEffect(fileUri) {
        if (!fileUri.isNullOrBlank()) {
            viewModel.openOrFocusFile(fileUri, forceReadOnly, initialFontSize, initialWordWrap)
        }
    }

    LaunchedEffect(state.message, state.error) {
        val msg = state.error ?: state.message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearMessage()
    }

    // Back returns to Explorer while preserving open editor tabs!
    BackHandler { onClose() }

    val visualTransformation = remember(tab?.language, tab?.matches, tab?.currentMatchIdx, dark) {
        val lang = tab?.language ?: SyntaxLanguage.PLAIN
        val matches = tab?.matches.orEmpty()
        val activeMatch = tab?.currentMatchIdx ?: -1
        SyntaxVisualTransformation(lang, matches, activeMatch, dark)
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.backToExplorer)
                    }
                },
                title = {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = tab?.fileName ?: strings.textEditorTitle,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (tab?.isDirty == true) {
                                Text(" *", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                            }
                            if (tab?.isReadOnly == true) {
                                Text(
                                    " [RO]",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        if (tab != null) {
                            Text(
                                text = "${tab.schemeLabel} • ${tab.encoding.charsetName} • ${tab.lineEnding.label} • ${ExplorerLogic.formatSize(tab.totalBytes)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.undo() },
                        enabled = tab?.canUndo == true && tab.isReadOnly == false
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = strings.undo)
                    }
                    IconButton(
                        onClick = { viewModel.redo() },
                        enabled = tab?.canRedo == true && tab.isReadOnly == false
                    ) {
                        Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = strings.redo)
                    }
                    IconButton(onClick = { viewModel.toggleSearchBar() }) {
                        Icon(Icons.Filled.Search, contentDescription = strings.findReplace)
                    }
                    IconButton(
                        onClick = { viewModel.saveActiveTab() },
                        enabled = tab != null && !tab.isReadOnly && !tab.isSaving
                    ) {
                        Icon(Icons.Filled.Save, contentDescription = strings.save)
                    }
                    Box {
                        IconButton(onClick = { showOverflow = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = strings.more)
                        }
                        DropdownMenu(expanded = showOverflow, onDismissRequest = { showOverflow = false }) {
                            DropdownMenuItem(
                                text = { Text(strings.goToLineEllipsis) },
                                onClick = { showOverflow = false; showGoToLineDialog = true }
                            )
                            DropdownMenuItem(
                                text = { Text(strings.encodingMenu(tab?.encoding?.charsetName ?: "UTF-8")) },
                                onClick = { showOverflow = false; showEncodingDialog = true }
                            )
                            DropdownMenuItem(
                                text = {
                                    val next = if (tab?.lineEnding == LineEnding.LF) LineEnding.CRLF else LineEnding.LF
                                    Text(strings.lineEndingMenu(next.label))
                                },
                                onClick = {
                                    showOverflow = false
                                    val next = if (tab?.lineEnding == LineEnding.LF) LineEnding.CRLF else LineEnding.LF
                                    viewModel.changeLineEnding(next)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(strings.syntaxMenu(tab?.language?.label ?: "Plain")) },
                                onClick = { showOverflow = false; showLanguageDialog = true }
                            )
                            DropdownMenuItem(
                                text = { Text(if (state.wordWrap) strings.wordWrapOn else strings.wordWrapOff) },
                                onClick = {
                                    showOverflow = false
                                    val next = !state.wordWrap
                                    viewModel.toggleWordWrap()
                                    onWordWrapChanged(next)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(strings.fontSizePlus) },
                                onClick = {
                                    viewModel.adjustFontSize(1f)
                                    onFontSizeChanged((state.fontSizeSp + 1f).coerceIn(9f, 26f))
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(strings.fontSizeMinus) },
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
                .imePadding()
        ) {
            // Multi-Tab Strip
            if (state.tabs.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    state.tabs.forEach { t ->
                        val active = t.tabId == tab?.tabId
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (active) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surface,
                            tonalElevation = if (active) 2.dp else 0.dp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { viewModel.selectTab(t.tabId) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = buildString {
                                        append(t.fileName)
                                        if (t.isDirty) append(" •")
                                    },
                                    fontSize = 11.5.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (active) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = strings.closeTab,
                                    modifier = Modifier
                                        .size(14.dp)
                                        .clickable {
                                            if (t.isDirty) {
                                                pendingCloseTabId = t.tabId
                                            } else {
                                                viewModel.closeTab(t.tabId)
                                                if (state.tabs.size <= 1) onClose()
                                            }
                                        },
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                HorizontalDivider(thickness = 0.5.dp)
            }

            // Large-file Chunk Pager Bar
            if (tab != null && tab.chunkCount > 1) {
                Surface(color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = { viewModel.switchChunk(tab.chunkIndex - 1) },
                            enabled = tab.chunkIndex > 0,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Filled.ChevronLeft, contentDescription = strings.prevChunk, modifier = Modifier.size(18.dp))
                        }
                        Text(
                            text = strings.chunkStatus(tab.chunkIndex + 1, tab.chunkCount, tab.chunkFirstLine, tab.chunkLastLine, tab.totalLines),
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace
                        )
                        IconButton(
                            onClick = { viewModel.switchChunk(tab.chunkIndex + 1) },
                            enabled = tab.chunkIndex < tab.chunkCount - 1,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(Icons.Filled.ChevronRight, contentDescription = strings.nextChunk, modifier = Modifier.size(18.dp))
                        }
                    }
                }
                HorizontalDivider(thickness = 0.5.dp)
            }

            AnimatedVisibility(visible = state.showSearchBar) {
                SearchReplaceBar(
                    query = state.searchQuery,
                    replace = state.replaceQuery,
                    caseSensitive = state.caseSensitive,
                    useRegex = state.useRegex,
                    matchCount = tab?.matches?.size ?: 0,
                    currentMatch = tab?.currentMatchIdx ?: -1,
                    isReadOnly = tab?.isReadOnly ?: true,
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

            when {
                tab == null -> {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text(strings.noFileOpen, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                tab.isLoading -> {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                else -> {
                    val monoStyle = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = state.fontSizeSp.sp,
                        lineHeight = (state.fontSizeSp * 1.48f).sp,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    val lineCount = remember(tab.value.text) {
                        tab.value.text.count { it == '\n' } + 1
                    }
                    val gutterText = remember(tab.chunkFirstLine, lineCount) {
                        buildString {
                            for (i in 0 until lineCount) {
                                if (i > 0) append('\n')
                                append(tab.chunkFirstLine + i)
                            }
                        }
                    }
                    val gutterWidth = remember(tab.chunkLastLine, lineCount) {
                        val digits = maxOf(tab.chunkLastLine, tab.chunkFirstLine + lineCount).toString().length
                        (digits * 9 + 14).dp
                    }

                    // Continuous cross-line BasicTextField with synchronized line-number gutter
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(vScroll)
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(vertical = 6.dp)
                    ) {
                        Text(
                            text = gutterText,
                            style = monoStyle.copy(
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            ),
                            textAlign = TextAlign.End,
                            modifier = Modifier
                                .width(gutterWidth)
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f))
                                .padding(end = 6.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Box(
                            modifier = if (state.wordWrap) {
                                Modifier.weight(1f).padding(end = 10.dp)
                            } else {
                                Modifier.weight(1f).horizontalScroll(hScroll).padding(end = 24.dp)
                            }
                        ) {
                            BasicTextField(
                                value = tab.value,
                                onValueChange = { viewModel.updateTextFieldValue(it) },
                                textStyle = monoStyle,
                                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                visualTransformation = visualTransformation,
                                modifier = if (state.wordWrap) Modifier.fillMaxWidth() else Modifier.widthIn(min = 900.dp)
                            )
                        }
                    }

                    // Bottom block-editing & cursor status bar
                    val cursorPos = remember(tab.value.text, tab.value.selection, tab.chunkFirstLine) {
                        TextBlockOperations.cursorLineAndColumn(
                            tab.value.text,
                            tab.value.selection.end,
                            tab.chunkFirstLine
                        )
                    }
                    val selLen = kotlin.math.abs(tab.value.selection.end - tab.value.selection.start)

                    Surface(tonalElevation = 4.dp, modifier = Modifier.fillMaxWidth()) {
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 6.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                EditorBarBtn(Icons.Filled.SelectAll, strings.editorLines) { viewModel.selectFullLines() }
                                EditorBarBtn(Icons.Filled.ContentCopy, strings.editorCopy) {
                                    val lo = minOf(tab.value.selection.start, tab.value.selection.end).coerceIn(0, tab.value.text.length)
                                    val hi = maxOf(tab.value.selection.start, tab.value.selection.end).coerceIn(0, tab.value.text.length)
                                    if (hi > lo) {
                                        clipboard.setText(AnnotatedString(tab.value.text.substring(lo, hi)))
                                    }
                                }
                                EditorBarBtn(Icons.Filled.ContentCut, strings.editorCut, enabled = !tab.isReadOnly && selLen > 0) {
                                    val lo = minOf(tab.value.selection.start, tab.value.selection.end).coerceIn(0, tab.value.text.length)
                                    val hi = maxOf(tab.value.selection.start, tab.value.selection.end).coerceIn(0, tab.value.text.length)
                                    if (hi > lo) {
                                        clipboard.setText(AnnotatedString(tab.value.text.substring(lo, hi)))
                                        viewModel.replaceSelection("")
                                    }
                                }
                                EditorBarBtn(Icons.Filled.ContentPaste, strings.editorPaste, enabled = !tab.isReadOnly) {
                                    val clip = clipboard.getText()?.text ?: return@EditorBarBtn
                                    viewModel.replaceSelection(clip)
                                }
                                EditorBarBtn(Icons.Filled.FileCopy, strings.editorDup, enabled = !tab.isReadOnly) {
                                    viewModel.duplicateSelectedLines()
                                }
                                EditorBarBtn(Icons.AutoMirrored.Filled.FormatIndentIncrease, strings.editorIndent, enabled = !tab.isReadOnly) {
                                    viewModel.indentSelectedLines()
                                }
                                EditorBarBtn(Icons.AutoMirrored.Filled.FormatIndentDecrease, strings.editorOutdent, enabled = !tab.isReadOnly) {
                                    viewModel.outdentSelectedLines()
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                                    .padding(horizontal = 10.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = strings.editorLnCol(cursorPos.lineOneBased, cursorPos.columnOneBased) +
                                        if (selLen > 0) strings.editorSelCount(selLen) else "",
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = tab.language.label,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEncodingDialog && tab != null) {
        AlertDialog(
            onDismissRequest = { showEncodingDialog = false },
            title = { Text(strings.selectEncodingTitle) },
            text = {
                Column {
                    SupportedEncoding.entries.forEach { enc ->
                        TextButton(
                            onClick = { viewModel.changeEncoding(enc); showEncodingDialog = false },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (enc == tab.encoding) "● ${enc.displayName}" else enc.displayName, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showEncodingDialog = false }) { Text(strings.close) } }
        )
    }

    if (showLanguageDialog && tab != null) {
        AlertDialog(
            onDismissRequest = { showLanguageDialog = false },
            title = { Text(strings.syntaxHighlightingTitle) },
            text = {
                Column {
                    SyntaxLanguage.entries.forEach { lang ->
                        TextButton(
                            onClick = { viewModel.changeLanguage(lang); showLanguageDialog = false },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (lang == tab.language) "● ${lang.label}" else lang.label, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showLanguageDialog = false }) { Text(strings.close) } }
        )
    }

    if (showGoToLineDialog && tab != null) {
        var input by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showGoToLineDialog = false },
            title = { Text(strings.goToLineTitle(tab.totalLines)) },
            text = {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it.filter(Char::isDigit) },
                    label = { Text(strings.lineNumberLabel) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    input.toIntOrNull()?.let { viewModel.requestGoToLine(it) }
                    showGoToLineDialog = false
                }) { Text(strings.jump) }
            },
            dismissButton = { TextButton(onClick = { showGoToLineDialog = false }) { Text(strings.cancel) } }
        )
    }

    pendingCloseTabId?.let { closeId ->
        val closingTab = state.tabs.firstOrNull { it.tabId == closeId }
        AlertDialog(
            onDismissRequest = { pendingCloseTabId = null },
            title = { Text(strings.unsavedChangesTitle) },
            text = { Text(strings.unsavedChangesMsg(closingTab?.fileName.orEmpty())) },
            confirmButton = {
                TextButton(onClick = {
                    pendingCloseTabId = null
                    viewModel.closeTab(closeId)
                    if (state.tabs.size <= 1) onClose()
                }) { Text(strings.discard) }
            },
            dismissButton = {
                TextButton(onClick = { pendingCloseTabId = null }) { Text(strings.cancel) }
            }
        )
    }
}

@Composable
private fun EditorBarBtn(
    icon: ImageVector,
    label: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(
            icon,
            contentDescription = label,
            modifier = Modifier.size(14.dp),
            tint = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
        )
        Text(
            label,
            fontSize = 10.5.sp,
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
        )
    }
}

private class SyntaxVisualTransformation(
    private val language: SyntaxLanguage,
    private val matches: List<TextMatchRange>,
    private val activeMatchIdx: Int,
    private val darkTheme: Boolean
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        if (raw.isEmpty() || (language == SyntaxLanguage.PLAIN && matches.isEmpty())) {
            return TransformedText(text, OffsetMapping.Identity)
        }
        val highlighted = buildAnnotatedString {
            append(raw)
            if (language != SyntaxLanguage.PLAIN && raw.length <= 200_000) {
                var offset = 0
                val lines = raw.split('\n')
                for (line in lines) {
                    val spans = SyntaxHighlighter.tokenizeLine(line, language)
                    for (span in spans) {
                        val s = (offset + span.start).coerceIn(0, raw.length)
                        val e = (offset + span.end).coerceIn(s, raw.length)
                        if (e > s) {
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
                    }
                    offset += line.length + 1
                }
            }
            matches.forEachIndexed { idx, m ->
                val s = m.start.coerceIn(0, raw.length)
                val e = m.end.coerceIn(s, raw.length)
                if (e > s) {
                    addStyle(
                        SpanStyle(
                            background = if (idx == activeMatchIdx) Color(0xFFF97316).copy(alpha = 0.65f)
                            else Color(0xFFFBBF24).copy(alpha = 0.35f),
                            color = Color.Black
                        ),
                        s,
                        e
                    )
                }
            }
        }
        return TransformedText(highlighted, OffsetMapping.Identity)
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
    val strings = LocalArcStrings.current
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
                placeholder = { Text(strings.findPlaceholder) },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = if (matchCount == 0) "0/0" else "${currentMatch + 1}/$matchCount",
                style = MaterialTheme.typography.labelSmall
            )
            IconButton(onClick = onPrev, enabled = matchCount > 0, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Filled.KeyboardArrowUp, contentDescription = strings.previous)
            }
            IconButton(onClick = onNext, enabled = matchCount > 0, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Filled.KeyboardArrowDown, contentDescription = strings.next)
            }
            IconButton(onClick = onClose, modifier = Modifier.size(32.dp)) {
                Icon(Icons.Filled.Close, contentDescription = strings.close)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(
                value = replace,
                onValueChange = onReplaceChange,
                placeholder = { Text(strings.replacePlaceholder) },
                singleLine = true,
                enabled = !isReadOnly,
                modifier = Modifier.weight(1f)
            )
            FilterChip(selected = caseSensitive, onClick = onToggleCase, label = { Text("Aa") })
            FilterChip(selected = useRegex, onClick = onToggleRegex, label = { Text(".*") })
            Spacer(modifier = Modifier.width(2.dp))
            TextButton(onClick = onReplaceOne, enabled = !isReadOnly && matchCount > 0) { Text(strings.replaceOne) }
            TextButton(onClick = onReplaceAll, enabled = !isReadOnly && matchCount > 0) { Text(strings.replaceAll) }
        }
        HorizontalDivider()
    }
}
