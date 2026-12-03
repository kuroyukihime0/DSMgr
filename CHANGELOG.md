# Changelog

本文件记录 **DSMgr** 每个正式版本的核心变更。每次推送 `v*.*.*` 标签时，CI 会自动提取对应版本章节作为 GitHub Release 正文，并同步展示在客户端的「发现新版本」更新弹窗中。

---

## [v0.3.4] - 2026-12-03

### 新增功能
- **应用自动与手动检查更新**：
  - 设置页新增「应用更新」卡片，展示当前版本、支持开关自动检查更新（每 24 小时静默检测一次）与手动立即检查。
  - 发现新版本时弹出结构化更新日志弹窗，支持「忽略此版本」与「稍后」。
  - **Android 应用内一键升级**：通过 Ktor 流式分块下载 APK 并展示实时进度条，下载完成后通过 `FileProvider` 自动拉起系统安装器覆盖安装。
  - **iOS / macOS / Windows / Linux**：自动匹配当前平台安装包直链并拉起系统浏览器下载。
- **结构化更新日志体系**：新增 `CHANGELOG.md` 并接入 Release CD，自动同步到 GitHub Releases 与客户端更新弹窗。

---

## [v0.3.3] - 2026-12-03

### 问题修复
- **iOS 构建修复**：将 Koin 初始化从 JVM 专属的 `GlobalContext` 替换为跨平台 `KoinPlatformTools.defaultContext()`，补齐 Darwin TLS 挑战回调的 `@OptIn(UnsafeNumber::class)` 与 ObjC Category 扩展导入，恢复五端全绿构建。

---

## [v0.3.2] - 2026-12-03

### 新增功能
- **多语言国际化 (i18n)**：完整支持 **简体中文、繁體中文、English、Español、Deutsch** 五种语言，默认跟随系统语言，支持在设置页实时切换并持久化。

---

## [v0.3.1] - 2026-12-03

### 优化与修复
- **流式下载与文本预览**：重构 File Station 下载与预览为 Ktor 流式分块读取，彻底消除大文件 OOM、30 秒超时强杀与主线程磁盘 I/O 阻塞。
- **连接与安全加固**：QuickConnect 改为并发竞速探测；新增全仓库会话过期（`SessionExpired`）自动清理与回退登录页；完善 Android/Desktop `TOFU_PINNING` SHA-256 指纹校验；支持 GitHub Secrets 注入 Android Release Keystore 固定签名。
- **移动端体验优化**：二级运维页面新增顶栏返回导航与 Android 系统返回键拦截；全项目错误提示统一本地化。
- **项目文档**：新增完整的 `README.md`。

---

## [v0.3.0] - 2026-12-03

### 新增功能与修复
- 补全 DSM 7.3 / 7.4 全套 11 个管理模块（控制台、实时趋势图、进程管理器、文件管理、传输队列、容器管理、下载中心、存储空间管理员、套件中心、虚拟机管理、日志中心、控制面板、主题与电源设置）。
- 修复 Android 10+ MediaStore 分区存储下载、QuickConnect 已保存节点重连、iOS 自签名证书与 Keychain 安全存储等核心问题。
