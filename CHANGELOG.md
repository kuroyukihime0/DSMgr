# Changelog

本文件记录 **DSMgr** 每个正式版本的核心变更。每次推送 `v*.*.*` 标签时，CI 会自动提取对应版本章节作为 GitHub Release 正文，并同步展示在客户端的「发现新版本」更新弹窗中。

---

## [v1.8.11] - 2026-12-26

### AI 运维助手三模式审批（含独立大模型风险审核）与最新主流模型列表
- **按会话独立切换的三种执行审批模式**：
  - 支持在输入框上方一键切换当前会话的审批策略：**完全手动审核（默认）**、**AI 自动审核** 与 **完全自动执行**（开启完全自动前弹出风险确认）；模式按会话持久化至本地 SQLite（自动平滑迁移旧库），新建会话默认保持手动审核；
  - **独立大模型风险审核（`AgentRiskReviewer`）**：在「AI 自动审核」模式下，每次变更或高危工具调用均通过完全隔离的非流式请求（不污染主会话上下文、不传入工具列表）提交大模型评估风险，低风险操作自动放行并标注审核理由，高风险操作转手动确认并在审批卡片中展示风险说明；
  - **严格安全防线与热切换**：支持推理模型 `<think>` 剥离与多 JSON 注入拦截、超长命令/参数（> 6000 字符）自动 Fail-closed、网络/解析异常自动降级手动确认、前置高危命令/工具确定性护栏（拦截 `rm -rf /` 与 `/volume*/*`、格式化/裸盘写入、`curl|bash`、`base64 -d|sh`、重启、清空回收站、SSH 修改等），以及 `o4-mini` 等推理模型 `max_completion_tokens` 自动适配；支持在等待审批或审核飞行中即时热切换模式；
  - 工具卡片新增 `AI 审核中`、`AI 已审核`、`自动执行` 状态徽标与审核理由回看，并补齐简中 / 繁中 / 英 / 德 / 西 5 语种文案。
- **更新各大平台最新官方常用模型与快选配置**：
  - 同步更新 DeepSeek（`deepseek-flash` / `deepseek-v4-pro`）、OpenAI（`gpt-6.3-astra` / `gpt-6.2-sol` / `gpt-6.1-terra` / `gpt-6-luna` / `o4-mini`）、Anthropic（新增官方 OpenAI 兼容预设，`claude-opus-5-6` / `claude-sonnet-5-6` / `claude-haiku-5-5` / `claude-fable-5-2`）、Gemini（`gemini-4-carbon` / `gemini-4-neon` / `gemini-4-hydrogen` / `gemini-helium` / `gemini-3.8-flash`）、OpenRouter 与 Ollama（`qwen4` / `qwen3-coder` / `gemma4` / `llama4:scout` / `deepseek-r1:14b` / `gpt-oss:20b`）最新常用模型；
  - 模型配置弹窗新增按当前端点自动匹配的**常用模型快捷标签列表**（自定义中转站提供跨平台主流快选），同时完整保留模型名称自由自定义输入与一键清空。

---

## [v1.8.10] - 2026-12-25

### 修复 ghcr.io 等第三方镜像更新 1050 失败与错误提示被吞问题
- **第三方镜像源自动无缝回退至托管宿主机终端 `docker pull`**：
  - 针对 DSM Container Manager 原生 `SYNO.Docker.Image` 拒绝未登记第三方注册表（`ghcr.io`、`lscr.io`、`quay.io` 等返回错误码 `1050`）的系统限制，在 `ContainerRepository` 中实现自动兜底机制：检测到已安装托管「宿主机终端」时自动通过租赁机制唤醒执行原生 `docker pull`（兼容 Container Manager 与旧版 Docker 套件路径），实时将下载进度推送至更新弹窗，拉取完成后无缝衔接 Compose 项目（`clean_stream` → `build_stream`）与单容器重建；未安装托管终端时给出清晰引导提示；
  - 抽离通用非交互终端执行器 `TerminalCommandExecutor`，完善跨分片 `\r\n` / `\r` 规范化（避免常规输出出现双倍空行同时保留拉取进度行刷新）、`stty -echo` 消除 PTY 80 列回显污染、`OccupiedByOtherClient` 快速失败，以及取消/超时自动发送 `Ctrl-C` 并在 `NonCancellable` 块中可靠关闭会话与释放租赁；
  - 强化安全与权限边界：AI 镜像工具（`update_docker_image` / `manage_docker_image` / `create_container`）严格遵循「允许 AI 使用宿主机终端」开关，排除本地 10 分钟轮询超时与会话过期/网络错误误触发二次回退，并为镜像仓库路径增加 OCI 白名单字符校验。
- **修复 Docker 镜像更新吞报错与手动拉取体验**：
  - 修复 `DockerScreen` 单个镜像更新失败后调用 `reload()` 将 `errorText` 清空导致弹窗静默消失且无报错的问题（新增 `clearError` 参数，失败时立即关闭进度框并持久化展示错误）；
  - 手动拉取镜像弹窗升级为 `pullImageAndWait`（自动支持 `ghcr.io` 等第三方源）、新增顶部可取消拉取 Banner 并与一键更新状态互斥；补齐 `TerminalCommandExecutorTest` 与 `ContainerRepositoryUpdateTest` 全量回归单测。

---

## [v1.8.9] - 2026-12-25

### 修复 ghcr.io 等第三方镜像源拉取与一键更新报错
- **修复 `SYNO.Docker.Image` `pull_start` 误拼 `docker.io/` 前缀问题**：
  - 在 `ContainerManagerApi.pullImageStart` 中新增 `splitPullImageParams`：对第三方注册表镜像（如 `ghcr.io`、`lscr.io`、`quay.io`、`localhost:5000` 及私有仓库）按 DSM「从 URL 添加」规范自动拆分为 `registry=<域名>` + `repository=<路径>` + `tag=<标签>`，彻底解决更新 `ghcr.io/iky002/ambra:latest` 等镜像时被 DSM 错拼为 `docker.io/ghcr.io/...` 导致 `pull access denied` 的问题；
  - 对带 `docker.io/`（含 `docker.io/library/`、`index.docker.io/`）前缀的镜像自动剥离前缀走 DSM 默认 Docker Hub，避免出现重复 `docker.io/docker.io/...`；
  - 统一覆盖客户端镜像一键更新、手动拉取镜像弹窗以及 AI 助手 `update_docker_image`、`manage_docker_image(pull)`、`create_container` 全部拉取入口。
- **边界输入校验与规范化加固**：
  - 支持直接粘贴带 `https://` / `http://` 前缀的镜像地址，拒绝其他非 HTTP scheme、`@sha256:...` digest 拉取、冲突 tag / 尾冒号空 tag / 多冒号、非法 `host:port`、多余斜杠及控制字符/空白输入，同时统一将 `registry` 与仓库路径归一化为小写（保留 `tag` 大小写敏感）；
  - 移除 `DockerScreen` 手动拉取弹窗中的重复手写切分逻辑，统一交由 `splitPullImageParams` 校验；同步修复 `OciRegistryClient` 对 `localhost` 大小写不一致的问题，并补齐 30+ 项边界回归单元测试。

---

## [v1.8.8] - 2026-12-24

### 修复 Docker 镜像一键更新与 Compose 项目报错 2104
- **根治 `SYNO.Docker.Project` 数字开头 UUID 报 `code 2104` 错误**：
  - 修复 `ContainerManagerApi` 中 `SYNO.Docker.Project` 所有带 `id` 参数的请求（`get`、`update` 及 `start/stop/restart/build/clean/delete` 全部流式与非流式变体），统一按 DSM Web UI 规范做 JSON 字符串引号编码（`"<uuid>"`）并在请求与响应解析处一致处理首尾空白与空 ID 校验，解决存在数字开头 UUID（如 `17ec52bc-...`）的 Compose 项目时点击镜像「一键更新」报错 `加载容器失败：服务端返回错误（code 2104）` 的问题；
  - 加固 `listProjects()` 解析逻辑，兼容嵌套 `projects` 对象映射并自动过滤非项目元数据节点。
- **镜像更新计划拉取限流与安全护栏对齐**：
  - 为 `DockerScreen` 与 AI 工具 `update_docker_image` 批量拉取 Compose YAML 增加并发上限（`Semaphore(6)`）与 fail-fast 及时取消，失败提示清晰展示具体项目名并同步清理旧状态 Banner；
  - 将客户端 `buildUpdatePlan()` 的托管 `dsmgr-host-shell` Compose 项目保护与 AI 侧对齐（排除托管项目并在共用镜像时禁用 DSM 原生 `upgrade_start` 防误重建）；
  - 补齐数字开头 UUID、首尾空白、非 stream 回退路径及 `listProjects` 元数据过滤等回归单元测试。

---

## [v1.8.7] - 2026-12-22

### 客户端全屏文本编辑器与 AI 精准局部编辑能力
- **File Station 全屏文本编辑器（支持最高 2 MB UTF-8 文本文件）**：
  - 替换原弹窗预览为全屏文本编辑器，内置 1:1 对齐行号栏（支持大字体自适应与关闭/开启自动换行切换）、YAML / JSON / INI & `.env` / Shell / 代码 / Markdown & XML 轻量语法高亮、折叠式查找与局部替换栏（支持大小写切换 `Aa`、匹配高亮与上/下一个自动滚动定位、`Enter / Shift+Enter` 快捷跳转、单处替换推进与全部替换）；
  - 全链路无损保存：下载与写回均严格保留原文件 `LF / CRLF` 换行符与 `UTF-8 BOM`，并在打开前自动拦截超过 2 MB、二进制（含 NUL 字节）及非 UTF-8 文件防止写坏原文件；
  - 交互与快捷键完善：支持未保存修改 `*` 脏标记、退出二次确认弹窗（保存并退出 / 放弃更改）、`Cmd/Ctrl + S` 保存 / `Cmd/Ctrl + F` 查找 / `Esc` 关闭、移动端返回键拦截保护，以及扩展常见配置文件（`Dockerfile`、`Makefile`、`.env*`、`.gitignore`、`toml`、`sql` 等）单击直达编辑，同时对图片与文本文件区分「预览」与「编辑文本」菜单项。
- **AI 运维助手升级 `read_text_file` 并新增 `edit_text_file`（内置 54 项工具）**：
  - `read_text_file` 升级支持 2 MB 完整读取与可选 1-based `start_line` / `end_line` 按行切片、行号前缀及编码/换行符元信息，防越界与防超长单行死循环，超过 2 MB 的纯文本自动回退头段预览（二进制文件直接拦截防乱码）；
  - 新增 `edit_text_file`（`MUTATION` 风险确认），支持批量 `edits: [{old_text, new_text, replace_all?}]` 与单处快捷参数 `old_text` / `new_text`，严格唯一匹配校验（非唯一需提供上下文或显式 `replace_all=true`），保留原文件换行符与 BOM 写回并返回精简 Unified Diff（防大行距 32 位整数溢出）；
  - 补齐 5 种语言编辑器与工具本地化文案、系统提示词以及 `FileStationApiTest` / `TextFileEditEngineTest` / `DsmNewToolsTest` 全量回归单元测试。

