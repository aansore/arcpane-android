package dev.arcpane.files.ui.i18n

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import dev.arcpane.files.data.AppLanguage
import dev.arcpane.files.data.ExternalMimeCategory
import dev.arcpane.files.data.SortField
import dev.arcpane.files.data.ThemeMode
import dev.arcpane.files.transfer.TransferStatus
import dev.arcpane.files.vfs.archive.ZipCompressionPreset
import java.util.Locale

@Immutable
interface ArcStrings {
    val isChinese: Boolean
    val ok: String
    val cancel: String
    val close: String
    val save: String
    val delete: String
    val rename: String
    val create: String
    val apply: String
    val back: String
    val more: String
    val reset: String
    val done: String
    val remove: String
    val edit: String
    val clearAll: String
    val reject: String
    val discard: String
    val keepEditing: String
    val jump: String
    val unlock: String
    val test: String
    val grant: String
    val refresh: String
    val sort: String
    val actions: String
    val up: String
    val selected: String
    val menu: String
    val modeDual: String
    val modeSingle: String
    val openEditorTabs: String
    val terminal: String
    val search: String
    val toggleDualSinglePane: String
    val transfers: String
    val storagePermissionBanner: String
    val filterPlaceholder: String
    val closeSearch: String
    val actionCopyToOther: String
    val actionMoveToOther: String
    val actionSync: String
    val actionSwap: String
    val actionNew: String
    val actionSelect: String
    val actionAll: String
    val actionInvert: String
    val actionZip: String
    val actionDel: String
    val newFolder: String
    val newFile: String
    val folderName: String
    val fileName: String
    val deleteSelectedTitle: String
    val deleteSelectedMessage: (Int) -> String
    val renameTitle: (String) -> String
    val selectedCountLabel: (Int) -> String
    val archivePasswordTitle: (String) -> String
    val drawerSubtitle: String
    val storageUsedFormat: (String, String) -> String
    val sectionWorkspace: String
    val internalStorage: String
    val downloads: String
    val localTerminal: String
    val localTerminalRootSubtitle: String
    val localTerminalSubtitle: String
    val sectionRootAccess: String
    val rootMode: String
    val rootGranted: String
    val rootChecking: String
    val rootUnavailable: String
    val rootUnknown: String
    val sectionBookmarks: String
    val pin: String
    val emptyBookmarksHint: String
    val removeBookmark: String
    val sectionRemote: String
    val addConnection: String
    val emptyRemoteHint: String
    val trustedSshHosts: String
    val trustedSshHostsSubtitle: (Int) -> String
    val sectionAppearance: String
    val languageLabel: String
    val langSystem: String
    val langZh: String
    val langEn: String
    val showHiddenFiles: String
    val dynamicColor: String
    val previewSampleFolder: String
    val fontSize: String
    val iconSize: String
    val decreaseFont: String
    val increaseFont: String
    val decreaseIcon: String
    val increaseIcon: String
    val clearExternalCache: String
    val clearExternalCacheSubtitle: String
    val themeSystem: String
    val themeLight: String
    val themeDark: String
    val themeOled: String
    val emptyFolder: String
    val dirFileCount: (Int, Int) -> String
    val sortName: String
    val sortSize: String
    val sortDate: String
    val sortExtension: String
    val ctxSelectToggle: String
    val ctxRangeSelect: String
    val ctxOpenTerminalHere: String
    val ctxOpenTextEditor: String
    val ctxOpenHexEditor: String
    val ctxOpenWith: String
    val ctxExtractOther: String
    val ctxExtractAllHere: String
    val ctxExtractAllOther: String
    val ctxPermissions: String
    val ctxProperties: String
    val nameLabel: String
    val conflictTitle: String
    val conflictMessage: (String) -> String
    val conflictApplyAll: String
    val conflictOverwrite: String
    val conflictSkip: String
    val conflictRename: String
    val conflictCancelAll: String
    val hostKeyMismatchTitle: String
    val hostKeyTrustTitle: String
    val hostKeyMismatchMsg: (String, Int) -> String
    val hostKeyTrustMsg: (String, Int) -> String
    val hostKeyTypeLabel: (String) -> String
    val hostKeyPrevTrusted: String
    val hostKeyAcceptNew: String
    val hostKeyTrustSave: String
    val knownHostsTitle: (Int) -> String
    val knownHostsEmpty: String
    val propertiesTitle: String
    val propName: String
    val propProtocol: String
    val propPath: String
    val propType: String
    val propDirectory: String
    val propSize: String
    val propCalculating: String
    val propModified: String
    val propPermissions: String
    val propOwner: String
    val propSymlink: String
    val chmodTitle: String
    val chmodOctalLabel: (String, String) -> String
    val permOwner: String
    val permGroup: String
    val permOthers: String
    val openWithTitle: (String) -> String
    val builtInTextEditor: String
    val builtInHexEditor: String
    val externalApp: String
    val extAuto: String
    val extText: String
    val extImage: String
    val extAudio: String
    val extVideo: String
    val extOther: String
    val compressZipTitle: String
    val archiveNameLabel: String
    val compressionLevel: String
    val zipStore: String
    val zipFast: String
    val zipNormal: String
    val zipMaximum: String
    val zipPasswordOptional: String
    val createZip: String
    val archivePasswordLabel: String
    val remoteNewTitle: String
    val remoteEditTitle: String
    val remoteProtocol: String
    val remoteDisplayName: String
    val remoteHostIp: String
    val remotePort: String
    val remoteGuestAnonymous: String
    val remoteAnonymousLogin: String
    val remoteUsername: String
    val remotePassword: String
    val remoteDomainOptional: String
    val remoteShareLabel: String
    val remoteDiscover: String
    val remotePassiveMode: String
    val remotePrivateKeyTitle: String
    val remoteImportFile: String
    val remotePemKeyOptional: String
    val remotePassphraseOptional: String
    val remoteInitialPath: String
    val remoteTesting: String
    val transfersTitle: (Int) -> String
    val clearFinished: String
    val noTransferTasks: String
    val transferLeftCount: (Int) -> String
    val statusQueued: String
    val statusRunning: String
    val statusCompleted: String
    val statusFailed: String
    val statusCancelled: String
    val taskZipTitle: (String) -> String
    val taskExtractTitle: (String) -> String
    val taskExtractItemsTitle: (Int) -> String
    val textEditorTitle: String
    val backToExplorer: String
    val undo: String
    val redo: String
    val findReplace: String
    val goToLineEllipsis: String
    val encodingMenu: (String) -> String
    val lineEndingMenu: (String) -> String
    val syntaxMenu: (String) -> String
    val wordWrapOn: String
    val wordWrapOff: String
    val fontSizePlus: String
    val fontSizeMinus: String
    val closeTab: String
    val prevChunk: String
    val nextChunk: String
    val chunkStatus: (Int, Int, Int, Int, Int) -> String
    val noFileOpen: String
    val editorLines: String
    val editorCopy: String
    val editorCut: String
    val editorPaste: String
    val editorDup: String
    val editorIndent: String
    val editorOutdent: String
    val editorLnCol: (Int, Int) -> String
    val editorSelCount: (Int) -> String
    val selectEncodingTitle: String
    val syntaxHighlightingTitle: String
    val goToLineTitle: (Int) -> String
    val lineNumberLabel: String
    val unsavedChangesTitle: String
    val unsavedChangesMsg: (String) -> String
    val findPlaceholder: String
    val replacePlaceholder: String
    val previous: String
    val next: String
    val replaceOne: String
    val replaceAll: String
    val hexEditorTitle: String
    val goToOffset: String
    val hexPad: String
    val asciiInput: String
    val asciiInputPlaceholder: String
    val goToOffsetTitle: String
    val goToOffsetPlaceholder: String
    val searchBinaryTitle: String
    val findNext: String
    val unsavedBinaryTitle: String
    val unsavedBinaryMsg: (Int, String) -> String
    val terminalTitle: String
    val newTab: String
    val newShellSh: String
    val newRootShellSu: String
    val copyOutput: String
    val pasteClipboard: String
    val clearScreen: String
    val restartShell: String
    val forceKill: String
    val sendCtrlC: String
    val cursorStyleLabel: String
    val cursorBlock: String
    val cursorUnderline: String
    val cursorBar: String
    val scrollbackLinesPill: (Int) -> String
    val toastRootEnabled: String
    val toastRootUnavailable: String
    val toastRootDisabled: String
    val toastSyncedOtherPane: String
    val toastSelectItemsFirst: String
    val toastCreateFolderFailed: (String) -> String
    val toastCreateFileFailed: (String) -> String
    val toastRenameFailed: (String) -> String
    val toastChmodUpdated: (String) -> String
    val toastChmodFailed: String
    val toastAlreadyBookmarked: String
    val toastBookmarked: (String) -> String
    val toastConnectionSaved: (String) -> String
    val toastConnectionRemoved: String
    val toastNoSharesFound: String
    val toastShareDiscoveryFailed: (String) -> String
    val toastRemovedKnownHost: (String) -> String
    val toastClearedKnownHosts: String
    val toastClearedCache: (String) -> String
    val toastOpenFailed: (String) -> String
    val errReadDirectory: String
    val errArchivePasswordRequired: String
    val errFailedImportKey: (String) -> String

