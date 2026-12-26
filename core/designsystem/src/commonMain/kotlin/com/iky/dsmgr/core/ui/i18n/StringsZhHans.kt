package com.iky.dsmgr.core.ui.i18n

object StringsZhHans : DsmgrStrings {
    override val commonRefresh = "刷新"
    override val commonCancel = "取消"
    override val commonConfirm = "确定"
    override val commonClose = "关闭"
    override val commonDelete = "删除"
    override val commonOpen = "打开"
    override val commonAdd = "添加"
    override val commonAll = "全部"
    override val commonRunning = "运行中"
    override val commonStopped = "已停止"
    override val commonNormal = "正常"
    override val commonUnknown = "未知"
    override val commonUser = "用户"
    override val commonSaving = "保存中..."
    override val commonBackToMore = "返回更多"

    override val tabDashboard = "控制台"
    override val tabFiles = "文件"
    override val tabDocker = "容器"
    override val tabDownloads = "下载"
    override val tabStorage = "存储"
    override val tabPackages = "套件"
    override val tabVmm = "虚拟机"
    override val tabLogs = "日志"
    override val tabControlPanel = "控制面板"
    override val tabSettings = "更多"

    override val themeFollowSystem = "跟随系统"
    override val themeLight = "浅色"
    override val themeDark = "深色"
    override val languageFollowSystem = "跟随系统"

    override val errNetworkPrefix = "网络请求失败："
    override val errSslUntrusted: (host: String) -> String = { host -> "证书不受信任（$host），请检查 SSL 策略" }
    override val errTwoFactorRequired = "当前账号已启用二次验证，请输入 6 位 OTP 验证码"
    override val errPermissionDenied: (code: Int) -> String = { code -> "账号、密码错误或权限不足（错误码 $code）" }
    override val errSessionExpired: (code: Int) -> String = { code -> "登录会话已过期，请重新登录（错误码 $code）" }
    override val errApiUnsupported: (apiName: String) -> String = { api -> "目标设备不支持接口 $api（请确认 DSM 版本或套件已安装）" }
    override val errServerError: (code: Int, raw: String?) -> String = { code, raw ->
        if (!raw.isNullOrBlank()) "服务端错误（$code）：$raw" else "服务端返回错误（错误码 $code）"
    }

    override val authSavedNodes = "已保存的 NAS 节点"
    override val authDeleteNode = "删除节点"
    override val authSubtitle = "连接 Synology DSM 7.3 / 7.4"
    override val authModeDirect = "IP / 域名"
    override val authModeQuickConnect = "QuickConnect"
    override val authQuickConnectId = "QuickConnect ID"
    override val authQuickConnectPlaceholder = "例如：myhome-nas"
    override val authServerHost = "服务器地址"
    override val authPort = "端口"
    override val authUseHttps = "使用 HTTPS 加密连接"
    override val authTrustSelfSigned = "信任自签名 SSL 证书（内网推荐）"
    override val authUsername = "账号"
    override val authPassword = "密码"
    override val authShowPassword = "显示密码"
    override val authHidePassword = "隐藏密码"
    override val authOtpLabel = "二次验证码 (OTP)"
    override val authOtpPlaceholder = "6 位动态验证码"
    override val authRememberDevice = "记住此设备（免重复二次验证）"
    override val authVerifyAndLogin = "验证并登录"
    override val authConnectNas = "连接 NAS"
    override val authErrOtpEmpty = "请输入 6 位二次验证 (OTP) 动态码"
    override val authErrQcEmpty = "请输入 QuickConnect ID"
    override val authErrHostEmpty = "请输入 NAS 服务器地址（IP 或域名）"
    override val authErrPortRange = "端口范围必须为 1 - 65535"
    override val authErrCredentialsEmpty = "请输入账号和密码"

    override val dashTitle = "控制台"
    override val dashPollingSubtitle = "每 3 秒实时采样"
    override val dashTabOverview = "系统概览"
    override val dashTabMonitor = "实时图表与进程"
    override val dashRefreshFailed: (String) -> String = { "刷新失败：$it" }
    override val dashSystemSummary: (ramMb: Long, temp: String, uptime: String) -> String = { ram, temp, up -> "内存：$ram MB  |  温度：$temp  |  运行时间：$up" }
    override val dashResourceMonitor = "资源监控"
    override val dashCpuUsage = "CPU 占用"
    override val dashCpuDetail: (total: Int, user: Int, sys: Int) -> String = { t, u, s -> "$t%（用户 $u% / 系统 $s%）" }
    override val dashMemoryUsage = "内存占用"
    override val dashDownloadRate = "下载速率"
    override val dashUploadRate = "上传速率"
    override val dashStorageSpace = "存储空间"
    override val dashActiveConnections: (Int) -> String = { "当前连接用户 ($it)" }
    override val dashDetectedCapabilities = "已探测到的套件能力"
    override val dashCpuMemTrend = "CPU 与内存实时趋势"
    override val dashNetworkThroughput = "网络实时吞吐"
    override val dashTaskManagerTitle = "任务管理器 (Top 15 进程)"
    override val dashLoadingProcesses = "正在采集进程信息..."
    override val dashProcessMeta: (pid: Int, status: String) -> String = { pid, st -> "PID $pid · 状态 $st" }
    override val dashUptimeDaysHours: (Long, Long) -> String = { d, h -> "${d}天 ${h}小时" }
    override val dashUptimeHoursMins: (Long, Long) -> String = { h, m -> "${h}小时 ${m}分钟" }
    override val dashUptimeMins: (Long) -> String = { m -> "${m}分钟" }

