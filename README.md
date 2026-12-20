# ArcPane

[![CI](https://github.com/aansore/arcpane-android/actions/workflows/ci.yml/badge.svg)](https://github.com/aansore/arcpane-android/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/aansore/arcpane-android)](https://github.com/aansore/arcpane-android/releases)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

现代高性能 **原生 Android 双栏文件管理器**（Jetpack Compose + Material 3 + 统一 VFS 架构）。  
A modern, high-performance **native Android dual-pane file manager** built with Jetpack Compose, Material 3, and a unified Virtual File System (VFS).

---

## 核心特性 / Features

- **自由切换双栏 / 单栏 / Dual & Single Pane**  
  MT 风格高密度并排双栏与单栏一键切换，独立面包屑、返回栈、排序（名称/大小/时间/扩展名，文件夹置顶）、搜索过滤、多选（全选/反选/区间连选）、复制/移动/同步/互换。
- **本地与 Root 文件管理 / Local & Root Management**  
  适配 Android 11+ `MANAGE_EXTERNAL_STORAGE`；集成 `libsu`（兼容 Magisk / KernelSU / APatch），静默探测、无感降级、真实 Unix 权限与软链接显示、`chmod` 八进制勾选面板与只读分区错误提示。
- **压缩包虚拟浏览与操作 / Archive Virtual Browsing**  
  支持直接浏览 `ZIP`、`7Z`、`TAR`、`TAR.GZ`、`TAR.BZ2`、`TAR.XZ`、`RAR` 内部文件树；支持单/多文件与整包解压（含密码弹窗）、选中项打包为 ZIP（支持压缩等级与 AES-256 加密）。
- **内置文本 / 代码编辑器 / Built-in Text Editor**  
  行虚拟化 `LazyColumn` 渲染、行号、等宽字体缩放、自动换行开关、9 种语法高亮（JSON / XML / YAML / Kotlin / Java / Shell / Properties / HTML / Markdown）、编码识别与切换（UTF-8 / GBK / UTF-16LE / ISO-8859-1）、LF/CRLF 切换、正则查找替换、撤销/重做、指定行跳转；支持 Local / Root / FTP / SMB / SFTP 透明缓存编辑与安全写回（Root 尽量保留权限与所有者）。
- **内置 Hex 十六进制编辑器 / Paged Hex Editor**  
  基于 4KB 按需分页 + 有界 LRU 缓存与脏页覆盖引擎，低内存打开大型二进制/SO/镜像文件；Offset / Hex / ASCII 三列双向联动高亮、`8B`/`16B` 行宽切换、Hex 键盘与 ASCII 输入、字节序列/ASCII 跨页查找、跳转偏移、撤销/重做与只读保护。
- **远程文件传输 / Remote Protocols**  
  支持 **FTP / FTPS**（被动模式、匿名、UTF-8/GBK）、**SMB2/SMB3**（域/共享/访客）、**SFTP**（密码与 Ed25519/RSA 私钥导入）；所有远程凭据使用 Android Keystore AES-256-GCM 加密存储。
- **外部 APP 打开 / Open With**  
  基于 `FileProvider` + 私有临时缓存自动清理，支持将 Local / Root / Archive / Remote 文件安全移交第三方应用打开。
- **后台传输引擎 / Foreground Transfer Service**  
  Foreground Service (`dataSync`) + 通知栏实时进度 + 应用内可展开任务面板，支持冲突策略（覆盖 / 跳过 / 自动重命名 / 应用到全部）与随时取消。
- **Material 3 主题 / Theming**  
  支持跟随系统、浅色、深色、纯黑 OLED 与 Android 12+ 动态取色。

---

## 架构概览 / Architecture

```mermaid
flowchart TD
    UI["Jetpack Compose UI (Dual-Pane Explorer / Text Editor / Hex Editor)"] --> VM["ViewModels (Koin DI)"]
    VM --> VFS["VfsRegistry & FileSystemProvider Interface"]
    VM --> TE["TransferEngine + Foreground TransferService"]
    VFS --> L["LocalFileSystemProvider"]
    VFS --> R["RootFileSystemProvider (libsu + RootService)"]
    VFS --> A["ArchiveFileSystemProvider (zip4j / commons-compress / xz / junrar)"]
    VFS --> F["FtpFileSystemProvider (commons-net)"]
    VFS --> S["SmbFileSystemProvider (smbj)"]
    VFS --> SF["SftpFileSystemProvider (mwiede/jsch)"]
    VM --> ED["VfsEditorBridge (Text / Paged Hex Engines)"]
    VM --> EX["ExternalOpenBridge (FileProvider + LRU/TTL Cache)"]
    VM --> CR["RemoteConnectionRepository (Android Keystore AES-GCM)"]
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

本项目使用 **GitHub Actions** 作为唯一编译器与打包签名环境（无本地 Android SDK 依赖，无二进制 `gradle-wrapper.jar`）：

- **CI (`.github/workflows/ci.yml`)**：推送至 `main` 时自动使用 Temurin JDK 17 与 Gradle `8.11.1` 执行 `testDebugUnitTest lintDebug assembleDebug` 并上传 Debug APK。
- **Release (`.github/workflows/release.yml`)**：推送 `v*` 标签（如 `v0.1.0`）时，从仓库 Actions Secrets 解码 PKCS12 签名证书，执行 R8 混淆与资源压缩并自动发布 `ArcPane-<tag>-universal-release.apk` 与 `SHA256SUMS.txt`。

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
