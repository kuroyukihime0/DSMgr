# DSMgr 架构设计文档

> **项目名称**：DSMgr  
> **包名 / Application ID**：`com.iky.dsmgr`  
> **目标平台**：Android / iOS / Desktop (macOS, Windows, Linux)  
> **技术底座**：Kotlin Multiplatform (KMP) + Compose Multiplatform (CMP)  
> **目标系统兼容**：Synology DSM 7.3 / DSM 7.4（向下兼顾 DSM 7.x）

---

## 1. 项目概览与设计原则

### 1.1 产品定位
DSMgr 是一款基于 Compose Multiplatform 构建的跨平台群晖（Synology DSM）综合管理客户端，旨在用一套现代化 UI 与共享业务逻辑，在手机、平板与桌面端提供接近 Web 端的高效 NAS 运维与文件管理体验。

### 1.2 核心设计原则
1. **协议与 UI 彻底解耦**：将群晖 WebAPI 封装为独立的纯 KMP 模块 `core:synology-api`，不依赖任何 UI 或平台框架。
2. **动态能力协商，拒绝硬编码**：针对 DSM 7.3 / 7.4 接口演进，通过 `SYNO.API.Info` 动态探测接口路径与最高版本，依据服务端能力动态控制功能入口。
3. **安全优先**：全面采用 `POST` 表单编码、强制 `SynoToken` + Session Cookie 校验、支持 TOFU 证书指纹固定，以及各平台原生加密存储（Keystore / Keychain）。
4. **多端原生体验**：遵循 Material 3 自适应布局规范，手机端单栏底部导航，平板与桌面端采用侧边导航（NavigationRail / NavigationDrawer）与列表-详情双栏视图。

---

## 2. 总体架构与模块划分

### 2.1 分层架构（Clean Architecture + MVI）

```mermaid
flowchart TD
    UI["Presentation Layer (Compose Multiplatform UI + MVI ViewModel)"]
    Domain["Domain Layer (UseCases + Repository Interfaces + Domain Models)"]
    Data["Data Layer (Repository Impl + Local DB / DataStore / SecureStorage)"]
    Api["Protocol Layer (core:synology-api + Ktor Client + ApiRegistry)"]
    Platform["Platform Layer (expect/actual: SSL, Keychain, FilePicker, Downloader)"]

    UI --> Domain
    Domain --> Data
    Data --> Api
    Data --> Platform
    Api --> Platform
```

* **Presentation Layer**：基于单向数据流（UDF / MVI），每个页面由 `UiState`、`UiEvent`（用户意图）和 `UiEffect`（一次性事件如 Toast/导航）组成。
* **Domain Layer**：纯 Kotlin 业务用例与领域模型，隔离群晖原始 JSON DTO 的字段噪音与版本差异。
* **Data Layer**：负责多节点状态管理、本地缓存、下载队列记录以及协议层 DTO 到领域模型的映射。
* **Protocol Layer**：专注群晖通信协议（认证、Token 刷新、Compound 复合请求、错误码归一化）。

### 2.2 Gradle 多模块依赖规划

```mermaid
flowchart LR
    App["composeApp (Android/iOS/Desktop 入口)"]
    FeatAuth["feature:auth"]
    FeatDash["feature:dashboard"]
    FeatFiles["feature:files"]
    FeatMon["feature:monitor"]
    FeatCtrl["feature:controlpanel"]
    FeatPkg["feature:packages"]
    FeatDocker["feature:docker"]
    FeatDl["feature:downloadstation"]
    FeatVmm["feature:vmm"]
    FeatSet["feature:settings"]

    CoreDS["core:designsystem"]
    CoreModel["core:model"]
    CoreData["core:data"]
    CoreApi["core:synology-api"]
    CoreNet["core:network"]
    CoreSec["core:security"]
    CoreDb["core:database"]

    App --> FeatAuth
    App --> FeatDash
    App --> FeatFiles
    App --> FeatMon
    App --> FeatCtrl
    App --> FeatPkg
    App --> FeatDocker
    App --> FeatDl
    App --> FeatVmm
    App --> FeatSet

    FeatAuth --> CoreDS
    FeatAuth --> CoreData
    FeatDash --> CoreDS
    FeatDash --> CoreData
    FeatFiles --> CoreDS
    FeatFiles --> CoreData
    FeatMon --> CoreDS
    FeatMon --> CoreData
    FeatCtrl --> CoreDS
    FeatCtrl --> CoreData
    FeatPkg --> CoreDS
    FeatPkg --> CoreData
    FeatDocker --> CoreDS
    FeatDocker --> CoreData
    FeatDl --> CoreDS
    FeatDl --> CoreData
    FeatVmm --> CoreDS
    FeatVmm --> CoreData
    FeatSet --> CoreDS
    FeatSet --> CoreData

    CoreData --> CoreApi
    CoreData --> CoreDb
    CoreData --> CoreSec
    CoreData --> CoreModel
    CoreApi --> CoreNet
    CoreApi --> CoreModel
    CoreDS --> CoreModel
```

