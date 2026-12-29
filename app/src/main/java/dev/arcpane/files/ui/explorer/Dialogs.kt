package dev.arcpane.files.ui.explorer

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DataObject
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import dev.arcpane.files.data.DefaultOpenRule
import dev.arcpane.files.data.DefaultOpenTargetType
import dev.arcpane.files.data.ExternalMimeCategory
import dev.arcpane.files.data.ResolvedExternalApp
import dev.arcpane.files.transfer.ConflictAction
import dev.arcpane.files.transfer.ConflictDecision
import dev.arcpane.files.transfer.ConflictRequest
import dev.arcpane.files.ui.i18n.LocalArcStrings
import dev.arcpane.files.vfs.FileNode
import dev.arcpane.files.vfs.MediaKind
import dev.arcpane.files.vfs.MimeTypeResolver
import dev.arcpane.files.vfs.archive.ZipCompressionPreset
import dev.arcpane.files.vfs.remote.ConnectionTestResult
import dev.arcpane.files.vfs.remote.HostKeyPromptRequest
import dev.arcpane.files.vfs.remote.RemoteConnection
import dev.arcpane.files.vfs.remote.RemoteProtocol
import dev.arcpane.files.vfs.remote.SmbShareInfo
import dev.arcpane.files.vfs.remote.SshHostKey
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

private val DialogShape = RoundedCornerShape(22.dp)

@Composable
fun TextInputDialog(
    title: String,
    initialValue: String = "",
    label: String? = null,
    confirmLabel: String? = null,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalArcStrings.current
    var value by remember { mutableStateOf(initialValue) }
    AlertDialog(
        shape = DialogShape,
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = value,
                onValueChange = { value = it },
                label = { Text(label ?: strings.nameLabel) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(value) }, enabled = value.isNotBlank()) {
                Text(confirmLabel ?: strings.ok)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}

@Composable
fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String? = null,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalArcStrings.current
    AlertDialog(
        shape = DialogShape,
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(confirmLabel ?: strings.ok) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}

@Composable
fun ConflictDialog(
    request: ConflictRequest,
    onDecision: (ConflictDecision) -> Unit
) {
    val strings = LocalArcStrings.current
    var applyAll by remember { mutableStateOf(false) }
    AlertDialog(
        shape = DialogShape,
        onDismissRequest = { onDecision(ConflictDecision(ConflictAction.SKIP, applyAll)) },
        title = { Text(strings.conflictTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(strings.conflictMessage(request.fileName))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = applyAll, onCheckedChange = { applyAll = it })
                    Text(strings.conflictApplyAll)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TextButton(onClick = { onDecision(ConflictDecision(ConflictAction.OVERWRITE, applyAll)) }) {
                        Text(strings.conflictOverwrite)
                    }
                    TextButton(onClick = { onDecision(ConflictDecision(ConflictAction.SKIP, applyAll)) }) {
                        Text(strings.conflictSkip)
                    }
                    TextButton(onClick = { onDecision(ConflictDecision(ConflictAction.AUTO_RENAME, applyAll)) }) {
                        Text(strings.conflictRename)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onDecision(ConflictDecision(ConflictAction.CANCEL, applyToAll = true)) }) {
                Text(strings.conflictCancelAll)
            }
        }
    )
}

@Composable
fun HostKeyVerificationDialog(
    request: HostKeyPromptRequest,
    onDecision: (accept: Boolean) -> Unit
) {
    val strings = LocalArcStrings.current
    val mismatch = request.isMismatch
    AlertDialog(
        shape = DialogShape,
        onDismissRequest = { onDecision(false) },
        icon = if (mismatch) {
            { Icon(Icons.Filled.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error) }
        } else null,
        title = {
            Text(
                text = if (mismatch) strings.hostKeyMismatchTitle else strings.hostKeyTrustTitle,
                color = if (mismatch) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (mismatch) {
                        strings.hostKeyMismatchMsg(request.host, request.port)
                    } else {
                        strings.hostKeyTrustMsg(request.host, request.port)
                    },
                    style = MaterialTheme.typography.bodySmall
                )
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(strings.hostKeyTypeLabel(request.keyType), style = MaterialTheme.typography.labelSmall)
                        Text("SHA256:\n${request.fingerprintSha256}", style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
                        Text("MD5: ${request.fingerprintMd5}", style = MaterialTheme.typography.labelSmall, fontFamily = FontFamily.Monospace)
                    }
                }
                request.existingTrusted?.let { old ->
                    Text(
                        text = "${strings.hostKeyPrevTrusted}\n${old.fingerprintSha256}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onDecision(true) }) {
                Text(
                    text = if (mismatch) strings.hostKeyAcceptNew else strings.hostKeyTrustSave,
                    color = if (mismatch) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                )
            }
        },
        dismissButton = {
            TextButton(onClick = { onDecision(false) }) { Text(strings.reject) }
        }
    )
}