    override val filesTitle = "文件管理"
    override val filesBackParent = "返回上一级"
    override val filesCreateFolder = "新建文件夹"
    override val filesUploadText = "新建并上传文本"
    override val filesSharingManage = "共享链接管理"
    override val filesTransferQueue: (Int) -> String = { "传输队列 ($it)" }
    override val filesRootBreadcrumb = "共享文件夹"
    override val filesSearchPlaceholder = "在当前目录筛选文件名..."
    override val filesEmptyDir = "当前目录为空"
    override val filesNoMatch = "未找到匹配的文件"
    override val filesLoadFailed: (String) -> String = { "加载失败：$it" }
    override val filesShareLoadFailed: (String) -> String = { "加载共享链接失败：$it" }
    override val filesPreviewFailed: (String) -> String = { "预览失败：$it" }
    override val filesDownloading: (String) -> String = { "开始下载「$it」..." }
    override val filesDownloadedTo: (String) -> String = { "已下载至：$it" }
    override val filesDownloadFailed: (String) -> String = { "下载失败：$it" }
    override val filesShareCreated: (String) -> String = { "共享链接：$it" }
    override val filesShareCreateFailed: (String) -> String = { "创建共享链接失败：$it" }
    override val filesShareDeleteFailed: (String) -> String = { "删除共享链接失败：$it" }
    override val filesFolderCreateFailed: (String) -> String = { "创建失败：$it" }
    override val filesUploading: (String) -> String = { "正在上传「$it」..." }
    override val filesUploaded: (String) -> String = { "已上传「$it」" }
    override val filesUploadFailed: (String) -> String = { "上传失败：$it" }
    override val filesRenameFailed: (String) -> String = { "重命名失败：$it" }
    override val filesDeleteFailed: (String) -> String = { "删除失败：$it" }
    override val filesFolderNameLabel = "文件夹名称"
    override val filesCreateAction = "创建"
    override val filesRenameTitle = "重命名"
    override val filesNewNameLabel = "新名称"
    override val filesDeleteTitle = "确认删除"
    override val filesDeleteConfirm: (String) -> String = { "确定要永久删除「$it」吗？此操作无法撤销。" }
    override val filesUploadDialogTitle = "新建并上传文本文件"
    override val filesFileNameLabel = "文件名"
    override val filesContentLabel = "文件内容"
    override val filesUploadAction = "上传"
    override val filesInvalidNameHint = "名称不能包含 / \\ \" 控制字符，也不能为 . 或 .."
    override val filesSharingDialogTitle: (Int) -> String = { "共享链接管理 ($it)" }
    override val filesNoSharingLinks = "暂无共享链接"
    override val filesTransferDialogTitle: (Int) -> String = { "传输队列 ($it)" }
    override val filesNoTransfers = "暂无传输记录"
    override val filesClearCompleted = "清空已完成"
    override val filesDirDownload = "下载"
    override val filesDirUpload = "上传"
    override val filesStatusRunning = "进行中"
    override val filesStatusCompleted = "已完成"
    override val filesStatusFailed = "失败"
    override val filesSavedAt: (String) -> String = { "已保存：$it" }
    override val filesPreviewTitle: (String) -> String = { "预览：$it" }
    override val filesInspectPath = "路径"
    override val filesInspectType = "类型"
    override val filesTypeFolder = "文件夹"
    override val filesTypeFile = "文件"
    override val filesInspectSize = "大小"
    override val filesInspectOwner = "所有者"
    override val filesInspectDesc = "描述"
    override val filesMenuInspect = "查看详情"
    override val filesMenuDownload = "下载到本地"
    override val filesMenuPreview = "预览"
    override val filesMenuEditText = "编辑文本"
    override val filesMenuShare = "创建共享链接"
    override val filesMenuRename = "重命名"
    override val filesMenuDelete = "删除"
    override val filesEditorSearchHint = "查找内容…"
    override val filesEditorReplaceHint = "替换为…"
    override val filesEditorReplaceOne = "替换"
    override val filesEditorReplaceAll = "全部替换"
    override val filesEditorReplacedCount: (Int) -> String = { "已替换 $it 处" }
    override val filesEditorWrapOn = "换行"
    override val filesEditorWrapOff = "不换行"
    override val filesEditorUnsavedTitle = "有未保存的修改"
    override val filesEditorUnsavedMessage = "直接关闭将丢失当前编辑的内容，是否先保存？"
    override val filesEditorDiscard = "放弃修改"
    override val filesEditorSaveAndExit = "保存并退出"
    override val filesEditorBinaryError = "该文件包含二进制数据，不支持文本编辑"
    override val filesEditorTooLargeError = "文件超过 2 MB，暂不支持在线文本编辑"
    override val filesEditorEncodingError = "暂仅支持 UTF-8 编码的文本文件"
    override val filesEditorLinesCount: (Int) -> String = { "$it 行" }

    override val dockerTitle = "容器管理"
    override val dockerSubtitle: (running: Int, total: Int) -> String = { r, t -> "Container Manager ($r/$t 运行中)" }
    override val dockerUnsupported = "目标 NAS 未安装或未启用 Container Manager (Docker) 套件"
    override val dockerLoadFailed: (String) -> String = { "加载容器失败：$it" }
    override val dockerLogFailed: (String) -> String = { "获取日志失败：$it" }
    override val dockerActionFailed: (action: String, name: String, err: String) -> String = { a, n, e -> "${a}容器「$n」失败：$e" }
    override val dockerActionStart = "启动"
    override val dockerActionStop = "停止"
    override val dockerActionRestart = "重启"
    override val dockerEmpty = "暂无容器"
    override val dockerViewLogs = "查看日志"
    override val dockerLogsTitle: (String) -> String = { "日志：$it" }
    override val dockerNoLogs = "暂无日志输出"
    override val dockerRefreshLogs = "刷新日志"

    override val dlTitle = "下载中心"
    override val dlSubtitle: (Int) -> String = { "Download Station ($it 个任务)" }
    override val dlFilterActive = "下载中"
    override val dlFilterPaused = "已暂停"
    override val dlFilterFinished = "已完成"
    override val dlUnsupported = "目标 NAS 未安装或未启用 Download Station 套件"
    override val dlLoadFailed: (String) -> String = { "加载下载任务失败：$it" }
    override val dlOpFailed: (String) -> String = { "操作失败：$it" }
    override val dlCreateFailed: (String) -> String = { "创建任务失败：$it" }
    override val dlDeleteFailed: (String) -> String = { "删除失败：$it" }
    override val dlEmpty = "暂无下载任务"
    override val dlCreateTitle = "新增下载任务"
    override val dlLinkLabel = "下载链接"
    override val dlDestLabel = "保存目录（可选）"
    override val dlDestPlaceholder = "留空使用默认下载目录"
    override val dlDeleteTitle = "删除下载任务"
    override val dlDeleteConfirm: (String) -> String = { "确定要从 Download Station 删除「$it」吗？" }
    override val dlPause = "暂停"
    override val dlResume = "恢复"