### 2.3 包名与源码目录约定

所有共享代码统一使用根包名 `com.iky.dsmgr`：

```text
DSMgr/
├── composeApp/
│   └── src/
│       ├── commonMain/kotlin/com/iky/dsmgr/       # AppShell、全局导航、DI 组装
│       ├── androidMain/kotlin/com/iky/dsmgr/      # MainActivity、NetworkSecurityConfig
│       ├── iosMain/kotlin/com/iky/dsmgr/          # MainViewController
│       └── desktopMain/kotlin/com/iky/dsmgr/      # main()、Window/MenuBar/Tray
├── core/
│   ├── model/           # com.iky.dsmgr.core.model.*
│   ├── network/         # com.iky.dsmgr.core.network.* (Ktor 引擎、SSL/TOFU)
│   ├── synology-api/    # com.iky.dsmgr.core.api.* (SYNO.* 接口与版本协商)
│   ├── security/        # com.iky.dsmgr.core.security.* (凭据加密存储)
│   ├── database/        # com.iky.dsmgr.core.database.* (Room KMP / DataStore)
│   ├── data/            # com.iky.dsmgr.core.data.* (Repositories)
│   └── designsystem/    # com.iky.dsmgr.core.ui.* (M3 主题、自适应组件、图表)
├── feature/
│   ├── auth/            # com.iky.dsmgr.feature.auth.*
│   ├── dashboard/       # com.iky.dsmgr.feature.dashboard.*
│   ├── files/           # com.iky.dsmgr.feature.files.*
│   ├── monitor/         # com.iky.dsmgr.feature.monitor.*
│   ├── controlpanel/    # com.iky.dsmgr.feature.controlpanel.*
│   ├── packages/        # com.iky.dsmgr.feature.packages.*
│   ├── docker/          # com.iky.dsmgr.feature.docker.*
│   ├── downloadstation/ # com.iky.dsmgr.feature.downloadstation.*
│   ├── vmm/             # com.iky.dsmgr.feature.vmm.*
│   └── settings/        # com.iky.dsmgr.feature.settings.*
└── docs/
    └── ARCHITECTURE.md
```

---

## 3. 技术栈与多平台边界

### 3.1 核心依赖矩阵

| 类别 | 选型 | 说明 |
| :--- | :--- | :--- |
| **语言与协程** | Kotlin 2.x + `kotlinx-coroutines` + `kotlinx-datetime` | 全平台共享异步流与时间处理 |
| **UI 框架** | Compose Multiplatform + Material 3 + `material3-adaptive` | 响应式布局、动态主题与统一渲染 |
| **导航** | Jetpack Navigation Compose (Multiplatform) | 类型安全路由 (`@Serializable` Route) |
| **网络引擎** | **Ktor Client** | Android: `OkHttp` / iOS: `Darwin` / Desktop: `OkHttp` (统一 SSL 配置模型) |
| **序列化** | `kotlinx.serialization` (JSON) | 全局开启 `ignoreUnknownKeys = true`, `isLenient = true`, `coerceInputValues = true` |
| **依赖注入** | **Koin** (`koin-core`, `koin-compose-viewmodel`) | 零反射、多平台 ViewModel 注入 |
| **持久化** | **Room KMP** + **DataStore Preferences** | 节点信息、API 快照缓存、传输任务队列、用户偏好 |
| **图片加载** | **Coil 3** (`coil-compose`, `coil-network-ktor3`) | 复用 Ktor Client，自动附带群晖 Cookie / `SynoToken` 加载缩略图 |
| **文件交互** | **FileKit** | 跨平台文件选择器与保存对话框 |
| **图表组件** | Compose Canvas 自定义轻量化折线/面积图 | 资源监控高频刷新（2s/次），避免重型图表库跨端兼容问题 |