@Composable
fun KnownHostsDialog(
    keys: List<SshHostKey>,
    onRemove: (host: String, port: Int) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalArcStrings.current
    AlertDialog(
        shape = DialogShape,
        onDismissRequest = onDismiss,
        title = { Text(strings.knownHostsTitle(keys.size)) },
        text = {
            if (keys.isEmpty()) {
                Text(strings.knownHostsEmpty, style = MaterialTheme.typography.bodySmall)
            } else {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    keys.forEach { key ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${key.hostId} · ${key.keyType}", fontWeight = FontWeight.Medium, fontSize = 12.sp)
                                    Text(key.fingerprintSha256, fontFamily = FontFamily.Monospace, fontSize = 9.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(onClick = { onRemove(key.host, key.port) }) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = strings.remove)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (keys.isNotEmpty()) {
                TextButton(onClick = onClearAll) { Text(strings.clearAll, color = MaterialTheme.colorScheme.error) }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.close) }
        }
    )
}

@Composable
fun PropertiesDialog(
    node: FileNode,
    calculatedSize: Long?,
    onDismiss: () -> Unit
) {
    val strings = LocalArcStrings.current
    val dateFormat = remember { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US) }
    AlertDialog(
        shape = DialogShape,
        onDismissRequest = onDismiss,
        title = { Text(strings.propertiesTitle) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PropRow(strings.propName, node.name)
                PropRow(strings.propProtocol, node.scheme.displayLabel)
                PropRow(strings.propPath, node.path)
                PropRow(strings.propType, if (node.isDirectory) strings.propDirectory else node.mimeType)
                PropRow(
                    strings.propSize,
                    when {
                        calculatedSize != null -> "${ExplorerLogic.formatSize(calculatedSize)} ($calculatedSize B)"
                        node.isDirectory -> strings.propCalculating
                        else -> ExplorerLogic.formatSize(node.size)
                    }
                )
                if (node.lastModified > 0L) {
                    PropRow(strings.propModified, dateFormat.format(Date(node.lastModified)))
                }
                node.permissionsDisplay?.let {
                    PropRow(strings.propPermissions, "$it (${node.octalPermissions ?: ""})")
                }
                if (node.uid != null || node.gid != null) {
                    PropRow(strings.propOwner, "UID ${node.uid ?: "?"} : GID ${node.gid ?: "?"}")
                }
                node.symlinkTarget?.let {
                    PropRow(strings.propSymlink, it)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(strings.close) }
        }
    )
}

@Composable
private fun PropRow(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        Text(value, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
    }
}

@Composable
fun ChmodDialog(
    node: FileNode,
    onApply: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalArcStrings.current
    var mode by remember { mutableIntStateOf(node.unixMode ?: if (node.isDirectory) 0x1ED else 0x1A4) }

    AlertDialog(
        shape = DialogShape,
        onDismissRequest = onDismiss,
        title = { Text(strings.chmodTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = strings.chmodOctalLabel(node.name, "%04o".format(mode and 0xFFF)),
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.primary
                )
                PermRow(strings.permOwner, mode, 0x100, 0x80, 0x40) { mode = it }
                PermRow(strings.permGroup, mode, 0x20, 0x10, 0x8) { mode = it }
                PermRow(strings.permOthers, mode, 0x4, 0x2, 0x1) { mode = it }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    BitCheck("SUID", (mode and 0x800) != 0) { mode = mode xor 0x800 }
                    BitCheck("SGID", (mode and 0x400) != 0) { mode = mode xor 0x400 }
                    BitCheck("Sticky", (mode and 0x200) != 0) { mode = mode xor 0x200 }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onApply(mode and 0xFFF) }) { Text(strings.apply) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}

@Composable
private fun PermRow(label: String, mode: Int, rBit: Int, wBit: Int, xBit: Int, onUpdate: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, modifier = Modifier.width(54.dp), style = MaterialTheme.typography.bodySmall)
        BitCheck("R", (mode and rBit) != 0) { onUpdate(mode xor rBit) }
        BitCheck("W", (mode and wBit) != 0) { onUpdate(mode xor wBit) }
        BitCheck("X", (mode and xBit) != 0) { onUpdate(mode xor xBit) }
    }
}