    override val storageTitle = "存储空间管理员"
    override val storageEmpty = "暂无存储信息"
    override val storageSubtitle = "存储卷、存储池与硬盘 S.M.A.R.T. 健康状态"
    override val storageLoadFailed: (String) -> String = { "加载存储信息失败：$it" }
    override val storageVolumes: (Int) -> String = { "存储卷 ($it)" }
    override val storagePools: (Int) -> String = { "存储池 ($it)" }
    override val storageRaidType = "RAID 类型"
    override val storageDisks: (Int) -> String = { "物理硬盘与 S.M.A.R.T. ($it)" }
    override val storageDiskMeta: (capacity: String, temp: String, smart: String) -> String = { c, t, s -> "容量：$c  |  温度：$t  |  S.M.A.R.T.：$s" }
    override val storageSerial = "序列号"

    override val pkgTitle = "套件中心"
    override val pkgSubtitle: (total: Int, running: Int) -> String = { t, r -> "已安装 $t 个套件（$r 个运行中）" }
    override val pkgSearchPlaceholder = "搜索已安装套件..."
    override val pkgLoadFailed: (String) -> String = { "加载套件失败：$it" }
    override val pkgOpFailed: (String) -> String = { "操作失败：$it" }
    override val pkgEmpty = "暂无匹配套件"
    override val pkgVersion = "版本"
    override val pkgStart = "启动"
    override val pkgStop = "停用"

    override val vmmTitle = "虚拟机管理 (VMM)"
    override val vmmSubtitle: (running: Int, total: Int) -> String = { r, t -> "$r/$t 运行中" }
    override val vmmUnsupported = "目标 NAS 未安装或未启用 Virtual Machine Manager 套件"
    override val vmmLoadFailed: (String) -> String = { "加载虚拟机列表失败：$it" }
    override val vmmActionFailed: (action: String, name: String, err: String) -> String = { a, n, e -> "${a}「$n」失败：$e" }
    override val vmmEmpty = "暂无虚拟机"
    override val vmmSpec: (vcpu: Int, ramMb: Long) -> String = { c, r -> "配置：$c vCPU  |  $r MB 内存" }
    override val vmmPowerOn = "开机"
    override val vmmShutdown = "关机"
    override val vmmForceOff = "强制断电"
    override val vmmForceOffTitle = "确认强制断电"
    override val vmmForceOffConfirm: (String) -> String = { "确定要对虚拟机「$it」执行强制断电吗？未保存的数据可能丢失。" }
    override val vmmConfirmForceOff = "确认断电"

    override val logsTitle = "日志中心"
    override val logsCount: (Int) -> String = { "共 $it 条记录" }
    override val logsFilterInfo = "信息"
    override val logsFilterWarn = "警告"
    override val logsFilterError = "错误"
    override val logsSearchPlaceholder = "搜索日志内容或用户名..."
    override val logsLoadFailed: (String) -> String = { "加载日志失败：$it" }
    override val logsEmpty = "暂无匹配日志"

    override val cpTitle = "控制面板"
    override val cpTabTasks = "计划任务"
    override val cpTabShares = "共享文件夹"
    override val cpTabUsers = "用户"
    override val cpTabSsh = "SSH"
    override val cpLoadTasksFailed: (String) -> String = { "加载计划任务失败：$it" }
    override val cpLoadSharesFailed: (String) -> String = { "加载共享文件夹失败：$it" }
    override val cpLoadUsersFailed: (String) -> String = { "加载用户列表失败：$it" }
    override val cpLoadSshFailed: (String) -> String = { "加载 SSH 配置失败：$it" }
    override val cpEmptyTasks = "暂无计划任务"
    override val cpEmptyShares = "暂无共享文件夹"
    override val cpEmptyUsers = "暂无用户"
    override val cpTaskMeta: (owner: String, next: String) -> String = { o, n -> "所有者：$o · 下次执行：$n" }
    override val cpTaskAction: (String) -> String = { "操作：$it" }
    override val cpTaskToggled: (enabled: Boolean, name: String) -> String = { e, n -> "已${if (e) "启用" else "停用"}任务「$n」" }
    override val cpTaskRunTriggered: (String) -> String = { "已触发运行「$it」" }
    override val cpTaskRunNow = "立即运行"
    override val cpTaskOpFailed: (String) -> String = { "操作失败：$it" }
    override val cpTaskRunFailed: (String) -> String = { "运行失败：$it" }
    override val cpBadgeRecycleBin = "回收站"
    override val cpBadgeEncrypted = "已加密"
    override val cpShareVolPath = "存储路径"
    override val cpEnableSsh = "启用 SSH 服务"
    override val cpEnableSshDesc = "允许通过终端 SSH 访问群晖命令行"
    override val cpSshPort = "SSH 端口"
    override val cpInvalidPort = "请输入有效的端口号 (1 - 65535)"
    override val cpSshSaved = "SSH 设置已保存"
    override val cpSshSaveFailed: (String) -> String = { "保存失败：$it" }
    override val cpSaveSsh = "保存 SSH 配置"

    override val settingsTitle = "更多与设置"
    override val settingsCurrentConnection = "当前连接"
    override val settingsAccountSsl: (user: String, ssl: String) -> String = { u, s -> "账号：$u  |  SSL：$s" }
    override val settingsToolsTitle = "运维工具"
    override val settingsToolCpDesc = "计划任务、共享文件夹、用户与 SSH 开关"
    override val settingsToolPkgDesc = "查看并启停 NAS 已安装套件"
    override val settingsToolStorageDesc = "存储卷、存储池与硬盘 S.M.A.R.T."
    override val settingsToolVmmDesc = "查看虚拟机状态与开关机"
    override val settingsToolLogsDesc = "系统与连接日志筛选检索"
    override val settingsThemeTitle = "外观主题"
    override val settingsLanguageTitle = "语言 / Language"
    override val settingsPowerTitle = "系统电源管理"
    override val settingsReboot = "重启 NAS"
    override val settingsShutdown = "关闭 NAS"
    override val settingsRebootConfirm = "确定要立即重新启动当前群晖设备吗？服务将在重启期间暂时中断。"
    override val settingsShutdownConfirm = "确定要立即关闭当前群晖设备吗？关机后需通过物理按键或 WOL 唤醒。"
    override val settingsPowerSent: (String) -> String = { "已发送「$it」指令" }
    override val settingsPowerFailed: (String) -> String = { "操作失败：$it" }
    override val settingsConfirmExecute = "确认执行"
    override val settingsLogout = "断开连接并退出登录"
    override val settingsCacheTitle = "本地缓存"
    override val settingsCacheCalculating = "正在计算..."
    override val settingsCacheClearBtn = "清除缓存"
    override val settingsCacheClearing = "清理中..."
    override val settingsCacheCleared = "缓存已清除"