### 3.2 平台差异抽象 (`expect / actual`)

| 能力 | Android (`androidMain`) | iOS (`iosMain`) | Desktop (`desktopMain`) |
| :--- | :--- | :--- | :--- |
| **安全存储** | Android Keystore + Encrypted SharedPreferences / Tink | Keychain Services (`SecItem*`) | macOS Keychain / Windows DPAPI / Linux Secret Service (降级本地 AES-GCM) |
| **自定义 SSL / TOFU** | OkHttp `X509TrustManager` + SHA-256 指纹校验 | `NSURLSessionDelegate` 证书挑战校验 | OkHttp `X509TrustManager` + SHA-256 指纹校验 |
| **大文件后台下载** | WorkManager / 前台服务流式写入 `MediaStore` | `URLSession` Background Configuration | 协程分块流式下载至用户下载目录 |
| **WOL 网络唤醒** | JVM `DatagramSocket` UDP 广播 | POSIX `socket` / `NWConnection` UDP | JVM `DatagramSocket` UDP 广播 |
| **系统通知/应用锁** | NotificationManager / BiometricPrompt | UNUserNotificationCenter / LocalAuthentication | SystemTray 通知 / 系统密码 |

---

## 4. 核心协议层设计 (`core:synology-api`) —— DSM 7.3 & 7.4 适配

### 4.1 认证与会话生命周期

DSM 7.3 与 7.4 在认证与安全补丁后大幅收紧了参数校验与 CSRF 保护，本架构废弃早期 `auth.cgi` + `v4` + `GET` 旧写法，统一采用如下规范：

1. **严格 POST 表单请求**：所有登录与写操作通过 `POST /webapi/{resolvedPath}` 发送，使用 `application/x-www-form-urlencoded` 严格 URL 编码，杜绝拼接原始字符串导致的分隔符拦截。
2. **`SYNO.API.Auth` v6 / v7 协商**：
   * 必传参数：`format=cookie`、`enable_syno_token=yes`、`enable_device_token=yes`、`device_name=DSMgr-<Platform>`。
   * 持久化服务端返回的 `did` (`device_id`)，后续登录携带 `device_id` 跳过重复 2FA。
3. **双凭据拦截器**：
   * 维护内存与安全存储中的 `sid`、`synoToken`、`cookie (id=...)`。
   * Ktor 请求拦截器自动附加 Header：`X-SYNO-TOKEN: <synoToken>` 与 `Cookie: id=<sid>; did=<deviceId>`。
4. **现代 2FA 支持**：
   * 错误码 `403`（需要 2FA）：解析返回体区分 **OTP 验证码** 与 **Approve Sign-In（登录批准）**，支持用户输入 OTP 或轮询批准状态。

```mermaid
sequenceDiagram
    participant App as DSMgr Client
    participant Reg as ApiRegistry
    participant NAS as Synology DSM 7.3/7.4

    App->>NAS: GET /webapi/entry.cgi?api=SYNO.API.Info&version=1&method=query&query=all
    NAS-->>Reg: 返回全量 SYNO.* 映射 (path, minVersion, maxVersion)
    App->>NAS: POST /webapi/{authPath} (SYNO.API.Auth v6/v7, enable_syno_token=yes, device_id)
    alt 需要二次验证 (403)
        NAS-->>App: 返回 2FA 类型 (OTP / Approve Sign-In)
        App->>NAS: 提交 otp_code 或轮询批准状态
    end
    NAS-->>App: 返回 sid + synoToken + did + Set-Cookie
    App->>NAS: 业务请求 (Header: X-SYNO-TOKEN + Cookie)
    alt 会话过期 (105 / 106 / 107 / 119)
        NAS-->>App: Error 119 (SID not found)
        App->>NAS: 携带加密凭据 + did 静默重登
        NAS-->>App: 新 sid + synoToken
        App->>NAS: 自动重放原业务请求
    end
```

### 4.2 动态 API 发现与版本协商 (`ApiRegistry`)

由于群晖不公开 7.3 与 7.4 之间内部 API 的小版本变更，所有业务请求必须经过 `ApiRegistry` 动态路由：

