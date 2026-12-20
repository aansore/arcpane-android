# Changelog

All notable changes to ArcPane will be documented in this file.

## [0.2.0] - 2026-12-20

### Added
- Built-in multi-tab local terminal (`TerminalSession`, `AnsiParser`, `TerminalViewModel`, `TerminalScreen`) supporting `sh` and Root (`su -mm` / `su`) shells, ANSI color parsing, command history, Tab filename completion, 2,000-line scrollback, quick extra keys bar, copy output, font zoom, and context menu "Open Terminal here".
- SFTP TOFU `known_hosts` host key verification (`SshHostKey`, `KnownHostsRepository`, `InteractiveHostKeyCoordinator`, `ArcPaneHostKeyRepository`) replacing `StrictHostKeyChecking=no` with `yes`, interactive trust / mismatch warning dialog (`HostKeyVerificationDialog`), and Trusted SSH Hosts management dialog (`KnownHostsDialog`).
- Remote connection pooling & keep-alive (`ExpiringResourcePool`, `RemoteConnectionPool`) with TTL eviction and protocol health checks (`NOOP` / `setControlKeepAliveTimeout` for FTP, `isConnected` for SMB, multiplexed `Session` keep-alive for SFTP).
- Pure-Kotlin DCE/RPC v5.0 + NDR20 `NetrShareEnum` Level 1 (`srvsvc`) SMB share auto-discovery (`SrvSvcNdrCodec`, `SmbShareEnumerator`), allowing automatic share enumeration inside the connection dialog and root-level browsing when share name is left blank.
- Enhanced multi-tab chunked Text Editor (`ChunkedTextDocument`, `TextBlockOperations`) with 256KB newline-aligned chunk loading for large files, cross-chunk line navigation/search, multi-tab strip, persistent tab badge in Explorer top bar, continuous cross-line cursor selection, and block actions (Expand Lines, Copy, Cut, Paste, Duplicate, Indent, Outdent).
- Unit tests for `RootPathResolver`, expanded `UnixStatParser`, `SshHostKey`, `ExpiringResourcePool`, `SrvSvcNdrCodec`, `AnsiParser`, `ChunkedTextDocument`, and `TextBlockOperations`.

### Changed
- Redesigned UI across themes (`Obsidian Slate` dark, `Pure Black` OLED, `Arctic Pearl` light), 14dp rounded file panes with animated active indicator, protocol badges, Up button, pill breadcrumbs, squircle file icons, branded drawer header with `StatFs` storage bar, grouped drawer cards, 22dp rounded dialogs, and floating rounded bottom dock with `AnimatedContent` mode switch.
- Upgraded GitHub Actions workflows (`ci.yml`, `release.yml`) to Node 24 native actions (`actions/checkout@v6`, `actions/setup-java@v5`, `gradle/actions/setup-gradle@v6`, `actions/upload-artifact@v7`, `softprops/action-gh-release@v3`) to eliminate Node 20 runner deprecation warnings.

### Fixed
- Root mode access to `Android/data` and `Android/obb` on Android 11–15 via `RootPathResolver` (`/storage/emulated/<uid>/Android/...` and `/sdcard/Android/...` → `/data/media/<uid>/...`), toybox-safe 3-tier `ls -lan` listing & `stat` fallback without `%N`, base64 stream fallback, and automatic Root escalation for unreadable local directories when Root is enabled.
- Side navigation drawer no longer blocks popup notifications: moved `SnackbarHost` outside `ModalNavigationDrawer` as a top-level overlay sibling.

## [0.1.0] - 2026-12-20

### Added
- Unified Virtual File System (`FileSystemProvider`, `FileNode`, `VfsUri`, `VfsRegistry`) across Local, Root, Archive, FTP/FTPS, SMB2/SMB3, and SFTP.
- MT-inspired dual-pane / single-pane Jetpack Compose + Material 3 explorer with independent breadcrumbs, back stacks, sorting (directories first), search filtering, multi-selection (all/invert/range), copy/move/sync/swap quick actions, and side navigation drawer.
- Material 3 themes: System, Light, Dark, Pure Black OLED, and Android 12+ Dynamic Color.
- Local storage management (`MANAGE_EXTERNAL_STORAGE` banner + API 26–29 runtime permission support), recursive directory sizing, properties dialog, and Coil image thumbnails.
- Root file management via `libsu` (`core` / `service` / `nio`) with silent root probe, graceful non-root fallback, real Unix permissions/UID/GID/symlink parsing, `chmod` octal checkbox dialog, and read-only partition (`EROFS`) error messaging.
- Read-only virtual archive browsing for `ZIP`, `7Z`, `TAR`, `TAR.GZ`, `TAR.BZ2`, `TAR.XZ`, and `RAR`, single/multi/full extraction across any VFS destination, password prompts, and ZIP creation with compression presets and optional AES-256 encryption.
- Built-in line-virtualized Text / Code editor with line numbers, font zoom, word wrap, 9-language syntax highlighting, BOM/UTF-8/GBK/UTF-16LE/ISO-8859-1 detection & switching, LF/CRLF conversion, Undo/Redo, Go to Line, regex Find & Replace, and transparent VFS staging/write-back preserving Root permissions/owner.
- Built-in paged Hex editor (4KB pages, bounded LRU clean cache, dirty-page overlay) with Offset/Hex/ASCII 3-column view, bidirectional highlight, 8B/16B row width toggle, Hex nibble keypad & ASCII input, cross-page Hex/ASCII search, Go to Offset, Undo/Redo, read-only lock, and chunked patched write-back.
- Remote protocol manager (FTP/FTPS, SMB2/SMB3, SFTP with password & Ed25519/RSA private key import), connectivity testing, and Android Keystore AES-256-GCM encrypted credential persistence.
- `FileProvider`-based external app launcher (`Open With`) with streaming temp cache and automatic TTL/LRU cleanup.
- Cross-VFS `TransferEngine` + Foreground `TransferService` (`dataSync`) with notification progress, expandable task sheet, conflict policies (Overwrite / Skip / Auto-Rename / Apply to All), and cancellation.
- Pure-cloud GitHub Actions CI (`testDebugUnitTest`, `lintDebug`, `assembleDebug`) and tagged signed Release APK publishing (`SHA256SUMS.txt`).