    override val updateSectionTitle = "应用更新"
    override val updateCurrentVersion: (String) -> String = { "当前版本：v$it" }
    override val updateAutoCheckLabel = "自动检查更新"
    override val updateAutoCheckDesc = "启动时每 24 小时静默检查 GitHub 新版本"
    override val updateCheckNow = "立即检查更新"
    override val updateChecking = "正在检查更新..."
    override val updateUpToDate: (String) -> String = { "当前已是最新版本 (v$it)" }
    override val updateCheckFailed: (String) -> String = { "检查更新失败：$it" }
    override val updateDialogTitle: (String) -> String = { "发现新版本 $it" }
    override val updateNoReleaseNotes = "本次发布包含功能改进与问题修复。"
    override val updateDownloadAndInstall = "下载并安装"
    override val updateGoToDownload = "前往下载"
    override val updateIgnoreVersion = "忽略此版本"
    override val updateLater = "稍后"
    override val updateDownloading: (Int?) -> String = { pct -> if (pct != null) "正在下载安装包 ($pct%)..." else "正在下载安装包..." }
    override val updateInstallerLaunched = "安装包下载完成，已拉起系统安装程序"
    override val updateDownloadAndExport = "下载并保存 IPA"
    override val updateExportPickerLaunched = "IPA 下载完成，请在「文件」中选择保存位置"
    override val updateInstallFailed: (String) -> String = { "更新失败：$it" }

    override val tabOps = "运维台"
    override val opsHubSubtitle = "计算、存储与系统运维中心"
    override val opsGroupCompute = "计算与虚拟化"
    override val opsGroupStorage = "存储与传输"
    override val opsGroupSystem = "系统与套件"
    override val opsSwitchTool = "切换工具"
    override val opsQuickLaunch = "运维快捷入口"
    override val opsToolDockerDesc = "管理容器、镜像与运行状态"
    override val opsToolDownloadsDesc = "BT / HTTP 任务与下载队列"

    override val authDefaultBadge = "默认"
    override val authSetDefault = "设为默认节点"
    override val authUnsetDefault = "取消默认节点"
    override val authAutoConnecting: (String) -> String = { "正在连接默认节点 $it..." }

    override val dockerTabContainers = "容器"
    override val dockerTabProjects = "Compose"
    override val dockerTabImages = "镜像"
    override val dockerSearchPlaceholder = "搜索容器、项目或镜像"
    override val dockerActionForceStop = "强制停止"
    override val dockerActionDelete = "删除"
    override val dockerOpenTerminal = "终端"
    override fun dockerTerminalEntryTitle(name: String) = "打开终端 · $name"
    override val dockerTerminalEntryHint = "选择快捷入口或输入自定义命令（留空则连接容器默认控制台）："
    override val dockerTerminalDefaultEntry = "默认终端"
    override val dockerTerminalCommandLabel = "入口命令"
    override val dockerTerminalCommandPlaceholder = "例如 /bin/sh、/bin/bash、ash"
    override val dockerTerminalConnect = "连接终端"
    override val dockerTerminalConnecting = "正在连接..."
    override val dockerTerminalConnected = "已连接"
    override val dockerTerminalExited = "进程已退出"
    override val dockerTerminalDetached = "已被其他客户端接管"
    override val dockerTerminalClosed = "连接已断开"
    override val dockerTerminalClear = "清屏"
    override val dockerTerminalReconnect = "重连"
    override val dockerTerminalInputPlaceholder = "输入命令后回车发送..."
    override val dockerTerminalSend = "发送"
    override val dockerTerminalOccupiedTitle = "终端已被占用"
    override val dockerTerminalOccupiedMessage = "该终端会话当前正被其他客户端连接，是否强制接管？"
    override val dockerTerminalForceAttach = "强制接管"
    override val dockerDeleteConfirm: (String) -> String = { "确定要删除「$it」吗？此操作不可撤销。" }
    override val dockerProjectBuildStart = "构建并启动"
    override val dockerProjectClean = "清理"
    override val dockerProjectEditYaml = "编辑 YAML"
    override val dockerProjectCreate = "新建 Compose 项目"
    override val dockerProjectNameLabel = "项目名称"
    override val dockerProjectPathLabel = "共享目录路径（如 /docker/myapp）"
    override val dockerProjectYamlLabel = "docker-compose.yml 内容"
    override val dockerProjectsEmpty = "暂无 Compose 项目"
    override val dockerImagesEmpty = "暂无本地镜像"
    override val dockerImagePull = "拉取镜像"
    override val dockerImagePullHint = "镜像名称（如 nginx:latest）"
    override val dockerDetailTitle: (String) -> String = { "容器详情：$it" }

    override val tabPhotos = "相册"
    override val photosTitle = "Synology Photos"
    override val photosSubtitle = "个人空间、共享空间与相册浏览"
    override val photosTabPersonal = "个人空间"
    override val photosTabShared = "共享空间"
    override val photosTabAlbums = "相册"
    override val photosEmpty = "暂无照片或视频"
    override val photosAlbumsEmpty = "暂无相册"
    override val photosSystemAlbumsTitle = "系统相册"
    override val photosMyAlbumsTitle = "我的相册"
    override val photosSysRecentlyAdded = "最近添加"
    override val photosSysFavorites = "收藏夹"
    override val photosSysPeople = "人物"
    override val photosSysConcepts = "主题"
    override val photosSysSimilar = "相似项目"
    override val photosSysPlaces = "位置"
    override val photosSysTags = "标签"
    override val photosSysVideos = "视频"
    override val photosLoadMore = "加载更多"
    override val photosDownloadOriginal = "下载原图"
    override val photosSavedTo: (String) -> String = { "已保存至：$it" }
    override val photosUnsupported = "目标设备未安装或未启用 Synology Photos"
    override val photosItemCount: (Int) -> String = { "$it 项" }
    override val photosTotalItems: (Int) -> String = { "共 $it 项" }
    override val photosTotalFolders: (Int) -> String = { "$it 个文件夹" }
    override val photosSimilarGroups: (Int) -> String = { "共 $it 组相似项目" }
    override val photosBackToAlbums = "返回相册列表"
    override val photosViewAll = "全部照片"
    override val photosViewFolders = "文件夹"
    override val photosFoldersEmpty = "暂无文件夹"
    override val photosBackToParent = "返回上级"
    override val photosPrev = "上一张"
    override val photosNext = "下一张"
    override val photosViewOriginal = "查看原图"
    override val photosOriginalLoaded = "原图"
    override val photosMoreActions = "更多操作"
    override val photosActionInfo = "查看详细信息"
    override val photosActionDelete = "删除"
    override val photosDeleteConfirmTitle = "确认删除"
    override val photosDeleteConfirmBody: (String) -> String = { "确定要从 NAS 删除「$it」吗？此操作会将其移至回收站或永久删除。" }
    override val photosDeleted = "已删除"
    override val photosInfoTitle = "详细信息"
    override val photosInfoFilename = "文件名"
    override val photosInfoPath = "路径"
    override val photosInfoSpace = "所属空间"
    override val photosInfoTakenTime = "拍摄时间"
    override val photosInfoResolution = "分辨率"
    override val photosInfoFileSize = "文件大小"
    override val photosInfoCamera = "拍摄设备"
    override val photosInfoLens = "镜头"
    override val photosInfoExposure = "拍摄参数"
    override val photosInfoLocation = "拍摄地点"
    override val photosInfoCoordinates = "GPS 坐标"
    override val photosInfoTags = "标签"
    override val photosInfoDescription = "描述"
    override val photosInfoDuration = "视频时长"
    override val photosInfoCodec = "编码格式"

