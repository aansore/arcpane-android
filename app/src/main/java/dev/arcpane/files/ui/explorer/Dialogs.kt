package dev.arcpane.files.ui.explorer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.arcpane.files.data.ExternalMimeCategory
import dev.arcpane.files.transfer.ConflictAction
import dev.arcpane.files.transfer.ConflictDecision
import dev.arcpane.files.transfer.ConflictRequest
import dev.arcpane.files.ui.i18n.LocalArcStrings
import dev.arcpane.files.vfs.FileNode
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

@Composable
fun OpenWithDialog(
    node: FileNode,
    onOpenBuiltInMedia: (() -> Unit)? = null,
    onOpenTextEditor: () -> Unit,
    onOpenHexEditor: () -> Unit,
    onOpenExternal: (ExternalMimeCategory) -> Unit,
    onDismiss: () -> Unit
) {
    val strings = LocalArcStrings.current
    val mediaKind = dev.arcpane.files.vfs.MimeTypeResolver.mediaKind(node)
    AlertDialog(
        shape = DialogShape,
        onDismissRequest = onDismiss,
        title = { Text(strings.openWithTitle(node.name)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (onOpenBuiltInMedia != null && mediaKind != null) {
                    val mediaLabel = when (mediaKind) {
                        dev.arcpane.files.vfs.MediaKind.IMAGE -> strings.builtInImageViewer
                        dev.arcpane.files.vfs.MediaKind.VIDEO -> strings.builtInVideoPlayer
                        dev.arcpane.files.vfs.MediaKind.AUDIO -> strings.builtInAudioPlayer
                    }
                    TextButton(onClick = onOpenBuiltInMedia, modifier = Modifier.fillMaxWidth()) {
                        Text(mediaLabel, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold, modifier = Modifier.fillMaxWidth())
                    }
                }
                TextButton(onClick = onOpenTextEditor, modifier = Modifier.fillMaxWidth()) {
                    Text(strings.builtInTextEditor, modifier = Modifier.fillMaxWidth())
                }
                TextButton(onClick = onOpenHexEditor, modifier = Modifier.fillMaxWidth()) {
                    Text(strings.builtInHexEditor, modifier = Modifier.fillMaxWidth())
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(strings.externalApp, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                ExternalMimeCategory.entries.forEach { cat ->
                    TextButton(onClick = { onOpenExternal(cat) }, modifier = Modifier.fillMaxWidth()) {
                        Text(strings.externalCategoryLabel(cat), modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        },
        confirmButton = {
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