---

## [v1.8.6] - 2026-12-22

### AI 运维助手全链路工具能力全面补齐（内置 53 项工具）
- **File Station 文件搜索、批量管理与视觉看图**：
  - 新增 `search_files`（递归通配符/关键字搜索）、`view_nas_image`（读取 800 KB 内 JPEG/PNG/WebP/GIF 图片供视觉模型分析，并通用化多模态附件提示文案）、`copy_or_move_files`（批量复制/移动并拦截自包含目录与原地移动）、`manage_archive`（ZIP 压缩/多格式解压并防止输出压缩包落入源目录）与 `empty_recycle_bin`（清空顶层共享文件夹 `#recycle` 回收站）；同步强化 `validateNasAbsolutePath` 控制字符过滤。
- **Docker 镜像更新检测、一键重建与悬空清理**：
  - 新增 `check_docker_image_updates`（跨 Docker Hub、`ghcr.io`、`lscr.io`、`quay.io` 及私有仓库检测更新）与 `update_docker_image`（按与 UI 一致的归属规则无感重建受影响的运行中 Compose 项目与单容器，自动排除托管 `dsmgr-host-shell` 项目/容器并在共用镜像时禁用服务端原生升级防误重建）；
  - 增强 `manage_docker_image`（新增 `prune` 清理 `<none>` 悬空镜像、`pull` 改用轮询等待拉取完成、统一 `repo:tag` 拆分与校验）及 `control_compose_project`（新增 `rebuild` 干净重建与 fail-closed 保护）。
- **套件中心升级、DSM 系统通知与 Synology Photos 搜索/相册管理**：
  - 增强 `list_packages` 展示可用更新版本，为 `control_package` 新增 `upgrade`（`DANGEROUS` + fail-closed 核验可用更新并透传升级链接）；
  - 增强 `get_control_panel_info` 新增 `notifications` 分区查看 DSM 系统告警通知，新增 `clear_dsm_notifications`（`DANGEROUS`）清空系统通知；
  - 新增 `search_photos`（个人/共享空间关键字搜索照片与视频）与 `manage_photo_album`（新建相册及向相册批量添加照片）；
  - 补齐全部 53 项工具的 5 种语言标题与摘要本地化、系统提示词与全覆盖回归单元测试。

---

## [v1.8.5] - 2026-12-22

### AI 运维助手 Docker 容器与 Compose 创建/生命周期能力补齐
- **新增 `create_container` 工具与底层容器创建 API**：
  - 在 `ContainerManagerApi` 与 `ContainerRepository` 实现 `createContainer`（对接 DSM `SYNO.Docker.Container` `create` 的标准 `profile` JSON，支持 `bridge` / `host` / `none` / 自定义网络、端口映射、卷挂载、环境变量、内存上限、自动重启、高权限、`cmd` 与 `is_run_instantly`），并新增 `pullImageAndWait` 轮询拉取状态直至完成；
  - 向 AI Agent 开放 `create_container`（`DANGEROUS` 风险确认），支持直观字符串数组参数（`ports`、`volumes`、`env`）与严格类型/镜像/挂载路径校验，默认在本地缺少镜像时自动拉取并等待完成后再创建启动；确认卡片预览自动对敏感环境变量及 URL 内嵌凭据（`scheme://user:pass@host`）脱敏，并同步补齐 5 种语言工具本地化标题与摘要。
- **全面增强 `create_compose_project` 与 `control_compose_project`**：
  - `create_compose_project` 新增 `auto_create_folder`（默认 `true`，逐级确保 `share_path` 子目录存在并准确透传权限或父共享文件夹缺失错误）与 `auto_build`（默认 `true`，创建后自动匹配新建项目 ID 并执行构建启动），同时禁止抢占托管的 `dsmgr-host-shell` 名称或 `container_name`；
  - `control_compose_project` 补齐 `clean`（清理容器与网络，保留 YAML 与卷）和 `delete`（删除项目）操作，定级为 `DANGEROUS` 并对托管的 `dsmgr-host-shell` 项目采用 fail-closed 安全保护；
  - 补齐 `ContainerManagerApiTest`、`ContainerRepositoryUpdateTest` 与 `DsmNewToolsTest` 回归单元测试。

---

## [v1.8.4] - 2026-12-18

### 桌面端应用内更新下载与安装
- **桌面端（macOS / Windows / Linux）全面支持应用内下载并直接唤起系统安装器**：
  - 统一全平台安装包后缀判定（Android `.apk`、iOS `.ipa`、macOS `.dmg`、Windows `.msi`、Linux `.deb`），桌面端检测新版本后可直接在更新弹窗内流式下载安装包并展示实时进度条，下载完成后自动拉起对应系统安装程序（macOS `open` 挂载打开 `.dmg`、Windows `msiexec /i` 启动 `.msi` 向导、Linux `xdg-open` 唤起软件安装器并在无关联时打开所在目录提示路径）；
  - 全链路安全与健壮性加固：强制 HTTPS 下载与合法 URL scheme 校验、`socketTimeoutMillis = 300_000L` 防大包超时、`Content-Length` 下载完整性防截断校验、`.part` 原子落盘与 Windows 文件锁退避重命名、所有子进程重定向 stdout/stderr 至 `DISCARD` 防管道阻塞；
  - 将 `~/.dsmgr/cache/updates` 接入桌面端本地缓存大小统计与一键清理，全程不跟随符号链接安全删除（`LinkOption.NOFOLLOW_LINKS`），并对下载中与刚拉起安装器的安装包提供并发清理保护；
  - 优化更新弹窗状态机：安装器拉起后（`ReadyToInstall`）确认按钮自动切换为「关闭」，杜绝误触二次重复下载；外部浏览器打开重试成功自动清除历史错误状态；
  - 为 Windows `nativeDistributions` 补齐固定 `upgradeUuid`，支持后续 `.msi` 安装包原地覆盖升级；同步补齐全平台与桌面端更新单元测试。

---

## [v1.8.3] - 2026-12-18

### 问题修复与上传协议加固
- **彻底修复文件上传、文本创建/编辑、AI `write_text_file` 与相册上传触发 `Server returned error (code 101)` 的问题**：
  - 根因定位：Ktor 3.1.2 `MultiPartFormDataContent` 默认输出不带双引号的 `name=api` 且为每个子 part 注入非标 `Content-Length`，同时 multipart 上传请求 URL 缺少 `api`/`version`/`method` query 参数，导致 Synology DSM `entry.cgi` 无法解析路由参数并直接返回错误码 `101`；
  - 在 `SynologyApiClient` 新增标准 RFC 7578 `buildMultipartFormBody`，使用纯字母数字 boundary（`DSMgrBoundary` + 24 位十六进制）、无 `charset` 外层 `Content-Type`、精确外层 `Content-Length`、全字段双引号 `name="..."`（无子 part `Content-Length`）、保留键去重（`api`/`version`/`method`/`file`）且严格将 `file` 置于末尾，并在 `uploadAuthenticatedMultipart` URL query 显式携带 `api`/`version`/`method`，一次性修复 FileStation（本地上传、新建/编辑文本、AI 写入文件）与 Photos（时间线/文件夹/共享空间上传）全链路上传；
  - 同步为大文件流式下载与 multipart 上传显式设置 `socketTimeoutMillis = 300_000L`，避免在长传输或服务端落盘期间误触全局 30 秒超时。
- **路径规范化与文件名校验一致性加固**：
  - 抽取公共 `normalizeDsmFolderPath` 统一供 `FileStationApi` 与 `TransferRepository` 复用，自动折叠连续斜杠 `//`、裁剪首尾空白并拦截空路径、根目录 `/`、空白路径段及 `.`/`..` 遍历段；
  - 统一 `FilesScreen` 与 `DsmFileTools` 文件名规则（新增禁止双引号 `"` 与 `0x7F` 控制字符），在「新建并上传文本文件」弹窗补齐非法文件名错误提示，并同步更新 5 种语言提示文案；
  - 补齐 `FileStationApiTest` 与 `PhotosApiTest` 线级（wire-level）multipart 协议回归测试（覆盖普通文件、0 字节文件、UTF-8 中文文件名、鉴权头、`119` 会话过期及异常路径拦截）。

---

## [v1.8.2] - 2026-12-18

### AI 运维助手体验升级与问题修复
- **修复桌面端（Desktop）Agent 流式输出被缓冲、一次性吐出的问题**：
  - 在 `DsmAgentService` 请求头显式声明 `Accept-Encoding: identity`、`Cache-Control: no-cache` 及兼容 JSON 的 `Accept: text/event-stream, application/json;q=0.9, */*;q=0.1`，禁止 OkHttp 自动注入 `Accept-Encoding: gzip` 导致中转站/代理对 SSE 进行压缩缓冲；
  - 改为统一通过 `bodyAsChannel()` 增量嗅探首行（自动去除 UTF-8 BOM），即使代理返回 `text/plain` / `application/octet-stream` 也能逐段实时流式上屏，同时正确捕获 `text/event-stream` 下的纯 JSON 错误响应。
- **容器与宿主机命令卡片展示实际命令与 AI 简短说明**：
  - 为 `exec_container_shell` 与 `exec_host_shell` 新增可选 `description` 参数并引导模型用用户语言给出简短用途说明，同步将 `commandText` / `commandDescription` 持久化至 SQLite 并纳入历史会话检索索引（100% 向后兼容旧会话记录）；
  - 执行后在工具卡片中以柔和次级文案展示 AI 命令说明、以浅色等宽命令条展示实际执行的原始命令（折叠 2 行预览，展开后支持滚动与无 `$ ` 前缀污染的纯净复制，且展开态框选复制不再误触折叠卡片）。
- **运行中支持 Pending 待发送队列（排队、编辑、删除与自动续发）**：
  - AI 思考或执行工具期间输入框保持可用，支持按 `Enter` 或点击右侧入队按钮（含终端「AI 接管」）将后续指令加入待发送队列，当前轮次正常完成后自动按顺序续发；
  - 输入区上方展示待发送队列托盘，支持原位内联编辑（自动聚焦、`Enter` 保存、`Esc` 取消，编辑期间自动暂挂防误发）、单条删除与一键清空；主动点击「停止」或当前轮次异常中断时保留队列不丢失并暂停自动续发，支持手动点击「立即发送」；
  - 同步补齐 5 种语言 UI 文案与 `exec_host_shell` 本地化标题，并新增 Desktop OkHttp 端到端流式与队列状态机回归测试。

