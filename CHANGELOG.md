# Changelog

All notable changes to ArcPane will be documented in this file.

## [0.2.3] - 2026-12-29

### Added
- **Per-Extension Default Open App Rules (`DefaultOpenRule`, `DefaultOpenRulesLogic`)**: persisted via DataStore (`PreferencesRepository.defaultOpenRules`), allowing users to toggle *"Always open `.ext` files with selected app"* directly inside the redesigned **Open With** sheet and launch matching files directly on future taps. Includes fallback to Open With if a saved app is uninstalled, plus a **Default Open Apps** management dialog inside the drawer.
- **Installed External App Discovery (`ExternalOpenBridge.queryExternalApps`)**: added minimal `<queries>` visibility for `ACTION_VIEW */*` in `AndroidManifest.xml` (no `QUERY_ALL_PACKAGES`) so Android 11+ lists matching apps with real app icons inside `OpenWithSheet`.
- **Recursive VFS Search (`VfsRecursiveSearch`)**: BFS recursive search starting from the current pane directory across all VFS schemes with debouncing, hidden-folder skipping (unless enabled or query starts with `.`), symlink loop protection, virtual pseudo-fs skipping (`/proc`, `/sys`, `/dev`) when searching from `/`, live count badge/spinner, truncation caps, and relative parent subfolder labels on result rows.
- Unit tests in `DefaultOpenRulesLogicTest` and `VfsRecursiveSearchTest`, plus expanded `ExplorerLogicTest` and `ArcStringsTest`.

### Changed
- **Beautified Open With Sheet (`OpenWithSheet`)**: replaced the plain alert dialog with a Midnight Steel `ModalBottomSheet` featuring a file header card, current default indicator with quick Clear button, default-handler switch, outlined glass cards for ArcPane built-in tools and installed external apps with real icons, and system-chooser MIME category pills.
- **Beautified Recursive Search Bar**: replaced `OutlinedTextField` with a sleek Midnight Steel capsule bar (`BasicTextField`), leading cyan search icon, live scanning spinner, result count pill, clear button, and cancel button.
- **Removed Top-Bar Single/Dual Mode Pill**: cleaned up the header beside `ArcPane` per user request.
- **Full Root Mode Access & Cleaner Drawer**:
  - When Root mode is enabled and granted, **both panes escalate all `local://` paths to `root://`** (including `/`, `/system`, `/vendor`, `/data`, `/proc`, `/sys`, `/apex`, `/mnt`, and `Android/data|obb`), and revert cleanly to `local://` when disabled.
  - `RootFileSystemProvider` now parses valid `ls` stdout entries even when `ls` exits non-zero due to partial mountpoint errors, adds `ls -la` and `ls -1A` fallback tiers for virtual filesystems, silences noisy `test -d` stderr, and chunks base64 fallback writes (`32KB`) to avoid `ARG_MAX`.
  - Removed shortcut path chips (`/`, `/system`, `/data`, `Android/data`) beneath the Root Mode toggle in `ExplorerDrawer`.
  - Updated `ROOT` breadcrumb root segment label from `ROOT:/` to `/` next to the `ROOT` pill badge; added inline `StatFs` storage bar and readable thumbnail support in Root mode.
- Bumped version to `0.2.3` (`versionCode` base `5`, per-ABI `51`–`54`).

### Fixed
- **Scroll Position Restoration**: returning from a subdirectory or closing a file editor/player/terminal now restores the exact previous `LazyColumn` scroll index and pixel offset via per-URI `ScrollPosition` state and `entriesLoadedForUri` guards.
- **Finger-Positioned Context Menu**: long-pressing a file/folder in single-pane (or dual-pane) mode now opens the `DropdownMenu` at the user's touch coordinates (`DpOffset`) instead of always anchored to the left edge.

## [0.2.2] - 2026-12-26