    // v0.2.2 Midnight Steel & built-in media players
    val storageBarLabel: (String, String, Int) -> String
    val storagePercentUsed: (String) -> String
    val itemCount: (Int) -> String
    val ctxOpenMediaPlayer: String
    val builtInImageViewer: String
    val builtInVideoPlayer: String
    val builtInAudioPlayer: String
    val mediaLoading: String
    val mediaLoadFailed: (String) -> String
    val mediaOpenExternal: String
    val mediaRotate: String
    val mediaInfo: String
    val mediaImageCounter: (Int, Int) -> String
    val mediaZoomHint: String
    val mediaDimensions: String
    val mediaFileSize: String
    val mediaMimeType: String
    val mediaPath: String
    val videoSpeedBoostActive: (String) -> String
    val videoLongPressHint: (String) -> String
    val videoAspectFit: String
    val videoAspectFill: String
    val videoAspectStretch: String
    val videoLockControls: String
    val videoUnlockControls: String
    val videoPlaybackSpeed: String
    val videoLongPressBoostSpeed: String
    val videoLoopOn: String
    val videoLoopOff: String
    val videoBrightness: (Int) -> String
    val videoVolume: (Int) -> String
    val videoRotateScreen: String
    val videoPrev: String
    val videoNext: String
    val videoPlay: String
    val videoPause: String
    val videoSeekForward: String
    val videoSeekBack: String
    val videoEmptySource: String
    val audioNowPlaying: String
    val audioUnknownArtist: String
    val audioUnknownAlbum: String
    val audioPlaylistTitle: (Int) -> String
    val audioRepeatList: String
    val audioRepeatOne: String
    val audioShuffle: String

    // v0.2.3 recursive search, beautified Open With, default open rules, full root access
    val searchingSubdirs: String
    val searchNoResults: String
    val searchResultCount: (Int, Boolean) -> String
    val clearSearch: String
    val builtInMediaPlayerFallback: String
    val openWithSheetSubtitle: (String, String) -> String
    val openWithSetDefault: (String) -> String
    val openWithCurrentDefault: (String) -> String
    val openWithClearDefault: String
    val openWithBuiltInSection: String
    val openWithInstalledAppsSection: String
    val openWithByTypeSection: String
    val openWithNoAppsFound: String
    val openWithDefaultBadge: String
    val defaultHandlersTitle: String
    val defaultHandlersSubtitle: (Int) -> String
    val defaultHandlersEmpty: String
    val toastDefaultSaved: (String, String) -> String
    val toastDefaultCleared: (String) -> String
    val toastAllDefaultsCleared: String

    fun languageLabel(lang: AppLanguage): String = when (lang) {
        AppLanguage.SYSTEM -> langSystem
        AppLanguage.ZH -> langZh
        AppLanguage.EN -> langEn
    }

    fun themeLabel(mode: ThemeMode): String = when (mode) {
        ThemeMode.SYSTEM -> themeSystem
        ThemeMode.LIGHT -> themeLight
        ThemeMode.DARK -> themeDark
        ThemeMode.OLED -> themeOled
    }

    fun sortLabel(field: SortField): String = when (field) {
        SortField.NAME -> sortName
        SortField.SIZE -> sortSize
        SortField.DATE -> sortDate
        SortField.EXTENSION -> sortExtension
    }

    fun externalCategoryLabel(cat: ExternalMimeCategory): String = when (cat) {
        ExternalMimeCategory.AUTO -> extAuto
        ExternalMimeCategory.TEXT -> extText
        ExternalMimeCategory.IMAGE -> extImage
        ExternalMimeCategory.AUDIO -> extAudio
        ExternalMimeCategory.VIDEO -> extVideo
        ExternalMimeCategory.OTHER -> extOther
    }

    fun zipPresetLabel(preset: ZipCompressionPreset): String = when (preset) {
        ZipCompressionPreset.STORE -> zipStore
        ZipCompressionPreset.FAST -> zipFast
        ZipCompressionPreset.NORMAL -> zipNormal
        ZipCompressionPreset.MAXIMUM -> zipMaximum
    }

    fun transferStatusLabel(status: TransferStatus): String = when (status) {
        TransferStatus.QUEUED -> statusQueued
        TransferStatus.RUNNING -> statusRunning
        TransferStatus.COMPLETED -> statusCompleted
        TransferStatus.FAILED -> statusFailed
        TransferStatus.CANCELLED -> statusCancelled
    }

    companion object {
        val english: ArcStrings = EnglishArcStrings
        val chinese: ArcStrings = ChineseArcStrings

        fun resolve(
            language: AppLanguage,
            localeTag: String = Locale.getDefault().toLanguageTag()
        ): ArcStrings {
            return when (language) {
                AppLanguage.ZH -> chinese
                AppLanguage.EN -> english
                AppLanguage.SYSTEM -> {
                    if (localeTag.lowercase(Locale.US).startsWith("zh")) chinese else english
                }
            }
        }
    }
}

