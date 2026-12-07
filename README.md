# DSMgr

**DSMgr** 是一款基于 **Kotlin Multiplatform + Compose Multiplatform (Material 3)** 构建的跨平台 Synology NAS 管理客户端，面向 **Synology DSM 7.3 / 7.4** 深度适配，一套代码原生运行于 **Android、iOS、macOS、Windows、Linux** 五大平台。

---

## 界面预览

### 移动端（浅色 / 深色 / 专项功能）

| 登录与节点管理 | 首页概览（浅色） | 首页概览（深色） | AI 运维助手 |
| :---: | :---: | :---: | :---: |
| <img src="docs/previews/01_auth_light.png" width="200" alt="登录页" /> | <img src="docs/previews/02_dashboard_light.png" width="200" alt="首页概览浅色" /> | <img src="docs/previews/03_dashboard_dark.png" width="200" alt="首页概览深色" /> | <img src="docs/previews/13_ai_agent.png" width="200" alt="AI 运维助手" /> |

| Synology Photos | 照片全屏详情 | 文件管理 | Docker 容器管理 |
| :---: | :---: | :---: | :---: |
| <img src="docs/previews/06_photos.png" width="200" alt="Synology Photos" /> | <img src="docs/previews/11_photo_detail.png" width="200" alt="照片全屏详情" /> | <img src="docs/previews/05_files.png" width="200" alt="文件管理" /> | <img src="docs/previews/07_docker.png" width="200" alt="Docker 容器管理" /> |

| 原生容器终端 | 控制面板 | 运维中心 | 设置与更新 |
| :---: | :---: | :---: | :---: |
| <img src="docs/previews/12_docker_terminal.png" width="200" alt="原生容器终端" /> | <img src="docs/previews/08_controlpanel.png" width="200" alt="控制面板" /> | <img src="docs/previews/09_opshub.png" width="200" alt="运维中心" /> | <img src="docs/previews/10_settings.png" width="200" alt="设置与更新" /> |

| 存储空间管理员 | 套件中心与更新 | 下载中心 | 虚拟机管理 (VMM) |
| :---: | :---: | :---: | :---: |
| <img src="docs/previews/14_storage.png" width="200" alt="存储空间管理员" /> | <img src="docs/previews/15_packages.png" width="200" alt="套件中心与更新" /> | <img src="docs/previews/16_downloads.png" width="200" alt="下载中心" /> | <img src="docs/previews/17_vmm.png" width="200" alt="虚拟机管理" /> |

### 桌面宽屏（macOS / Windows / Linux）

<p align="center">
  <img src="docs/previews/04_dashboard_desktop.png" width="760" alt="桌面宽屏首页概览" />
</p>

---

## 核心特性

### 认证与安全连接
- **DSM 7.3 / 7.4 协议原生适配**：启动时通过 `SYNO.API.Info` 动态探测接口路径与版本（自动协商 `SYNO.API.Auth` v6/v7），全量采用 POST 表单认证并自动注入 `X-SYNO-TOKEN` 与 Cookie。
- **二次验证与免重登**：完整支持 2FA（6 位 OTP 动态码）与受信任设备令牌（`device_id`）持久化。
- **QuickConnect 极速直连**：内置 QuickConnect 解析器，支持并发竞速探测 LAN / DDNS / 外网 / 中继地址，优先选择最快可用链路。
- **多 NAS 节点管理与加密凭据库**：
  - Android：Android Keystore（AES-256-GCM）加密存储，禁用云备份泄露；
  - iOS：原生 Keychain（`kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly`）加密存储；
  - Desktop：本地 AES-256-GCM 原子落盘加密库（`~/.dsmgr/vault.dat`）。
- **灵活的 SSL 策略**：支持严格 CA 校验证书、自签名证书信任与证书 SHA-256 指纹校验（`TOFU_PINNING`）。