### Added
- **Built-in Image Viewer (`ImageViewerScreen`)**: multi-format support powered by Coil (`coil-gif` + `coil-svg` + `ImageDecoderDecoder` on API 28+ / `GifDecoder` on API 26–27) covering `PNG`, `JPEG`, `GIF`, `WEBP`, `BMP`, `SVG`, `HEIC`, `HEIF`, `AVIF`, `TIFF`, `DNG`, and `ICO`. Features `HorizontalPager` sibling swiping, pinch-to-zoom (`1x–5x`) and pan, double-tap zoom toggle, 90° rotation, info overlay (resolution/size/MIME/path), and transparent VFS staging via `ExternalOpenBridge.resolveLocalMediaFile`.
- **Built-in Video Player (`VideoPlayerScreen`)**: powered by lightweight `media3-exoplayer:1.5.1` rendered via Compose `AndroidView(TextureView)` (no `media3-ui` bloat) for `MP4`, `M4V`, `MKV`, `WEBM`, `AVI`, `MOV`, `3GP`, `TS`/`M2TS`, `FLV`, `WMV`, `MPG`/`MPEG`, `OGV`, `RMVB`, and `VOB`. Defaults to **long-press `2.0x` speed boost** (configurable `1.5x–3.0x`) with haptic feedback and a glowing top-center pill indicator; restores playback speed immediately on release. Includes double-tap `-10s` / play-pause / `+10s`, horizontal drag seek scrub, vertical left brightness / right volume gestures, Fit/Fill/Stretch aspect ratio modes, screen lock, orientation toggle, loop toggle, playlist prev/next, and `FLAG_KEEP_SCREEN_ON`.
- **Built-in Audio Player (`AudioPlayerScreen`)**: powered by `media3-exoplayer:1.5.1` for `MP3`, `WAV`, `FLAC`, `OGG`/`OGA`, `OPUS`, `M4A`/`M4B`, `AAC`, `AMR`, `WMA`, `AIFF`, `APE`, `MIDI`, `WV`, `AC3`, and `MKA`. Displays embedded album cover art & ID3 metadata via `MediaMetadataRetriever` (with Midnight Steel fallback artwork), seek slider, `List` / `Repeat One` / `Shuffle` modes, playback speed selector (`0.5x–2.0x`), folder playlist bottom sheet, and auto-advance.
- **Default Built-In Media Routing**: tapping image, video, or audio files across Local, Root, Archive, FTP, SMB, and SFTP now opens the corresponding built-in player by default with the current pane's sorted sibling playlist; context menu (`Play in ArcPane`) and `OpenWithDialog` also expose the built-in players alongside external apps.
- Directory item counts (`childCount`) in `LocalFileSystemProvider` for directories with up to 120 entries, plus inline `StatFs` storage gradient bar in single-pane local mode.
- Unit tests in `MediaPlaybackLogicTest` and expanded `MimeTypeResolverTest` / `ArcStringsTest` covering multi-format media classification, aspect ratio sizing, duration/speed formatting, playlist wrap/shuffle, and v0.2.2 EN/ZH labels.

### Changed
- **Midnight Steel Dark-Glass UI Redesign**:
  - Updated default dark palette (`#0D1119` canvas, `#111824` top bar, `#151D2B` elevated row cards, `#253348` borders, `#38BDF8` → `#2DD4BF` cyan-teal gradient storage bar) and defaulted `dynamicColor = false` so the signature aesthetic renders immediately on Android 12+ (still toggleable).
  - **Explorer Main Screen**: 48dp top bar with hairline divider and outlined cyan `SINGLE`/`DUAL` pill badge; full-bleed single-pane list with outlined scheme badge, clean cyan-highlighted active breadcrumb, inline storage bar, spacious hairline-divided rows with `yyyy-MM-dd HH:mm · N items · [drwxrwx---]` outlined permission pills, and a rounded-top dark-glass bottom dock featuring a glowing cyan `+` pill on `New`/`新建`.
  - **Side Navigation Drawer**: 304dp rounded-end drawer with unboxed header and outlined teal `v0.2.2` badge, subtitle capsule, standalone outlined storage card, outside section headers with individual outlined dark-glass row cards for Workspace/Bookmarks/Remote/Trusted SSH, cyan Root switch with shortcut chips, and outlined pill chips for Language & Theme selectors.
- Added `android:configChanges="orientation|screenSize|screenLayout|smallestScreenSize|keyboardHidden"` on `MainActivity` so rotating during video playback preserves player state.
- Bumped version to `0.2.2` (`versionCode` base `4`, per-ABI `41`–`44`).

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