@Immutable
private object EnglishArcStrings : ArcStrings {
    override val isChinese: Boolean = false
    override val ok: String = "OK"
    override val cancel: String = "Cancel"
    override val close: String = "Close"
    override val save: String = "Save"
    override val delete: String = "Delete"
    override val rename: String = "Rename"
    override val create: String = "Create"
    override val apply: String = "Apply"
    override val back: String = "Back"
    override val more: String = "More"
    override val reset: String = "Reset"
    override val done: String = "Done"
    override val remove: String = "Remove"
    override val edit: String = "Edit"
    override val clearAll: String = "Clear All"
    override val reject: String = "Reject"
    override val discard: String = "Discard"
    override val keepEditing: String = "Keep Editing"
    override val jump: String = "Jump"
    override val unlock: String = "Unlock"
    override val test: String = "Test"
    override val grant: String = "Grant"
    override val refresh: String = "Refresh"
    override val sort: String = "Sort"
    override val actions: String = "Actions"
    override val up: String = "Up"
    override val selected: String = "Selected"
    override val menu: String = "Menu"
    override val modeDual: String = "DUAL"
    override val modeSingle: String = "SINGLE"
    override val openEditorTabs: String = "Open Editor Tabs"
    override val terminal: String = "Terminal"
    override val search: String = "Search"
    override val toggleDualSinglePane: String = "Toggle Dual/Single Pane"
    override val transfers: String = "Transfers"
    override val storagePermissionBanner: String = "All-files access required to browse local storage"
    override val filterPlaceholder: String = "Search recursively in current folder..."
    override val closeSearch: String = "Close search"
    override val actionCopyToOther: String = "Copy"
    override val actionMoveToOther: String = "Move"
    override val actionSync: String = "Sync"
    override val actionSwap: String = "Swap"
    override val actionNew: String = "New"
    override val actionSelect: String = "Select"
    override val actionAll: String = "All"
    override val actionInvert: String = "Invert"
    override val actionZip: String = "Zip"
    override val actionDel: String = "Del"
    override val newFolder: String = "New Folder"
    override val newFile: String = "New File"
    override val folderName: String = "Folder name"
    override val fileName: String = "Filename"
    override val deleteSelectedTitle: String = "Delete selected"
    override val deleteSelectedMessage: (Int) -> String = { n -> "Permanently delete $n item(s)?" }
    override val renameTitle: (String) -> String = { name -> "Rename '$name'" }
    override val selectedCountLabel: (Int) -> String = { n -> "$n selected" }
    override val archivePasswordTitle: (String) -> String = { name -> "Password for $name" }
    override val drawerSubtitle: String = "Dual-Pane VFS • Root • PTY Terminal"
    override val storageUsedFormat: (String, String) -> String = { used, total -> "$used used of $total" }
    override val sectionWorkspace: String = "Workspace"
    override val internalStorage: String = "Internal Storage"
    override val downloads: String = "Downloads"
    override val localTerminal: String = "Local Terminal"
    override val localTerminalRootSubtitle: String = "Open PTY shell (sh / root#)"
    override val localTerminalSubtitle: String = "Open interactive PTY shell"
    override val sectionRootAccess: String = "Root Access"
    override val rootMode: String = "Root Mode"
    override val rootGranted: String = "Granted (full filesystem access)"
    override val rootChecking: String = "Detecting su..."
    override val rootUnavailable: String = "Not rooted"
    override val rootUnknown: String = "Unknown"
    override val sectionBookmarks: String = "Bookmarks"
    override val pin: String = "Pin"
    override val emptyBookmarksHint: String = "Pin active folder for one-tap access"
    override val removeBookmark: String = "Remove bookmark"
    override val sectionRemote: String = "Remote (FTP / SMB / SFTP)"
    override val addConnection: String = "Add connection"
    override val emptyRemoteHint: String = "Add FTP, FTPS, SMB2/3, or SFTP servers"
    override val trustedSshHosts: String = "Trusted SSH Hosts"
    override val trustedSshHostsSubtitle: (Int) -> String = { n -> "$n pinned TOFU fingerprint(s)" }
    override val sectionAppearance: String = "Appearance & Settings"
    override val languageLabel: String = "Language"
    override val langSystem: String = "System"
    override val langZh: String = "中文"
    override val langEn: String = "English"
    override val showHiddenFiles: String = "Show hidden files"
    override val dynamicColor: String = "Dynamic Color (M3)"
    override val previewSampleFolder: String = "Documents"
    override val fontSize: String = "Font Size"
    override val iconSize: String = "Icon Size"
    override val decreaseFont: String = "Decrease font"
    override val increaseFont: String = "Increase font"
    override val decreaseIcon: String = "Decrease icon"
    override val increaseIcon: String = "Increase icon"
    override val clearExternalCache: String = "Clear external cache"
    override val clearExternalCacheSubtitle: String = "Remove staged remote/archive files"
    override val themeSystem: String = "System"
    override val themeLight: String = "Light"
    override val themeDark: String = "Dark"
    override val themeOled: String = "OLED"
    override val emptyFolder: String = "Empty folder"
    override val dirFileCount: (Int, Int) -> String = { dirs, files -> "$dirs dir · $files file" }
    override val sortName: String = "Name"
    override val sortSize: String = "Size"
    override val sortDate: String = "Date"
    override val sortExtension: String = "Extension"
    override val ctxSelectToggle: String = "Select / Toggle"
    override val ctxRangeSelect: String = "Range select here"
    override val ctxOpenTerminalHere: String = "Open Terminal here"
    override val ctxOpenTextEditor: String = "Open in Text Editor"
    override val ctxOpenHexEditor: String = "Open in Hex Editor"
    override val ctxOpenWith: String = "Open With..."
    override val ctxExtractOther: String = "Extract to other pane"
    override val ctxExtractAllHere: String = "Extract all to current pane"
    override val ctxExtractAllOther: String = "Extract all to other pane"
    override val ctxPermissions: String = "Permissions (chmod)"
    override val ctxProperties: String = "Properties"
    override val nameLabel: String = "Name"
    override val conflictTitle: String = "File already exists"
    override val conflictMessage: (String) -> String = { name -> "'$name' already exists at destination." }
    override val conflictApplyAll: String = "Apply to all remaining conflicts"
    override val conflictOverwrite: String = "Overwrite"
    override val conflictSkip: String = "Skip"
    override val conflictRename: String = "Rename"
    override val conflictCancelAll: String = "Cancel All"
    override val hostKeyMismatchTitle: String = "SSH Host Key Changed!"
    override val hostKeyTrustTitle: String = "Trust SSH Host?"
    override val hostKeyMismatchMsg: (String, Int) -> String = { host, port ->
                "WARNING: The remote host key for $host:$port has CHANGED. This could indicate a man-in-the-middle attack or server reinstall."
            }
    override val hostKeyTrustMsg: (String, Int) -> String = { host, port ->
                "First connection to $host:$port. Verify the fingerprint before trusting (TOFU):"
            }
    override val hostKeyTypeLabel: (String) -> String = { type -> "Key Type: $type" }
    override val hostKeyPrevTrusted: String = "Previously trusted:"
    override val hostKeyAcceptNew: String = "Accept New Key"
    override val hostKeyTrustSave: String = "Trust & Save"
    override val knownHostsTitle: (Int) -> String = { n -> "Trusted SSH Hosts ($n)" }
    override val knownHostsEmpty: String = "No saved SSH host fingerprints yet."
    override val propertiesTitle: String = "Properties"
    override val propName: String = "Name"
    override val propProtocol: String = "Protocol"
    override val propPath: String = "Path"
    override val propType: String = "Type"
    override val propDirectory: String = "Directory"
    override val propSize: String = "Size"
    override val propCalculating: String = "Calculating..."
    override val propModified: String = "Modified"
    override val propPermissions: String = "Permissions"
    override val propOwner: String = "Owner"
    override val propSymlink: String = "Symlink →"
    override val chmodTitle: String = "Permissions (chmod)"
    override val chmodOctalLabel: (String, String) -> String = { name, oct -> "$name  •  Octal: $oct" }
    override val permOwner: String = "Owner"
    override val permGroup: String = "Group"
    override val permOthers: String = "Others"
    override val openWithTitle: (String) -> String = { name -> "Open '$name'" }
    override val builtInTextEditor: String = "Built-in Text Editor"
    override val builtInHexEditor: String = "Built-in Hex Editor"
    override val externalApp: String = "External App"
    override val extAuto: String = "Auto Detect"
    override val extText: String = "Text"
    override val extImage: String = "Image"
    override val extAudio: String = "Audio"
    override val extVideo: String = "Video"
    override val extOther: String = "Other (*/*)"
    override val compressZipTitle: String = "Compress to ZIP"
    override val archiveNameLabel: String = "Archive name"
    override val compressionLevel: String = "Compression level"
    override val zipStore: String = "Store"
    override val zipFast: String = "Fast"
    override val zipNormal: String = "Normal"
    override val zipMaximum: String = "Maximum"
    override val zipPasswordOptional: String = "AES-256 Password (optional)"
    override val createZip: String = "Create ZIP"
    override val archivePasswordLabel: String = "Archive Password"
    override val remoteNewTitle: String = "New Remote Connection"
    override val remoteEditTitle: String = "Edit Connection"
    override val remoteProtocol: String = "Protocol"
    override val remoteDisplayName: String = "Display Name"
    override val remoteHostIp: String = "Host / IP"
    override val remotePort: String = "Port"
    override val remoteGuestAnonymous: String = "Guest / Anonymous"
    override val remoteAnonymousLogin: String = "Anonymous login"
    override val remoteUsername: String = "Username"
    override val remotePassword: String = "Password"
    override val remoteDomainOptional: String = "Domain (optional)"
    override val remoteShareLabel: String = "Share (blank = browse all)"
    override val remoteDiscover: String = "Discover"
    override val remotePassiveMode: String = "Passive mode (PASV)"
    override val remotePrivateKeyTitle: String = "Private Key (Ed25519/RSA)"
    override val remoteImportFile: String = "Import file"
    override val remotePemKeyOptional: String = "PEM Private Key (optional)"
    override val remotePassphraseOptional: String = "Key Passphrase (optional)"
    override val remoteInitialPath: String = "Initial Path"
    override val remoteTesting: String = "Testing connection..."
    override val transfersTitle: (Int) -> String = { n -> "Transfers ($n)" }
    override val clearFinished: String = "Clear finished"
    override val noTransferTasks: String = "No transfer tasks"
    override val transferLeftCount: (Int) -> String = { n -> "$n left" }
    override val statusQueued: String = "QUEUED"
    override val statusRunning: String = "RUNNING"
    override val statusCompleted: String = "COMPLETED"
    override val statusFailed: String = "FAILED"
    override val statusCancelled: String = "CANCELLED"
    override val taskZipTitle: (String) -> String = { name -> "Zip $name" }
    override val taskExtractTitle: (String) -> String = { name -> "Extract $name" }
    override val taskExtractItemsTitle: (Int) -> String = { n -> "Extract $n item(s)" }
    override val textEditorTitle: String = "Text Editor"
    override val backToExplorer: String = "Back to Explorer"
    override val undo: String = "Undo"
    override val redo: String = "Redo"
    override val findReplace: String = "Find & Replace"
    override val goToLineEllipsis: String = "Go to line..."
    override val encodingMenu: (String) -> String = { enc -> "Encoding ($enc)" }
    override val lineEndingMenu: (String) -> String = { eol -> "Line ending → $eol" }
    override val syntaxMenu: (String) -> String = { lang -> "Syntax ($lang)" }
    override val wordWrapOn: String = "Word Wrap: ON"
    override val wordWrapOff: String = "Word Wrap: OFF"
    override val fontSizePlus: String = "Font size +"
    override val fontSizeMinus: String = "Font size -"
    override val closeTab: String = "Close tab"
    override val prevChunk: String = "Previous chunk"
    override val nextChunk: String = "Next chunk"
    override val chunkStatus: (Int, Int, Int, Int, Int) -> String = { idx, cnt, first, last, total ->
                "Chunk $idx/$cnt  •  Lines $first–$last (of $total)"
            }
    override val noFileOpen: String = "No file open"
    override val editorLines: String = "Lines"
    override val editorCopy: String = "Copy"
    override val editorCut: String = "Cut"
    override val editorPaste: String = "Paste"
    override val editorDup: String = "Dup"
    override val editorIndent: String = "Indent"
    override val editorOutdent: String = "Outdent"
    override val editorLnCol: (Int, Int) -> String = { ln, col -> "Ln $ln, Col $col" }
    override val editorSelCount: (Int) -> String = { n -> "  •  Sel $n" }
    override val selectEncodingTitle: String = "Select Encoding"
    override val syntaxHighlightingTitle: String = "Syntax Highlighting"
    override val goToLineTitle: (Int) -> String = { total -> "Go to line (1–$total)" }
    override val lineNumberLabel: String = "Line number"
    override val unsavedChangesTitle: String = "Unsaved changes"
    override val unsavedChangesMsg: (String) -> String = { name -> "Close '$name' and discard unsaved edits?" }
    override val findPlaceholder: String = "Find"
    override val replacePlaceholder: String = "Replace"
    override val previous: String = "Previous"
    override val next: String = "Next"
    override val replaceOne: String = "One"
    override val replaceAll: String = "All"
    override val hexEditorTitle: String = "Hex Editor"
    override val goToOffset: String = "Go to Offset"
    override val hexPad: String = "HEX Pad"
    override val asciiInput: String = "ASCII Input"
    override val asciiInputPlaceholder: String = "Type ASCII char to overwrite"
    override val goToOffsetTitle: String = "Go to Offset (Hex)"
    override val goToOffsetPlaceholder: String = "e.g. 1A40 or 0x100"
    override val searchBinaryTitle: String = "Search Binary"
    override val findNext: String = "Find Next"
    override val unsavedBinaryTitle: String = "Unsaved binary edits"
    override val unsavedBinaryMsg: (Int, String) -> String = { n, name -> "Discard $n modified byte(s) in $name?" }
    override val terminalTitle: String = "Terminal"
    override val newTab: String = "New tab"
    override val newShellSh: String = "New Shell (sh)"
    override val newRootShellSu: String = "New Root Shell (su)"
    override val copyOutput: String = "Copy output"
    override val pasteClipboard: String = "Paste"
    override val clearScreen: String = "Clear screen"
    override val restartShell: String = "Restart shell"
    override val forceKill: String = "Force Kill (SIGKILL)"
    override val sendCtrlC: String = "Send Ctrl+C"
    override val cursorStyleLabel: String = "Cursor style"
    override val cursorBlock: String = "Block"
    override val cursorUnderline: String = "Underline"
    override val cursorBar: String = "Bar"
    override val scrollbackLinesPill: (Int) -> String = { n -> "↑ $n lines · ↓" }
    override val toastRootEnabled: String = "Root mode enabled — full system access unlocked"
    override val toastRootUnavailable: String = "Root access unavailable on this device"
    override val toastRootDisabled: String = "Root mode disabled"
    override val toastSyncedOtherPane: String = "Synced other pane"
    override val toastSelectItemsFirst: String = "Select items first"
    override val toastCreateFolderFailed: (String) -> String = { err -> "Create folder failed: $err" }
    override val toastCreateFileFailed: (String) -> String = { err -> "Create file failed: $err" }
    override val toastRenameFailed: (String) -> String = { err -> "Rename failed: $err" }
    override val toastChmodUpdated: (String) -> String = { oct -> "Permissions updated to $oct" }
    override val toastChmodFailed: String = "chmod failed"
    override val toastAlreadyBookmarked: String = "Already bookmarked"
    override val toastBookmarked: (String) -> String = { title -> "Bookmarked '$title'" }
    override val toastConnectionSaved: (String) -> String = { name -> "Saved '$name'" }
    override val toastConnectionRemoved: String = "Connection removed"
    override val toastNoSharesFound: String = "No public disk shares found"
    override val toastShareDiscoveryFailed: (String) -> String = { err -> "Share discovery failed: $err" }
    override val toastRemovedKnownHost: (String) -> String = { host -> "Removed trusted host key for $host" }
    override val toastClearedKnownHosts: String = "Cleared all trusted SSH host keys"
    override val toastClearedCache: (String) -> String = { size -> "Cleared $size cache" }
    override val toastOpenFailed: (String) -> String = { err -> "No app found or open failed: $err" }
    override val errReadDirectory: String = "Unable to read directory"
    override val errArchivePasswordRequired: String = "Archive password required"
    override val errFailedImportKey: (String) -> String = { err -> "Failed to import key: $err" }

