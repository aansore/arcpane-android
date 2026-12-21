package dev.arcpane.files.ui.editor

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.arcpane.files.editor.hex.HexDocumentEngine
import dev.arcpane.files.ui.i18n.LocalArcStrings
import org.koin.androidx.compose.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HexEditorScreen(
    fileUri: String,
    forceReadOnly: Boolean,
    onClose: () -> Unit,
    viewModel: HexEditorViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val strings = LocalArcStrings.current
    val listState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }
    val hScroll = rememberScrollState()

    var showGoToDialog by remember { mutableStateOf(false) }
    var showSearchDialog by remember { mutableStateOf(false) }
    var showUnsavedDialog by remember { mutableStateOf(false) }
    var useAsciiInput by remember { mutableStateOf(false) }

    LaunchedEffect(fileUri) {
        viewModel.openFile(fileUri, forceReadOnly)
    }

    LaunchedEffect(state.message, state.error) {
        val msg = state.error ?: state.message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearMessage()
    }

    LaunchedEffect(state.scrollToRowRequest) {
        val row = state.scrollToRowRequest ?: return@LaunchedEffect
        listState.animateScrollToItem(row.coerceAtLeast(0))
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
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = strings.back)
                    }
                },
                title = {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = state.fileName.ifEmpty { strings.hexEditorTitle },
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1
                            )
                            if (state.isDirty) {
                                Text(
                                    text = " •${state.dirtyByteCount}",
                                    color = MaterialTheme.colorScheme.primary,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                            if (state.isReadOnly) {
                                Text(
                                    text = " [RO]",
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                        Text(
                            text = "${state.schemeLabel} • ${state.fileLength} B • ${state.bytesPerRow}B/row",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    TextButton(onClick = { viewModel.toggleBytesPerRow() }) {
                        Text("${state.bytesPerRow}B")
                    }
                    IconButton(onClick = { viewModel.undo() }, enabled = state.canUndo && !state.isReadOnly) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = strings.undo)
                    }
                    IconButton(onClick = { viewModel.redo() }, enabled = state.canRedo && !state.isReadOnly) {
                        Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = strings.redo)
                    }
                    IconButton(onClick = { showGoToDialog = true }) {
                        Icon(Icons.Filled.MyLocation, contentDescription = strings.goToOffset)
                    }
                    IconButton(onClick = { showSearchDialog = true }) {
                        Icon(Icons.Filled.Search, contentDescription = strings.search)
                    }
                    IconButton(
                        onClick = { viewModel.save() },
                        enabled = !state.isReadOnly && !state.isSaving
                    ) {
                        Icon(Icons.Filled.Save, contentDescription = strings.save)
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
            if (state.isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                val rowCount = remember(state.fileLength, state.bytesPerRow) {
                    if (state.fileLength <= 0L) 0
                    else ((state.fileLength + state.bytesPerRow - 1) / state.bytesPerRow).toInt()
                }

                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(hScroll)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "OFFSET  ",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(72.dp)
                    )
                    for (col in 0 until state.bytesPerRow) {
                        Text(
                            text = "%02X".format(col),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.width(24.dp)
                        )
                        if (col == 7 && state.bytesPerRow == 16) {
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "ASCII",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                HorizontalDivider()

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .horizontalScroll(hScroll)
                ) {
                    items(count = rowCount, key = { it }) { rowIdx ->
                        val rowOffset = rowIdx.toLong() * state.bytesPerRow
                        val bytes = remember(rowIdx, state.bytesPerRow, state.revision) {
                            viewModel.readRow(rowIdx, state.bytesPerRow)
                        }
                        Row(
                            modifier = Modifier
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "%08X".format(rowOffset),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.5.sp,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.85f),
                                modifier = Modifier.width(72.dp)
                            )

                            for (col in 0 until state.bytesPerRow) {
                                val cellOffset = rowOffset + col
                                if (col < bytes.size) {
                                    val value = bytes[col].toInt() and 0xFF
                                    val isSelected = state.selectedOffset == cellOffset
                                    val isDirtyCell = viewModel.isOffsetDirty(cellOffset)
                                    val bg = when {
                                        isSelected -> MaterialTheme.colorScheme.primary
                                        isDirtyCell -> Color(0xFFF59E0B).copy(alpha = 0.30f)
                                        else -> Color.Transparent
                                    }
                                    val fg = when {
                                        isSelected -> MaterialTheme.colorScheme.onPrimary
                                        isDirtyCell -> Color(0xFFF59E0B)
                                        value == 0 -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                        else -> MaterialTheme.colorScheme.onSurface
                                    }
                                    Text(
                                        text = "%02X".format(value),
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.5.sp,
                                        color = fg,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier
                                            .width(24.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(bg)
                                            .clickable { viewModel.selectOffset(cellOffset) }
                                    )
                                } else {
                                    Spacer(modifier = Modifier.width(24.dp))
                                }
                                if (col == 7 && state.bytesPerRow == 16) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                }
                            }

                            Spacer(modifier = Modifier.width(10.dp))

                            Row {
                                for (col in bytes.indices) {
                                    val cellOffset = rowOffset + col
                                    val isSelected = state.selectedOffset == cellOffset
                                    val isDirtyCell = viewModel.isOffsetDirty(cellOffset)
                                    val ch = HexDocumentEngine.formatAsciiByte(bytes[col])
                                    Text(
                                        text = ch.toString(),
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.5.sp,
                                        color = when {
                                            isSelected -> MaterialTheme.colorScheme.onPrimary
                                            isDirtyCell -> Color(0xFFF59E0B)
                                            ch == '.' -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                            else -> MaterialTheme.colorScheme.onSurface
                                        },
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(
                                                if (isSelected) MaterialTheme.colorScheme.primary
                                                else Color.Transparent
                                            )
                                            .clickable { viewModel.selectOffset(cellOffset) }
                                    )
                                }
                            }
                        }
                    }
                }

                // Bottom inspector + Hex/ASCII editor bar
                val selOffset = state.selectedOffset
                val selByte = state.selectedByte
                if (selOffset != null && selByte != null) {
                    Surface(tonalElevation = 4.dp, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "0x%08X (%d)  HEX:%02X  U8:%d  BIN:%s".format(
                                        selOffset,
                                        selOffset,
                                        selByte,
                                        selByte,
                                        selByte.toString(2).padStart(8, '0')
                                    ),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (!state.isReadOnly) {
                                    TextButton(onClick = { useAsciiInput = !useAsciiInput }) {
                                        Text(if (useAsciiInput) strings.hexPad else strings.asciiInput)
                                    }
                                }
                            }

                            if (!state.isReadOnly) {
                                if (useAsciiInput) {
                                    var asciiBuf by remember { mutableStateOf("") }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = asciiBuf,
                                            onValueChange = { next ->
                                                if (next.isNotEmpty()) {
                                                    val ch = next.last()
                                                    viewModel.inputAsciiChar(ch)
                                                    asciiBuf = ""
                                                }
                                            },
                                            placeholder = { Text(strings.asciiInputPlaceholder) },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                } else {
                                    val digits = "0123456789ABCDEF"
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        for (i in 0..7) {
                                            HexKey(digits[i]) { viewModel.inputHexNibble(i) }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        for (i in 8..15) {
                                            HexKey(digits[i]) { viewModel.inputHexNibble(i) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showGoToDialog) {
        var input by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showGoToDialog = false },
            title = { Text(strings.goToOffsetTitle) },
            text = {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = { Text(strings.goToOffsetPlaceholder) },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = { viewModel.goToOffset(input); showGoToDialog = false }) { Text(strings.jump) }
            },
            dismissButton = {
                TextButton(onClick = { showGoToDialog = false }) { Text(strings.cancel) }
            }
        )
    }

    if (showSearchDialog) {
        var tab by remember { mutableIntStateOf(0) }
        var query by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSearchDialog = false },
            title = { Text(strings.searchBinaryTitle) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TabRow(selectedTabIndex = tab) {
                        Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Hex") })
                        Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("ASCII") })
                    }
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text(if (tab == 0) "e.g. 4D 5A 90" else "e.g. ELF") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (tab == 0) viewModel.searchHex(query) else viewModel.searchAscii(query)
                    showSearchDialog = false
                }) { Text(strings.findNext) }
            },
            dismissButton = {
                TextButton(onClick = { showSearchDialog = false }) { Text(strings.cancel) }
            }
        )
    }

    if (showUnsavedDialog) {
        AlertDialog(
            onDismissRequest = { showUnsavedDialog = false },
            title = { Text(strings.unsavedBinaryTitle) },
            text = { Text(strings.unsavedBinaryMsg(state.dirtyByteCount, state.fileName)) },
            confirmButton = {
                TextButton(onClick = { showUnsavedDialog = false; onClose() }) { Text(strings.discard) }
            },
            dismissButton = {
                TextButton(onClick = { showUnsavedDialog = false }) { Text(strings.keepEditing) }
            }
        )
    }
}

@Composable
private fun HexKey(label: Char, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .width(38.dp)
            .height(34.dp)
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label.toString(),
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                fontSize = 13.sp
            )
        }
    }
}