---

## [v1.8.1] - 2026-12-18

### 问题修复与稳定性加固
- **彻底修复 Docker Compose 镜像一键更新与 DSM Container Manager 官方行为不一致的问题**：
  - 对齐 DSM 7.2+ Container Manager 官方前端实现：项目操作优先调用 `*_stream`（`clean_stream` / `build_stream` / `start_stream` / `stop_stream` / `restart_stream`），仅在旧版服务端返回 `ApiUnsupported`（102/103/104）时回退非流式接口；
  - 放开 DSM 原生 `SYNO.Docker.Image` `upgrade_start / upgrade_status` 一键更新快路径，所有已被 DSM 标记可更新且单 Tag 匹配的镜像（含 Compose 项目内镜像）直接复用官方更新能力并展示 `current/total` 进度，且不再在已启动任务超时/失败时并发发起冲突重建；
  - 对 `ghcr.io` 等非原生镜像，拉取完成后改为仅对运行中的受影响 Compose 项目按 **`clean_stream`（清理旧容器与网络、保留数据卷与 YAML）→ `build_stream`（原地重建启动）** 顺序执行，彻底根治固定 `container_name` 下出现 `<12位hash>_<name>` 残留容器及 DSM 网页端报错「容器 undefined 不存在」的问题；已停止的 Compose 项目不再被误启动。
- **Compose 归属识别、流式响应解码与批量更新编排全面加固**：
  - `DockerImageRefUtils` 新增 `extractComposeServiceNames` 与 `matchesComposeDefaultName`，支持带注释、锚点、引号与空映射的 YAML 并精确匹配默认命名规则；`recreateContainerFromProfile` 增加多字段及全量 `Labels` 的 Compose 容器硬性安全网，绝不对 Compose 托管容器误执行单容器删除重建；
  - 重构 `executeUpdateAll` 批量更新为单次快照 + 动态登记待重建项目模式，解决同一 Compose 项目多镜像部分失败或原生更新运行期回退导致的漏重建问题；并对 `clean -> build` 与 `delete -> create` 后半段增加 `NonCancellable` 防中断保护，同时收紧 `UPGRADING_NATIVE` 阶段取消按钮防止锁提前释放；
  - 加固 `decodeStreamUnit` / `decodeTaskProgress`，修复 `"error": false/0` 误报、非空 JSON 错误对象漏报、美化 JSON 吞掉错误码 `103`、负退出码与 SSE `data:` 前缀解析问题，并补齐三模块回归单元测试。

---

## [v1.8.0] - 2026-12-18

### 全新重磅功能
- **全 Registry 非固定版本镜像更新检测（全面支持 `ghcr.io` 等第三方镜像源）**：
  - 内置纯 KMP **OCI Distribution Spec（Registry HTTP API v2）** 检测客户端，全面覆盖 `ghcr.io`、`lscr.io`、`quay.io`、`gcr.io`、`docker.io` 及自定义私有仓库；自动处理匿名 Bearer Token 鉴权、跳过多架构 attestation 清单并按 NAS 架构匹配远端 `config.digest` 与本地 `Image ID`，彻底补齐 DSM Container Manager 无法检测 `ghcr.io` 更新的短板；
  - 默认聚焦浮动 Tag（`latest`、`stable`、`main`、`v1`、`alpine` 等），支持一键切换「包含固定版本号」；Docker Hub 镜像若已被 DSM 原生标记 `upgradable=true` 则直接快速命中，不浪费拉取配额。
- **类似 Container Manager 的「一键无感更新镜像并自动重建容器 / Compose」**：
  - 点击镜像页「一键更新 / 全部更新」或容器/Compose 卡片上的「有更新」徽章后，自动并发反查并展示受影响的 **Compose 项目** 与 **普通单容器** 清单，可选勾选更新后清理旧 `<none>` 悬空镜像；
  - 先通过 `SYNO.Docker.Image` `pull_start / pull_status` 后台拉取新镜像（拉取期间旧容器全程不停机并实时展示已下载大小），随后按需调用 `SYNO.Docker.Project` `build_stream` 增量重建 Compose 项目，以及读取并清洗原生 Container Profile 原地重建普通单容器（100% 保留卷、端口、环境变量与网络，仅恢复原运行状态；自动保护系统套件容器与 `dsmgr-host-shell` 托管容器）；
  - 拉取阶段支持随时取消，重建阶段支持隐藏弹窗至顶部进度横幅后台执行。
- **终端单条/超屏命令输出一键复制**：
  - `Vt100TerminalBuffer` 扩展回滚缓冲至 `2500` 行，自动追踪每次提交命令的逻辑输出区间（`clear` 后仍严格有序），并在复制提取时自动还原终端自动折行（超宽 JSON/日志不再出现多余换行）；
  - 终端顶栏新增复制入口，支持 **一键复制最近一条命令的完整输出（跨屏无截断）**、**一键复制全部历史输出**，以及按最近命令逐条复制或打开「查看/框选」分块懒加载预览自由局部选段复制。

---

## [v1.7.4] - 2026-12-14

### 安装包瘦身与构建优化
- **Android 正式版启用 R8 Full Mode 裁剪与资源压缩**：开启 `isMinifyEnabled = true`、`isShrinkResources = true` 并接入 `proguard-android-optimize.txt` 与精简应用侧规则 `composeApp/proguard-rules.pro`（复用各依赖库 Consumer Rules、保留可还原行号堆栈），Android Release APK 体积大幅缩减至约 **2.6 MB**，同时提升运行时性能。
- **iOS 正式版启用符号剥离与死代码裁剪**：在 `iosApp/project.yml` Release 配置中显式开启 `DEAD_CODE_STRIPPING`、`DEPLOYMENT_POSTPROCESSING` 与 `STRIP_INSTALLED_PRODUCT`，进一步精简未签名 IPA 二进制体积。

---

## [v1.7.3] - 2026-12-09

### 稳定性加固与相册细节修复
- **全站 `BindPagerTabSync` 极端时序竞态消除**：引入 `PagerSyncTracker` 同步标记外部点击目标与来自 Pager 的回写来源，彻底消除惯性停稳瞬间点击 Tab 被弹回旧页、以及打断跨页动画继续拖拽时被反向抢占手势的问题；同步补齐 `LaunchedEffect(pagerState, selectedPage)` 与 `selectedPage >= 0` 保护。
- **相册交互与状态一致性打磨**：
  - **右侧时间轴滑块加固**：`TimelineEdgeScrubber` 改为 `.pointerInput(Unit)` + `try/finally` 复位 `isDragging`，避免拖动中容器高度变化导致气泡常驻；空闲态移除 26dp 单击拦截，解决 7–9 列高密度模式下最右列照片点击被误吞问题；
  - **保留个人/共享空间各自滚动位置**：切回已缓存空间时不再强制滚回顶部，未命中缓存时在加载前调用非挂起 `requestScrollToItem(0)`，避免网络返回后打断用户滚动；
  - **批量删除防串台与空态可下拉刷新**：批量删除期间禁止切换 Tab 并通过 `reloadSeq` 校验结果落盘；相册 3 处空态统一接入 `DsmgrEmptyState` 支持下拉刷新。

---

## [v1.7.2] - 2026-12-08

### 问题修复
- **彻底修复相册滑动切换个人空间 / 共享空间后无法点击照片与无法滚动列表**：
  - 将 `PhotosScreen` 的 `allPhotosGridState` 与 `foldersGridState` 拆分为各 Tab 独立实例，彻底消除 `HorizontalPager` 滑动切换时同一 `LazyGridState` 在相邻活跃页面间迁移导致的滚动与点击异常；
  - `PhotosScreen.switchTab` 改为基于实时 `MutableState`（`activeTabName`）判重，消除快速往返滑动在重组前丢失切回回调的问题。
- **全站 `HorizontalPager` 滑动同步可靠性加固（`BindPagerTabSync`）**：
  - 通过原子快照（`PagerSyncSnapshot`）同步监听 `currentPage`、`settledPage`、`isScrollInProgress` 与 `programmaticTargetPage`，滑动中实时响应、静止后强制按 `settledPage` 兜底对齐，防止相册卡在不可交互的 `PhotosTabPeekPlaceholder`，并同步加固首页根 Tab、控制面板、Docker、下载中心、日志中心与套件中心共 7 个滑动分页页面。

---

## [v1.7.1] - 2026-12-08

### 终端引擎升级与 AI 运维协同
- **全新纯 KMP 2D VT100/xterm 终端引擎**：全面升级容器与宿主机终端渲染核心，完整支持备用屏缓冲区（`CSI ?1049h/l`、`?1047h/l`、`?47h/l`）、光标绝对/相对定位、滚动区域（`DECSTBM`）、行内编辑、反显（`7m/27m`）及 16/256/24-bit 真彩色。
  - 运行 `top` / `htop` / `watch` / `less` / `vim` / `nano` 等全屏实时刷新程序时原地平滑刷新，不再刷屏堆积，退出后自动恢复主屏历史记录。
  - 备用屏采用无折行固定网格并支持双向滚动，视口缩放自动防抖同步 PTY 尺寸（`SIGWINCH`），底部快捷栏新增 `q` 键方便移动端一键退出 `top` / `less`。
- **终端一键 AI 接管**：终端顶部栏新增「AI 接管」入口，点击输入问题（或留空自动分析）即可抓取最近终端命令与纯净输出，并自动明确告知 AI 运维助手当前环境为 **NAS 宿主机终端（`exec_host_shell`）** 或指定 **Docker 容器（`exec_container_shell`）**，无缝发起排查与修复会话；宿主机终端转交 AI 时自动跳过退出停机，避免与 AI 后续命令执行冲突。

---

## [v1.7.0] - 2026-12-08

### 全新重磅功能
- **免 SSH 宿主机终端（Host Shell）**：无需开启 NAS 22 端口、无需额外反代或第二套密码，直接复用当前 DSM HTTPS 账户会话与原生 `/docker/ws` 加密通道进入 NAS 宿主机完整命令行。
  - **透明安心的一键引导部署**：首次进入提供清晰架构与安全说明（轻量 `alpine:3.21` Compose 项目、复用 DSM 账户鉴权、`network_mode: none` 完全断网 + 只读根文件系统），支持自定义存放路径、部署前预览完整 `docker-compose.yml` 与 4 步实时部署进度。
  - **全生命周期防重复托管**：固定托管名称 `dsmgr-host-shell` 与模板版本号标签，彻底防止重复安装；支持一键唤醒连接、版本检测与重建升级、彻底卸载清理、半安装状态自动自愈，并在 Docker 容器列表中标注「DSMgr 托管」徽标。
  - **退出自动停机与会话租约保护**：默认开启「退出终端后自动停止容器」，平时零特权容器常驻；内置并发租约引用计数，保障手动终端与 AI 助手并发使用时互不提前停机。