### 全套 NAS 运维模块
| 模块 | 核心能力 |
| --- | --- |
| **控制台 & 资源监控** | Compound 复合请求实时采样（3s 周期）、CPU / 内存 / 网络 Canvas 实时折线趋势图、存储卷概览、在线连接用户、Top 进程任务管理器 |
| **文件管理 (File Station)** | 共享文件夹与层级目录浏览、面包屑导航、名称/大小/修改时间排序、目录递归搜索、新建/重命名/移动/复制（目录选择器）/压缩 ZIP/解压归档/删除/清空回收站、共享链接管理、图片大图预览、文本预览与在线编辑、多文件批量上传进度条与流式分块下载 |
| **相册 (Synology Photos)** | 个人空间 / 共享空间 / 相册 / 多级文件夹浏览与封面加载（Coil 3 内存+磁盘二级缓存）、**按年月时间线分组与右侧快捷定位条**、服务端全局搜索（人物/地点/标签/文件名）、新建相册与多选批量加入相册、多文件批量上传、全屏沉浸式大图滑动与缩放预览、流式原图下载（支持写入 iOS 系统相册） |
| **AI 运维助手 (Agent)** | 内置 **33 项** MCP 风格 DSM 运维工具（系统巡检、硬盘温度/SMART、Docker 容器/镜像/Compose/Shell、文件读写与分享、套件、日志、计划任务、VMM、Download Station），支持 OpenAI 兼容端点（DeepSeek / OpenAI / Gemini / OpenRouter / 本地 Ollama）、变更/高危操作人工审批卡片、**272k 默认可配置自动上下文压缩**（单次超大工具返回按窗口 50% 自动精简并标注）、**本地 SQLite 无上限多会话存储与跨会话关键词搜索**，以及支持 GFM 表格与代码复制的原生 Markdown 渲染 |
| **容器管理 (Container Manager)** | 容器列表与状态筛选、启停/重启/强制停止/删除/详情/日志、**原生 WebSocket 容器终端（`/docker/ws`）**（ANSI 彩色输出、自定义入口 `/bin/bash`/`/bin/sh`、快捷按键栏与会话抢占）；Compose 项目管理与 **YAML 实时语法高亮编辑**；本地镜像列表/拉取/删除 |
| **下载中心 (Download Station)** | 自动适配 v2/v1 接口、任务进度与速率监控、新建 HTTP/HTTPS/Magnet 任务、暂停/恢复/删除 |
| **存储空间管理员** | 存储卷使用率、存储池 RAID 状态、SSD 缓存状态、物理硬盘温度/坏道/通电时间/NVMe 剩余寿命与 S.M.A.R.T. 健康详情、序列号一键复制与 AI 健康分析入口 |
| **套件中心 (Package Center)** | 已安装套件搜索与状态筛选、可更新套件版本徽标与一键更新、一键启动与停用 |
| **虚拟机管理 (VMM)** | 虚拟机列表、vCPU/内存配置、开机/正常关机/强制断电（二次确认） |
| **日志中心 (Log Center)** | 兼容 `SYNO.Core.SyslogClient.Log` 与 `SYNO.LogCenter.History`，支持级别筛选与关键字搜索 |
| **控制面板** | 计划任务（启用/停用/立即运行）、共享文件夹详情（回收站/加密状态）、本地用户列表、SSH 开关与端口配置 |
| **更多与设置** | 浅色 / 深色 / 跟随系统持久化主题切换、**多语言国际化**（简体中文 / 繁體中文 / English / Español / Deutsch，默认跟随系统并支持实时切换）、**自动/手动检查更新**（GitHub Releases 24h 静默检测、忽略版本、按平台匹配直链、Android 应用内流式下载一键安装）、NAS 远程重启/关机（二次确认）、一键断开与会话过期自动登出 |

---

## 下载安装