    override val storageBarLabel: (String, String, Int) -> String = { used, total, pct ->
        "Storage: $used / $total ($pct% used)"
    }
    override val storagePercentUsed: (String) -> String = { pct -> "($pct used)" }
    override val itemCount: (Int) -> String = { n -> if (n == 1) "1 item" else "$n items" }
    override val ctxOpenMediaPlayer: String = "Play in ArcPane"
    override val builtInImageViewer: String = "Built-in Image Viewer"
    override val builtInVideoPlayer: String = "Built-in Video Player"
    override val builtInAudioPlayer: String = "Built-in Audio Player"
    override val mediaLoading: String = "Loading media..."
    override val mediaLoadFailed: (String) -> String = { err -> "Failed to load media: $err" }
    override val mediaOpenExternal: String = "Open externally"
    override val mediaRotate: String = "Rotate"
    override val mediaInfo: String = "Info"
    override val mediaImageCounter: (Int, Int) -> String = { idx, total -> "$idx / $total" }
    override val mediaZoomHint: String = "Pinch or double-tap to zoom"
    override val mediaDimensions: String = "Resolution"
    override val mediaFileSize: String = "File size"
    override val mediaMimeType: String = "Format"
    override val mediaPath: String = "Path"
    override val videoSpeedBoostActive: (String) -> String = { s -> "» $s Speed Boost" }
    override val videoLongPressHint: (String) -> String = { s -> "Hold for $s" }
    override val videoAspectFit: String = "Fit"
    override val videoAspectFill: String = "Fill"
    override val videoAspectStretch: String = "Stretch"
    override val videoLockControls: String = "Lock"
    override val videoUnlockControls: String = "Locked · Tap to unlock"
    override val videoPlaybackSpeed: String = "Speed"
    override val videoLongPressBoostSpeed: String = "Long-press speed"
    override val videoLoopOn: String = "Loop on"
    override val videoLoopOff: String = "Loop off"
    override val videoBrightness: (Int) -> String = { pct -> "Brightness $pct%" }
    override val videoVolume: (Int) -> String = { pct -> "Volume $pct%" }
    override val videoRotateScreen: String = "Rotate screen"
    override val videoPrev: String = "Previous"
    override val videoNext: String = "Next"
    override val videoPlay: String = "Play"
    override val videoPause: String = "Pause"
    override val videoSeekForward: String = "+10s"
    override val videoSeekBack: String = "-10s"
    override val videoEmptySource: String = "Unable to open video source"
    override val audioNowPlaying: String = "Now Playing"
    override val audioUnknownArtist: String = "Unknown artist"
    override val audioUnknownAlbum: String = "Unknown album"
    override val audioPlaylistTitle: (Int) -> String = { n -> "Playlist ($n)" }
    override val audioRepeatList: String = "List"
    override val audioRepeatOne: String = "One"
    override val audioShuffle: String = "Shuffle"