    override val agentShortLabel = "AI 助手"
    override val agentTitle = "AI 运维助手"
    override val agentWelcomeTitle = "DSMgr 智能运维助手"
    override val agentWelcomeSubtitle = "已内置 54 项 NAS 能力：系统/进程/硬盘健康、延迟等待、Docker/Compose 与镜像更新、容器/宿主机 Shell、文件读写与局部编辑、相册看图与管理、套件、日志、计划任务、VMM 与下载"
    override val agentOpsCardSubtitle = "自然语言巡检 NAS、排查容器日志、部署 Compose 与受控执行 Shell"
    override val agentNotConfiguredHint = "未配置模型 · 点击右侧配置"
    override val agentConfigureBtn = "配置 AI 模型接口（支持 DeepSeek / OpenAI / Gemini / Ollama）"
    override val agentQuickPromptsTitle = "快捷指令"
    override val agentQuickPrompts = listOf(
        "巡检 NAS 资源与存储健康" to "请帮我全面巡检当前 NAS 的 CPU、内存、网络和存储卷健康状态，并检查各物理硬盘温度与 SMART，总结是否有潜在风险。",
        "排查异常或高占用容器" to "请列出当前所有 Docker 容器，找出已停止或 CPU/内存占用最高的容器并给出建议。",
        "编写并部署 Compose 服务" to "我想在 /docker 目录下创建一个新的 Docker Compose 项目，请先查看 /docker 目录并询问我想部署什么服务。",
        "检查容器报错日志" to "请列出运行中的容器，帮我检查关键容器最近是否有报错日志。",
    )
    override val agentSessionsBtn = "会话"
    override val agentSessionsCountBtn: (Int) -> String = { "会话($it)" }
    override val agentModelBtn = "模型"
    override val agentClearDesc = "清空对话"
    override val agentClearConfirmTitle = "清空当前对话"
    override val agentClearConfirmBody = "确定要清空当前会话的所有聊天记录和上下文吗？此操作不可撤销。"
    override val agentClearConfirmAction = "清空"
    override val agentInputPlaceholder = "输入 NAS 运维需求，如：检查 nginx 日志并排查报错..."
    override val agentInputQueuePlaceholder = "输入后续指令，当前任务完成后自动发送..."
    override val agentStopDesc = "停止"
    override val agentSendDesc = "发送"
    override val agentQueueSendDesc = "加入待发送队列"
    override val agentQueueHeader: (Int) -> String = { "待发送队列 ($it)" }
    override val agentQueueClearAll = "清空"
    override val agentQueueSendNowDesc = "立即发送"
    override val agentQueueEditDesc = "重新编辑"
    override val agentQueueDeleteDesc = "删除"
    override val agentWaitingApproval = "等待你的确认..."
    override val agentReviewingAction = "AI 正在评估操作风险..."
    override val agentThinking = "正在思考与执行..."
    override val agentRiskDangerousTitle: (String) -> String = { "高危操作审批 · $it" }
    override val agentRiskMutationTitle: (String) -> String = { "变更确认 · $it" }
    override val agentApproveAction = "允许执行"
    override val agentRejectAction = "拒绝"
    override val agentStatusReviewing = "AI 审核中"
    override val agentStatusRunning = "执行中"
    override val agentStatusSucceeded = "已完成"
    override val agentStatusRejected = "已拒绝"
    override val agentStatusFailed = "失败"
    override val agentStatusPending = "待确认"
    override val agentApprovalModeMenuHeader = "当前会话执行审核模式"
    override val agentApprovalModeManual = "手动审核"
    override val agentApprovalModeManualTitle = "完全手动审核"
    override val agentApprovalModeManualDesc = "每次变更或执行命令前都需要手动确认"
    override val agentApprovalModeAiReview = "AI 自动审核"
    override val agentApprovalModeAiReviewTitle = "AI 自动审核"
    override val agentApprovalModeAiReviewDesc = "单独提交给大模型评估风险，低风险自动执行，高风险转手动确认"
    override val agentApprovalModeFullAuto = "完全自动"
    override val agentApprovalModeFullAutoTitle = "完全自动执行"
    override val agentApprovalModeFullAutoDesc = "自动执行所有工具与命令，无需手动确认（请谨慎使用）"
    override val agentApprovalFullAutoConfirmTitle = "切换为完全自动执行？"
    override val agentApprovalFullAutoConfirmBody = "开启后，本会话中所有变更和高危命令（包括删除、容器控制与 Shell 命令）都将跳过确认直接自动执行。你可以随时在输入框上方切回手动或 AI 自动审核。"
    override val agentApprovalFullAutoConfirmAction = "开启完全自动"
    override val agentBadgeAiApproved = "AI 已审核"
    override val agentBadgeFullAuto = "自动执行"
    override val agentAiReviewReasonLabel: (String) -> String = { "AI 风险评估：$it" }
    override val agentAiReviewPassedLabel: (String) -> String = { "AI 审核通过：$it" }
    override val agentConfigDialogTitle = "AI 模型配置（OpenAI 兼容）"
    override val agentConfigModelLabel = "模型名称"
    override val agentConfigPopularModelsLabel = "常用模型（点击填入，也可上方自定义输入）"
    override val agentConfigApiKeyLabel = "API Key（本地 Ollama 可留空）"
    override val agentConfigContextWindowLabel = "上下文压缩窗口（tokens，默认 272000）"
    override val agentConfigContextWindowHint: (String, String) -> String = { compactAt, toolMax ->
        "达到 80%（约 $compactAt）自动压缩；单次工具输出上限 50%（约 $toolMax）"
    }
    override val agentConfigContextWindowRangeError: (Int, Int) -> String = { min, max ->
        "请输入有效数值：$min ~ $max"
    }
    override val agentConfigTestBtn = "测试连接"
    override val agentConfigTestOk: (String) -> String = { "连接成功（模型回复: $it）" }
    override val agentConfigTestFail: (String) -> String = { "连接失败：$it" }
    override val agentConfigCloudKeyHint = "云端模型端点需要填写 API Key 后才能保存使用"
    override val agentSessionsDialogTitle = "会话与上下文管理"
    override val agentSessionsNewBtn = "新建"
    override val agentSessionsContextSummary: (String, String) -> String = { used, total -> "当前上下文：$used / $total" }
    override val agentSessionsCompactionCount: (Int) -> String = { "本会话已自动/手动压缩 $it 次" }
    override val agentSessionsCompactNowBtn = "立即压缩当前上下文"
    override val agentSessionsSearchPlaceholder = "搜索历史会话标题或聊天内容..."
    override val agentSessionsClearSearchDesc = "清除搜索"
    override val agentSessionsListHeader: (Int) -> String = { "本地 SQLite 历史会话（按当前 NAS 隔离，共 $it 个）" }
    override val agentSessionsSearchHeader: (Int) -> String = { "搜索结果：匹配 $it 个会话" }
    override val agentSessionsEmpty = "暂无历史会话"
    override val agentSessionsSearchEmpty: (String) -> String = { "未找到匹配「$it」的历史会话" }
    override val agentSessionsUntitled = "新对话"
    override val agentSessionsMeta: (Int, String) -> String = { count, tokens -> "$count 条消息 · 约 $tokens tokens" }
    override val agentSessionsDeleteTitle = "删除历史会话"
    override val agentSessionsDeleteBody: (String) -> String = { "确定要删除会话「$it」吗？删除后无法恢复。" }
    override val agentSessionsDeleteDesc = "删除会话"
    override val agentMarkdownCopy = "复制"
    override val agentMarkdownCopied = "已复制 ✓"
    override val agentMarkdownExpandRows: (Int, Int, Int) -> String = { step, rem, total ->
        "继续展开 $step 行（剩余 $rem / 共 $total 行）"
    }
    override val agentMarkdownCollapseRows: (Int) -> String = { "收起表格（共 $it 行）" }
    override val agentStatsTitle = "当前会话详情"
    override val agentStatsSourceApi = "API 实测"
    override val agentStatsSourceEst = "本地估算"
    override val agentStatsContextLabel = "上下文窗口"
    override val agentStatsRoundsLabel = "请求轮数"
    override val agentStatsLastTokenLabel = "最近一次 Token"
    override val agentStatsTotalTokenLabel = "累计总 Token"
    override val agentStatsInOutFormat: (String, String) -> String = { i, o -> "输入 $i · 输出 $o" }
    override val agentStatsCacheRateLabel = "缓存命中率"
    override val agentStatsCacheDetail: (String, String) -> String = { pct, cached -> "$pct（命中 $cached）" }
    override val agentStatsToolsLabel: (Int) -> String = { "已调用工具（共 $it 次）" }
    override val agentStatsToolsEmpty = "本会话暂未调用工具"
    override val agentSpeedStreaming: (String) -> String = { "实时输出 · $it tok/s" }
    override val agentSpeedLast: (String) -> String = { "上次速度 · $it tok/s" }
    override val agentRetryAction = "重试"
    override val agentContinueAction = "继续"
    override val dockerAskAi = "AI 诊断"
    override val dockerAskAiContainerPrompt: (String, String, String) -> String = { name, image, status ->
        "请帮我诊断容器 $name（镜像 $image，状态 $status），查看其最近日志与配置，排查是否有异常并给出建议。"
    }
    override val dockerAskAiLogsPrompt: (String, String) -> String = { name, snippet ->
        "请帮我分析容器 $name 的最近日志是否有异常或报错，并给出排查和修复建议：\n```\n$snippet\n```"
    }