前往 [GitHub Releases](https://github.com/kuroyukihime0/DSMgr/releases) 下载对应平台的预构建安装包：

| 平台 | 产物文件 | 说明 |
| --- | --- | --- |
| **Android** | `DSMgr-x.y.z.apk` | 支持 Android 8.0 (API 26)+ |
| **iOS** | `DSMgr-x.y.z.ipa` | 未签名 IPA（arm64），需使用自签工具（AltStore / SideStore / TrollStore 等）安装 |
| **macOS** | `DSMgr-1.x.x.dmg` | Apple Silicon / macOS 桌面端（内置精简 JRE） |
| **Windows** | `DSMgr-1.x.x.msi` | Windows x64 安装包 |
| **Linux** | `dsmgr_1.x.x_amd64.deb` | Debian / Ubuntu x64 安装包 |

> 注：Desktop `jpackage` 要求安装包主版本号 `>= 1`，因此桌面端安装包版本号对应映射为 `1.x.x`（如 `v0.3.1` 对应桌面端 `1.3.1`）。

---

## 技术栈与项目架构

- **语言与框架**：Kotlin 2.1.20、Compose Multiplatform 1.8.0、Material 3、Coroutines、Kotlinx Serialization
- **网络、存储与依赖注入**：Ktor Client 3.1.2（Android/Desktop 使用 OkHttp，iOS 使用 Darwin）、AndroidX SQLite 2.5.1（`BundledSQLiteDriver` WAL 模式本地持久化）、Coil 3.1.0（内存 + 持久磁盘二级缓存）、Koin 4.0.4
- **响应式自适应布局**：宽屏（Desktop / 平板 `>= 600dp`）采用侧边 `NavigationRail`，窄屏（手机 `< 600dp`）采用底部 `NavigationBar` + 二级页面返回导航与系统返回键拦截

```text
DSMgr/
├── composeApp/              # 多平台入口（Android / iOS / Desktop）与自适应导航壳
├── iosApp/                  # iOS SwiftUI 容器与 XcodeGen 配置 (project.yml)
├── core/
│   ├── model/               # 跨平台领域模型与统一本地化错误映射
│   ├── network/             # Ktor HttpClient 工厂与三端 TLS 策略实现
│   ├── synology-api/        # DSM 7.3/7.4 协议层、动态版本协商、流式传输与单元测试
│   ├── security/            # 三端硬件级/AES 加密 KeyValueStore 与节点凭据库
│   ├── data/                # Repository 编排、会话生命周期管理与跨平台流式本地存储
│   └── designsystem/        # Material 3 主题、轻量级矢量图标库与实时图表组件
└── feature/                 # 11 个独立业务功能模块 (auth / dashboard / files / docker / ...)
```

更多架构与协议细节请参阅 [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)。

---

## 本地开发与构建

### 环境要求
- **JDK 21**
- **Android SDK**（Compile SDK 35，Min SDK 26）
- **Xcode 16+ & XcodeGen**（仅构建 iOS 时需要）

### 常用命令

```bash
# 运行核心模块单元测试
./gradlew :core:model:desktopTest :core:synology-api:desktopTest :core:security:desktopTest :core:data:desktopTest --no-daemon

# 运行 Desktop 桌面端应用
./gradlew :composeApp:run

# 构建 Android Debug APK
./gradlew :composeApp:assembleDebug --no-daemon

# 打包当前系统桌面安装包 (DMG / MSI / DEB)
./gradlew :composeApp:packageDistributionForCurrentOS --no-daemon
```

### Android Release 签名配置（可选）
CI 发布流程支持通过 GitHub Repository Secrets 注入固定的 Android Release Keystore，以确保跨版本覆盖升级时签名一致：

| Secret 名称 | 说明 |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | Base64 编码后的 `.jks` / `.keystore` 文件内容 |
| `ANDROID_KEYSTORE_PASSWORD` | Keystore 密码 |
| `ANDROID_KEY_ALIAS` | 签名密钥别名 |
| `ANDROID_KEY_PASSWORD` | 密钥密码 |

若未配置上述 Secrets，构建脚本会自动回退至 Debug 签名以保证构建可用。

---

## 分支管理与 CI/CD

本项目采用标准 **Git Flow** 工作流：
- `main`：稳定发布分支，每次发版均打 `vX.Y.Z` 标签；
- `develop`：日常集成开发分支；
- `feature/*` / `fix/*` / `release/*`：功能开发、缺陷修复与发布准备分支。

推送代码触发 [.github/workflows/ci.yml](.github/workflows/ci.yml)（单元测试 + Android/macOS/Windows/Linux/iOS 编译检查）；推送 `v*.*.*` 标签自动触发 [.github/workflows/release.yml](.github/workflows/release.yml) 打包五端产物并发布至 GitHub Releases。