    override val searchingSubdirs: String = "Searching subdirectories..."
    override val searchNoResults: String = "No matching files found"
    override val searchResultCount: (Int, Boolean) -> String = { n, trunc -> if (trunc) "$n+" else "$n" }
    override val clearSearch: String = "Clear search"
    override val builtInMediaPlayerFallback: String = "Built-in Media Player"
    override val openWithSheetSubtitle: (String, String) -> String = { size, mime -> "$size · $mime" }
    override val openWithSetDefault: (String) -> String = { ext -> "Always open .$ext files with selected app" }
    override val openWithCurrentDefault: (String) -> String = { name -> "Default: $name" }
    override val openWithClearDefault: String = "Clear"
    override val openWithBuiltInSection: String = "ArcPane Built-in"
    override val openWithInstalledAppsSection: String = "External Apps"
    override val openWithByTypeSection: String = "Open via System Chooser"
    override val openWithNoAppsFound: String = "No specific app detected; pick a type below"
    override val openWithDefaultBadge: String = "Default"
    override val defaultHandlersTitle: String = "Default Open Apps"
    override val defaultHandlersSubtitle: (Int) -> String = { n -> "$n file types configured" }
    override val defaultHandlersEmpty: String = "No default app rules configured yet"
    override val toastDefaultSaved: (String, String) -> String = { ext, app -> "Default for .$ext set to $app" }
    override val toastDefaultCleared: (String) -> String = { ext -> "Cleared default for .$ext" }
    override val toastAllDefaultsCleared: String = "Cleared all default app rules"
}