    override val commonCopy = "复制"
    override val commonCopied = "已复制"
    override val commonEdit = "编辑"
    override val commonSave = "保存"
    override val commonAskAi = "问 AI"
    override val commonRetry = "重试"
    override val commonClearAll = "全部清除"
    override val commonSelect = "选择"
    override val commonSelectAll = "全选"
    override val commonSelectedCount: (Int) -> String = { "已选 $it 项" }

    override val opsBentoDocker = "容器"
    override val opsBentoDownloads = "BT / HTTP"
    override val opsBentoStorage = "RAID / 硬盘"
    override val settingsSslStrict = "严格 CA 校验证书"
    override val settingsSslTofu = "首次信任证书固定"
    override val settingsSslTrustAll = "信任自签名证书"
    override val settingsLogoutConfirmBody: (String) -> String = { "确定要退出当前 NAS（$it）的登录会话吗？" }

    override val dashNotificationsTitle = "DSM 通知中心"
    override val dashNotificationsEmpty = "暂无系统通知"
    override val dashNotificationsClearConfirm = "确定要清除所有 DSM 系统通知吗？"
    override val dashProcessLoadFailed: (String) -> String = { "进程列表加载失败：$it" }
    override val dashAskAiProcessPrompt: (String, Int, String) -> String = { cmd, cpu, mem ->
        "我的 NAS 进程 `$cmd` 当前占用 CPU $cpu%、内存 $mem，请帮我分析这个进程的作用以及负载偏高的常见原因和排查建议。"
    }
    override val dashAskAiNotifyPrompt: (String) -> String = { msg ->
        "请帮我解释这条群晖 DSM 系统通知的含义，并给出是否需要处理及具体排查步骤：\n$msg"
    }

