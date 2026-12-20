# ArcPane

[![CI](https://github.com/aansore/arcpane-android/actions/workflows/ci.yml/badge.svg)](https://github.com/aansore/arcpane-android/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/aansore/arcpane-android)](https://github.com/aansore/arcpane-android/releases)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

现代高性能 **原生 Android 双栏文件管理器**（Jetpack Compose + Material 3 + 统一 VFS 架构 + 内置本地终端）。  
A modern, high-performance **native Android dual-pane file manager** built with Jetpack Compose, Material 3, a unified Virtual File System (VFS), and an integrated local terminal.

---

## 核心特性 / Features

- **自由切换双栏 / 单栏 & 焕新 UI / Redesigned Dual & Single Pane**  
  MT 风格高密度并排双栏与单栏一键切换，14dp 圆角卡片、激活栏动态高亮条、协议徽章、一键返回上级按钮、Obsidian Slate 深色 / 纯黑 OLED / Arctic Pearl 浅色三套调色板与动态取色；通知条悬浮于侧边抽屉之上，永不被遮挡。
- **本地与 Root 文件管理（支持 `Android/data`） / Local & Root Management**  
  适配 Android 11+ `MANAGE_EXTERNAL_STORAGE`；集成 `libsu`（兼容 Magisk / KernelSU / APatch），自动将 `/storage/emulated/<uid>/Android/(data|obb)` 与 `/sdcard/Android/(data|obb)` 解析至 `/data/media/<uid>/...`，采用兼容 toybox 的多级 `ls -lan` + `FileSystemManager` 列表与读写回退策略，支持真实 Unix 权限与软链接、`chmod` 八进制面板及只读分区提示。
- **内置本地终端 / Integrated Local Terminal**  
  多标签页交互式控制台，支持普通 `sh` 与 Root (`su -mm` / `su`) 会话、ANSI 彩色输出解析、命令历史、路径 Tab 自动补全、2,000 行滚动缓存、快捷扩展按键栏（`Ctrl+C`、`TAB`、`↑/↓`、`/`、`-`、`|`、`~`、常用命令）、输出复制与字号缩放，可从工具栏、侧边栏或任意目录菜单直达。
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
    UI["Jetpack Compose UI (Dual-Pane Explorer / Terminal / Multi-Tab Text / Hex)"] --> VM["ViewModels (Koin DI)"]
    UI --> SN["Overlay SnackbarHost (Above Drawer)"]
    VM --> VFS["VfsRegistry & FileSystemProvider Interface"]
    VM --> TE["TransferEngine + Foreground TransferService"]
    VM --> TERM["TerminalSession (sh / su -mm + ANSI Parser)"]
    VFS --> L["LocalFileSystemProvider"]
    VFS --> R["RootFileSystemProvider (libsu + /data/media Resolver)"]
    VFS --> A["ArchiveFileSystemProvider (zip4j / commons-compress / xz / junrar)"]
    VFS --> POOL["RemoteConnectionPool (TTL + Keep-Alive)"]
    POOL --> F["FtpFileSystemProvider (commons-net)"]
    POOL --> S["SmbFileSystemProvider (smbj + srvsvc NetrShareEnum)"]
    POOL --> SF["SftpFileSystemProvider (mwiede/jsch + TOFU known_hosts)"]
    VM --> ED["VfsEditorBridge (Chunked Text / Paged Hex Engines)"]
    VM --> EX["ExternalOpenBridge (FileProvider + LRU/TTL Cache)"]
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

本项目使用 **GitHub Actions (Node 24 原生 Actions)** 作为唯一编译器与打包签名环境（无本地 Android SDK 依赖，无二进制 `gradle-wrapper.jar`）：

- **CI (`.github/workflows/ci.yml`)**：推送至 `main` 时自动使用 Temurin JDK 17 与 Gradle `8.11.1` 执行 `testDebugUnitTest lintDebug assembleDebug` 并上传 Debug APK、单测与 Lint 报告。
- **Release (`.github/workflows/release.yml`)**：推送 `v*` 标签（如 `v0.2.0`）时，从仓库 Actions Secrets 解码 PKCS12 签名证书，执行 R8 混淆与资源压缩并自动发布 `ArcPane-<tag>-universal-release.apk` 与 `SHA256SUMS.txt`。

已升级至 Node 24 原生 Actions：`actions/checkout@v6`、`actions/setup-java@v5`、`gradle/actions/setup-gradle@v6`、`actions/upload-artifact@v7`、`softprops/action-gh-release@v3`。

所需 Secrets：`KEYSTORE_BASE64`、`KEYSTORE_PASSWORD`、`KEY_ALIAS`、`KEY_PASSWORD`。

---

## 技术栈 / Tech Stack

- **Gradle** `8.11.1` · **AGP** `8.7.3` · **Kotlin** `2.0.21` · **Compose BOM** `2024.12.01` · **JDK** `17`
- **minSdk** `26` (Android 8.0) · **targetSdk** `35` · **compileSdk** `35`
- **Application ID**: `dev.arcpane.files`
- **核心库**: Koin 4.0, libsu 6.0, Apache Commons Compress 1.27.1, XZ 1.10, zip4j 2.11.5, junrar 7.5.5, smbj 0.14.0, commons-net 3.11.1, mwiede/jsch 0.2.21, Coil 2.7.0, DataStore 1.1.1

---

## 许可证 / License

本项目采用 [MIT License](LICENSE) 开源。