- **AI 运维助手接入宿主机命令能力（`exec_host_shell`）**：在已部署托管容器且开启「允许 AI 助手调用宿主机终端」开关时，AI 运维助手可请求执行 NAS 宿主机诊断命令（含 `/usr/syno/bin` 群晖命令路径），强制 `DANGEROUS` 人工审批弹窗确认，自动按需唤醒与停机。

---

## [v1.6.7] - 2026-12-08

### 问题修复与全站体验打磨
- **修复 Docker 容器列表 CPU / RAM 全为 `0% / 0 MB`**：`ContainerManagerApi` 兼容解析 DSM 7 `SYNO.Docker.Container` `list` 的 `cpu` / `memory` / `memoryPercent` 及嵌套指标字段，并在运行中容器缺少指标时自动兜底调用 `SYNO.Docker.Container.Resource` `method=get` 按名称/ID 合并实时资源；内存展示按 `KB / MB / GB` 自适应格式化。
- **全站功能入口图标与暗黑模式配色统一**：在 `DsmgrExtendedColors` 集中定义亮/暗自适应语义色（暗黑模式自动提亮对比度并提升徽章底色透明度），统一接入右上角「切换工具」弹窗、运维中心（含日志中心）、仪表盘快捷工具条、桌面端侧边导航栏与相册系统相册卡片。
- **移动端窄屏布局与交互全面优化**：
  - **套件中心**：重构 `PackageCard` 为上下两行布局，有更新时套件名称不再被升级与启停按钮挤压截断；
  - **文件管理**：列表副标题补齐文件/目录修改时间并增加单行省略保护；
  - **控制面板**：4 栏分段器自动收紧内边距（英文 `Shared Folders` 精简为 `Shares`），消除窄屏标签裁切；
  - **全站空状态可下拉刷新**：新增统一 `DsmgrEmptyState`（内置可滚动容器），覆盖控制面板、Docker、日志中心、套件中心与 VMM；同时修复 VMM 首屏双加载转圈、存储管理空状态文案，并补齐下载中心保存路径与虚拟机描述展示。

---

## [v1.6.6] - 2026-12-08

### 体验优化与问题修复
- **修复相册手机端多选操作栏文字挤压变形**：移动端窄屏下重构为清晰的双行操作栏（上行展示单行「已选 X 项」与「全选」，下行均分布局「批量下载 / 加入相册 / 批量删除」并支持窄屏省略保护），彻底解决左下角计数被挤压成竖排的问题。
- **计划任务展示所属应用程序与具体操作**：`SYNO.Core.TaskScheduler` 解析并映射任务所属应用程序（如 `Hyper Backup`、`Task Scheduler` 等）与具体操作（如「将数据备份到本地卷」「备份完整性检查」及脚本首行预览），同步展示在计划任务卡片与「立即运行」二次确认弹窗中，同名任务一目了然；兼容 `extra` 为数组/字符串/空值等 DSM 异构返回。

---

## [v1.6.5] - 2026-12-08

### 体验升级与画质优化
- **相册照片墙按列数分档加载高清画质**：双指放大至每行 `1 列` 自动加载 `xl` 高清大图、每行 `2 列` 自动加载 `m` 中高清缩略图、`3～9 列` 保持 `sm` 轻量缩略图，彻底解决 1～2 列大图模式下画面发糊的问题；相邻离屏预览 Tab 维持 `sm` 避免无谓带宽消耗。
- **双向缩放无缝过渡与缓存安全降级**：缩放切换分辨率时通过 Coil 内存缓存 `placeholderMemoryCacheKey` 沿用已有清晰度无缝过渡不闪白；`SynologyPhotoFetcher` 新增 `xl → m → sm` / `m → sm` 本地磁盘优先降级，且按实际命中分辨率分键落盘、不因网络/会话错误盲目重试，杜绝高分辨率缓存被低清图污染。

---

## [v1.6.4] - 2026-12-07

### 体验升级与问题修复
- **修复 iOS 保存更新 `.ipa` 报错且点击保存无反应**：修复 `PlatformUpdateBridge.ios.kt` 与 `LocalMediaBridge.ios.kt` 中 Kotlin/Native 与 Obj-C 互操作使用 `!==` 比较 `presentedViewController` 导致系统「文件」弹窗打开瞬间即被误判取消、提前删除临时 `.ipa` 文件的问题；同步补齐 `isBeingDismissed()` 防护、协程取消清理与回调竞态保护。
- **相册照片墙双指缩放升级为 `1～9` 列且容器保持全宽**：移除外层网格容器的整体缩放效果（不再出现双指捏合时容器跟着缩小露边的问题），改为 `GridCells.Fixed(1..9)` 配合 `.animateItem()` 平滑重排，并针对 `1～9` 列自适应调整间距、圆角、视频播放角标与多选圆点尺寸。

---

## [v1.6.3] - 2026-12-07

### 体验升级与问题修复
- **相册照片墙实时连续双指缩放**：双指捏合时网格实时跟随手指比例缩放并带弹簧回弹，支持单次连续捏合在 5 档密度（`2列 ↔ 3列 ↔ 4列 ↔ 5列 ↔ 6列`）间顺滑过渡与 `.animateItem()` 瓦片重排；通过 `PointerEventPass.Initial` 拦截多指手势与 `.clipToBounds()` 裁剪，彻底避免坐标抖动、画面溢出与误触照片。
- **修复全站横向滑动 Tab 状态滞后与交互异常**：抽离统一的 `BindPagerTabSync` 同步组件接入相册、App 底部主 Tab、Docker、控制面板、下载中心、套件中心、日志中心 7 处 `HorizontalPager`，由 `settledPage` 升级为 `currentPage` 实时同步（含跨页动画跳过、手指打断动画恢复与半偏移归位），彻底解决相册左右滑切个人/共享空间时顶栏计数错乱及页面不可点击问题。

---

## [v1.6.2] - 2026-12-07

### 体验升级与问题修复
- **相册照片墙双指捏合缩放**：参考 iOS 相册与 Synology Photos 官方体验，支持在时间轴、自定义相册及系统相册照片墙中双指捏合切换 3 档自适应网格密度（宽松大图 / 标准 / 紧凑总览），不干扰单指滚动与横滑切页。
- **相册右侧日期条重构为自动淡隐滑块**：移除常驻遮挡右侧照片的宽卡片，改为紧贴右边缘的 `5dp` 超窄滑块（静止 1.5 秒自动淡隐，零遮挡），仅在拖动时于左侧浮现 `YYYY-MM` 日期气泡。
- **修复点击历史月份后变成「暂无照片或视频」**：改用 `SYNO.Foto.Browse.Item` / `SYNO.FotoTeam.Browse.Item` 官方 `start_time=0` + `end_time=月末时间戳` 精准定位任意历史月份，支持无缝向下分页及顶部胶囊一键返回最新。
- **修复 DSM 通知中心全部清除报 120 错误**：`SYNO.Core.DSMNotify` 清除参数由 `action=clear` 修正为 DSM 官方 `action=apply` + `clean=all`（兼容旧版回退 `action=clean`）。

---

## [v1.6.1] - 2026-12-07

### 体验优化与问题修复
- **搜索栏与右侧切换按钮视觉统一**：将全局 `DsmgrSearchField` 重构为更紧凑的 `42dp` 圆角搜索条（全区域点击聚焦 + 聚焦边框动效 + 一键清空），并新增等高 `42dp` 的 `DsmgrSearchToggleButton` 替换文件管理「递归搜索」与相册「全库搜索」处的 `FilterChip`，彻底消除高低不齐问题。
- **修复相册从文件夹切回日期模式卡死无限 Loading**：去重 `LaunchedEffect` 文件夹依赖键消除切换竞态；为文件夹封面探测增加 `Semaphore(4)` 并发限流防止占满连接池；为 `fetchCount` 统计请求补充 5 秒超时保护。
- **相册右侧年月定位条接入全库时间线**：新增 `SYNO.Foto.Browse.Timeline` / `SYNO.FotoTeam.Browse.Timeline` 接口支持，右侧定位条覆盖全库完整年月跨度并支持点击任意历史月份直接按偏移量跨页跳转、无缝向下分页，且在刷新/上传/删除后自动同步更新。
- **修复 DSM 通知中心原始 JSON 参数未解析**：新增 `DsmNotificationParser` 自动将 `SYNO.Core.DSMNotify` 的模板 Key（如 `SecurityScanPackageOutOfDate`、`SecurityScanAlarm` 等）及 `%PARAM%` JSON 参数渲染为可读中文标题与正文，并过滤 `DESKTOP_NOTIFY_*` 等内部字段。

---

## [v1.6.0] - 2026-12-07

### File Station 进阶文件管理
- **移动 / 复制与目录选择器**：新增可逐级浏览共享目录的 `FolderPickerDialog`，支持将文件或目录移动/复制至目标位置（自动禁止选入源目录自身及其子目录），操作后自动失效源/目标目录缓存并刷新列表。
- **压缩为 ZIP / 解压归档**：支持自定义归档名压缩文件或文件夹为 `.zip`（目录默认保留完整名称追加 `.zip`），以及选择目标文件夹一键解压常见归档（`.zip` / `.tar` / `.gz` / `.7z` / `.rar` 等）。
- **目录递归搜索**：搜索栏新增「当前目录 / 递归搜索」模式切换（450ms 自动防抖，取消或切换关键词自动执行 `stop` + `clean` 清理服务端任务），支持在搜索结果中直接重命名、删除、移动并实时同步视图。
- **清空回收站**：支持按当前共享文件夹分批（每批 200 条）安全清空 `#recycle`，若当前位于回收站或其子目录内，清空后自动返回共享根目录。
- **多文件批量上传 + 进度条**：Android / iOS / Desktop 三端原生文件选择器全面支持多选上传（单文件 ≤64 MB、单批累计 ≤128 MB 内存安全保护），顶部展示实时文件数与线性进度条。

### Synology Photos 重度相册体验
- **年月时间线分组 + 右侧快捷定位条**：相册网格按拍摄年月自动分组（`YYYY-MM`），右侧提供悬浮年月快速跳转条（未知日期兜底显示 `—`），大图全屏滑动顺序与时间线网格严格对齐。
- **服务端全库搜索**：支持在个人空间（`SYNO.Foto.Search.Search`）与共享空间（`SYNO.FotoTeam.Search.Search`）切换服务端全库搜索（人物 / 地点 / 标签 / 文件名），450ms 自动防抖并在时间线与文件夹视图中保持状态一致。
- **新建相册 & 多选批量加入相册**：支持独立新建普通相册，以及在多选模式下将选中照片批量加入已有相册或直接新建并加入。
- **多文件照片批量上传**：支持从本地多选照片批量上传至个人空间或共享空间当前目录（自动解析根目录 ID 并兼容 `upload_to_folder` / `upload` 与多版本降级），上传完成后自动刷新列表与文件夹封面缓存。