```kotlin
data class ApiDescriptor(
    val name: String,
    val path: String,
    val minVersion: Int,
    val maxVersion: Int,
    val requestFormat: String? = null
)

// 每个客户端 API 定义自身已验证的兼容版本区间
interface SynoApiSpec {
    val apiName: String
    val minSupportedVersion: Int
    val maxSupportedVersion: Int
}

// 运行时协商：取客户端支持上限与服务端 maxVersion 的较小值
fun ApiRegistry.resolve(spec: SynoApiSpec): ResolvedEndpoint? {
    val desc = entries[spec.apiName] ?: return null
    val negotiatedVersion = minOf(spec.maxSupportedVersion, desc.maxVersion)
    if (negotiatedVersion < spec.minSupportedVersion || negotiatedVersion < desc.minVersion) {
        return null
    }
    return ResolvedEndpoint(path = desc.path, version = negotiatedVersion)
}
```

* **能力探测 (`DsmCapabilities`)**：登录初始化时基于 `ApiRegistry` 生成当前 NAS 的能力矩阵（如 `hasContainerManager`、`hasDownloadStation`、`hasVmm`、`hasStorageTiering`、`hasPhotos`），UI 层据此动态显示/隐藏导航入口，避免因未安装套件或版本差异引发崩溃。

### 4.3 Compound 复合请求优化 (`SYNO.Entry.Request`)

控制台（Dashboard）单次刷新涉及系统状态、存储空间、CPU/内存占用、在线用户、计划任务、最新日志等 6~8 个接口。通过封装 `CompoundRequestBuilder`：
* 将多个子请求序列化为 `compound` JSON 数组，调用 `SYNO.Entry.Request` (`method=request`, `mode=parallel`) 合并为 **1 次 HTTP 往返**。
* 支持单个子请求失败隔离（`stop_when_error=false`），确保某个套件异常不影响整个 Dashboard 渲染。

### 4.4 DSM 7.3 & 7.4 专项兼容策略

| 适配领域 | DSM 7.3 / 7.4 变化点 | DSMgr 架构应对方案 |
| :--- | :--- | :--- |
| **认证与 OAuth 安全加固** | 严格参数转义与分隔符检查、强 CSRF 校验 | 全量 Ktor 表单编码 + 强制 `X-SYNO-TOKEN` + 禁止 URL 明文拼接敏感参数 |
| **证书策略收紧** | 私有 CA / 自签名证书场景增多 | 节点级三档 SSL 策略：`STRICT_CA` / `TOFU_PINNING`（默认推荐）/ `TRUST_ALL` |
| **Container Manager** | 取代旧版 Docker，新增 Compose Project 管理 | 通过 `ApiRegistry` 动态探测 `SYNO.Docker.Container` 与 `SYNO.Docker.Project` |
| **存储空间与 Tiering** | DSM 7.3 引入 Synology Tiering，7.4 优化存储效率 | 存储 DTO 启用未知字段忽略，领域模型预留 `TieringStatus` 扩展字段 |
| **安全风险指标** | DSM 7.3 集成 KEV / EPSS / LEV 风险评估 | 安全状态模块按字段存在性渐进展示风险等级，兼容未开启或旧版返回 |
| **相册与多媒体** | Photo Station / Moments 已淘汰 | 仅规划对接 `SYNO.Foto.*` / `SYNO.FotoTeam.*`（Synology Photos） |

### 4.5 统一错误码与结果模型

业务层不直接暴露原始 HTTP 异常或数字错误码，统一封装为 `DsmResult<T>`：

```kotlin
sealed interface DsmError {
    data class Network(val cause: Throwable) : DsmError
    data class SslUntrusted(val sha256Fingerprint: String, val host: String) : DsmError
    data class SessionExpired(val code: Int) : DsmError        // 105, 106, 107, 119
    data class TwoFactorRequired(val type: TwoFactorType) : DsmError // 403
    data class PermissionDenied(val code: Int) : DsmError      // 400, 401, 402, 407
    data class ApiUnsupported(val apiName: String) : DsmError  // 102, 103, 104
    data class ServerError(val code: Int, val rawMessage: String?) : DsmError
}
```

---

## 5. 本地数据与安全存储设计

### 5.1 数据库表规划 (`core:database` - Room KMP)

