# ArcPane

[![CI](https://github.com/aansore/arcpane-android/actions/workflows/ci.yml/badge.svg)](https://github.com/aansore/arcpane-android/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/aansore/arcpane-android)](https://github.com/aansore/arcpane-android/releases)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

现代高性能 **原生 Android 双栏文件管理器**（Jetpack Compose + Material 3 + 统一 VFS 架构 + 原生 PTY 终端）。  
A modern, high-performance **native Android dual-pane file manager** built with Jetpack Compose, Material 3, a unified Virtual File System (VFS), and a native C JNI PTY terminal.

---

## 核心特性 / Features

- **Midnight Steel 深邃玻璃态 UI & 双语紧凑双栏 / Midnight Steel UI & Bilingual Dual-Pane**  
  采用 `#0D1119` 深邃蓝灰画布、青绿渐变存储进度条、描边胶囊徽章、圆角悬浮玻璃底栏（`新建` 青色发光胶囊）与独立卡片式侧边抽屉；精简无冗余顶栏；支持 **进入子目录/打开文件返回时精准恢复原滚动位置** 与 **跟随手指按压位置弹出长按菜单**；内置胶囊式 **当前目录递归搜索**（BFS + 相对路径提示 + 数量徽章）；默认跟随系统语言并支持即时切换 **跟随系统 / 中文 / English**；触摸任意栏位即刻激活双栏；支持字体（`75%–125%`）与图标大小（`16dp–42dp`）微调。
- **美化打开方式 & 默认应用记忆 / Beautified Open With & Default App Rules**  
  基于 `ModalBottomSheet` 的玻璃态打开方式面板，通过 `<queries>` 自动发现已安装应用并展示真实应用图标；支持勾选“**以后点击 `.ext` 文件默认使用此方式打开**”（同时支持内置工具与外部应用），并可在侧边抽屉管理/清除已保存规则。
- **内置多格式图片 / 视频 / 音频播放器 / Built-In Multi-Format Media Players**  
  全 VFS 源（Local / Root / Archive / FTP / SMB / SFTP）点击媒体文件**默认使用内置播放器打开**并自动挂载同目录播放列表：
  - **图片查看器**：Coil + `coil-gif` / `coil-svg` / `ImageDecoder`，支持 `PNG/JPG/GIF/WEBP/BMP/SVG/HEIC/AVIF/TIFF/DNG`、左右翻页、双指缩放/双击放大、90° 旋转与信息面板。
  - **视频播放器**：轻量 `media3-exoplayer` + `TextureView`，支持 `MP4/MKV/WEBM/AVI/MOV/3GP/TS/FLV/WMV/MPEG/OGV/RMVB/VOB`，**默认长按 `2.0x` 倍速播放**（可选 `1.5x–3.0x`，松开即恢复）、双击快退/播放/快进、滑动调节进度/亮度/音量、比例切换、锁定与横竖屏切换。
  - **音频播放器**：支持 `MP3/WAV/FLAC/OGG/OPUS/M4A/AAC/AMR/WMA/AIFF/APE/MIDI/AC3/MKA`，内嵌封面与 ID3 解析、列表/单曲/随机模式、倍速调节与播放列表弹窗。
- **本地与 Root 全系统目录管理 / Local & Full-System Root Management**  
  适配 Android 11+ `MANAGE_EXTERNAL_STORAGE`；集成 `libsu`（兼容 Magisk / KernelSU / APatch）。开启 Root 模式后双栏**全局升级为 Root 访问**（涵盖 `/`、`/system`、`/vendor`、`/data`、`/proc`、`/sys`、`/apex`、`/mnt` 及 `Android/data|obb`）；容忍部分挂载点非零退出码并配备 `ls -lan`/`ls -la`/`FileSystemManager`/`ls -1A` 多级回退与分块 Base64 写入，支持真实 Unix 权限与软链接、`chmod` 八进制面板及只读分区提示。
- **Termux 风格原生 PTY 交互式终端 / Termux-Inspired Native PTY Terminal**  
  基于纯 C JNI (`libarcpane_pty.so`，支持 `arm64-v8a` / `armeabi-v7a` / `x86` / `x86_64` 与 Android 15 16KB 页对齐) 的真实伪终端；纯黑 OLED 画布、**块状/下划线/竖线可选闪烁光标**（输入时常亮、块状模式下反色渲染字符、非活跃态空心框指示）、双指捏合缩放字号、垂直滑动回看与悬浮回到底部胶囊、一键粘贴图标，以及 **Termux 经典 2×7 扩展按键栏**（`ESC / - HOME ↑ END PGUP` + `TAB CTRL ALT ← ↓ → PGDN`，长按 `CTRL` 直发 `Ctrl+C`）。
- **压缩包虚拟浏览与操作 / Archive Virtual Browsing**  
  支持直接浏览 `ZIP`、`7Z`、`TAR`、`TAR.GZ`、`TAR.BZ2`、`TAR.XZ`、`RAR` 内部文件树；支持单/多文件与整包解压（含密码弹窗）、选中项打包为 ZIP（支持压缩等级与 AES-256 加密）。
- **增强型多标签文本 / 代码编辑器 / Multi-Tab Chunked Text Editor**  
  支持多标签页并行打开与切换、超大文件 256KB 行对齐分块按需加载与跨块行跳转、连续跨行光标选择与多行块级操作（复制/剪切/粘贴/复制行/缩进/反缩进）、行号栏、字号缩放、自动换行、9 种语法高亮、UTF-8/GBK/UTF-16LE/ISO-8859-1 编码切换、LF/CRLF 切换、正则查找替换、撤销/重做与 VFS 透明写回。
- **内置 Hex 十六进制编辑器 / Paged Hex Editor**  
  基于 4KB 按需分页 + 有界 LRU 缓存与脏页覆盖引擎，低内存打开大型二进制/SO/镜像文件；Offset / Hex / ASCII 三列双向联动高亮、`8B`/`16B` 行宽切换、Hex 键盘与 ASCII 输入、跨页字节/ASCII 查找、跳转偏移、撤销/重做与只读保护。
- **远程文件传输与安全校验 / Remote Protocols, Pooling & Security**  
  - **FTP / FTPS**：连接池保活（`NOOP` 心跳 + `setControlKeepAliveTimeout`）、被动模式、匿名、UTF-8/GBK。
  - **SMB2 / SMB3**：连接池复用 + 纯 Kotlin DCE/RPC `NetrShareEnum` (`srvsvc`) **共享列表自动发现**（共享名留空亦可直接枚举浏览）。
  - **SFTP**：会话复用保活、密码与 Ed25519/RSA 私钥导入、**TOFU `known_hosts` 主机指纹校验与管理**（支持首次信任确认、密钥变更告警与侧边栏受信任主机管理）。
  - 所有远程凭据使用 Android Keystore AES-256-GCM 加密存储。
- **外部 APP 打开 / Open With**  
  基于 `FileProvider` + 私有临时缓存自动清理，支持将 Local / Root / Archive / Remote 文件安全移交第三方应用打开。
- **后台传输引擎 / Foreground Transfer Service**  
  Foreground Service (`dataSync`) + 通知栏实时进度 + 应用内可展开任务面板，支持冲突策略（覆盖 / 跳过 / 自动重命名 / 应用到全部）与随时取消。

---

## 架构概览 / Architecture

```mermaid
flowchart TD
    UI["Jetpack Compose UI (Midnight Steel / PTY Terminal / Text / Hex / Media Players)"] --> VM["ViewModels (Koin DI)"]
    UI --> SCALE["ArcPaneUiScale (Custom Font Scale & Icon Size)"]
    UI --> SN["Overlay SnackbarHost (Above Drawer)"]
    VM --> VFS["VfsRegistry & FileSystemProvider Interface"]
    VM --> TE["TransferEngine + Foreground TransferService"]
    VM --> TERM["TerminalSession + VtTerminalEmulator + NativePty (libarcpane_pty.so)"]
    VFS --> L["LocalFileSystemProvider"]
    VFS --> R["RootFileSystemProvider (libsu + /data/media Resolver)"]
    VFS --> A["ArchiveFileSystemProvider (zip4j / commons-compress / xz / junrar)"]
    VFS --> POOL["RemoteConnectionPool (TTL + Keep-Alive)"]
    POOL --> F["FtpFileSystemProvider (commons-net)"]
    POOL --> S["SmbFileSystemProvider (smbj + srvsvc NetrShareEnum)"]
    POOL --> SF["SftpFileSystemProvider (mwiede/jsch + TOFU known_hosts)"]
    VM --> ED["VfsEditorBridge (Chunked Text / Paged Hex Engines)"]
    VM --> EX["ExternalOpenBridge (FileProvider + VFS Media Staging Cache)"]
    EX --> MEDIA["ImageViewer (Coil GIF/SVG) / VideoPlayer & AudioPlayer (Media3 ExoPlayer)"]
    VM --> CR["RemoteConnectionRepository (Android Keystore AES-GCM)"]
    VM --> KH["KnownHostsRepository (known_hosts.json + HostKeyCoordinator)"]
```

---

## 权限说明 / Permissions

| 权限 / Permission | 用途 / Purpose |
| --- | --- |
| `MANAGE_EXTERNAL_STORAGE` | Android 11+ 本地完整文件管理（可拒绝，仍可浏览远程与缓存） |
| `READ/WRITE_EXTERNAL_STORAGE` | Android 8.0–10 本地文件访问兼容 |
| `INTERNET` / `ACCESS_NETWORK_STATE` | FTP / FTPS / SMB / SFTP 远程文件协议 |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_DATA_SYNC` | 后台长耗时复制、移动、解压与压缩 |
| `POST_NOTIFICATIONS` | Android 13+ 传输进度通知显示 |

---

## 纯云端构建与发布 / Cloud Build & Release

本项目使用 **GitHub Actions (Node 24 原生 Actions)** 作为唯一编译器（含预装 NDK + CMake 编译 `libarcpane_pty.so`）与打包签名环境（无本地 Android SDK 依赖，无二进制 `gradle-wrapper.jar`）：

- **CI (`.github/workflows/ci.yml`)**：推送至 `main` 时自动使用 Temurin JDK 17、Gradle `8.11.1` 与 runner NDK/CMake 执行 `testDebugUnitTest lintDebug assembleDebug` 并上传分架构 Debug APK (`arcpane-debug-apks`)、单测与 Lint 报告。
- **Release (`.github/workflows/release.yml`)**：推送 `v*` 标签（如 `v0.2.3`）时，从仓库 Actions Secrets 解码 PKCS12 签名证书，开启 R8 full mode 与资源优化，按架构编译并签名发布 4 个独立 APK（`ArcPane-<tag>-arm64-v8a-release.apk`、`armeabi-v7a`、`x86`、`x86_64`）与 `SHA256SUMS.txt`（主流手机请选择 `arm64-v8a`）。

已升级至 Node 24 原生 Actions：`actions/checkout@v6`、`actions/setup-java@v5`、`gradle/actions/setup-gradle@v6`、`actions/upload-artifact@v7`、`softprops/action-gh-release@v3`。

所需 Secrets：`KEYSTORE_BASE64`、`KEYSTORE_PASSWORD`、`KEY_ALIAS`、`KEY_PASSWORD`。

---

## 技术栈 / Tech Stack

- **Gradle** `8.11.1` · **AGP** `8.7.3` · **Kotlin** `2.0.21` · **Compose BOM** `2024.12.01` · **JDK** `17` · **CMake/NDK**（pure C11 `libarcpane_pty.so`）
- **minSdk** `26` (Android 8.0) · **targetSdk** `35` · **compileSdk** `35`
- **Application ID**: `dev.arcpane.files`
- **核心库**: Koin 4.0, libsu 6.0, Apache Commons Compress 1.27.1, XZ 1.10, zip4j 2.11.5, junrar 7.5.5, smbj 0.14.0, commons-net 3.11.1, mwiede/jsch 0.2.21, Coil 2.7.0 (`coil-compose` / `coil-gif` / `coil-svg`), Media3 ExoPlayer 1.5.1, DataStore 1.1.1

---

## 许可证 / License

本项目采用 [MIT License](LICENSE) 开源。