### 体验打磨与文档更新
- **窄屏移动端相册工具栏优化**：移动端将顶部分段切换栏与次级操作栏拆分排版，彻底消除窄屏下「个人空间 / 共享空间 / 相册」标签挤压截断，并保持左右滑切 Tab 无高度跳动。
- **项目截图与文档更新**：刷新全部 13 张既有界面预览并新增存储空间管理员、套件中心、下载中心与虚拟机管理 4 张模块截图；全仓库清理内联全限定类名为标准 `import`。

---

## [v1.5.0] - 2026-12-07

### 核心功能新增
- **文件管理完整闭环**：
  - 支持 Android / iOS / Desktop 三端原生文件选择器上传本地文件（≤64 MB）至 NAS 目录；
  - 支持常见图片格式（JPG / PNG / WebP / GIF / BMP）点击全屏高清直览与下载；
  - 支持文本文件在线编辑并直接保存写回 NAS（加载失败或截断文件自动保护禁编）；
  - 新增按名称 / 大小 / 修改时间升降序排序（文件夹始终置顶）。
- **相册全面增强（含轻量多端视频播放）**：
  - 新增按文件名实时筛选搜索与多选模式（全选、批量下载原图、带确认的批量删除）；
  - 新增轻量多端原生视频播放：点击视频流式缓冲至应用缓存目录后自动唤起系统原生播放器（iOS `AVPlayerViewController`、Android `FileProvider` 系统播放器、Desktop 默认播放器），并完整纳入设置页本地缓存统计与清理。
- **存储深度运维**：
  - 解析并展示 SSD 缓存卡片（模式、RAID 类型与用量进度）、NVMe/SSD 剩余寿命百分比、坏道计数告警与通电小时数，异常存储池/硬盘支持一键「问 AI」诊断。
- **套件更新管理 & DSM 通知中心**：
  - 套件中心自动检测可用更新版本，展示更新徽章并支持带二次确认的一键升级；
  - 首页顶部新增 DSM 通知中心铃铛与未读角标，支持底部抽屉查看全部系统通知、清空通知及单条通知一键「问 AI」。
- **AI 运维快捷入口扩展**：
  - 在日志中心（WARN / ERROR 卡片）、存储管理（异常硬盘/存储池）、首页监控（高负载进程）及 DSM 系统通知中全面接入上下文一键「问 AI」。

### 交互体验升级与缺陷修复
- **全站下拉刷新 & 一键复制 & 下载分享闭环**：10 个核心列表页统一支持下拉刷新；全站路径、分享链接、EXIF、Docker 日志（加载自动滚底）与详情、系统日志、硬盘序列号、DSM 通知均支持文本选择与一键复制；下载完成后的文件/原图支持三端一键「打开 / 分享」（iOS 弹出原生分享面板，可直接存入系统相册或隔空投送）。
- **桌面端快捷键与宽屏优化**：全屏看图支持 `←` / `→` / `Esc` 与鼠标滚轮平滑缩放（不干扰触控板横滑切页）；文件管理支持 `Backspace` 返回上级；全局支持 `Cmd/Ctrl + K` 唤起 AI 助手、`Cmd/Ctrl + R` 刷新当前页；宽屏自动隐藏首页重复的快捷入口栏。
- **操作反馈与稳定性修复**：Docker / VMM / Packages 启停与运维操作成功后展示可关闭反馈横幅；修复 Docker YAML 保存失败锁死编辑器、`<none>` 悬空镜像无法删除、iOS 状态栏与系统深浅色主题跟随、Dashboard 进程 4 秒自动轮询与错误去重、Control Panel SSH 脏状态保护、Download Station 状态本地化、相册本地时区时间显示及多处 i18n 遗留问题。

---

## [v1.4.12] - 2026-12-07

### 新增与交互优化
- **全站 Tab 页接入 `HorizontalPager` 左右滑动切换**：
  - 首页底部 4 个主 Tab（概览 / 文件 / 运维 / 设置）支持左右平滑滑动，并与底部悬浮导航栏实时联动；离屏自动暂停概览轮询与文件返回键拦截；
  - 相册（个人 / 共享 / 相册）、容器（容器 / 项目 / 映像）、下载、套件、日志、控制面板（计划任务 / 共享文件夹 / 用户 / SSH）全面支持左右滑动切页与独立状态保持；
  - 相册滑动时实时预览目标空间缓存或系统相册卡片，进入子目录/相册详情时自动关闭外层横向翻页防误触。
- **相册图片详细信息新增路径展示**：
  - 在全屏预览「详细信息」弹窗（及 AI 工具 `get_photo_detail`）中显示图片的完整 NAS 路径（如 `/Photos/...` 或 `/photo/...`），支持 5 种语言本地化。

### 全项目稳定性与安全修复
- **凭据存储与下载安全加固**：Android Keystore 仅在永久密钥失效时重置，不再因锁屏等瞬时异常清空凭据；Desktop / `NasProfileStore` 增加损坏自动备份恢复；全端文件下载改用 `.part` 临时文件写入并自动去重，失败绝不误删同名旧文件；iOS `ioDispatcher` 切换至 `Dispatchers.IO`。
- **首页、浮层栈与系统适配**：修复首页 2 秒轻量轮询闭包陈旧导致一直全量拉取的问题，监控页进程列表改为独立加载防卡死；首页聚合请求透出 119 会话过期；`FullScreenOverlayHost` 升级为浮层栈支持嵌套全屏浮层；修复手机/平板底部系统导航栏安全区遮挡与登出旋屏自动重连。
- **容器、终端与运维模块修复**：容器终端捕获 WebSocket 断连发送异常防崩溃、修复 `sessionJob` 泄漏、优化持续输出时的手动上滑与自动跟随逻辑；Compose YAML 加载失败禁止覆盖保存且保存/创建失败保留编辑内容；Docker 与控制面板按 Tab 隔离请求序号防切页永久转圈；计划任务「立即运行」与 VMM「关机」补齐二次确认；下载站空列表轮询不再闪烁。
- **AI Agent 与更新机制**：消除跨 NAS 切换命名空间串库竞态；容器命令执行限制 256 KB 缓冲并改尾部窗口扫描防 OOM；工具 JSON 参数解析失败向模型报错反馈；兼容带注释头的 SSE 响应；SQLite 回滚失败自动重建连接；修复更新检查 ETag 304 静默提醒与 iOS 导出器边界泄漏。

---

## [v1.4.11] - 2026-12-05

### 修复
- **彻底修复 Synology Photos「相似项目」分组解析与组内照片拉取**：
  - 适配 DSM 7.2/7.3 `SYNO.Foto.Browse.SimilarItem` 的实际堆叠数据结构，准确解析嵌套 `similar` 对象中的分组 ID、每组照片数量、代表封面与成员 ID 列表，并自动过滤未分组的普通照片；
  - 点击进入相似分组时，改用精确成员 ID 调用 `SYNO.Foto.Browse.Item`（`method=get`, `id=[...]`）分批拉取该组照片，彻底解决每组数量不显示以及点进去变成全库照片的问题。

---

## [v1.4.10] - 2026-12-05

### 修复与体验优化
- **修复相册系统相册与自建相册进入空白问题**：
  - 修复 `v1.4.9` 中在 `LaunchedEffect` 调用挂起 `scrollToItem(0)` 导致从相册页切入「最近添加 / 收藏夹 / 人物 / 主题 / 相似项目」等视图时协程挂起、未触发加载的问题，改为非挂起 `requestScrollToItem(0)`。
- **固定顶部总数提示条**：
  - 将相册（全部照片、相册详情、文件夹、系统分类/相似分组）与文件管理左上角的「共 XX 项」移出滚动列表并固定在列表上方，上下滑动浏览时始终可见。

---

## [v1.4.9] - 2026-12-05

### 修复与体验优化
- **Synology Photos 收藏相册与相似项目修复**：
  - 修复「收藏」系统相册展示全部照片的问题：优先调用 DSM 7.2+ 官方过滤接口 `SYNO.Foto.Browse.Item`（`list_with_filter` / `count_with_filter`），仅回退至专用 `SYNO.Foto.Favorite` 接口，绝不再回退到未过滤的全量列表；
  - 重构「相似项目」为两级分组浏览交互（与官方客户端一致）：第一级展示相似分组卡片与每组照片数量，点击进入第二级查看该组内的相似照片，支持个人/共享空间精准路由与删除后实时同步分组计数。
- **相册与文件管理总数显示及自动分页优化**：
  - 相册单页加载量提升至 200 条，列表左上方新增真实总数显示（支持 5 种语言），并将底部手动「加载更多」按钮升级为滚动接近底部自动无缝预加载（内置失败防抖避免死循环）；
  - 全屏大图预览支持接近已加载末尾（剩余 ≤ 15 张）时自动预加载下一页，并实时展示真实总张数（如 `1 / 1520`），左右滑动跨页更顺滑；
  - 文件管理列表左上方新增当前目录文件总数显示（搜索筛选时显示 `匹配数 / 总数`）。
- **首页温度读数与 DSM 控制面板对齐**：
  - 修复部分机型/DIY 平台上首页系统温度显示偏高的问题：优先读取与 DSM 控制面板「信息中心 → 常规」一致的 `SYNO.Core.System`（`method=info`）`sys_temp` 与 `sys_tempwarn`，不可用时自动优雅回退至 `SYNO.DSM.Info`。

---

## [v1.4.8] - 2026-12-05

### 构建与发布流水线优化
- **Apple（macOS / iOS）Release CD 全面提速与稳定性优化**：
  - 将 macOS Desktop（`.dmg`）与 iOS Unsigned IPA（`.ipa`）合并至同一台 `macos-15` Runner 顺序构建，只申请 1 台 macOS 机器并复用 Gradle 缓存，大幅减少排队超时；
  - 新增 `~/.konan`（Kotlin/Native 工具链与平台库）跨次构建缓存，并为 `linkReleaseFrameworkIosArm64` 禁用独立 Kotlin/Native Compiler Daemon、配置单 JVM 4 GB 堆上限与 `--max-workers=2`，消除 7 GB Runner 内存争抢与磁盘 Swap；
  - 为 iOS Release 关闭不必要的轻量调试信息（`-Xadd-light-debug=disable`）与 Xcode `.dSYM` 生成，并跳过 Homebrew 自动更新以加快构建速度。

---

## [v1.4.7] - 2026-12-04