1. **`nas_profiles`（NAS 节点配置表）**
   * `id`, `name`, `host`, `port`, `useHttps`, `sslPolicy`, `pinnedCertSha256`, `quickConnectId`, `username`, `dsmVersion`, `model`, `isActive`, `lastConnectedAt`
   * *注：密码、SID、SynoToken、DeviceId 不落明文库，仅存引用 Key，实体值存入 `core:security`。*
2. **`api_info_cache`（API 路由快照表）**
   * `profileId`, `dsmVersion`, `apiName`, `path`, `minVersion`, `maxVersion`, `updatedAt`
3. **`dashboard_widgets`（控制台小组件布局表）**
   * `profileId`, `widgetType`, `sortOrder`, `isVisible`
4. **`transfer_tasks`（上传/下载传输任务表）**
   * `taskId`, `profileId`, `direction (UPLOAD/DOWNLOAD)`, `remotePath`, `localPath`, `fileName`, `totalBytes`, `transferredBytes`, `status`, `createdAt`

### 5.2 凭据安全存储 (`core:security`)

```kotlin
interface SecureCredentialStore {
    suspend fun saveCredentials(profileId: String, credentials: NasCredentials)
    suspend fun getCredentials(profileId: String): NasCredentials?
    suspend fun updateSession(profileId: String, sid: String, synoToken: String, deviceId: String?)
    suspend fun deleteCredentials(profileId: String)
}
```

---

## 6. UI/UX 与多端自适应架构 (`core:designsystem`)

### 6.1 响应式导航壳层 (`WindowSizeClass`)

| 窗口宽度断点 | 典型设备 | 导航结构 | 内容区布局 |
| :--- | :--- | :--- | :--- |
| **Compact** (`< 600dp`) | Android / iOS 手机 | 底部 `NavigationBar`（4 主入口 + 更多抽屉/页） | 单栏栈式页面 |
| **Medium** (`600dp ~ 840dp`) | 折叠屏 / 平板竖屏 | 左侧 `NavigationRail` | 卡片网格 / 适度双栏 |
| **Expanded** (`> 840dp`) | 平板横屏 / macOS / Win / Linux | 左侧常驻 `PermanentNavigationDrawer`（含顶部 NAS 切换器） | **List-Detail 双栏布局**（如 File Station 左树右文件、Docker 左容器列表右实时日志） |

### 6.2 桌面端专属体验增强
* **窗口状态记忆**：持久化窗口尺寸与位置。
* **键盘快捷键**：文件管理支持 `Cmd/Ctrl + F` 搜索、`Enter` 进入目录、`Backspace` 返回上级、`F5 / Cmd+R` 刷新。
* **拖拽上传**：桌面端 File Station 支持直接将本地文件拖入窗口触发上传队列。

---

## 7. 功能模块与核心 API 映射表

### P0：MVP 核心版
| 模块 | 核心功能 | 关键 `SYNO.*` API |
| :--- | :--- | :--- |
| **认证与节点** | 多节点切换、SSL/TOFU、2FA/OTP、记住设备、关机/重启/WOL | `SYNO.API.Info`, `SYNO.API.Auth`, `SYNO.Core.System` |
| **控制台** | 系统健康、存储概览、资源简图、在线用户、计划任务、最新日志、通知 | `SYNO.Entry.Request` (Compound), `SYNO.Core.System.Utilization`, `SYNO.Storage.CGI.Storage`, `SYNO.Core.CurrentConnection`, `SYNO.Core.Desktop.Defs` |
| **文件管理** | 共享目录浏览、搜索、收藏、新建/重命名/移动/复制/删除、压缩解压、上传下载队列、共享链接 | `SYNO.FileStation.List`, `SYNO.FileStation.Search`, `SYNO.FileStation.Favorite`, `SYNO.FileStation.CreateFolder`, `SYNO.FileStation.Rename`, `SYNO.FileStation.CopyMove`, `SYNO.FileStation.Delete`, `SYNO.FileStation.Compress`, `SYNO.FileStation.Extract`, `SYNO.FileStation.Upload`, `SYNO.FileStation.Download`, `SYNO.FileStation.Sharing` |