    override val filesTotalItems: (Int) -> String = { "共 $it 项" }
    override val filesDeleteShareConfirm: (String) -> String = { "确定删除「$it」的共享链接吗？删除后原链接将立即失效。" }
    override val filesUploadFile = "上传文件"
    override val filesSortName = "名称"
    override val filesSortSize = "大小"
    override val filesSortTime = "修改时间"
    override val filesTextSaved = "文件已保存"
    override val filesImagePreviewTitle: (String) -> String = { "图片预览：$it" }
    override val filesImageTooLarge = "图片大于 15 MB，请下载后查看"

    override val photosSearchPlaceholder = "按文件名筛选照片或视频…"
    override val photosPlayVideo = "播放视频"
    override val photosVideoDownloading = "正在缓冲视频…"
    override val photosVideoPlayFailed: (String) -> String = { "视频播放失败：$it" }
    override val photosBatchDownload = "批量下载"
    override val photosBatchDelete = "批量删除"
    override val photosBatchDeleteConfirm: (Int) -> String = { "确定永久删除选中的 $it 个项目吗？此操作无法撤销。" }
    override val photosBatchDownloaded: (Int, Int) -> String = { ok, total -> "已下载 $ok / $total 项" }
    override val photosBatchDeleted: (Int) -> String = { "已删除 $it 项" }

    override val storageSsdCaches: (Int) -> String = { "SSD 缓存 ($it)" }
    override val storageSsdCacheMode: (String) -> String = { "模式：$it" }
    override val storageDiskLifeRemaining: (Int) -> String = { "剩余寿命 $it%" }
    override val storageDiskBadSectors: (Int) -> String = { "坏道 $it" }
    override val storageDiskPowerOnHours: (Int) -> String = { "通电 $it 小时" }
    override val storageAskAiPrompt: (String) -> String = { detail ->
        "请帮我诊断群晖存储管理器的以下异常状态并给出安全处理建议：\n$detail"
    }

    override val pkgUpdateAvailable: (String) -> String = { "可更新至 $it" }
    override val pkgUpgradeAction = "更新"
    override val pkgUpgrading = "正在更新…"
    override val pkgUpgradeTriggered: (String) -> String = { "已开始更新套件：$it" }

    override val logsAskAiPrompt: (String, String) -> String = { level, msg ->
        "请帮我分析这条群晖 [$level] 系统日志的原因及排查建议：\n$msg"
    }

    override val commonShareOrOpen = "打开 / 分享"
    override val actionSucceeded: (String, String) -> String = { action, target -> "已完成「$action」：$target" }

    override val filesMenuMove = "移动到…"
    override val filesMenuCopy = "复制到…"
    override val filesMenuCompress = "压缩为 ZIP"
    override val filesMenuExtract = "解压到…"
    override val filesEmptyRecycleBin = "清空回收站"
    override val filesEmptyRecycleBinConfirm: (String) -> String = { "确定永久清空「$it」回收站中的所有文件吗？此操作不可撤销。" }
    override val filesRecycleBinEmptied = "回收站已清空"
    override val filesFolderPickerTitle: (String) -> String = { "选择目标目录 · $it" }
    override val filesSelectThisFolder = "选择此目录"
    override val filesCompressTitle = "压缩为 ZIP"
    override val filesCompressNameLabel = "压缩包名称"
    override val filesTaskRunning: (String) -> String = { "正在执行「$it」…" }
    override val filesRecursiveSearch = "递归搜索"
    override val filesRecursiveSearching = "正在递归搜索子目录…"
    override val filesUploadingProgress: (Int, Int, String) -> String = { done, total, current -> "正在上传 ($done/$total)：$current" }
    override val filesBatchUploaded: (Int, Int) -> String = { ok, total -> "已上传 $ok / $total 个文件" }

    override val photosCreateAlbum = "新建相册"
    override val photosAlbumNameLabel = "相册名称"
    override val photosAlbumCreated: (String) -> String = { "已创建相册「$it」" }
    override val photosAddToAlbum = "加入相册"
    override val photosAddToAlbumTitle = "选择目标相册"
    override val photosAddedToAlbum: (Int, String) -> String = { count, album -> "已将 $count 项加入「$album」" }
    override val photosUploadAction = "上传照片"
    override val photosUploading: (Int, Int) -> String = { done, total -> "正在上传照片 ($done/$total)…" }
    override val photosUploadedSummary: (Int, Int) -> String = { ok, total -> "已上传 $ok / $total 张照片" }
    override val photosServerSearchToggle = "全库搜索"
    override val photosServerSearchHint = "搜索人物、地点、标签或文件名"
    override val photosUnknownDate = "未知日期"