### 新增与优化
- **AI 运维助手新增相册多模态看图能力（`view_photo`，41 项 → 42 项）**：
  - 支持视觉模型直接查看 Synology Photos 中的照片画面或视频封面帧，自动按 `standard`（~480px）/ `high`（~1280px）拉取压缩预览图并内置体积与图片魔数校验、超大/异常响应自动降级；
  - 采用 OpenAI Chat Completions 兼容的两步瞬态多模态注入（`role: "tool"` 仅留纯文本，图片仅在紧邻的一轮推理中作为多模态 `user` 消息发送，用完即释，绝不污染永久上下文与本地 SQLite 数据库）；
  - 针对 DeepSeek / 纯文本 Ollama / OpenRouter 等不支持视觉的模型，自动识别拒收报错并优雅回退至纯文本回复，引导用户切换视觉模型。

---

## [v1.4.6] - 2026-12-04

### 新增与优化
- **AI 运维助手能力大幅扩展（34 项 → 41 项）**：
  - **新增 5 项 Synology Photos 相册工具**：支持列出自建相册与系统分类（人物/主题/位置/标签，`list_photo_albums`）、浏览个人/共享空间相册文件夹（`list_photo_folders`）、按空间/相册/文件夹/8 个系统相册分页查询照片与视频（`list_photos`）、查询完整元数据与 EXIF/GPS/视频编码信息（`get_photo_detail`），以及受高危审批保护的删除照片/视频（`delete_photo`）；
  - **新增 NAS 文本文件写入工具（`write_text_file`）**：受变更审批保护，支持向指定目录写入或更新 `.env`、`nginx.conf`、脚本与配置文件（单次上限 256 KB，写完自动刷新目录缓存），与 `read_text_file` 形成读写闭环；
  - **新增系统进程监控工具（`list_system_processes`）**：支持按 CPU 或内存占用排序列出 NAS 运行进程（PID、命令、CPU%、内存、状态），便于快速定位性能瓶颈；
  - 同步更新 System Prompt、5 套语言本地化工具名称与欢迎文案（出于安全考量不开放 NAS 电源重启/关机给 Agent）。

---

## [v1.4.5] - 2026-12-04

### 新增与优化
- **设置页新增「本地缓存」管理与一键清理**：
  - 在「设置」页面新增「本地缓存」卡片，副标题实时展示当前本地缓存占用大小（相册图片磁盘缓存 + 更新残留临时安装包缓存），右侧提供「清除缓存」一键清理按钮与清理状态反馈；
  - 清理时与相册 Coil `ImageLoader` 安全联动（通过 `memoryCache.clear()` + `diskCache.clear()` 避免破坏活跃磁盘索引），同时保护正在下载或导出中的更新安装包不被误删，且绝不触碰用户配置、已保存节点及 AI 对话记录；
  - 全面支持 Android / iOS / Desktop 三端与 5 种语言本地化。

---

## [v1.4.4] - 2026-12-04

### 新增与优化
- **Synology Photos 系统内置相册与共享空间文件夹修复**：
  - 修复共享空间切换至「文件夹」视图时显示为空（「暂无文件夹」）的问题：改为通过 `SYNO.FotoTeam.Browse.Folder` (`method=get`) 动态解析真实根目录 ID，正常展示根目录照片、视频及子文件夹；
  - 「相册」标签新增全部 8 个 Synology Photos 系统内置相册（**最近添加 / 收藏夹 / 人物 / 主题 / 相似项目 / 位置 / 标签 / 视频**），支持二级分类浏览与人物头像缩略图（`type=person`），并补全 5 种语言本地化。
- **图片全屏详情页交互全面升级**：
  - 双击放大改为以点击位置为焦点的平滑过渡动画，双指缩放上限提升至 **8×** 并支持捏合中心锚定、图片贴合边界限制与微缩放自动回弹；
  - 全屏底色与沉浸式遮罩始终跟随系统亮/暗色主题，修复亮色模式下顶部/底部渐变遮罩出现灰黑分界线的问题；
  - 顶部下载按钮右侧新增「更多」菜单，支持**查看图片/视频详细信息**（分辨率、大小、拍摄时间、EXIF 相机/镜头/曝光参数、拍摄地点与 GPS、标签、描述、视频时长与编解码器）及**删除**（带二次确认、自动同步列表/缓存与分页）。
- **iOS 应用内直接下载 `.ipa` 并导出到「文件」**：
  - iOS 端「发现新版本」支持应用内流式下载 `.ipa` 安装包并实时显示进度，下载完成后自动拉起系统文件选择器（`UIDocumentPickerViewController`），可直接保存至「我的 iPhone」或 iCloud 云盘；保存或取消后立即自动清理本地临时缓存目录。

---

## [v1.4.3] - 2026-12-04

### 新增与优化
- **AI 运维助手断流/报错智能恢复（「重试 / 继续」）**：
  - 在最新一条失败或中断的 Assistant 气泡底部新增内联操作按钮：0 进度失败时显示 **「重试」**（原地重置气泡并重发上一条问题，不产生重复用户气泡），已有部分流式文本或工具执行进度时显示 **「继续」**（保留已完成工具结果与上下文，一键续写）；一旦发送新消息，旧气泡上的恢复按钮自动消失；
  - 完善断流/停止/切会话时的 `llmHistory` 收口逻辑与 SQLite `is_interrupted` 持久化：0 进度失败自动回滚悬空 `user` 消息，半途中断自动保留已执行工具与半截文本并补齐收尾 `assistant` 标记，防止后续追问触发连续 `user` 报错或重复执行高危工具；
  - 上下文窗口快捷预设新增 **`512k`**（`64k / 128k / 200k / 272k / 512k / 1M`）。
- **首页与下载轮询大幅省电与降载优化**：
  - 接入前台生命周期感知（`repeatOnLifecycle(STARTED)`）与浮层遮挡检测，App 切到系统后台或打开 AI 助手浮层时自动暂停首页与 Download Station 轮询，切回前台自动恢复；
  - 首页自动刷新调整为 **2 秒**轻量轮询，仅请求 `SYNO.DSM.Info` 与 `SYNO.Core.System.Utilization`（存储卷、活跃连接与进程列表仅在首次加载或手动点击右上角刷新时更新，且首次失败时自动升级为全量补齐）；
  - 有数据后的 2 秒自动刷新完全静默，右上角刷新按钮不再反复转圈。

---

## [v1.4.2] - 2026-12-04

### 优化与修复
- **修复 iOS CI/CD 链接失败问题**：在 [iosApp/project.yml](iosApp/project.yml) 与 [composeApp/build.gradle.kts](composeApp/build.gradle.kts) 补充系统库链接参数 `-lsqlite3`，修复 `v1.4.1` 切换至 `NativeSQLiteDriver` 后静态 `ComposeApp.framework` 在 Xcode 最终链接阶段报 `_sqlite3_*` 未定义符号的问题。

---

## [v1.4.1] - 2026-12-04

### 优化与修复
- **Android / iOS 安装包大幅瘦身（APK 体积减少 ~7 MB）**：
  - 将 Android 与 iOS 端的本地 SQLite 驱动由 `sqlite-bundled` 切换为系统原生驱动（`AndroidSQLiteDriver` / `NativeSQLiteDriver`），移除 APK 中 4 个 ABI 共 7.52 MB 的 `libsqliteJni.so` 动态库，仅 Desktop JVM 保留 `BundledSQLiteDriver`；
  - 将会话存储 SQL 的 `ON CONFLICT ... DO UPDATE` 改为标准的 `INSERT OR REPLACE` 与事务内 `INSERT OR IGNORE + UPDATE`，全面兼容 Android 8/9（SQLite 3.19+）及现有会话数据库。

---

## [v1.4.0] - 2026-12-04

### 新增功能
- **AI 运维助手流式文本输出与实时生成速率（tok/s）**：
  - 全链路接入 OpenAI 兼容 SSE 流式输出（`stream: true` + `stream_options.include_usage: true`，兼容自动降级重试与非 SSE 回退），长回复实时逐段呈现，无需等待整段生成结束；
  - 输入框上方新增实时速率状态条：流式输出期间动态显示当前生成速度（`tok/s`），流结束后保留展示最近一次记录的速度，并与工具执行状态严格区分。
- **内置延迟等待工具 `wait_seconds`（33 项 → 34 项）**：
  - 支持在启动/重启容器、重建 Compose 项目或执行任务后自动等待 `1~120` 秒再继续巡检状态与日志，支持随时中断取消与 5 语本地化展示。
- **AI 运维助手顶栏精简与会话统计 Popover**：
  - 移除顶栏删除按钮（统一在会话管理弹窗中管理），优化顶栏布局，确保模型名与上下文占用完整可读；
  - 点击顶栏模型/Token 区域弹出当前会话详情 Popover，直观展示上下文占用进度条、请求轮数、最近一轮与累计 Input/Output Token、Prompt 缓存命中率以及已调用工具列表与次数（持久化至本地 SQLite）。

### 优化与修复
- **隐藏域名样式统一**：仪表盘与设置页隐藏的 NAS 域名占位符统一调整为 8 位星号 `********`。
- **全量安全与稳定性加固**：
  - **容器详情环境变量脱敏**：`get_container_detail` 自动对敏感环境变量键名及含凭据的 URL 打码 `***REDACTED***`，防止凭据随上下文外泄；
  - **原生容器终端修复**：修复终端连接失败/退出后状态错误回退为无限“连接中”的问题，区分连接超时与手动取消，并修复重连快照缓存键；
  - **AI Agent 稳健性**：修复自动上下文压缩后首轮失败回滚损坏 `llmHistory` 的竞态、修复 3 个 Docker 工具非简中审批摘要缺失容器名、补齐 `list_files` 路径穿越校验、执行期间禁用会话弹窗切换/删除；
  - **跨平台与核心层修复**：iOS 大文件流式下载补充 `autoreleasepool` 防内存飙升、`TOFU_PINNING` 空指纹改为 fail-closed 并兼容空格、上传取消异常正确收尾、Desktop 临时密钥文件先设 `0600` 权限再写入、Compose `*_stream` 请求延长超时、修复 `NasProfile.baseUrl` 裸 IPv6 格式、Android 更新下载进度节流；
  - **各功能模块体验修复**：控制面板 SSH 页签加载完成前禁用保存防止覆盖默认值；登录页切换已保存节点自动重置 2FA 状态；文件下载失败正确提示且不与旧错误横幅互斥遮蔽；Docker 拉取镜像/创建项目增加进行中进度反馈；Download Station 未安装时停止无意义 5s 轮询；设置页切节点 2FA 报错提示与电源状态按 NAS 隔离；相册分页偏移量与窄屏按钮防裁切；仪表盘窄屏防挤压。

---

## [v1.3.1] - 2026-12-04