@Immutable
private object ChineseArcStrings : ArcStrings {
    override val isChinese: Boolean = true
    override val ok: String = "确定"
    override val cancel: String = "取消"
    override val close: String = "关闭"
    override val save: String = "保存"
    override val delete: String = "删除"
    override val rename: String = "重命名"
    override val create: String = "创建"
    override val apply: String = "应用"
    override val back: String = "返回"
    override val more: String = "更多"
    override val reset: String = "重置"
    override val done: String = "完成"
    override val remove: String = "移除"
    override val edit: String = "编辑"
    override val clearAll: String = "清空全部"
    override val reject: String = "拒绝"
    override val discard: String = "放弃更改"
    override val keepEditing: String = "继续编辑"
    override val jump: String = "跳转"
    override val unlock: String = "解锁"
    override val test: String = "测试"
    override val grant: String = "授权"
    override val refresh: String = "刷新"
    override val sort: String = "排序"
    override val actions: String = "操作"
    override val up: String = "上级"
    override val selected: String = "已选"
    override val menu: String = "菜单"
    override val modeDual: String = "双栏"
    override val modeSingle: String = "单栏"
    override val openEditorTabs: String = "已打开的编辑标签"
    override val terminal: String = "终端"
    override val search: String = "搜索"
    override val toggleDualSinglePane: String = "切换双栏/单栏"
    override val transfers: String = "传输任务"
    override val storagePermissionBanner: String = "浏览本地存储需要授予所有文件访问权限"
    override val filterPlaceholder: String = "在当前目录递归搜索..."
    override val closeSearch: String = "关闭搜索"
    override val actionCopyToOther: String = "复制"
    override val actionMoveToOther: String = "移动"
    override val actionSync: String = "同步"
    override val actionSwap: String = "互换"
    override val actionNew: String = "新建"
    override val actionSelect: String = "多选"
    override val actionAll: String = "全选"
    override val actionInvert: String = "反选"
    override val actionZip: String = "压缩"
    override val actionDel: String = "删除"
    override val newFolder: String = "新建文件夹"
    override val newFile: String = "新建文件"
    override val folderName: String = "文件夹名称"
    override val fileName: String = "文件名"
    override val deleteSelectedTitle: String = "删除选中项"
    override val deleteSelectedMessage: (Int) -> String = { n -> "确定永久删除这 $n 个项目吗？" }
    override val renameTitle: (String) -> String = { name -> "重命名 “$name”" }
    override val selectedCountLabel: (Int) -> String = { n -> "已选 $n 项" }
    override val archivePasswordTitle: (String) -> String = { name -> "输入 $name 的密码" }
    override val drawerSubtitle: String = "双栏 VFS • Root • 原生 PTY 终端"
    override val storageUsedFormat: (String, String) -> String = { used, total -> "已用 $used / 共 $total" }
    override val sectionWorkspace: String = "工作区"
    override val internalStorage: String = "内部存储"
    override val downloads: String = "下载"
    override val localTerminal: String = "本地终端"
    override val localTerminalRootSubtitle: String = "打开 PTY 终端 (sh / root#)"
    override val localTerminalSubtitle: String = "打开交互式 PTY 终端"
    override val sectionRootAccess: String = "Root 权限"
    override val rootMode: String = "Root 模式"
    override val rootGranted: String = "已授权（全部系统目录可访问）"
    override val rootChecking: String = "正在检测 su..."
    override val rootUnavailable: String = "未获取 Root"
    override val rootUnknown: String = "未知"
    override val sectionBookmarks: String = "书签"
    override val pin: String = "收藏"
    override val emptyBookmarksHint: String = "收藏当前目录以便一键直达"
    override val removeBookmark: String = "移除书签"
    override val sectionRemote: String = "远程连接 (FTP / SMB / SFTP)"
    override val addConnection: String = "添加连接"
    override val emptyRemoteHint: String = "添加 FTP、FTPS、SMB2/3 或 SFTP 服务器"
    override val trustedSshHosts: String = "受信任 SSH 主机"
    override val trustedSshHostsSubtitle: (Int) -> String = { n -> "已固定 $n 条 TOFU 主机指纹" }
    override val sectionAppearance: String = "外观与设置"
    override val languageLabel: String = "语言"
    override val langSystem: String = "跟随系统"
    override val langZh: String = "中文"
    override val langEn: String = "English"
    override val showHiddenFiles: String = "显示隐藏文件"
    override val dynamicColor: String = "动态取色 (M3)"
    override val previewSampleFolder: String = "文档示例"
    override val fontSize: String = "字体大小"
    override val iconSize: String = "图标大小"
    override val decreaseFont: String = "减小字体"
    override val increaseFont: String = "增大字体"
    override val decreaseIcon: String = "减小图标"
    override val increaseIcon: String = "增大图标"
    override val clearExternalCache: String = "清理外部缓存"
    override val clearExternalCacheSubtitle: String = "清除远程与压缩包临时缓存文件"
    override val themeSystem: String = "跟随系统"
    override val themeLight: String = "浅色"
    override val themeDark: String = "深色"
    override val themeOled: String = "纯黑 OLED"
    override val emptyFolder: String = "空文件夹"
    override val dirFileCount: (Int, Int) -> String = { dirs, files -> "$dirs 文件夹 · $files 文件" }
    override val sortName: String = "名称"
    override val sortSize: String = "大小"
    override val sortDate: String = "时间"
    override val sortExtension: String = "扩展名"
    override val ctxSelectToggle: String = "选择 / 取消选择"
    override val ctxRangeSelect: String = "连选至此项"
    override val ctxOpenTerminalHere: String = "在此处打开终端"
    override val ctxOpenTextEditor: String = "用文本编辑器打开"
    override val ctxOpenHexEditor: String = "用 Hex 编辑器打开"
    override val ctxOpenWith: String = "打开方式..."
    override val ctxExtractOther: String = "解压到另一栏"
    override val ctxExtractAllHere: String = "全部解压到当前栏"
    override val ctxExtractAllOther: String = "全部解压到另一栏"
    override val ctxPermissions: String = "权限 (chmod)"
    override val ctxProperties: String = "属性"
    override val nameLabel: String = "名称"
    override val conflictTitle: String = "文件已存在"
    override val conflictMessage: (String) -> String = { name -> "目标位置已存在 “$name”。" }
    override val conflictApplyAll: String = "应用到其余所有冲突项"
    override val conflictOverwrite: String = "覆盖"
    override val conflictSkip: String = "跳过"
    override val conflictRename: String = "自动重命名"
    override val conflictCancelAll: String = "全部取消"
    override val hostKeyMismatchTitle: String = "SSH 主机密钥已变更！"
    override val hostKeyTrustTitle: String = "信任此 SSH 主机？"
    override val hostKeyMismatchMsg: (String, Int) -> String = { host, port ->
                "警告：远程主机 $host:$port 的密钥指纹已发生变化，可能存在中间人攻击或服务器重装。"
            }
    override val hostKeyTrustMsg: (String, Int) -> String = { host, port ->
                "首次连接至 $host:$port，请在信任前核对主机指纹 (TOFU)："
            }
    override val hostKeyTypeLabel: (String) -> String = { type -> "密钥类型：$type" }
    override val hostKeyPrevTrusted: String = "此前信任的指纹："
    override val hostKeyAcceptNew: String = "接受新密钥"
    override val hostKeyTrustSave: String = "信任并保存"
    override val knownHostsTitle: (Int) -> String = { n -> "受信任 SSH 主机 ($n)" }
    override val knownHostsEmpty: String = "暂无已保存的 SSH 主机指纹。"
    override val propertiesTitle: String = "属性"
    override val propName: String = "名称"
    override val propProtocol: String = "协议"
    override val propPath: String = "路径"
    override val propType: String = "类型"
    override val propDirectory: String = "目录"
    override val propSize: String = "大小"
    override val propCalculating: String = "计算中..."
    override val propModified: String = "修改时间"
    override val propPermissions: String = "权限"
    override val propOwner: String = "所有者"
    override val propSymlink: String = "软链接 →"
    override val chmodTitle: String = "权限 (chmod)"
    override val chmodOctalLabel: (String, String) -> String = { name, oct -> "$name  •  八进制：$oct" }
    override val permOwner: String = "所有者"
    override val permGroup: String = "用户组"
    override val permOthers: String = "其他人"
    override val openWithTitle: (String) -> String = { name -> "打开 “$name”" }
    override val builtInTextEditor: String = "内置文本编辑器"
    override val builtInHexEditor: String = "内置 Hex 编辑器"
    override val externalApp: String = "外部应用"
    override val extAuto: String = "自动识别"
    override val extText: String = "文本"
    override val extImage: String = "图片"
    override val extAudio: String = "音频"
    override val extVideo: String = "视频"
    override val extOther: String = "其他 (*/*)"
    override val compressZipTitle: String = "压缩为 ZIP"
    override val archiveNameLabel: String = "压缩包名称"
    override val compressionLevel: String = "压缩等级"
    override val zipStore: String = "仅存储"
    override val zipFast: String = "快速"
    override val zipNormal: String = "标准"
    override val zipMaximum: String = "极限"
    override val zipPasswordOptional: String = "AES-256 密码（可选）"
    override val createZip: String = "创建 ZIP"
    override val archivePasswordLabel: String = "压缩包密码"
    override val remoteNewTitle: String = "新建远程连接"
    override val remoteEditTitle: String = "编辑连接"
    override val remoteProtocol: String = "协议"
    override val remoteDisplayName: String = "显示名称"
    override val remoteHostIp: String = "主机 / IP"
    override val remotePort: String = "端口"
    override val remoteGuestAnonymous: String = "访客 / 匿名访问"
    override val remoteAnonymousLogin: String = "匿名登录"
    override val remoteUsername: String = "用户名"
    override val remotePassword: String = "密码"
    override val remoteDomainOptional: String = "域（可选）"
    override val remoteShareLabel: String = "共享名（留空自动枚举）"
    override val remoteDiscover: String = "发现"
    override val remotePassiveMode: String = "被动模式 (PASV)"
    override val remotePrivateKeyTitle: String = "私钥 (Ed25519/RSA)"
    override val remoteImportFile: String = "导入文件"
    override val remotePemKeyOptional: String = "PEM 私钥内容（可选）"
    override val remotePassphraseOptional: String = "私钥口令（可选）"
    override val remoteInitialPath: String = "初始路径"
    override val remoteTesting: String = "正在测试连接..."
    override val transfersTitle: (Int) -> String = { n -> "传输任务 ($n)" }
    override val clearFinished: String = "清除已完成"
    override val noTransferTasks: String = "暂无传输任务"
    override val transferLeftCount: (Int) -> String = { n -> "剩余 $n 项" }
    override val statusQueued: String = "排队中"
    override val statusRunning: String = "传输中"
    override val statusCompleted: String = "已完成"
    override val statusFailed: String = "失败"
    override val statusCancelled: String = "已取消"
    override val taskZipTitle: (String) -> String = { name -> "压缩 $name" }
    override val taskExtractTitle: (String) -> String = { name -> "解压 $name" }
    override val taskExtractItemsTitle: (Int) -> String = { n -> "解压 $n 个项目" }
    override val textEditorTitle: String = "文本编辑器"
    override val backToExplorer: String = "返回文件管理器"
    override val undo: String = "撤销"
    override val redo: String = "重做"
    override val findReplace: String = "查找与替换"
    override val goToLineEllipsis: String = "跳转至行..."
    override val encodingMenu: (String) -> String = { enc -> "编码 ($enc)" }
    override val lineEndingMenu: (String) -> String = { eol -> "换行符 → $eol" }
    override val syntaxMenu: (String) -> String = { lang -> "语法 ($lang)" }
    override val wordWrapOn: String = "自动换行：开"
    override val wordWrapOff: String = "自动换行：关"
    override val fontSizePlus: String = "增大字号"
    override val fontSizeMinus: String = "减小字号"
    override val closeTab: String = "关闭标签"
    override val prevChunk: String = "上一分片"
    override val nextChunk: String = "下一分片"
    override val chunkStatus: (Int, Int, Int, Int, Int) -> String = { idx, cnt, first, last, total ->
                "分片 $idx/$cnt  •  第 $first–$last 行（共 $total 行）"
            }
    override val noFileOpen: String = "未打开文件"
    override val editorLines: String = "选行"
    override val editorCopy: String = "复制"
    override val editorCut: String = "剪切"
    override val editorPaste: String = "粘贴"
    override val editorDup: String = "复制行"
    override val editorIndent: String = "缩进"
    override val editorOutdent: String = "反缩进"
    override val editorLnCol: (Int, Int) -> String = { ln, col -> "第 $ln 行，第 $col 列" }
    override val editorSelCount: (Int) -> String = { n -> "  •  已选 $n 字" }
    override val selectEncodingTitle: String = "选择编码"
    override val syntaxHighlightingTitle: String = "语法高亮"
    override val goToLineTitle: (Int) -> String = { total -> "跳转至行 (1–$total)" }
    override val lineNumberLabel: String = "行号"
    override val unsavedChangesTitle: String = "有未保存的更改"
    override val unsavedChangesMsg: (String) -> String = { name -> "确定关闭 “$name” 并放弃未保存的修改吗？" }
    override val findPlaceholder: String = "查找"
    override val replacePlaceholder: String = "替换为"
    override val previous: String = "上一个"
    override val next: String = "下一个"
    override val replaceOne: String = "替换当前"
    override val replaceAll: String = "全部替换"
    override val hexEditorTitle: String = "Hex 编辑器"
    override val goToOffset: String = "跳转偏移"
    override val hexPad: String = "十六进制键盘"
    override val asciiInput: String = "ASCII 输入"
    override val asciiInputPlaceholder: String = "输入 ASCII 字符以覆盖当前字节"
    override val goToOffsetTitle: String = "跳转到偏移 (Hex)"
    override val goToOffsetPlaceholder: String = "如 1A40 或 0x100"
    override val searchBinaryTitle: String = "查找二进制内容"
    override val findNext: String = "查找下一个"
    override val unsavedBinaryTitle: String = "有未保存的二进制修改"
    override val unsavedBinaryMsg: (Int, String) -> String = { n, name -> "放弃 $name 中已修改的 $n 个字节吗？" }
    override val terminalTitle: String = "终端"
    override val newTab: String = "新建标签"
    override val newShellSh: String = "新建 Shell (sh)"
    override val newRootShellSu: String = "新建 Root Shell (su)"
    override val copyOutput: String = "复制输出"
    override val pasteClipboard: String = "粘贴"
    override val clearScreen: String = "清屏"
    override val restartShell: String = "重启终端"
    override val forceKill: String = "强制结束 (SIGKILL)"
    override val sendCtrlC: String = "发送 Ctrl+C"
    override val cursorStyleLabel: String = "光标样式"
    override val cursorBlock: String = "块状"
    override val cursorUnderline: String = "下划线"
    override val cursorBar: String = "竖线"
    override val scrollbackLinesPill: (Int) -> String = { n -> "↑ $n 行 · 回到底部↓" }
    override val toastRootEnabled: String = "已启用 Root 模式 — 已解锁全部系统目录"
    override val toastRootUnavailable: String = "当前设备未获取到 Root 权限"
    override val toastRootDisabled: String = "已关闭 Root 模式"
    override val toastSyncedOtherPane: String = "已同步另一栏路径"
    override val toastSelectItemsFirst: String = "请先选择文件或文件夹"
    override val toastCreateFolderFailed: (String) -> String = { err -> "创建文件夹失败：$err" }
    override val toastCreateFileFailed: (String) -> String = { err -> "创建文件失败：$err" }
    override val toastRenameFailed: (String) -> String = { err -> "重命名失败：$err" }
    override val toastChmodUpdated: (String) -> String = { oct -> "权限已更新为 $oct" }
    override val toastChmodFailed: String = "修改权限失败"
    override val toastAlreadyBookmarked: String = "该目录已在书签中"
    override val toastBookmarked: (String) -> String = { title -> "已收藏 “$title”" }
    override val toastConnectionSaved: (String) -> String = { name -> "已保存 “$name”" }
    override val toastConnectionRemoved: String = "连接已删除"
    override val toastNoSharesFound: String = "未发现公开磁盘共享"
    override val toastShareDiscoveryFailed: (String) -> String = { err -> "共享枚举失败：$err" }
    override val toastRemovedKnownHost: (String) -> String = { host -> "已移除 $host 的信任指纹" }
    override val toastClearedKnownHosts: String = "已清空全部受信任 SSH 指纹"
    override val toastClearedCache: (String) -> String = { size -> "已清理 $size 缓存" }
    override val toastOpenFailed: (String) -> String = { err -> "未找到可用应用或打开失败：$err" }
    override val errReadDirectory: String = "无法读取目录"
    override val errArchivePasswordRequired: String = "此压缩包需要密码"
    override val errFailedImportKey: (String) -> String = { err -> "导入私钥失败：$err" }

