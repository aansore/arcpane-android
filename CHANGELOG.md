# Changelog

All notable changes to ArcPane will be documented in this file.

## [0.2.1] - 2026-12-21

### Added
- Bilingual **Chinese & English (中文 / English)** localization via `ArcStrings` / `LocalArcStrings` and `values-zh/strings.xml` (including notification channel strings), following the device locale by default with an instant in-app **Language / 语言** switcher (`System` / `中文` / `English`) persisted in DataStore.
- Termux-inspired **Terminal UI & cursor overhaul**: pure black OLED canvas, blinking cursor (~1 Hz, solid while typing/outputting, hollow outline when inactive) with inverted glyph rendering in Block mode and selectable **Block / Underline / Bar** cursor styles, two-finger pinch-to-zoom font sizing, floating scrollback jump pill, one-tap clipboard Paste icon, and authentic **2×7 full-width extra-keys grid** (`ESC`, `/`, `-`, `HOME`, `↑`, `END`, `PGUP`, `TAB`, sticky `CTRL` with long-press `Ctrl+C`, sticky `ALT`, `←`, `↓`, `→`, `PGDN`).
- `ALT` key modifier encoding (`TerminalKeyEncoder.encodeAltChar` / `TerminalSession.sendAlt`) and `cursorChar` snapshot field in `VtTerminalEmulator`.
- Per-ABI split APKs (`arm64-v8a`, `armeabi-v7a`, `x86`, `x86_64`) with deterministic ABI version codes (`31`–`34`) in `app/build.gradle.kts`, plus updated CI (`arcpane-debug-apks`) and Release (`ArcPane-<tag>-<abi>-release.apk` + `SHA256SUMS.txt`) workflows.
- Unit tests for `ArcStrings` (EN/ZH resolution & enum completeness), shrink-resize prompt/cursor preservation, `cursorChar`, and `ALT` key encoding.

### Changed
- **APK size optimization**: enabled `android.enableR8.fullMode=true` and `android.enableResourceOptimizations=true`, added `localeFilters` (`en`, `zh`, `zh-CN`), disabled APK `dependenciesInfo` / `vcsInfo`, excluded unused library resources (`org/bouncycastle/pqc/**`, `org/bouncycastle/x509/**`, `org/apache/commons/codec/language/bm/**`, Kotlin builtins/metadata), and narrowed `proguard-rules.pro` so R8 strips unused BouncyCastle PQC/JCA and archive/network classes safely.

### Fixed
- **Dual-pane immediate touch-to-activate**: touching or scrolling anywhere inside the inactive pane (`FilePane`) now immediately activates that pane on pointer-down via a non-consuming `PointerEventPass.Initial` listener without requiring an extra tap.
- **Invisible cursor on newly opened terminal**: fixed `VtTerminalEmulator.resizeScreen` pushing row 0 (shell prompt + cursor) off-screen into scrollback when the soft keyboard shrinks the viewport by trimming trailing blank rows below `cursorRow` first, and guaranteed visible cursor drawing on the terminal canvas.

## [0.2.0] - 2026-12-20