### 优化与修复
- **AI 运维助手运行时全量 5 语国际化**：补齐 `core/data` 层全部运行时系统提示（未配置提示、停止/中断状态、自动/手动上下文压缩通知、最大轮数提示、默认会话名）以及 33 项内置 DSM 工具卡片标题与参数摘要在简体中文、繁體中文、English、Español、Deutsch 五种语言下的动态本地化。
- **AI 模型配置预设匹配优化**：`AiProviderConfigDialog` 的预设端点 Chip 选中状态改为忽略大小写匹配。

---

## [v1.3.0] - 2026-12-04

### 新增功能
- **AI 运维助手全量 DSM 工具集（11 项 → 33 项）**：
  - **存储与硬盘健康**：新增 `get_storage_health`，支持查询存储卷、存储池/RAID 以及**每块物理硬盘的实时温度与 S.M.A.R.T. 健康状态**；
  - **Docker 补齐**：新增 Compose 项目 YAML 读取/更新（`get_compose_project` / `update_compose_project`）、本地镜像列表与拉取/删除（`list_docker_images` / `manage_docker_image`）；
  - **File Station 写与分享**：新增新建目录、重命名、高危删除（严格路径防穿越校验，禁止误删顶级共享文件夹）及分享链接列表/创建/删除；
  - **系统全模块接入**：补齐套件中心（列表/启停）、日志中心（按条数与级别检索）、控制面板（计划任务列表/运行/启停、共享文件夹/用户/SSH 查询与保留原端口的 SSH 修改）、虚拟机 VMM（列表/开机/关机/强制断电）及 Download Station（列表/新建/暂停/恢复/删除）。
- **重做原生 Compose Markdown 渲染器**：
  - 完整支持 **GFM 表格**（表头高亮、边框、斑马纹、左/中/右对齐、横向滚动、反引号内 `|` 防误切列、大表格每 40 行分批增量展开）；
  - 支持多级标题、嵌套有序/无序列表、引用块、分割线、带语言标签与一键复制的代码块、可点击链接（`LinkAnnotation.Url`）以及粗体/斜体/删除线/行内代码嵌套渲染（自动保护 `__init__` 等代码标识符）。
- **本地 SQLite 无上限多会话存储与跨会话搜索**：
  - 引入全平台 `androidx.sqlite:sqlite-bundled`（WAL 模式 + 外键级联删除 + 事务写入），按 NAS 节点隔离持久化**不限数量**的历史会话与聊天消息，自动清洗中断运行态并修复未闭合工具上下文；
  - 会话管理弹窗改用 `LazyColumn` 虚拟化渲染，支持新建/切换/删除会话（二次确认）以及**跨会话多关键词实时检索**（覆盖标题、正文与工具摘要，展示命中上下文片段）。
- **自动上下文压缩与 272k 可配置窗口**：
  - 模型配置支持自定义上下文窗口（默认 `272,000` tokens，提供 `64k / 128k / 200k / 272k / 1M` 快捷预设）；
  - 单次工具返回超出窗口 **50%** 预算时，按字符 token 成本精确保留头 60% + 尾 40% 并附带精简标注；
  - 对话达到 80% 窗口上限时自动触发两阶段压缩（折叠旧工具输出 + LLM 结构化摘要压缩，支持单轮多步兜底与一键手动压缩），顶栏实时展示当前上下文用量。
- **全项目 5 语国际化补齐**：补齐 AI 运维助手与 Markdown 控件在简体中文、繁體中文、English、Español、Deutsch 五种语言下的全部文案，全项目 UI 硬编码中文清零。
- **文档与预览图更新**：刷新全套 13 张界面预览截图（新增照片全屏详情页、原生容器终端与 AI 运维助手）并同步更新 `README.md`。

---

## [v1.2.0] - 2026-12-04

### 新增功能
- **内置 AI 运维助手（App 内 DSM 工具集）**：
  - 按 MCP Tool 规范在进程内实现 `DsmToolRegistry` 与 **11 项 NAS 运维能力**：系统资源与存储巡检、容器列表/日志/详情/生命周期控制、Compose 项目列表/创建部署/启停构建、受控非交互式容器 Shell（基于原生 `/docker/ws`，自动捕获退出码与 ANSI 清洗）、以及 NAS 目录浏览与配置文件读取；
  - 支持 **OpenAI 兼容接口（BYOK）**，内置 DeepSeek / OpenAI / OpenRouter / Gemini 兼容 / 本地 Ollama 一键预设与连接测试，API Key 经本地 `SecureStore` 加密存储，支持最多 8 轮自动 Tool Calling 推理、随时中止与会话切换自动隔离；
  - **高危操作内联审批流（Human-in-the-Loop）**：只读工具自动执行，容器 Shell、容器控制、Compose 部署等变更操作在对话流内弹出高亮审批卡片预览完整命令/YAML，经人工允许后才执行；
  - **多入口集成**：首页顶栏快捷按钮、运维中心置顶卡片、桌面端侧边栏入口，以及 Docker 容器更多菜单与日志弹窗中的一键 **「AI 诊断」**（自动带入容器名与最近报错日志）。

### 问题修复
- **修复 Android 端拉起软键盘时输入框下方大片空白**：在 `AndroidManifest.xml` 为 `MainActivity` 声明 `android:windowSoftInputMode="adjustResize"`，彻底消除系统默认 `adjustPan` 与 Compose `WindowInsets.ime` 叠加造成的双重位移及标题栏顶出问题。

---

## [v1.1.0] - 2026-12-04

### 新增功能
- **容器原生交互式终端（WebSocket）**：
  - 直接对接群晖 DSM Container Manager 原生 `/docker/ws` 双通道协议（`monitor` 控制通道 + `terminal` 数据通道），复用当前登录会话与 SSL/TOFU 证书策略，**无需 NAS 开启 SSH**，Android / iOS / 桌面端全平台可用；
  - 运行中容器卡片新增「终端」入口，支持快捷预设（`/bin/sh`、`/bin/bash`、`ash`、`默认终端`）及任意自定义启动命令，并记住上次入口；
  - 全屏深色沉浸式终端界面：内置高性能 ANSI 彩色与控制符解析（支持 16 色、粗体、清屏、退格、回车覆写与 256 色/RGB 安全过滤）、按行缓存渲染与智能自动滚底、长按复制、窗口自适应 `resize`、移动端快捷按键栏（`Ctrl+C`、`Ctrl+D`、`Tab`、`Esc`、`↑`、`↓`、`ls -la`、`clear`）与桌面端物理回车发送；
  - 内置 20 秒 WebSocket 心跳保活与无限长连接超时保护，支持被其他客户端占用（`1504`）时一键强制接管，退出终端自动销毁本次创建的自定义 exec 会话避免容器内残留僵尸进程。

---

## [v1.0.2] - 2026-12-04

### 相册缓存优化
- **磁盘缓存重启持久化生效**：将相册缩略图磁盘缓存命名空间改为按稳定 `profile.id` 隔离（去除每次登录变动的 `sid`），重启 App 或重新连接同一 NAS 后已缓存缩略图直接命中本地磁盘，不再重复下载。
- **切回相册零闪烁瞬开**：`ImageLoader` 改为进程内长生命周期复用，离开相册不再销毁内存缓存。
- **磁盘缓存容量调优**：显式配置各端持久化相册缓存目录，上限按剩余可用空间 2% 动态计算并夹在 **`10 MB ~ 500 MB`**。

---

## [v1.0.1] - 2026-12-04

### 体验优化
- **修复图片大图查看器底部操作栏切换抖动**：统一「查看原图」「加载中（饼状进度）」「✓ 原图」三态 chip 及整行操作栏高度为 `34.dp`，并消除 Material 3 可点击与不可点击 `Surface` 的隐形最小高度差，彻底消除状态切换或左右切图时的上下抖动。

---

## [v1.0.0] - 2026-12-04

### 里程碑与版本治理
- **正式发布 v1.0.0**：全平台（Android / iOS / macOS / Windows / Linux）版本号统一由 `gradle.properties` 单一来源驱动，自动同步至 Android、Desktop 打包参数、Kotlin `DsmgrBuildInfo`、iOS `Info.plist` 与 Release CI，彻底解决桌面端打包版本号错位导致的循环升级弹窗问题。

### 安全、网络与跨平台加固
- **iOS 证书指纹固定（TOFU Pinning）**：完整实现 iOS 端叶子证书 DER 提取与 `CC_SHA256` 指纹比对，与 Android/Desktop 行为完全一致。
- **Android / Desktop 安全存储容错**：为加密存储密钥读写加锁，并在 Keystore 密钥失效或桌面 `vault.key` 损坏时自动重建密钥并重试，避免登录或修改设置崩溃。
- **iOS 系统集成完善**：补齐 `Info.plist` 文件共享（`UIFileSharingEnabled` / `LSSupportsOpeningDocumentsInPlace`）与局域网权限说明（`NSLocalNetworkUsageDescription`），并将外部链接跳转统一切回主线程调用。
- **Android 主题系统栏同步**：应用内手动切换亮/暗色主题时，顶部状态栏与底部导航栏图标颜色自动实时同步，且不干扰全屏大图查看器沉浸态。

### 稳定性与并发竞态修复
- **会话与缓存一致性**：将三大 Repository 会话缓存清理由 Compose UI 层下沉至 `AuthRepository` 会话变更通知机制，避免配置变更误清缓存与首帧竞态；修复 `logout()` 与并发 `login()` 关闭新客户端竞态；QuickConnect 候选地址探测透传证书指纹并支持 IPv6。
- **API 解析与列表健壮性**：加固 `DashboardApi` 与 `QuickConnectResolver` 空字段解析并补齐 `hostname`、旧版 VMM 与团队相册能力探测；全量加固 `LazyColumn` 唯一 key 防止悬空 Docker 镜像等重复项引发崩溃；优化原图预览为单缓冲区直写降低内存峰值；为 APK 更新下载加防重入锁、补齐传输任务会话过期校验及主机地址协议/IPv6 自动清洗。

---

## [v0.5.3] - 2026-12-04

### 新增功能与体验优化
- **主 Tab 页会话级缓存**：在 `DashboardRepository`、`FileStationRepository`、`PhotosRepository` 中新增线程安全的会话级内存缓存（保留首页 30 点 CPU/内存/网络实时曲线历史、文件目录列表及相册视图数据），切换底部 Tab 不再重新加载或清空监控图表，登出与切换 NAS 节点时自动彻底清理缓存。
- **首页首次加载骨架屏**：新增自适应亮/暗色主题的流光骨架屏组件（`DsmgrShimmer`），首页资源监控与存储空间在首次加载前展示平滑骨架屏动效，加载失败时优雅切换为静态重试提示卡。
- **文件管理与相册目录返回滚动位置恢复**：为文件列表、相册文件夹网格与相册列表记录目录级滚动偏移量；进入下级目录或相册后返回上一级（支持返回键与面包屑跳转）精准恢复至进入前的位置，正向进入新目录则保持从顶部浏览。