@Composable
private fun BitCheck(label: String, checked: Boolean, onToggle: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = { onToggle() })
        Text(label, style = MaterialTheme.typography.bodySmall)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun OpenWithSheet(
    node: FileNode,
    resolvedApps: List<ResolvedExternalApp>,
    currentDefault: DefaultOpenRule?,
    onOpenBuiltIn: (targetType: DefaultOpenTargetType, saveAsDefault: Boolean) -> Unit,
    onOpenExternalApp: (app: ResolvedExternalApp, saveAsDefault: Boolean) -> Unit,
    onOpenExternalCategory: (category: ExternalMimeCategory, saveAsDefault: Boolean) -> Unit,
    onClearDefault: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalArcStrings.current
    val context = LocalContext.current
    val mediaKind = MimeTypeResolver.mediaKind(node)
    val ext = node.extension
    var setAsDefault by remember(node.uri) { mutableStateOf(false) }

    val (headerIcon, headerTint) = when {
        mediaKind == MediaKind.IMAGE -> Icons.Filled.Image to Color(0xFF38BDF8)
        mediaKind == MediaKind.VIDEO -> Icons.Filled.VideoFile to Color(0xFFF97316)
        mediaKind == MediaKind.AUDIO -> Icons.Filled.AudioFile to Color(0xFFFB7185)
        node.extension == "apk" -> Icons.Filled.Android to Color(0xFF34D399)
        MimeTypeResolver.isLikelyText(node) -> Icons.Filled.Description to Color(0xFF60A5FA)
        else -> Icons.AutoMirrored.Filled.InsertDriveFile to MaterialTheme.colorScheme.primary
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // File header card
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(headerTint.copy(alpha = 0.16f))
                        .border(0.9.dp, headerTint.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                ) {
                    Icon(headerIcon, contentDescription = null, tint = headerTint, modifier = Modifier.size(24.dp))
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = node.name,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = strings.openWithSheetSubtitle(
                            ExplorerLogic.formatSize(node.size),
                            node.mimeType
                        ),
                        fontSize = 10.5.sp,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Current default rule pill
            if (currentDefault != null && ext.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                    border = BorderStroke(0.9.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = strings.openWithCurrentDefault(
                                currentDefault.appLabel ?: currentDefault.targetType.name
                            ),
                            fontSize = 11.5.sp,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = strings.openWithClearDefault,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(onClick = onClearDefault)
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            // "Always open .ext files with selected app" toggle
            if (ext.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(0.9.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { setAsDefault = !setAsDefault }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = strings.openWithSetDefault(ext),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = setAsDefault,
                            onCheckedChange = { setAsDefault = it },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = MaterialTheme.colorScheme.primary,
                                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceContainerHigh
                            )
                        )
                    }
                }
            }

            // Built-in Tools section
            Text(
                text = strings.openWithBuiltInSection,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                if (mediaKind != null) {
                    val (mediaLabel, mediaIcon, mediaTint) = when (mediaKind) {
                        MediaKind.IMAGE -> Triple(strings.builtInImageViewer, Icons.Filled.Image, Color(0xFF38BDF8))
                        MediaKind.VIDEO -> Triple(strings.builtInVideoPlayer, Icons.Filled.VideoFile, Color(0xFFF97316))
                        MediaKind.AUDIO -> Triple(strings.builtInAudioPlayer, Icons.Filled.AudioFile, Color(0xFFFB7185))
                    }
                    OpenWithTargetCard(
                        icon = mediaIcon,
                        tint = mediaTint,
                        title = mediaLabel,
                        subtitle = "ArcPane",
                        isDefault = currentDefault?.targetType == DefaultOpenTargetType.BUILT_IN_MEDIA,
                        defaultBadge = strings.openWithDefaultBadge,
                        onClick = { onOpenBuiltIn(DefaultOpenTargetType.BUILT_IN_MEDIA, setAsDefault) }
                    )
                }
                OpenWithTargetCard(
                    icon = Icons.Filled.Code,
                    tint = Color(0xFF2DD4BF),
                    title = strings.builtInTextEditor,
                    subtitle = "ArcPane",
                    isDefault = currentDefault?.targetType == DefaultOpenTargetType.BUILT_IN_TEXT,
                    defaultBadge = strings.openWithDefaultBadge,
                    onClick = { onOpenBuiltIn(DefaultOpenTargetType.BUILT_IN_TEXT, setAsDefault) }
                )
                OpenWithTargetCard(
                    icon = Icons.Filled.DataObject,
                    tint = Color(0xFF818CF8),
                    title = strings.builtInHexEditor,
                    subtitle = "ArcPane",
                    isDefault = currentDefault?.targetType == DefaultOpenTargetType.BUILT_IN_HEX,
                    defaultBadge = strings.openWithDefaultBadge,
                    onClick = { onOpenBuiltIn(DefaultOpenTargetType.BUILT_IN_HEX, setAsDefault) }
                )
            }

            // Installed External Apps section
            Text(
                text = strings.openWithInstalledAppsSection,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
            if (resolvedApps.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = strings.openWithNoAppsFound,
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    resolvedApps.forEach { app ->
                        val appIconBitmap = remember(app.packageName) {
                            runCatching {
                                context.packageManager.getApplicationIcon(app.packageName)
                                    .toBitmap(96, 96)
                                    .asImageBitmap()
                            }.getOrNull()
                        }
                        val isAppDefault = currentDefault?.targetType == DefaultOpenTargetType.EXTERNAL_APP &&
                            currentDefault.packageName == app.packageName &&
                            (currentDefault.activityName == null || currentDefault.activityName == app.activityName)
                        OpenWithTargetCard(
                            iconBitmap = appIconBitmap,
                            icon = Icons.AutoMirrored.Filled.OpenInNew,
                            tint = MaterialTheme.colorScheme.secondary,
                            title = app.label,
                            subtitle = app.packageName,
                            isDefault = isAppDefault,
                            defaultBadge = strings.openWithDefaultBadge,
                            onClick = { onOpenExternalApp(app, setAsDefault) }
                        )
                    }
                }
            }

            HorizontalDivider(thickness = 0.6.dp, color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

            // Open via System Chooser by MIME category
            Text(
                text = strings.openWithByTypeSection,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                ExternalMimeCategory.entries.forEach { cat ->
                    val isCatDefault = currentDefault?.targetType == DefaultOpenTargetType.EXTERNAL_CATEGORY &&
                        currentDefault.mimeCategory == cat
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (isCatDefault) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                        else MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(
                            0.9.dp,
                            if (isCatDefault) MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)
                            else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable { onOpenExternalCategory(cat, setAsDefault) }
                    ) {
                        Text(
                            text = strings.externalCategoryLabel(cat),
                            fontSize = 11.sp,
                            fontWeight = if (isCatDefault) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isCatDefault) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
    }
}

@Composable
private fun OpenWithTargetCard(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String,
    isDefault: Boolean,
    defaultBadge: String,
    onClick: () -> Unit,
    iconBitmap: ImageBitmap? = null
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (isDefault) MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)
        else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            0.9.dp,
            if (isDefault) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
            else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            if (iconBitmap != null) {
                Image(
                    bitmap = iconBitmap,
                    contentDescription = title,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(8.dp))
                )
            } else {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .background(tint.copy(alpha = 0.15f))
                ) {
                    Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(19.dp))
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (isDefault) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                    border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.55f))
                ) {
                    Text(
                        text = defaultBadge,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun DefaultOpenRulesDialog(
    rules: Map<String, DefaultOpenRule>,
    onRemove: (String) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalArcStrings.current
    val sorted = remember(rules) { rules.values.sortedBy { it.extension } }
    AlertDialog(
        shape = DialogShape,
        onDismissRequest = onDismiss,
        title = { Text(strings.defaultHandlersTitle) },
        text = {
            if (sorted.isEmpty()) {
                Text(strings.defaultHandlersEmpty, style = MaterialTheme.typography.bodySmall)
            } else {
                Column(
                    modifier = Modifier
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    sorted.forEach { rule ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                                ) {
                                    Text(
                                        text = ".${rule.extension}",
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = rule.appLabel ?: rule.targetType.name,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    rule.packageName?.let { pkg ->
                                        Text(
                                            text = pkg,
                                            fontSize = 9.5.sp,
                                            fontFamily = FontFamily.Monospace,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                IconButton(onClick = { onRemove(rule.extension) }, modifier = Modifier.size(30.dp)) {
                                    Icon(Icons.Filled.DeleteOutline, contentDescription = strings.remove, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (sorted.isNotEmpty()) {
                TextButton(onClick = onClearAll) {
                    Text(strings.clearAll, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.close) }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CompressZipDialog(
    defaultName: String,
    onConfirm: (name: String, preset: ZipCompressionPreset, password: String?) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalArcStrings.current
    var name by remember { mutableStateOf(defaultName) }
    var preset by remember { mutableStateOf(ZipCompressionPreset.NORMAL) }
    var password by remember { mutableStateOf("") }

    AlertDialog(
        shape = DialogShape,
        onDismissRequest = onDismiss,
        title = { Text(strings.compressZipTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(strings.archiveNameLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(strings.compressionLevel, style = MaterialTheme.typography.labelSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    ZipCompressionPreset.entries.forEach { p ->
                        val label = strings.zipPresetLabel(p)
                        AssistChip(
                            onClick = { preset = p },
                            label = {
                                Text(if (p == preset) "● $label" else label, style = MaterialTheme.typography.labelSmall)
                            }
                        )
                    }
                }
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it },
                    label = { Text(strings.zipPasswordOptional) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name.trim(), preset, password.ifBlank { null }) },
                enabled = name.isNotBlank()
            ) { Text(strings.createZip) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}

@Composable
fun PasswordPromptDialog(
    title: String,
    onSubmit: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalArcStrings.current
    var password by remember { mutableStateOf("") }
    AlertDialog(
        shape = DialogShape,
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text(strings.archivePasswordLabel) },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(onClick = { onSubmit(password) }) { Text(strings.unlock) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RemoteConnectionDialog(
    existing: RemoteConnection?,
    importedPrivateKey: String?,
    discoveredShares: List<SmbShareInfo>,
    isDiscoveringShares: Boolean,
    shareDiscoveryError: String?,
    onDiscoverShares: (RemoteConnection) -> Unit,
    onPickKeyFile: () -> Unit,
    onTest: (RemoteConnection) -> Unit,
    isTesting: Boolean,
    testResult: ConnectionTestResult?,
    onSave: (RemoteConnection) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalArcStrings.current
    var protocol by remember { mutableStateOf(existing?.protocol ?: RemoteProtocol.SFTP) }
    var protocolMenuExpanded by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var host by remember { mutableStateOf(existing?.host ?: "") }
    var portText by remember { mutableStateOf((existing?.port ?: protocol.defaultPort).toString()) }
    var username by remember { mutableStateOf(existing?.username ?: "") }
    var password by remember { mutableStateOf(existing?.password ?: "") }
    var domain by remember { mutableStateOf(existing?.domain ?: "") }
    var share by remember { mutableStateOf(existing?.share ?: "") }
    var initialPath by remember { mutableStateOf(existing?.initialPath ?: "/") }
    var passiveMode by remember { mutableStateOf(existing?.passiveMode ?: true) }
    var anonymous by remember { mutableStateOf(existing?.anonymous ?: false) }
    var charset by remember { mutableStateOf(existing?.charset ?: "UTF-8") }
    var privateKeyPem by remember(existing, importedPrivateKey) {
        mutableStateOf(importedPrivateKey ?: existing?.privateKeyPem ?: "")
    }
    var passphrase by remember { mutableStateOf(existing?.passphrase ?: "") }

    fun buildConnection(): RemoteConnection {
        return RemoteConnection(
            id = existing?.id ?: UUID.randomUUID().toString(),
            name = name.ifBlank { "${protocol.label} $host" },
            protocol = protocol,
            host = host.trim(),
            port = portText.toIntOrNull() ?: protocol.defaultPort,
            username = username.trim(),
            password = password,
            domain = domain.trim(),
            share = share.trim(),
            passiveMode = passiveMode,
            charset = charset.ifBlank { "UTF-8" },
            anonymous = anonymous,
            privateKeyPem = privateKeyPem,
            passphrase = passphrase,
            initialPath = initialPath.ifBlank { "/" }
        )
    }

    AlertDialog(
        shape = DialogShape,
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) strings.remoteNewTitle else strings.remoteEditTitle) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ExposedDropdownMenuBox(
                    expanded = protocolMenuExpanded,
                    onExpandedChange = { protocolMenuExpanded = !protocolMenuExpanded }
                ) {
                    OutlinedTextField(
                        value = protocol.label,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(strings.remoteProtocol) },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = protocolMenuExpanded) },
                        modifier = Modifier
                            .menuAnchor(MenuAnchorType.PrimaryNotEditable)
                            .fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = protocolMenuExpanded,
                        onDismissRequest = { protocolMenuExpanded = false }
                    ) {
                        RemoteProtocol.entries.forEach { proto ->
                            DropdownMenuItem(
                                text = { Text(proto.label) },
                                onClick = {
                                    protocol = proto
                                    if (existing == null) portText = proto.defaultPort.toString()
                                    protocolMenuExpanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text(strings.remoteDisplayName) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text(strings.remoteHostIp) }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(
                        value = portText,
                        onValueChange = { portText = it.filter(Char::isDigit) },
                        label = { Text(strings.remotePort) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.width(84.dp)
                    )
                }

                if (protocol == RemoteProtocol.FTP || protocol == RemoteProtocol.FTPS || protocol == RemoteProtocol.SMB) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text(if (protocol == RemoteProtocol.SMB) strings.remoteGuestAnonymous else strings.remoteAnonymousLogin)
                        Switch(checked = anonymous, onCheckedChange = { anonymous = it })
                    }
                }

                if (!anonymous || protocol == RemoteProtocol.SFTP) {
                    OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text(strings.remoteUsername) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(strings.remotePassword) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (protocol == RemoteProtocol.SMB) {
                    OutlinedTextField(value = domain, onValueChange = { domain = it }, label = { Text(strings.remoteDomainOptional) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = share,
                            onValueChange = { share = it },
                            label = { Text(strings.remoteShareLabel) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(
                            onClick = { onDiscoverShares(buildConnection()) },
                            enabled = host.isNotBlank() && !isDiscoveringShares
                        ) {
                            Text(if (isDiscoveringShares) "..." else strings.remoteDiscover)
                        }
                    }
                    if (discoveredShares.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            discoveredShares.forEach { info ->
                                AssistChip(
                                    onClick = { share = info.name },
                                    label = { Text(if (share == info.name) "● ${info.name}" else info.name, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    } else if (shareDiscoveryError != null) {
                        Text(shareDiscoveryError, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                }

                if (protocol == RemoteProtocol.FTP || protocol == RemoteProtocol.FTPS) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text(strings.remotePassiveMode)
                        Switch(checked = passiveMode, onCheckedChange = { passiveMode = it })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AssistChip(onClick = { charset = "UTF-8" }, label = { Text(if (charset == "UTF-8") "● UTF-8" else "UTF-8") })
                        AssistChip(onClick = { charset = "GBK" }, label = { Text(if (charset == "GBK") "● GBK" else "GBK") })
                    }
                }

                if (protocol == RemoteProtocol.SFTP) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        Text(strings.remotePrivateKeyTitle, style = MaterialTheme.typography.labelSmall)
                        TextButton(onClick = onPickKeyFile) { Text(strings.remoteImportFile) }
                    }
                    OutlinedTextField(
                        value = privateKeyPem,
                        onValueChange = { privateKeyPem = it },
                        label = { Text(strings.remotePemKeyOptional) },
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (privateKeyPem.isNotBlank()) {
                        OutlinedTextField(
                            value = passphrase,
                            onValueChange = { passphrase = it },
                            label = { Text(strings.remotePassphraseOptional) },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                OutlinedTextField(value = initialPath, onValueChange = { initialPath = it }, label = { Text(strings.remoteInitialPath) }, singleLine = true, modifier = Modifier.fillMaxWidth())

                if (isTesting) {
                    Text(strings.remoteTesting, style = MaterialTheme.typography.bodySmall)
                } else if (testResult != null) {
                    Text(
                        text = testResult.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (testResult.success) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = { onTest(buildConnection()) },
                    enabled = host.isNotBlank() && !isTesting
                ) { Text(strings.test) }
                TextButton(
                    onClick = { onSave(buildConnection()) },
                    enabled = host.isNotBlank()
                ) { Text(strings.save) }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(strings.cancel) }
        }
    )
}