    override val storageBarLabel: (String, String, Int) -> String = { used, total, pct ->
        "存储空间: $used / $total (已用 $pct%)"
    }
    override val storagePercentUsed: (String) -> String = { pct -> "(已用 $pct)" }
    override val itemCount: (Int) -> String = { n -> "$n 项" }
    override val ctxOpenMediaPlayer: String = "使用内置播放器打开"
    override val builtInImageViewer: String = "内置图片查看器"
    override val builtInVideoPlayer: String = "内置视频播放器"
    override val builtInAudioPlayer: String = "内置音频播放器"
    override val mediaLoading: String = "正在加载媒体..."
    override val mediaLoadFailed: (String) -> String = { err -> "媒体加载失败：$err" }
    override val mediaOpenExternal: String = "外部打开"
    override val mediaRotate: String = "旋转"
    override val mediaInfo: String = "信息"
    override val mediaImageCounter: (Int, Int) -> String = { idx, total -> "$idx / $total" }
    override val mediaZoomHint: String = "双指缩放或双击放大"
    override val mediaDimensions: String = "分辨率"
    override val mediaFileSize: String = "文件大小"
    override val mediaMimeType: String = "格式"
    override val mediaPath: String = "路径"
    override val videoSpeedBoostActive: (String) -> String = { s -> "» $s 倍速播放中" }
    override val videoLongPressHint: (String) -> String = { s -> "长按 $s 倍速" }
    override val videoAspectFit: String = "适应"
    override val videoAspectFill: String = "填充"
    override val videoAspectStretch: String = "拉伸"
    override val videoLockControls: String = "锁定"
    override val videoUnlockControls: String = "已锁定 · 点击解锁"
    override val videoPlaybackSpeed: String = "倍速"
    override val videoLongPressBoostSpeed: String = "长按倍速"
    override val videoLoopOn: String = "循环已开"
    override val videoLoopOff: String = "循环已关"
    override val videoBrightness: (Int) -> String = { pct -> "亮度 $pct%" }
    override val videoVolume: (Int) -> String = { pct -> "音量 $pct%" }
    override val videoRotateScreen: String = "旋转屏幕"
    override val videoPrev: String = "上一个"
    override val videoNext: String = "下一个"
    override val videoPlay: String = "播放"
    override val videoPause: String = "暂停"
    override val videoSeekForward: String = "+10秒"
    override val videoSeekBack: String = "-10秒"
    override val videoEmptySource: String = "无法打开视频源"
    override val audioNowPlaying: String = "正在播放"
    override val audioUnknownArtist: String = "未知艺术家"
    override val audioUnknownAlbum: String = "未知专辑"
    override val audioPlaylistTitle: (Int) -> String = { n -> "播放列表（$n）" }
    override val audioRepeatList: String = "列表循环"
    override val audioRepeatOne: String = "单曲循环"
    override val audioShuffle: String = "随机播放"

