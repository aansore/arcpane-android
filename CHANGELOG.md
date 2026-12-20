# Changelog

All notable changes to ArcPane will be documented in this file.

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