    override val tabHostShell = "宿主机终端"
    override val hostShellTitle = "宿主机终端"
    override val hostShellSubtitle = "免 SSH 直连 NAS 宿主机命令行"
    override val hostShellHeroTitle = "免 SSH 宿主机终端"
    override val hostShellHeroSubtitle = "无需开启 22 端口，通过 DSM 原生加密通道直接访问 NAS 宿主机命令行"
    override val hostShellFeatureComposeTitle = "轻量 Compose 托管"
    override val hostShellFeatureComposeDesc = "在 Container Manager 中创建一个固定名称的极简 alpine 容器（约 7 MB），支持一键升级与彻底卸载，不会重复安装"
    override val hostShellFeatureAuthTitle = "复用 DSM 账户鉴权"
    override val hostShellFeatureAuthDesc = "全程走当前已登录的 DSM HTTPS 加密会话，无需额外密码、无需开放端口或配置新反代"
    override val hostShellFeatureSecurityTitle = "最小暴露面安全设计"
    override val hostShellFeatureSecurityDesc = "容器默认完全断网（network_mode: none）且根文件系统只读，支持退出终端自动停机，平时无特权实例常驻"
    override val hostShellDeployConfigSummary: (String, String) -> String = { path, image -> "存放路径：$path · 镜像：$image" }
    override val hostShellEditPath = "修改路径"
    override val hostShellSharePathLabel = "Compose 项目存放路径"
    override val hostShellPreviewYaml = "预览 Compose YAML"
    override val hostShellComposeTitle = "托管 Compose 配置"
    override val hostShellInstallAndConnect = "一键部署并进入终端"
    override val hostShellStepPrepareDir = "准备共享文件夹目录"
    override val hostShellStepCreateProject = "创建托管 Compose 项目"
    override val hostShellStepBuildStart = "拉取镜像并启动容器"
    override val hostShellStepVerifyReady = "检测容器就绪状态"
    override val hostShellConnectNow = "连接宿主机终端"
    override val hostShellWakingContainer = "正在唤醒托管容器…"
    override val hostShellStatusStandby = "已停止 · 待命"
    override val hostShellVersionBadge: (Int, String) -> String = { v, img -> "模板 v$v · $img" }
    override val hostShellUpdateAvailable: (Int, Int) -> String = { cur, latest -> "检测到新托管配置（v$cur → v$latest）" }
    override val hostShellUpgradeNow = "立即升级"
    override val hostShellUpgraded = "托管容器已升级完成"
    override val hostShellAutoStopTitle = "退出终端后自动停止容器"
    override val hostShellAutoStopDesc = "关闭终端后自动停机，平时不保留运行中的特权容器"
    override val hostShellAutoStoppedNotice = "已自动停止宿主机托管容器"
    override val hostShellAllowAiTitle = "允许 AI 助手调用宿主机终端"
    override val hostShellAllowAiDesc = "开启后 AI 运维助手可请求在宿主机执行命令（按当前会话的审核模式执行，默认手动确认）"
    override val hostShellStopNow = "停止容器"
    override val hostShellStoppedNotice = "已停止宿主机托管容器"
    override val hostShellMaintenanceTitle = "托管容器维护"
    override val hostShellViewCompose = "查看 Compose 配置"
    override val hostShellRebuildAction = "检查更新 / 重建"
    override val hostShellUninstallAction = "卸载托管容器"
    override val hostShellUninstallConfirm = "确定要卸载并清理 DSMgr 宿主机终端托管容器（dsmgr-host-shell）及其 Compose 项目吗？"
    override val hostShellUninstalledNotice = "已卸载宿主机托管容器"
    override val hostShellUnavailableTitle = "需要 Container Manager"
    override val hostShellUnavailableDesc = "免 SSH 宿主机终端依赖群晖 Container Manager，请先在套件中心安装并启用，且确保当前使用 DSM 管理员账号登录。"
    override val hostShellOpenPackages = "前往套件中心"
    override val hostShellManagedBadge = "DSMgr 托管"
    override val hostShellTerminalSubtitle = "NAS 宿主机 · DSM 会话鉴权"
    override val terminalAiTakeover = "AI 接管"
    override val terminalAiDialogTitle = "转交 AI 运维助手"
    override val terminalAiTargetHost = "目标环境：NAS 宿主机（Host Shell）"
    override val terminalAiTargetContainer: (String) -> String = { "目标环境：Docker 容器「$it」" }
    override val terminalAiQuestionLabel = "需要 AI 帮你做什么？"
    override val terminalAiQuestionPlaceholder = "例如：帮我分析报错原因并给出修复命令（留空则自动分析）"
    override val terminalAiDefaultQuestion = "请帮我分析终端最近的命令与输出，解释原因并给出排查或修复方案。"
    override val terminalAiSubmit = "交给 AI 处理"
    override val terminalAiHostPrompt: (String, String) -> String = { q, out ->
        buildString {
            appendLine("我当前正在操作 **NAS 宿主机终端（Host Shell）**（如需继续执行宿主机命令，请使用 `exec_host_shell` 工具）。")
            appendLine()
            appendLine("我的问题/需求：$q")
            if (out.isNotBlank()) {
                appendLine()
                appendLine("以下是终端最近的命令与输出记录：")
                appendLine("```")
                appendLine(out)
                append("```")
            }
        }
    }
    override val terminalAiContainerPrompt: (String, String, String) -> String = { name, q, out ->
        buildString {
            appendLine("我当前正在操作 Docker 容器 **`$name`** 的终端（如需继续在该容器内执行命令，请使用 `exec_container_shell` 工具并指定 `container_name = \"$name\"`）。")
            appendLine()
            appendLine("我的问题/需求：$q")
            if (out.isNotBlank()) {
                appendLine()
                appendLine("以下是终端最近的命令与输出记录：")
                appendLine("```")
                appendLine(out)
                append("```")
            }
        }
    }

    override val dockerCheckUpdates = "检查更新"
    override val dockerCheckingUpdates = "正在检测镜像更新…"
    override val dockerUpdateAvailableBadge = "有更新"
    override val dockerUpdateAction = "一键更新"
    override val dockerUpdateAll: (Int) -> String = { "全部更新 ($it)" }
    override val dockerUpdatesFoundSummary: (Int) -> String = { "检测到 $it 个镜像有新版本" }
    override val dockerAllUpToDate = "所有非固定版本镜像均为最新"
    override val dockerIncludePinnedTags = "包含固定版本号"
    override val dockerUpdateDialogTitle = "更新镜像并自动重建"
    override val dockerUpdateAffectedProjects = "将自动重建的 Compose 项目"
    override val dockerUpdateAffectedContainers = "将自动重建的普通容器（保持原运行状态）"
    override val dockerUpdateNoAffected = "当前无关联容器或项目，仅拉取最新镜像。"
    override val dockerUpdatePruneOld = "更新完成后清理无用旧镜像（<none>）"
    override val dockerUpdateStart = "开始更新"
    override val dockerUpdateProgressTitle = "正在更新镜像"
    override val dockerUpdatePhasePulling: (String) -> String = { "正在后台拉取最新镜像：$it" }
    override val dockerUpdatePhaseUpgrading: (String) -> String = { "正在通过 DSM 原生升级：$it" }
    override val dockerUpdatePhaseRebuilding: (String) -> String = { "正在重建 Compose 项目：$it" }
    override val dockerUpdatePhaseRecreating: (String) -> String = { "正在原地重建并恢复容器：$it" }
    override val dockerUpdatePhasePruning = "正在清理旧悬空镜像…"
    override val dockerUpdateSucceeded: (String) -> String = { "已完成更新：$it" }

    override val terminalCopyAction = "复制"
    override val terminalCopyDialogTitle = "复制终端输出"
    override val terminalCopyLastOutput = "复制最近一条输出"
    override val terminalCopyAllOutput = "复制全部历史输出"
    override val terminalCopyRecentCommands = "按命令复制单条输出（支持超屏）"
    override val terminalCopyViewFull = "查看/框选"
    override val terminalCopyLinesCount: (Int) -> String = { "$it 行" }
    override val terminalCopyCopiedNotice: (Int) -> String = { "已复制 $it 行到剪贴板" }
    override val terminalCopyEmpty = "当前暂无可复制的终端输出"
    override val terminalCopyFullOutputTitle = "完整输出（支持自由框选）"
}