### P1：V1.0 系统运维与高频套件
| 模块 | 核心功能 | 关键 `SYNO.*` API |
| :--- | :--- | :--- |
| **资源监控** | CPU/内存/网络/磁盘/卷实时图表、服务与进程、连接用户与限速 | `SYNO.Core.System.Utilization`, `SYNO.Core.System.Process`, `SYNO.Core.CurrentConnection` |
| **存储管理员** | 存储池、存储卷、硬盘健康与 S.M.A.R.T.、Tiering 状态 | `SYNO.Storage.CGI.Storage`, `SYNO.Storage.CGI.Smart`, `SYNO.Storage.CGI.HddMan` |
| **套件中心** | 已安装/全部/社群套件浏览、启停、安装与卸载 | `SYNO.Core.Package`, `SYNO.Core.Package.Server`, `SYNO.Core.Package.Control`, `SYNO.Core.Package.Installation` |
| **控制面板** | 信息中心、共享文件夹、用户与群组、计划任务（运行/日志）、外接设备弹出、DDNS/网络、SSH 开关、系统更新 | `SYNO.Core.System`, `SYNO.Core.Share`, `SYNO.Core.User`, `SYNO.Core.Group`, `SYNO.Core.TaskScheduler`, `SYNO.Core.ExternalDevice.*`, `SYNO.Core.DDNS.*`, `SYNO.Core.Terminal`, `SYNO.Core.Upgrade.*` |
| **Container Manager** | 容器列表、启停/重启、资源占用、实时日志、镜像、Compose Project | `SYNO.Docker.Container`, `SYNO.Docker.Container.Log`, `SYNO.Docker.Image`, `SYNO.Docker.Project` |
| **Download Station** | 任务列表、新建磁力/种子/HTTP、暂停/恢复/删除、文件筛选、限速 | `SYNO.DownloadStation2.Task` (兼容 `SYNO.DownloadStation.Task`), `SYNO.DownloadStation.Info` |
| **VMM & 日志中心** | 虚拟机开关机/状态、日志中心概览与筛选 | `SYNO.Virtualization.Guest`, `SYNO.Virtualization.Host`, `SYNO.LogCenter.History` |

### P2：V2.0 进阶扩展
* **QuickConnect 解析与竞速择优**（`global.quickconnect.to/Serv.php` → 内网直连 / 公网 / 中继自动切换）
* **媒体与文档在线预览**（图片浏览、代码/文本查看器、PDF、音视频流）
* **Synology Photos**（`SYNO.Foto.*` 浏览与相册备份）
* **SSH 终端、SAN Manager (iSCSI)、安全顾问、应用生物识别锁**

---

## 8. 测试与质量保障策略

1. **DSM 7.3 & 7.4 API 快照合约测试（核心防回归机制）**
   * 在 `core/synology-api/src/commonTest/resources/` 中维护脱敏后的 `api_info_dsm_7_3.json` 与 `api_info_dsm_7_4.json` 真机快照。
   * 单元测试自动校验所有注册的 `SynoApiSpec` 在两份快照中均能成功解析且版本合法，避免线上出现 `104 (version not supported)`。
2. **协议层单元测试（Ktor `MockEngine`）**
   * 覆盖：正常登录 + `SynoToken` 注入、2FA 拦截与重试、Session `119` 过期静默续签并重放、Compound 请求部分失败容错、异常 JSON 字段前向兼容。
3. **跨端构建 CI**
   * GitHub Actions 并行验证：Android APK 构建、Desktop (macOS/Windows/Linux) 打包、iOS Framework 编译与全量 `commonTest`。

---

## 9. 分阶段开发路线图

| 阶段 | 目标 | 核心交付物 |
| :--- | :--- | :--- |
| **Phase 0：工程与协议基座** | 跑通三端构建与 DSM 7.3/7.4 通信 | CMP 多模块工程骨架、`core:network`（含 TOFU SSL）、`core:synology-api`（Auth v6/v7 + `ApiRegistry` + Compound）、三端自适应导航壳层 |
| **Phase 1：MVP 可用版** | 满足日常状态查看与文件管理 | 多 NAS 节点管理 + 控制台 Dashboard + File Station 基础读写/上传下载队列 + 电源管理 |
| **Phase 2：V1.0 完整管理版** | 覆盖核心运维与高频套件 | 资源监控实时图表 + 存储空间/S.M.A.R.T. + 套件中心 + 控制面板核心项 + Container Manager + Download Station |
| **Phase 3：V2.0 进阶打磨** | 补齐生态体验与桌面端增强 | QuickConnect 智能择优 + VMM + 日志中心 + 在线预览 + 桌面端快捷键/拖拽上传 + 应用锁 |