### Added
- Native C11 JNI PTY backend (`app/src/main/cpp/arcpane_pty.c`, `CMakeLists.txt`, `NativePty.kt`) compiling `libarcpane_pty.so` for `arm64-v8a`, `armeabi-v7a`, `x86`, and `x86_64` with Android 15 16KB page-size alignment (`-Wl,-z,max-page-size=16384`), supporting `/dev/ptmx`, `grantpt`/`unlockpt`/`ptsname_r`, `setsid`, `TIOCSCTTY`, `TIOCSWINSZ`, `poll()`-guarded reads, and process-group signals.
- Pure-Kotlin VT100/xterm terminal emulator (`VtTerminalEmulator`) with main/alternate screen buffers (`?1049h/l`), 2,000-line scrollback, incremental UTF-8/CJK wide-character decoding, 16/256/truecolor SGR, scroll regions, DSR (`CSI 6 n`), Canvas rendering with vertical scrollback drag, hidden IME sink, hardware keyboard bindings, and sticky `CTRL` / `ESC` / `TAB` / arrows / `PASTE` extra-keys bar.
- Universal `ShellLaunchBuilder` with Android `PATH`/env pass-through, `mksh`-safe `PS1`, `su` launch without `-mm` (compatible with Magisk/KernelSU/APatch/SuperSU), and `RootPathResolver` `postLaunchCd` for `Android/data`.
- Custom UI **Font Size** (`75%–125%`) and **Icon Size** (`16dp–42dp`) sliders with `[-]`/`[+]` stepper buttons, unclipped touch area, live preview strip, optimistic instant UI updates, and Reset button in the side drawer, persisted via DataStore (`PreferencesRepository`) and propagated globally across file icons, drawer icons, pane headers, top bar, and bottom quick action bar via `LocalArcPaneUiScale`.
- SFTP TOFU `known_hosts` host key verification (`SshHostKey`, `KnownHostsRepository`, `InteractiveHostKeyCoordinator`, `ArcPaneHostKeyRepository`) replacing `StrictHostKeyChecking=no` with `yes`, interactive trust / mismatch warning dialog (`HostKeyVerificationDialog`), and Trusted SSH Hosts management dialog (`KnownHostsDialog`).
- Remote connection pooling & keep-alive (`ExpiringResourcePool`, `RemoteConnectionPool`) with TTL eviction and protocol health checks (`NOOP` / `setControlKeepAliveTimeout` for FTP, `isConnected` for SMB, multiplexed `Session` keep-alive for SFTP).
- Pure-Kotlin DCE/RPC v5.0 + NDR20 `NetrShareEnum` Level 1 (`srvsvc`) SMB share auto-discovery (`SrvSvcNdrCodec`, `SmbShareEnumerator`), allowing automatic share enumeration inside the connection dialog and root-level browsing when share name is left blank.
- Enhanced multi-tab chunked Text Editor (`ChunkedTextDocument`, `TextBlockOperations`) with 256KB newline-aligned chunk loading for large files, cross-chunk line navigation/search, multi-tab strip, persistent tab badge in Explorer top bar, continuous cross-line cursor selection, and block actions (Expand Lines, Copy, Cut, Paste, Duplicate, Indent, Outdent).
- Unit tests for `VtTerminalEmulator`, `ShellLaunchBuilder`, `TerminalSession` (with fake `PtyBackend`), `TerminalViewportMetrics`, `ArcPaneUiScale`, `RootPathResolver`, expanded `UnixStatParser`, `SshHostKey`, `ExpiringResourcePool`, `SrvSvcNdrCodec`, `AnsiParser`, `ChunkedTextDocument`, and `TextBlockOperations`.

### Changed
- Tightened overall UI density and typography across `Theme.kt`, `ExplorerScreen.kt` (compact 44dp–52dp top bar & 14dp rounded bottom dock), `FilePane.kt` (compact rows, headers, footers, 11dp corners), and `ExplorerDrawer.kt` (slimmer 288dp width).
- Removed the red `ROOT` badge/icon next to the top-bar Terminal button in both Explorer and Terminal screens; switched Explorer tab/transfer badges to the theme primary color.
- Upgraded GitHub Actions workflows (`ci.yml`, `release.yml`) to Node 24 native actions (`actions/checkout@v6`, `actions/setup-java@v5`, `gradle/actions/setup-gradle@v6`, `actions/upload-artifact@v7`, `softprops/action-gh-release@v3`).

### Fixed
- Fixed Terminal re-open crash (`IllegalArgumentException: maxHeight(-27/-38) must be >= than minHeight(0)`) when reopening Terminal or animating IME height by adding `TerminalViewportMetrics`, clipping Canvas rendering with `clipRect`, pre-measuring text with unbounded constraints (`drawText(textLayoutResult)`), hiding the soft keyboard on exit, resizing the PTY on font/viewport/tab changes, and auto-restarting exited tabs on reopen.
- Fixed ineffective custom Icon Size setting by removing the `26dp` clipped slider height, adding `[-]`/`[+]` stepper buttons and a live preview card, applying optimistic synchronous state updates in `ExplorerViewModel`, switching `LocalArcPaneUiScale` to `compositionLocalOf`, and scaling drawer, pane header, row action, top bar, and bottom dock icons globally.
- Replaced pipe-based non-interactive shell terminal with a real native Linux PTY (`libarcpane_pty.so`), fixing terminal unresponsiveness, interactive prompt/job control, and full-screen TUI apps (`vim`, `top`, `less`, `htop`).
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