### 问题修复
- **修复 iOS 简体中文地区误判为繁体中文**：重构 `resolveLanguageTag` 严格按 BCP 47 规范优先识别 `Hans` / `Hant` 字形脚本（并剥离 Apple 平台 `@...` 后缀），彻底解决 iOS 系统语言为简体中文且地区为香港/台湾/澳门（如 `zh-Hans-HK` / `zh-Hans-TW`）时跟随系统被误判为繁体的问题；同时 iOS 端支持按首选语言列表顺次匹配。
- **修复相册封面探测与文件写操作缓存一致性**：相册文件夹封面查询绕过列表缓存写入，避免污染文件夹照片列表；文件新建、重命名、删除及文本上传后自动精确失效受影响目录及子目录缓存，并修复搜索词跨目录残留与缓存未命中时的滚动恢复竞态。

---

## [v0.5.2] - 2026-12-04

### 新增功能与体验优化
- **iOS 原生全屏与缩放修复**：补齐 `Info.plist` `UILaunchScreen` 与支持方向配置并将 `ContentView` 切换为全屏 `.ignoresSafeArea()`，彻底消除 iOS 端上下大黑边与兼容模式放大问题。
- **Synology Photos 大图查看全面升级**：
  - 改为挂载至主窗口根节点的真正 Edge-to-Edge 全屏浮层，彻底消除上下渐变与屏幕边缘的缝隙；
  - 画布与工具栏自动跟随 App 亮/暗主题（亮色白底深字、暗色纯黑底白字），点击隐藏工具栏后平滑过渡至纯黑沉浸态，同步反色状态栏与导航栏图标；
  - 左下角新增「查看原图」按钮，点击后流式拉取原图并展示**饼状扇形加载进度与百分比**（内置 50MB 内存保护与滑动自动取消），加载完成后无缝覆盖显示完整分辨率原图；
  - 持久化记忆相册「全部照片 / 文件夹」视图模式，不再每次重置。
- **自动登录、节点切换与隐私脱敏**：
  - 已配置默认节点自动连接时展示极简启动加载页（隐藏冗余登录表单，支持一键取消）；添加的首个节点自动设为默认节点；
  - 「更多 / 设置」页新增已保存 NAS 节点列表，支持原地无感切换节点（含 2FA OTP 弹窗支持与跨节点状态隔离）；
  - 登录时自动获取 NAS 服务器主机名展示在标题栏下方；首页与设置页中的域名+端口默认以星号（`••••••••••••`）脱敏隐藏，点击旁侧眼睛图标可切换完整展示。
- **Compose `@Preview` 套件与 README 预览图**：新增覆盖全主要页面的 Mock Compose 预览与 2x 高清预览图集（`docs/previews/`）。

---

## [v0.5.1] - 2026-12-04

### 体验优化
- **Synology Photos 移动端顶部精简**：合并空间切换、文件夹/全部视图切换与刷新按钮至单行紧凑工具栏，子目录/相册改用轻量化面包屑返回条，大幅释放移动端相册网格可滚动面积。
- **全屏沉浸式大图浏览页**：点击照片改为纯黑全屏浏览，支持 `HorizontalPager` 左右滑动切图、双击（1x ↔ 2.5x）与双指捏合缩放/平移、单击隐藏上下工具栏以及浏览页内直接下载原图。

---

## [v0.5.0] - 2026-12-04

### 新增功能
- **Synology Photos 完整支持（个人空间 / 共享空间 / 相册 / 文件夹）**：
  - 支持个人空间、共享空间与相册浏览，个人与共享空间均支持「全部照片 / 文件夹」视图一键切换，支持多级子文件夹钻取、文件夹封面自动加载与路径面包屑返回；
  - 接入 **Coil 3** 跨平台图片加载与解码，提供内存与磁盘二级缓存、按视图尺寸降采样、EXIF 方向校正与多 NAS 缓存隔离；
  - 支持高清（`xl`）Lightbox 大图预览、上一张/下一张切换、元数据查看与流式**原图下载**；
  - 补齐 5 种语言文案，并在首页概览、运维中心、桌面侧边栏与快速切换器中提供直达入口。

### 问题修复与体验优化
- **修复 Android 进入容器管理崩溃**：转义 `YamlVisualTransformation` 环境变量正则中的闭合花括号（`\$\{[^}]+\}`），兼容 Android ICU 正则引擎，并优化转义引号解析与常量复用。
- **修复首页套件能力标签显示灰态**：已探测到的 `File Station` 与 `Synology Photos` 改用启用态高亮样式并支持点击直达。
- **Docker 与控制面板修复**：支持 DSM 7.2+ Compose `*_stream` 接口的多行 NDJSON 响应解析；修复拉取带端口号私有仓库镜像（如 `registry:5000/app:v1`）的名称分割错误；修复修改 SSH 设置时静默关闭 Telnet 的问题。
- **Release CD 优化**：统一 Android（`DSMgr-<版本>.apk`）与 iOS（`DSMgr-<版本>.ipa`）发布包命名；修复 GitHub Actions Android Release Keystore 解码条件与 macOS BSD `grep` 兼容问题。

---

## [v0.4.3] - 2026-12-04

### 新增功能
- **Compose YAML 实时语法高亮**：为「编辑 YAML」与「新建 Compose 项目」编辑器新增轻量级跨端语法高亮，自动适配浅/深色主题，高亮区分键名、注释、字符串、端口/数字、布尔值、环境变量 `${VAR}` 与结构符号。

### 问题修复
- **Docker Compose 项目列表解析修复**：适配 DSM 7.2+ Container Manager `SYNO.Docker.Project` `list` 返回的 UUID 键值字典格式，并支持 `*_stream`（如 `start_stream`）方法自动回退。
- **容器日志接口修复**：将 `SYNO.Docker.Container.Log` 请求升级为 `method=get`（并自动回退 `SYNO.Docker.Container:get_log` 与旧版 `list`），兼容 `created`/`date`、`text`/`log` 等多版本字段。
- **计划任务版本兼容修复**：`SYNO.Core.TaskScheduler` 自动按版本顺序回退（`协商版本 → v2 → v1 → v3`）不再误调 `.Root`，并适配 DSM 7 `tasks=[{"id":...}]` 运行参数格式。

---

## [v0.4.2] - 2026-12-03

### 体验与视觉全面打磨（全 11 页面一致性升级）
- **100% 统一 Soft-Tonal 设计语言**：将下载中心、存储空间、套件中心、虚拟机、日志中心、控制面板与概览页剩余卡片全部迁移至 `DsmgrCard`、`DsmgrGradientProgressBar`、`DsmgrSegmentedControl`、`DsmgrSearchField` 与 `DsmgrBanner`，消除移动端运维子页「双重标题栏」，桌面端同步补齐统一页头。
- **Tab 切换状态保留**：接入 `SaveableStateHolder` 与 `rememberSaveable`，在文件管理进入多层目录或切换 Docker/控制面板子 Tab 后，切回不再丢失位置。
- **高危操作二次确认与防重入**：为删除已保存节点、Docker 强制停止与 Compose 清理、停止运行中套件、删除共享外链、退出登录补齐二次确认弹窗，并为电源操作、下载删除与任务运行补齐 loading 防连点状态。
- **移动端窄屏（360dp）与深色模式优化**：Docker 运行中容器次要操作收纳进溢出菜单；下载/日志筛选栏支持横滑；控制面板改用胶囊分段切换；所有列表主标题补齐 `weight(1f)` 与单行省略保护；修复深色模式登录按钮文字对比度与日志 `WARN` 警告色；所有含输入页补齐 `imePadding()` 与搜索一键清除按钮。
- **异步竞态修复与细节打磨**：切换 NAS 时自动清空概览历史监控曲线；Docker / 文件预览补齐请求序号与目标校验；登录表单支持键盘 `Next / Done` 回车直连；文件面包屑自动滚动至末尾；概览检测到的能力芯片支持点击直达。

---

## [v0.4.1] - 2026-12-03

### 新增功能
- **默认节点与启动自动连接**：支持在登录页已保存节点列表或设置页将指定 NAS 设为默认节点，冷启动时自动静默连接直达主页。
- **Docker 全面增强（容器 + Compose + 镜像）**：
  - 顶部新增「容器 / Compose / 镜像」三段切换与全局搜索；
  - 容器新增强制停止（SIGKILL）、详情查看（端口/挂载卷/环境变量/命令）与删除确认；
  - 新增 **Compose 项目管理（`SYNO.Docker.Project`）**：支持列表查看、启动/停止/重启/构建并启动/清理/删除、在线查看与编辑 `docker-compose.yml` 以及新建项目；
  - 新增 **镜像管理（`SYNO.Docker.Image`）**：支持本地镜像列表、拉取镜像（`repo:tag`）与删除。

### 问题修复与体验优化
- **套件中心 120 报错修复**：移除 `SYNO.Core.Package` `additional` 中不兼容的 `dname` 字段并增加自动回退重试。
- **计划任务接口兼容修复**：支持 `SYNO.Core.TaskScheduler` 与 `SYNO.Core.TaskScheduler.Root` 双接口解析与 `entry.cgi` 兜底调用。
- **文件管理交互优化**：子目录按系统返回键逐级返回上级目录不再误退 App；移动端顶栏操作按钮精简为「刷新 + 更多菜单」，避免挤占标题宽度。
- **Release CD 容错升级**：当失败平台数 `≤ 2` 时仍正常发布 GitHub Release 并上传已构建产物。

---

## [v0.4.0] - 2026-12-03

### 视觉与交互全面升级
- **全新五端统一矢量品牌图标**：设计深海蓝调极简三盘位 NAS 矢量 Logo，完整适配 Android Adaptive Icon、iOS AppIcon、macOS `.icns`、Windows `.ico`、Linux `.png` 及应用内矢量标识。
- **现代柔光双层设计体系**：升级浅/深色深海蓝调主题、浅蓝顶栏 + `28dp` 圆角托起画布、纯白极细描边卡片、胶囊分段控制器与渐变进度条。
- **登录页重设计**：全面优化移动端安全区与键盘避让，新增柔光 Hero 品牌区、已保存节点快速连接卡片、胶囊模式切换与分组安全设置容器。
- **底部悬浮药丸导航栏**：移动端替换传统底栏为悬浮药丸 Dock，自动适配页面底部安全留白。
- **运维工具全新三级直达交互**：
  - 新增独立「运维台 (Ops Hub)」一级页面（3 列 Bento 快捷卡 + 按计算/存储/系统分组的现代列表）；
  - 概览页内置「运维快捷入口」横滑胶囊条，一键直达 7 个运维模块；
  - 运维子页顶栏新增「切换工具」底部面板，支持跨工具一键横跳；设置页回归纯粹配置体验。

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