    override val searchingSubdirs: String = "正在递归搜索子目录..."
    override val searchNoResults: String = "未找到匹配的文件或文件夹"
    override val searchResultCount: (Int, Boolean) -> String = { n, trunc -> if (trunc) "$n+" else "$n" }
    override val clearSearch: String = "清空搜索"
    override val builtInMediaPlayerFallback: String = "内置媒体播放器"
    override val openWithSheetSubtitle: (String, String) -> String = { size, mime -> "$size · $mime" }
    override val openWithSetDefault: (String) -> String = { ext -> "以后点击 .$ext 文件默认使用此方式打开" }
    override val openWithCurrentDefault: (String) -> String = { name -> "当前默认：$name" }
    override val openWithClearDefault: String = "清除"
    override val openWithBuiltInSection: String = "ArcPane 内置工具"
    override val openWithInstalledAppsSection: String = "外部应用"
    override val openWithByTypeSection: String = "按类型调用系统选择"
    override val openWithNoAppsFound: String = "未检测到专用应用，可按下方类型调用系统打开"
    override val openWithDefaultBadge: String = "默认"
    override val defaultHandlersTitle: String = "默认打开方式"
    override val defaultHandlersSubtitle: (Int) -> String = { n -> "已配置 $n 种文件类型默认应用" }
    override val defaultHandlersEmpty: String = "暂未设置任何文件默认打开方式"
    override val toastDefaultSaved: (String, String) -> String = { ext, app -> "已将 .$ext 默认打开方式设为 $app" }
    override val toastDefaultCleared: (String) -> String = { ext -> "已清除 .$ext 的默认打开方式" }
    override val toastAllDefaultsCleared: String = "已清空全部默认打开方式"
}

val LocalArcStrings = compositionLocalOf { ArcStrings.english }
