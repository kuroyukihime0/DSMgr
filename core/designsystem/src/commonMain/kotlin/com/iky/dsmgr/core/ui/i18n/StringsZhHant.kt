package com.iky.dsmgr.core.ui.i18n

object StringsZhHant : DsmgrStrings {
    override val commonRefresh = "重新整理"
    override val commonCancel = "取消"
    override val commonConfirm = "確定"
    override val commonClose = "關閉"
    override val commonDelete = "刪除"
    override val commonOpen = "開啟"
    override val commonAdd = "新增"
    override val commonAll = "全部"
    override val commonRunning = "執行中"
    override val commonStopped = "已停止"
    override val commonNormal = "正常"
    override val commonUnknown = "未知"
    override val commonUser = "使用者"
    override val commonSaving = "儲存中..."
    override val commonBackToMore = "返回更多"

    override val tabDashboard = "控制台"
    override val tabFiles = "檔案"
    override val tabDocker = "容器"
    override val tabDownloads = "下載"
    override val tabStorage = "儲存空間"
    override val tabPackages = "套件"
    override val tabVmm = "虛擬機器"
    override val tabLogs = "日誌"
    override val tabControlPanel = "控制台設定"
    override val tabSettings = "更多"

    override val themeFollowSystem = "跟隨系統"
    override val themeLight = "淺色"
    override val themeDark = "深色"
    override val languageFollowSystem = "跟隨系統"

    override val errNetworkPrefix = "網路請求失敗："
    override val errSslUntrusted: (host: String) -> String = { host -> "憑證不受信任（$host），請檢查 SSL 策略" }
    override val errTwoFactorRequired = "目前帳號已啟用兩步驟驗證，請輸入 6 位數 OTP 驗證碼"
    override val errPermissionDenied: (code: Int) -> String = { code -> "帳號、密碼錯誤或權限不足（錯誤碼 $code）" }
    override val errSessionExpired: (code: Int) -> String = { code -> "登入工作階段已過期，請重新登入（錯誤碼 $code）" }
    override val errApiUnsupported: (apiName: String) -> String = { api -> "目標裝置不支援介面 $api（請確認 DSM 版本或套件已安裝）" }
    override val errServerError: (code: Int, raw: String?) -> String = { code, raw ->
        if (!raw.isNullOrBlank()) "伺服器錯誤（$code）：$raw" else "伺服器回傳錯誤（錯誤碼 $code）"
    }

    override val authSavedNodes = "已儲存的 NAS 節點"
    override val authDeleteNode = "刪除節點"
    override val authSubtitle = "連線至 Synology DSM 7.3 / 7.4"
    override val authModeDirect = "IP / 網域"
    override val authModeQuickConnect = "QuickConnect"
    override val authQuickConnectId = "QuickConnect ID"
    override val authQuickConnectPlaceholder = "例如：myhome-nas"
    override val authServerHost = "伺服器位址"
    override val authPort = "連接埠"
    override val authUseHttps = "使用 HTTPS 加密連線"
    override val authTrustSelfSigned = "信任自簽 SSL 憑證（內網推薦）"
    override val authUsername = "帳號"
    override val authPassword = "密碼"
    override val authShowPassword = "顯示密碼"
    override val authHidePassword = "隱藏密碼"
    override val authOtpLabel = "兩步驟驗證碼 (OTP)"
    override val authOtpPlaceholder = "6 位數動態驗證碼"
    override val authRememberDevice = "記住此裝置（免重複兩步驟驗證）"
    override val authVerifyAndLogin = "驗證並登入"
    override val authConnectNas = "連線 NAS"
    override val authErrOtpEmpty = "請輸入 6 位數兩步驟驗證 (OTP) 動態碼"
    override val authErrQcEmpty = "請輸入 QuickConnect ID"
    override val authErrHostEmpty = "請輸入 NAS 伺服器位址（IP 或網域）"
    override val authErrPortRange = "連接埠範圍必須為 1 - 65535"
    override val authErrCredentialsEmpty = "請輸入帳號與密碼"

    override val dashTitle = "控制台"
    override val dashPollingSubtitle = "每 3 秒即時取樣"
    override val dashTabOverview = "系統概覽"
    override val dashTabMonitor = "即時圖表與程序"
    override val dashRefreshFailed: (String) -> String = { "重新整理失敗：$it" }
    override val dashSystemSummary: (ramMb: Long, temp: String, uptime: String) -> String = { ram, temp, up -> "記憶體：$ram MB  |  溫度：$temp  |  運作時間：$up" }
    override val dashResourceMonitor = "資源監控"
    override val dashCpuUsage = "CPU 使用率"
    override val dashCpuDetail: (total: Int, user: Int, sys: Int) -> String = { t, u, s -> "$t%（使用者 $u% / 系統 $s%）" }
    override val dashMemoryUsage = "記憶體使用率"
    override val dashDownloadRate = "下載速率"
    override val dashUploadRate = "上傳速率"
    override val dashStorageSpace = "儲存空間"
    override val dashActiveConnections: (Int) -> String = { "目前連線使用者 ($it)" }
    override val dashDetectedCapabilities = "已偵測到的套件能力"
    override val dashCpuMemTrend = "CPU 與記憶體即時趨勢"
    override val dashNetworkThroughput = "網路即時吞吐量"
    override val dashTaskManagerTitle = "工作管理員 (Top 15 程序)"
    override val dashLoadingProcesses = "正在擷取程序資訊..."
    override val dashProcessMeta: (pid: Int, status: String) -> String = { pid, st -> "PID $pid · 狀態 $st" }
    override val dashUptimeDaysHours: (Long, Long) -> String = { d, h -> "${d}天 ${h}小時" }
    override val dashUptimeHoursMins: (Long, Long) -> String = { h, m -> "${h}小時 ${m}分鐘" }
    override val dashUptimeMins: (Long) -> String = { m -> "${m}分鐘" }

    override val filesTitle = "檔案管理"
    override val filesBackParent = "返回上一層"
    override val filesCreateFolder = "新增資料夾"
    override val filesUploadText = "新增並上傳文字檔"
    override val filesSharingManage = "共用連結管理"
    override val filesTransferQueue: (Int) -> String = { "傳輸佇列 ($it)" }
    override val filesRootBreadcrumb = "共用資料夾"
    override val filesSearchPlaceholder = "在目前目錄篩選檔案名稱..."
    override val filesEmptyDir = "目前目錄為空"
    override val filesNoMatch = "找不到符合的檔案"
    override val filesLoadFailed: (String) -> String = { "載入失敗：$it" }
    override val filesShareLoadFailed: (String) -> String = { "載入共用連結失敗：$it" }
    override val filesPreviewFailed: (String) -> String = { "預覽失敗：$it" }
    override val filesDownloading: (String) -> String = { "開始下載「$it」..." }
    override val filesDownloadedTo: (String) -> String = { "已下載至：$it" }
    override val filesDownloadFailed: (String) -> String = { "下載失敗：$it" }
    override val filesShareCreated: (String) -> String = { "共用連結：$it" }
    override val filesShareCreateFailed: (String) -> String = { "建立共用連結失敗：$it" }
    override val filesShareDeleteFailed: (String) -> String = { "刪除共用連結失敗：$it" }
    override val filesFolderCreateFailed: (String) -> String = { "建立失敗：$it" }
    override val filesUploading: (String) -> String = { "正在上傳「$it」..." }
    override val filesUploaded: (String) -> String = { "已上傳「$it」" }
    override val filesUploadFailed: (String) -> String = { "上傳失敗：$it" }
    override val filesRenameFailed: (String) -> String = { "重新命名失敗：$it" }
    override val filesDeleteFailed: (String) -> String = { "刪除失敗：$it" }
    override val filesFolderNameLabel = "資料夾名稱"
    override val filesCreateAction = "建立"
    override val filesRenameTitle = "重新命名"
    override val filesNewNameLabel = "新名稱"
    override val filesDeleteTitle = "確認刪除"
    override val filesDeleteConfirm: (String) -> String = { "確定要永久刪除「$it」嗎？此操作無法復原。" }
    override val filesUploadDialogTitle = "新增並上傳文字檔案"
    override val filesFileNameLabel = "檔案名稱"
    override val filesContentLabel = "檔案內容"
    override val filesUploadAction = "上傳"
    override val filesInvalidNameHint = "名稱不可包含 / \\ \" 控制字元，也不可為 . 或 .."
    override val filesSharingDialogTitle: (Int) -> String = { "共用連結管理 ($it)" }
    override val filesNoSharingLinks = "尚無共用連結"
    override val filesTransferDialogTitle: (Int) -> String = { "傳輸佇列 ($it)" }
    override val filesNoTransfers = "尚無傳輸紀錄"
    override val filesClearCompleted = "清除已完成"
    override val filesDirDownload = "下載"
    override val filesDirUpload = "上傳"
    override val filesStatusRunning = "進行中"
    override val filesStatusCompleted = "已完成"
    override val filesStatusFailed = "失敗"
    override val filesSavedAt: (String) -> String = { "已儲存：$it" }
    override val filesPreviewTitle: (String) -> String = { "預覽：$it" }
    override val filesInspectPath = "路徑"
    override val filesInspectType = "類型"
    override val filesTypeFolder = "資料夾"
    override val filesTypeFile = "檔案"
    override val filesInspectSize = "大小"
    override val filesInspectOwner = "擁有者"
    override val filesInspectDesc = "描述"
    override val filesMenuInspect = "檢視詳情"
    override val filesMenuDownload = "下載至本機"
    override val filesMenuPreview = "預覽"
    override val filesMenuEditText = "編輯文字"
    override val filesMenuShare = "建立共用連結"
    override val filesMenuRename = "重新命名"
    override val filesMenuDelete = "刪除"
    override val filesEditorSearchHint = "搜尋內容…"
    override val filesEditorReplaceHint = "取代為…"
    override val filesEditorReplaceOne = "取代"
    override val filesEditorReplaceAll = "全部取代"
    override val filesEditorReplacedCount: (Int) -> String = { "已取代 $it 處" }
    override val filesEditorWrapOn = "自動換行"
    override val filesEditorWrapOff = "不換行"
    override val filesEditorUnsavedTitle = "有尚未儲存的變更"
    override val filesEditorUnsavedMessage = "直接關閉將遺失目前編輯的內容，是否先儲存？"
    override val filesEditorDiscard = "捨棄變更"
    override val filesEditorSaveAndExit = "儲存並離開"
    override val filesEditorBinaryError = "此檔案包含二進位資料，不支援文字編輯"
    override val filesEditorTooLargeError = "檔案超過 2 MB，暫不支援線上文字編輯"
    override val filesEditorEncodingError = "目前僅支援 UTF-8 編碼的文字檔案"
    override val filesEditorLinesCount: (Int) -> String = { "$it 行" }

    override val dockerTitle = "容器管理"
    override val dockerSubtitle: (running: Int, total: Int) -> String = { r, t -> "Container Manager ($r/$t 執行中)" }
    override val dockerUnsupported = "目標 NAS 未安裝或未啟用 Container Manager (Docker) 套件"
    override val dockerLoadFailed: (String) -> String = { "載入容器失敗：$it" }
    override val dockerLogFailed: (String) -> String = { "取得日誌失敗：$it" }
    override val dockerActionFailed: (action: String, name: String, err: String) -> String = { a, n, e -> "${a}容器「$n」失敗：$e" }
    override val dockerActionStart = "啟動"
    override val dockerActionStop = "停止"
    override val dockerActionRestart = "重新啟動"
    override val dockerEmpty = "尚無容器"
    override val dockerViewLogs = "檢視日誌"
    override val dockerLogsTitle: (String) -> String = { "日誌：$it" }
    override val dockerNoLogs = "尚無日誌輸出"
    override val dockerRefreshLogs = "重新整理日誌"

    override val dlTitle = "下載中心"
    override val dlSubtitle: (Int) -> String = { "Download Station ($it 個任務)" }
    override val dlFilterActive = "下載中"
    override val dlFilterPaused = "已暫停"
    override val dlFilterFinished = "已完成"
    override val dlUnsupported = "目標 NAS 未安裝或未啟用 Download Station 套件"
    override val dlLoadFailed: (String) -> String = { "載入下載任務失敗：$it" }
    override val dlOpFailed: (String) -> String = { "操作失敗：$it" }
    override val dlCreateFailed: (String) -> String = { "建立任務失敗：$it" }
    override val dlDeleteFailed: (String) -> String = { "刪除失敗：$it" }
    override val dlEmpty = "尚無下載任務"
    override val dlCreateTitle = "新增下載任務"
    override val dlLinkLabel = "下載連結"
    override val dlDestLabel = "儲存目錄（選填）"
    override val dlDestPlaceholder = "留空使用預設下載目錄"
    override val dlDeleteTitle = "刪除下載任務"
    override val dlDeleteConfirm: (String) -> String = { "確定要從 Download Station 刪除「$it」嗎？" }
    override val dlPause = "暫停"
    override val dlResume = "繼續"

    override val storageTitle = "儲存空間管理員"
    override val storageEmpty = "暫無儲存空間資訊"
    override val storageSubtitle = "儲存空間、儲存集區與硬碟 S.M.A.R.T. 健康狀態"
    override val storageLoadFailed: (String) -> String = { "載入儲存資訊失敗：$it" }
    override val storageVolumes: (Int) -> String = { "儲存空間 ($it)" }
    override val storagePools: (Int) -> String = { "儲存集區 ($it)" }
    override val storageRaidType = "RAID 類型"
    override val storageDisks: (Int) -> String = { "實體硬碟與 S.M.A.R.T. ($it)" }
    override val storageDiskMeta: (capacity: String, temp: String, smart: String) -> String = { c, t, s -> "容量：$c  |  溫度：$t  |  S.M.A.R.T.：$s" }
    override val storageSerial = "序號"

    override val pkgTitle = "套件中心"
    override val pkgSubtitle: (total: Int, running: Int) -> String = { t, r -> "已安裝 $t 個套件（$r 個執行中）" }
    override val pkgSearchPlaceholder = "搜尋已安裝套件..."
    override val pkgLoadFailed: (String) -> String = { "載入套件失敗：$it" }
    override val pkgOpFailed: (String) -> String = { "操作失敗：$it" }
    override val pkgEmpty = "尚無符合的套件"
    override val pkgVersion = "版本"
    override val pkgStart = "啟動"
    override val pkgStop = "停用"

    override val vmmTitle = "虛擬機器管理 (VMM)"
    override val vmmSubtitle: (running: Int, total: Int) -> String = { r, t -> "$r/$t 執行中" }
    override val vmmUnsupported = "目標 NAS 未安裝或未啟用 Virtual Machine Manager 套件"
    override val vmmLoadFailed: (String) -> String = { "載入虛擬機器清單失敗：$it" }
    override val vmmActionFailed: (action: String, name: String, err: String) -> String = { a, n, e -> "${a}「$n」失敗：$e" }
    override val vmmEmpty = "尚無虛擬機器"
    override val vmmSpec: (vcpu: Int, ramMb: Long) -> String = { c, r -> "規格：$c vCPU  |  $r MB 記憶體" }
    override val vmmPowerOn = "開機"
    override val vmmShutdown = "關機"
    override val vmmForceOff = "強制斷電"
    override val vmmForceOffTitle = "確認強制斷電"
    override val vmmForceOffConfirm: (String) -> String = { "確定要對虛擬機器「$it」執行強制斷電嗎？未儲存的資料可能會遺失。" }
    override val vmmConfirmForceOff = "確認斷電"

    override val logsTitle = "日誌中心"
    override val logsCount: (Int) -> String = { "共 $it 筆紀錄" }
    override val logsFilterInfo = "資訊"
    override val logsFilterWarn = "警告"
    override val logsFilterError = "錯誤"
    override val logsSearchPlaceholder = "搜尋日誌內容或使用者名稱..."
    override val logsLoadFailed: (String) -> String = { "載入日誌失敗：$it" }
    override val logsEmpty = "尚無符合的日誌"

    override val cpTitle = "控制台設定"
    override val cpTabTasks = "任務排程表"
    override val cpTabShares = "共用資料夾"
    override val cpTabUsers = "使用者"
    override val cpTabSsh = "SSH"
    override val cpLoadTasksFailed: (String) -> String = { "載入排程任務失敗：$it" }
    override val cpLoadSharesFailed: (String) -> String = { "載入共用資料夾失敗：$it" }
    override val cpLoadUsersFailed: (String) -> String = { "載入使用者清單失敗：$it" }
    override val cpLoadSshFailed: (String) -> String = { "載入 SSH 設定失敗：$it" }
    override val cpEmptyTasks = "尚無排程任務"
    override val cpEmptyShares = "尚無共用資料夾"
    override val cpEmptyUsers = "尚無使用者"
    override val cpTaskMeta: (owner: String, next: String) -> String = { o, n -> "擁有者：$o · 下次執行：$n" }
    override val cpTaskAction: (String) -> String = { "操作：$it" }
    override val cpTaskToggled: (enabled: Boolean, name: String) -> String = { e, n -> "已${if (e) "啟用" else "停用"}任務「$n」" }
    override val cpTaskRunTriggered: (String) -> String = { "已觸發執行「$it」" }
    override val cpTaskRunNow = "立即執行"
    override val cpTaskOpFailed: (String) -> String = { "操作失敗：$it" }
    override val cpTaskRunFailed: (String) -> String = { "執行失敗：$it" }
    override val cpBadgeRecycleBin = "資源回收筒"
    override val cpBadgeEncrypted = "已加密"
    override val cpShareVolPath = "儲存路徑"
    override val cpEnableSsh = "啟用 SSH 服務"
    override val cpEnableSshDesc = "允許透過終端機 SSH 存取群暉命令列"
    override val cpSshPort = "SSH 連接埠"
    override val cpInvalidPort = "請輸入有效的連接埠號 (1 - 65535)"
    override val cpSshSaved = "SSH 設定已儲存"
    override val cpSshSaveFailed: (String) -> String = { "儲存失敗：$it" }
    override val cpSaveSsh = "儲存 SSH 設定"

    override val settingsTitle = "更多與設定"
    override val settingsCurrentConnection = "目前連線"
    override val settingsAccountSsl: (user: String, ssl: String) -> String = { u, s -> "帳號：$u  |  SSL：$s" }
    override val settingsToolsTitle = "維運工具"
    override val settingsToolCpDesc = "任務排程表、共用資料夾、使用者與 SSH 開關"
    override val settingsToolPkgDesc = "檢視並啟停 NAS 已安裝套件"
    override val settingsToolStorageDesc = "儲存空間、儲存集區與硬碟 S.M.A.R.T."
    override val settingsToolVmmDesc = "檢視虛擬機器狀態與開關機"
    override val settingsToolLogsDesc = "系統與連線日誌篩選檢索"
    override val settingsThemeTitle = "外觀主題"
    override val settingsLanguageTitle = "語言 / Language"
    override val settingsPowerTitle = "系統電源管理"
    override val settingsReboot = "重新啟動 NAS"
    override val settingsShutdown = "關閉 NAS"
    override val settingsRebootConfirm = "確定要立即重新啟動目前的群暉裝置嗎？服務將於重啟期間暫時中斷。"
    override val settingsShutdownConfirm = "確定要立即關閉目前的群暉裝置嗎？關機後需透過實體按鍵或 WOL 喚醒。"
    override val settingsPowerSent: (String) -> String = { "已傳送「$it」指令" }
    override val settingsPowerFailed: (String) -> String = { "操作失敗：$it" }
    override val settingsConfirmExecute = "確認執行"
    override val settingsLogout = "中斷連線並登出"
    override val settingsCacheTitle = "本機快取"
    override val settingsCacheCalculating = "正在計算..."
    override val settingsCacheClearBtn = "清除快取"
    override val settingsCacheClearing = "清理中..."
    override val settingsCacheCleared = "快取已清除"

    override val updateSectionTitle = "應用程式更新"
    override val updateCurrentVersion: (String) -> String = { "目前版本：v$it" }
    override val updateAutoCheckLabel = "自動檢查更新"
    override val updateAutoCheckDesc = "啟動時每 24 小時靜默檢查 GitHub 新版本"
    override val updateCheckNow = "立即檢查更新"
    override val updateChecking = "正在檢查更新..."
    override val updateUpToDate: (String) -> String = { "目前已是最新版本 (v$it)" }
    override val updateCheckFailed: (String) -> String = { "檢查更新失敗：$it" }
    override val updateDialogTitle: (String) -> String = { "發現新版本 $it" }
    override val updateNoReleaseNotes = "此版本包含功能改進與問題修復。"
    override val updateDownloadAndInstall = "下載並安裝"
    override val updateGoToDownload = "前往下載"
    override val updateIgnoreVersion = "忽略此版本"
    override val updateLater = "稍後"
    override val updateDownloading: (Int?) -> String = { pct -> if (pct != null) "正在下載安裝檔 ($pct%)..." else "正在下載安裝檔..." }
    override val updateInstallerLaunched = "安裝檔下載完成，已啟動系統安裝程式"
    override val updateDownloadAndExport = "下載並儲存 IPA"
    override val updateExportPickerLaunched = "IPA 下載完成，請在「檔案」中選擇儲存位置"
    override val updateInstallFailed: (String) -> String = { "更新失敗：$it" }

    override val tabOps = "維運台"
    override val opsHubSubtitle = "運算、儲存與系統維運中心"
    override val opsGroupCompute = "運算與虛擬化"
    override val opsGroupStorage = "儲存與傳輸"
    override val opsGroupSystem = "系統與套件"
    override val opsSwitchTool = "切換工具"
    override val opsQuickLaunch = "維運快捷入口"
    override val opsToolDockerDesc = "管理容器、映像與執行狀態"
    override val opsToolDownloadsDesc = "BT / HTTP 任務與下載佇列"

    override val authDefaultBadge = "預設"
    override val authSetDefault = "設為預設節點"
    override val authUnsetDefault = "取消預設節點"
    override val authAutoConnecting: (String) -> String = { "正在連線預設節點 $it..." }

    override val dockerTabContainers = "容器"
    override val dockerTabProjects = "Compose"
    override val dockerTabImages = "映像檔"
    override val dockerSearchPlaceholder = "搜尋容器、專案或映像檔"
    override val dockerActionForceStop = "強制停止"
    override val dockerActionDelete = "刪除"
    override val dockerOpenTerminal = "終端機"
    override fun dockerTerminalEntryTitle(name: String) = "開啟終端機 · $name"
    override val dockerTerminalEntryHint = "選擇快捷入口或輸入自訂指令（留空則連線容器預設主控台）："
    override val dockerTerminalDefaultEntry = "預設終端機"
    override val dockerTerminalCommandLabel = "入口指令"
    override val dockerTerminalCommandPlaceholder = "例如 /bin/sh、/bin/bash、ash"
    override val dockerTerminalConnect = "連線終端機"
    override val dockerTerminalConnecting = "正在連線..."
    override val dockerTerminalConnected = "已連線"
    override val dockerTerminalExited = "程序已結束"
    override val dockerTerminalDetached = "已被其他用戶端接管"
    override val dockerTerminalClosed = "連線已中斷"
    override val dockerTerminalClear = "清除畫面"
    override val dockerTerminalReconnect = "重連"
    override val dockerTerminalInputPlaceholder = "輸入指令後按 Enter 送出..."
    override val dockerTerminalSend = "送出"
    override val dockerTerminalOccupiedTitle = "終端機已被佔用"
    override val dockerTerminalOccupiedMessage = "此終端機工作階段目前正由其他用戶端使用，是否強制接管？"
    override val dockerTerminalForceAttach = "強制接管"
    override val dockerDeleteConfirm: (String) -> String = { "確定要刪除「$it」嗎？此操作無法復原。" }
    override val dockerProjectBuildStart = "建置並啟動"
    override val dockerProjectClean = "清理"
    override val dockerProjectEditYaml = "編輯 YAML"
    override val dockerProjectCreate = "新增 Compose 專案"
    override val dockerProjectNameLabel = "專案名稱"
    override val dockerProjectPathLabel = "共用資料夾路徑（如 /docker/myapp）"
    override val dockerProjectYamlLabel = "docker-compose.yml 內容"
    override val dockerProjectsEmpty = "尚無 Compose 專案"
    override val dockerImagesEmpty = "尚無本機映像檔"
    override val dockerImagePull = "拉取映像檔"
    override val dockerImagePullHint = "映像檔名稱（如 nginx:latest）"
    override val dockerDetailTitle: (String) -> String = { "容器詳情：$it" }

    override val tabPhotos = "相簿"
    override val photosTitle = "Synology Photos"
    override val photosSubtitle = "個人空間、共用空間與相簿瀏覽"
    override val photosTabPersonal = "個人空間"
    override val photosTabShared = "共用空間"
    override val photosTabAlbums = "相簿"
    override val photosEmpty = "尚無照片或影片"
    override val photosAlbumsEmpty = "尚無相簿"
    override val photosSystemAlbumsTitle = "系統相簿"
    override val photosMyAlbumsTitle = "我的相簿"
    override val photosSysRecentlyAdded = "最近新增"
    override val photosSysFavorites = "我的最愛"
    override val photosSysPeople = "人物"
    override val photosSysConcepts = "主題"
    override val photosSysSimilar = "相似項目"
    override val photosSysPlaces = "地點"
    override val photosSysTags = "標籤"
    override val photosSysVideos = "影片"
    override val photosLoadMore = "載入更多"
    override val photosDownloadOriginal = "下載原圖"
    override val photosSavedTo: (String) -> String = { "已儲存至：$it" }
    override val photosUnsupported = "目標裝置未安裝或未啟用 Synology Photos"
    override val photosItemCount: (Int) -> String = { "$it 項" }
    override val photosTotalItems: (Int) -> String = { "共 $it 項" }
    override val photosTotalFolders: (Int) -> String = { "$it 個資料夾" }
    override val photosSimilarGroups: (Int) -> String = { "共 $it 組相似項目" }
    override val photosBackToAlbums = "返回相簿列表"
    override val photosViewAll = "全部相片"
    override val photosViewFolders = "資料夾"
    override val photosFoldersEmpty = "尚無資料夾"
    override val photosBackToParent = "返回上層"
    override val photosPrev = "上一張"
    override val photosNext = "下一張"
    override val photosViewOriginal = "檢視原圖"
    override val photosOriginalLoaded = "原圖"
    override val photosMoreActions = "更多操作"
    override val photosActionInfo = "檢視詳細資訊"
    override val photosActionDelete = "刪除"
    override val photosDeleteConfirmTitle = "確認刪除"
    override val photosDeleteConfirmBody: (String) -> String = { "確定要從 NAS 刪除「$it」嗎？此操作會將其移至資源回收筒或永久刪除。" }
    override val photosDeleted = "已刪除"
    override val photosInfoTitle = "詳細資訊"
    override val photosInfoFilename = "檔案名稱"
    override val photosInfoPath = "路徑"
    override val photosInfoSpace = "所屬空間"
    override val photosInfoTakenTime = "拍攝時間"
    override val photosInfoResolution = "解析度"
    override val photosInfoFileSize = "檔案大小"
    override val photosInfoCamera = "拍攝裝置"
    override val photosInfoLens = "鏡頭"
    override val photosInfoExposure = "拍攝參數"
    override val photosInfoLocation = "拍攝地點"
    override val photosInfoCoordinates = "GPS 座標"
    override val photosInfoTags = "標籤"
    override val photosInfoDescription = "描述"
    override val photosInfoDuration = "影片長度"
    override val photosInfoCodec = "編碼格式"

    override val agentShortLabel = "AI 助手"
    override val agentTitle = "AI 維運助手"
    override val agentWelcomeTitle = "DSMgr 智慧維運助手"
    override val agentWelcomeSubtitle = "已內建 54 項 NAS 能力：系統/行程/硬碟健康、延遲等待、Docker/Compose 與映像檔更新、容器/主機 Shell、檔案讀寫與局部編輯、相簿看圖與管理、套件、日誌、排程任務、VMM 與下載"
    override val agentOpsCardSubtitle = "以自然語言巡檢 NAS、排查容器日誌、部署 Compose 與受控執行 Shell"
    override val agentNotConfiguredHint = "尚未設定模型 · 點擊右側設定"
    override val agentConfigureBtn = "設定 AI 模型介面（支援 DeepSeek / OpenAI / Gemini / Ollama）"
    override val agentQuickPromptsTitle = "快捷指令"
    override val agentQuickPrompts = listOf(
        "巡檢 NAS 資源與儲存健康" to "請幫我全面巡檢目前 NAS 的 CPU、記憶體、網路與儲存空間健康狀態，並檢查各實體硬碟溫度與 SMART，總結是否有潛在風險。",
        "排查異常或高負載容器" to "請列出目前所有 Docker 容器，找出已停止或 CPU/記憶體佔用最高的容器並給予建議。",
        "撰寫並部署 Compose 服務" to "我想在 /docker 目錄下建立新的 Docker Compose 專案，請先檢視 /docker 目錄並詢問我想部署什麼服務。",
        "檢查容器錯誤日誌" to "請列出執行中的容器，幫我檢查關鍵容器近期是否有錯誤日誌。",
    )
    override val agentSessionsBtn = "工作階段"
    override val agentSessionsCountBtn: (Int) -> String = { "工作階段($it)" }
    override val agentModelBtn = "模型"
    override val agentClearDesc = "清空對話"
    override val agentClearConfirmTitle = "清空目前對話"
    override val agentClearConfirmBody = "確定要清空目前工作階段的所有聊天記錄與上下文嗎？此操作無法復原。"
    override val agentClearConfirmAction = "清空"
    override val agentInputPlaceholder = "輸入 NAS 維運需求，例如：檢查 nginx 日誌並排查錯誤..."
    override val agentInputQueuePlaceholder = "輸入後續指令，目前任務完成後自動傳送..."
    override val agentStopDesc = "停止"
    override val agentSendDesc = "傳送"
    override val agentQueueSendDesc = "加入待傳送佇列"
    override val agentQueueHeader: (Int) -> String = { "待傳送佇列 ($it)" }
    override val agentQueueClearAll = "清空"
    override val agentQueueSendNowDesc = "立即傳送"
    override val agentQueueEditDesc = "重新編輯"
    override val agentQueueDeleteDesc = "刪除"
    override val agentWaitingApproval = "等待你的確認..."
    override val agentReviewingAction = "AI 正在評估操作風險..."
    override val agentThinking = "正在思考與執行..."
    override val agentRiskDangerousTitle: (String) -> String = { "高風險操作審批 · $it" }
    override val agentRiskMutationTitle: (String) -> String = { "變更確認 · $it" }
    override val agentApproveAction = "允許執行"
    override val agentRejectAction = "拒絕"
    override val agentStatusReviewing = "AI 審核中"
    override val agentStatusRunning = "執行中"
    override val agentStatusSucceeded = "已完成"
    override val agentStatusRejected = "已拒絕"
    override val agentStatusFailed = "失敗"
    override val agentStatusPending = "待確認"
    override val agentApprovalModeMenuHeader = "目前工作階段執行審核模式"
    override val agentApprovalModeManual = "手動審核"
    override val agentApprovalModeManualTitle = "完全手動審核"
    override val agentApprovalModeManualDesc = "每次變更或執行指令前都需要手動確認"
    override val agentApprovalModeAiReview = "AI 自動審核"
    override val agentApprovalModeAiReviewTitle = "AI 自動審核"
    override val agentApprovalModeAiReviewDesc = "單獨提交給大模型評估風險，低風險自動執行，高風險轉手動確認"
    override val agentApprovalModeFullAuto = "完全自動"
    override val agentApprovalModeFullAutoTitle = "完全自動執行"
    override val agentApprovalModeFullAutoDesc = "自動執行所有工具與指令，無需手動確認（請謹慎使用）"
    override val agentApprovalFullAutoConfirmTitle = "切換為完全自動執行？"
    override val agentApprovalFullAutoConfirmBody = "開啟後，本工作階段中所有變更與高風險指令（包含刪除、容器控制與 Shell 指令）都將略過確認直接自動執行。您可以隨時在輸入框上方切回手動或 AI 自動審核。"
    override val agentApprovalFullAutoConfirmAction = "開啟完全自動"
    override val agentBadgeAiApproved = "AI 已審核"
    override val agentBadgeFullAuto = "自動執行"
    override val agentAiReviewReasonLabel: (String) -> String = { "AI 風險評估：$it" }
    override val agentAiReviewPassedLabel: (String) -> String = { "AI 審核通過：$it" }
    override val agentConfigDialogTitle = "AI 模型設定（OpenAI 相容）"
    override val agentConfigModelLabel = "模型名稱"
    override val agentConfigPopularModelsLabel = "常用模型（點擊填入，也可上方自訂輸入）"
    override val agentConfigApiKeyLabel = "API Key（本機 Ollama 可留空）"
    override val agentConfigContextWindowLabel = "上下文壓縮視窗（tokens，預設 272000）"
    override val agentConfigContextWindowHint: (String, String) -> String = { compactAt, toolMax ->
        "達到 80%（約 $compactAt）自動壓縮；單次工具輸出上限 50%（約 $toolMax）"
    }
    override val agentConfigContextWindowRangeError: (Int, Int) -> String = { min, max ->
        "請輸入有效數值：$min ~ $max"
    }
    override val agentConfigTestBtn = "測試連線"
    override val agentConfigTestOk: (String) -> String = { "連線成功（模型回覆: $it）" }
    override val agentConfigTestFail: (String) -> String = { "連線失敗：$it" }
    override val agentConfigCloudKeyHint = "雲端模型端點需要填寫 API Key 才能儲存使用"
    override val agentSessionsDialogTitle = "工作階段與上下文管理"
    override val agentSessionsNewBtn = "新增"
    override val agentSessionsContextSummary: (String, String) -> String = { used, total -> "目前上下文：$used / $total" }
    override val agentSessionsCompactionCount: (Int) -> String = { "本工作階段已自動/手動壓縮 $it 次" }
    override val agentSessionsCompactNowBtn = "立即壓縮目前上下文"
    override val agentSessionsSearchPlaceholder = "搜尋歷史工作階段標題或聊天內容..."
    override val agentSessionsClearSearchDesc = "清除搜尋"
    override val agentSessionsListHeader: (Int) -> String = { "本機 SQLite 歷史工作階段（依目前 NAS 隔離，共 $it 個）" }
    override val agentSessionsSearchHeader: (Int) -> String = { "搜尋結果：符合 $it 個工作階段" }
    override val agentSessionsEmpty = "尚無歷史工作階段"
    override val agentSessionsSearchEmpty: (String) -> String = { "找不到符合「$it」的歷史工作階段" }
    override val agentSessionsUntitled = "新對話"
    override val agentSessionsMeta: (Int, String) -> String = { count, tokens -> "$count 則訊息 · 約 $tokens tokens" }
    override val agentSessionsDeleteTitle = "刪除歷史工作階段"
    override val agentSessionsDeleteBody: (String) -> String = { "確定要刪除工作階段「$it」嗎？刪除後無法復原。" }
    override val agentSessionsDeleteDesc = "刪除工作階段"
    override val agentMarkdownCopy = "複製"
    override val agentMarkdownCopied = "已複製 ✓"
    override val agentMarkdownExpandRows: (Int, Int, Int) -> String = { step, rem, total ->
        "繼續展開 $step 列（剩餘 $rem / 共 $total 列）"
    }
    override val agentMarkdownCollapseRows: (Int) -> String = { "收合表格（共 $it 列）" }
    override val agentStatsTitle = "目前工作階段詳情"
    override val agentStatsSourceApi = "API 實測"
    override val agentStatsSourceEst = "本機估算"
    override val agentStatsContextLabel = "上下文視窗"
    override val agentStatsRoundsLabel = "請求輪數"
    override val agentStatsLastTokenLabel = "最近一次 Token"
    override val agentStatsTotalTokenLabel = "累計總 Token"
    override val agentStatsInOutFormat: (String, String) -> String = { i, o -> "輸入 $i · 輸出 $o" }
    override val agentStatsCacheRateLabel = "快取命中率"
    override val agentStatsCacheDetail: (String, String) -> String = { pct, cached -> "$pct（命中 $cached）" }
    override val agentStatsToolsLabel: (Int) -> String = { "已呼叫工具（共 $it 次）" }
    override val agentStatsToolsEmpty = "本工作階段尚未呼叫工具"
    override val agentSpeedStreaming: (String) -> String = { "即時輸出 · $it tok/s" }
    override val agentSpeedLast: (String) -> String = { "上次速度 · $it tok/s" }
    override val agentRetryAction = "重試"
    override val agentContinueAction = "繼續"
    override val dockerAskAi = "AI 診斷"
    override val dockerAskAiContainerPrompt: (String, String, String) -> String = { name, image, status ->
        "請幫我診斷容器 $name（映像檔 $image，狀態 $status），檢視其近期日誌與設定，排查是否有異常並給予建議。"
    }
    override val dockerAskAiLogsPrompt: (String, String) -> String = { name, snippet ->
        "請幫我分析容器 $name 的近期日誌是否有異常或錯誤，並給予排查與修復建議：\n```\n$snippet\n```"
    }

    override val commonCopy = "複製"
    override val commonCopied = "已複製"
    override val commonEdit = "編輯"
    override val commonSave = "儲存"
    override val commonAskAi = "問 AI"
    override val commonRetry = "重試"
    override val commonClearAll = "全部清除"
    override val commonSelect = "選取"
    override val commonSelectAll = "全選"
    override val commonSelectedCount: (Int) -> String = { "已選 $it 項" }

    override val opsBentoDocker = "容器"
    override val opsBentoDownloads = "BT / HTTP"
    override val opsBentoStorage = "RAID / 硬碟"
    override val settingsSslStrict = "嚴格 CA 驗證憑證"
    override val settingsSslTofu = "首次信任憑證固定"
    override val settingsSslTrustAll = "信任自簽憑證"
    override val settingsLogoutConfirmBody: (String) -> String = { "確定要登出目前 NAS（$it）的連線工作階段嗎？" }

    override val dashNotificationsTitle = "DSM 通知中心"
    override val dashNotificationsEmpty = "暫無系統通知"
    override val dashNotificationsClearConfirm = "確定要清除所有 DSM 系統通知嗎？"
    override val dashProcessLoadFailed: (String) -> String = { "處理程序清單載入失敗：$it" }
    override val dashAskAiProcessPrompt: (String, Int, String) -> String = { cmd, cpu, mem ->
        "我的 NAS 處理程序 `$cmd` 目前佔用 CPU $cpu%、記憶體 $mem，請幫我分析其用途及負載偏高的常見原因與排查建議。"
    }
    override val dashAskAiNotifyPrompt: (String) -> String = { msg ->
        "請幫我解釋這條群暉 DSM 系統通知的含義，並給予是否需要處理及排查步驟：\n$msg"
    }

    override val filesTotalItems: (Int) -> String = { "共 $it 項" }
    override val filesDeleteShareConfirm: (String) -> String = { "確定刪除「$it」的共用連結嗎？刪除後原連結將立即失效。" }
    override val filesUploadFile = "上傳檔案"
    override val filesSortName = "名稱"
    override val filesSortSize = "大小"
    override val filesSortTime = "修改時間"
    override val filesTextSaved = "檔案已儲存"
    override val filesImagePreviewTitle: (String) -> String = { "圖片預覽：$it" }
    override val filesImageTooLarge = "圖片大於 15 MB，請下載後檢視"

    override val photosSearchPlaceholder = "依檔名篩選相片或影片…"
    override val photosPlayVideo = "播放影片"
    override val photosVideoDownloading = "正在緩衝影片…"
    override val photosVideoPlayFailed: (String) -> String = { "影片播放失敗：$it" }
    override val photosBatchDownload = "批次下載"
    override val photosBatchDelete = "批次刪除"
    override val photosBatchDeleteConfirm: (Int) -> String = { "確定永久刪除選取的 $it 個項目嗎？此操作無法復原。" }
    override val photosBatchDownloaded: (Int, Int) -> String = { ok, total -> "已下載 $ok / $total 項" }
    override val photosBatchDeleted: (Int) -> String = { "已刪除 $it 項" }

    override val storageSsdCaches: (Int) -> String = { "SSD 快取 ($it)" }
    override val storageSsdCacheMode: (String) -> String = { "模式：$it" }
    override val storageDiskLifeRemaining: (Int) -> String = { "剩餘壽命 $it%" }
    override val storageDiskBadSectors: (Int) -> String = { "壞軌 $it" }
    override val storageDiskPowerOnHours: (Int) -> String = { "通電 $it 小時" }
    override val storageAskAiPrompt: (String) -> String = { detail ->
        "請幫我診斷群暉儲存空間管理員的以下異常狀態並提供安全處理建議：\n$detail"
    }

    override val pkgUpdateAvailable: (String) -> String = { "可更新至 $it" }
    override val pkgUpgradeAction = "更新"
    override val pkgUpgrading = "正在更新…"
    override val pkgUpgradeTriggered: (String) -> String = { "已開始更新套件：$it" }

    override val logsAskAiPrompt: (String, String) -> String = { level, msg ->
        "請幫我分析這條群暉 [$level] 系統日誌的原因及排查建議：\n$msg"
    }

    override val commonShareOrOpen = "開啟 / 分享"
    override val actionSucceeded: (String, String) -> String = { action, target -> "已完成「$action」：$target" }

    override val filesMenuMove = "移動到…"
    override val filesMenuCopy = "複製到…"
    override val filesMenuCompress = "壓縮為 ZIP"
    override val filesMenuExtract = "解壓縮到…"
    override val filesEmptyRecycleBin = "清空資源回收筒"
    override val filesEmptyRecycleBinConfirm: (String) -> String = { "確定永久清空「$it」資源回收筒中的所有檔案嗎？此操作無法復原。" }
    override val filesRecycleBinEmptied = "資源回收筒已清空"
    override val filesFolderPickerTitle: (String) -> String = { "選擇目標目錄 · $it" }
    override val filesSelectThisFolder = "選擇此目錄"
    override val filesCompressTitle = "壓縮為 ZIP"
    override val filesCompressNameLabel = "壓縮檔名稱"
    override val filesTaskRunning: (String) -> String = { "正在執行「$it」…" }
    override val filesRecursiveSearch = "遞迴搜尋"
    override val filesRecursiveSearching = "正在遞迴搜尋子目錄…"
    override val filesUploadingProgress: (Int, Int, String) -> String = { done, total, current -> "正在上傳 ($done/$total)：$current" }
    override val filesBatchUploaded: (Int, Int) -> String = { ok, total -> "已上傳 $ok / $total 個檔案" }

    override val photosCreateAlbum = "新增相簿"
    override val photosAlbumNameLabel = "相簿名稱"
    override val photosAlbumCreated: (String) -> String = { "已建立相簿「$it」" }
    override val photosAddToAlbum = "加入相簿"
    override val photosAddToAlbumTitle = "選擇目標相簿"
    override val photosAddedToAlbum: (Int, String) -> String = { count, album -> "已將 $count 項加入「$album」" }
    override val photosUploadAction = "上傳相片"
    override val photosUploading: (Int, Int) -> String = { done, total -> "正在上傳相片 ($done/$total)…" }
    override val photosUploadedSummary: (Int, Int) -> String = { ok, total -> "已上傳 $ok / $total 張相片" }
    override val photosServerSearchToggle = "全庫搜尋"
    override val photosServerSearchHint = "搜尋人物、地點、標籤或檔名"
    override val photosUnknownDate = "未知日期"

    override val tabHostShell = "主機終端"
    override val hostShellTitle = "主機終端"
    override val hostShellSubtitle = "免 SSH 直連 NAS 主機命令列"
    override val hostShellHeroTitle = "免 SSH 主機終端"
    override val hostShellHeroSubtitle = "無須開啟 22 連接埠，透過 DSM 原生加密通道直連 NAS 主機命令列"
    override val hostShellFeatureComposeTitle = "輕量 Compose 託管"
    override val hostShellFeatureComposeDesc = "於 Container Manager 建立固定名稱的極簡 alpine 容器（約 7 MB），支援一鍵升級與徹底移除，絕不重複安裝"
    override val hostShellFeatureAuthTitle = "沿用 DSM 帳戶驗證"
    override val hostShellFeatureAuthDesc = "全程使用目前登入的 DSM HTTPS 加密工作階段，無須額外密碼、開放連接埠或設定新反向代理"
    override val hostShellFeatureSecurityTitle = "最小暴露面安全設計"
    override val hostShellFeatureSecurityDesc = "容器預設完全斷網（network_mode: none）且根檔案系統唯讀，支援離開終端自動停機"
    override val hostShellDeployConfigSummary: (String, String) -> String = { path, image -> "存放路徑：$path · 映像檔：$image" }
    override val hostShellEditPath = "修改路徑"
    override val hostShellSharePathLabel = "Compose 專案存放路徑"
    override val hostShellPreviewYaml = "預覽 Compose YAML"
    override val hostShellComposeTitle = "託管 Compose 設定"
    override val hostShellInstallAndConnect = "一鍵部署並進入終端"
    override val hostShellStepPrepareDir = "準備共用資料夾目錄"
    override val hostShellStepCreateProject = "建立託管 Compose 專案"
    override val hostShellStepBuildStart = "拉取映像檔並啟動容器"
    override val hostShellStepVerifyReady = "確認容器就緒狀態"
    override val hostShellConnectNow = "連線主機終端"
    override val hostShellWakingContainer = "正在喚醒託管容器…"
    override val hostShellStatusStandby = "已停止 · 待命"
    override val hostShellVersionBadge: (Int, String) -> String = { v, img -> "範本 v$v · $img" }
    override val hostShellUpdateAvailable: (Int, Int) -> String = { cur, latest -> "偵測到新託管設定（v$cur → v$latest）" }
    override val hostShellUpgradeNow = "立即升級"
    override val hostShellUpgraded = "託管容器升級完成"
    override val hostShellAutoStopTitle = "離開終端後自動停止容器"
    override val hostShellAutoStopDesc = "關閉終端後自動停機，平時不保留執行中的特權容器"
    override val hostShellAutoStoppedNotice = "已自動停止主機託管容器"
    override val hostShellAllowAiTitle = "允許 AI 助手呼叫主機終端"
    override val hostShellAllowAiDesc = "開啟後 AI 維運助手可請求於主機執行命令（依目前工作階段的審核模式執行，預設手動確認）"
    override val hostShellStopNow = "停止容器"
    override val hostShellStoppedNotice = "已停止主機託管容器"
    override val hostShellMaintenanceTitle = "託管容器維護"
    override val hostShellViewCompose = "檢視 Compose 設定"
    override val hostShellRebuildAction = "檢查更新 / 重建"
    override val hostShellUninstallAction = "移除託管容器"
    override val hostShellUninstallConfirm = "確定要移除並清理 DSMgr 主機終端託管容器（dsmgr-host-shell）與其 Compose 專案嗎？"
    override val hostShellUninstalledNotice = "已移除主機託管容器"
    override val hostShellUnavailableTitle = "需要 Container Manager"
    override val hostShellUnavailableDesc = "免 SSH 主機終端仰賴 Synology Container Manager，請先至套件中心安裝並啟用，並確認目前使用 DSM 管理員帳戶登入。"
    override val hostShellOpenPackages = "前往套件中心"
    override val hostShellManagedBadge = "DSMgr 託管"
    override val hostShellTerminalSubtitle = "NAS 主機 · DSM 工作階段驗證"
    override val terminalAiTakeover = "AI 接管"
    override val terminalAiDialogTitle = "轉交 AI 維運助手"
    override val terminalAiTargetHost = "目標環境：NAS 主機（Host Shell）"
    override val terminalAiTargetContainer: (String) -> String = { "目標環境：Docker 容器「$it」" }
    override val terminalAiQuestionLabel = "需要 AI 幫你做什麼？"
    override val terminalAiQuestionPlaceholder = "例如：分析錯誤原因並提供修復命令（留空則自動分析）"
    override val terminalAiDefaultQuestion = "請幫我分析終端最近的命令與輸出，解釋原因並給出排查或修復建議。"
    override val terminalAiSubmit = "交給 AI 處理"
    override val terminalAiHostPrompt: (String, String) -> String = { q, out ->
        buildString {
            appendLine("我目前正在操作 **NAS 主機終端（Host Shell）**（如需繼續執行主機命令，請使用 `exec_host_shell` 工具）。")
            appendLine()
            appendLine("我的問題/需求：$q")
            if (out.isNotBlank()) {
                appendLine()
                appendLine("以下是終端最近的命令與輸出紀錄：")
                appendLine("```")
                appendLine(out)
                append("```")
            }
        }
    }
    override val terminalAiContainerPrompt: (String, String, String) -> String = { name, q, out ->
        buildString {
            appendLine("我目前正在操作 Docker 容器 **`$name`** 的終端（如需繼續在該容器內執行命令，請使用 `exec_container_shell` 工具並指定 `container_name = \"$name\"`）。")
            appendLine()
            appendLine("我的問題/需求：$q")
            if (out.isNotBlank()) {
                appendLine()
                appendLine("以下是終端最近的命令與輸出紀錄：")
                appendLine("```")
                appendLine(out)
                append("```")
            }
        }
    }

    override val dockerCheckUpdates = "檢查更新"
    override val dockerCheckingUpdates = "正在偵測映像檔更新…"
    override val dockerUpdateAvailableBadge = "有更新"
    override val dockerUpdateAction = "一鍵更新"
    override val dockerUpdateAll: (Int) -> String = { "全部更新 ($it)" }
    override val dockerUpdatesFoundSummary: (Int) -> String = { "偵測到 $it 個映像檔有新版本" }
    override val dockerAllUpToDate = "所有非固定版本映像檔均為最新"
    override val dockerIncludePinnedTags = "包含固定版本號"
    override val dockerUpdateDialogTitle = "更新映像檔並自動重建"
    override val dockerUpdateAffectedProjects = "將自動重建的 Compose 專案"
    override val dockerUpdateAffectedContainers = "將自動重建的一般容器（維持原執行狀態）"
    override val dockerUpdateNoAffected = "目前無關聯容器或專案，僅拉取最新映像檔。"
    override val dockerUpdatePruneOld = "更新完成後清理無用舊映像檔（<none>）"
    override val dockerUpdateStart = "開始更新"
    override val dockerUpdateProgressTitle = "正在更新映像檔"
    override val dockerUpdatePhasePulling: (String) -> String = { "正在背景拉取最新映像檔：$it" }
    override val dockerUpdatePhaseUpgrading: (String) -> String = { "正在透過 DSM 原生升級：$it" }
    override val dockerUpdatePhaseRebuilding: (String) -> String = { "正在重建 Compose 專案：$it" }
    override val dockerUpdatePhaseRecreating: (String) -> String = { "正在原地重建並恢復容器：$it" }
    override val dockerUpdatePhasePruning = "正在清理舊懸空映像檔…"
    override val dockerUpdateSucceeded: (String) -> String = { "已完成更新：$it" }

    override val terminalCopyAction = "複製"
    override val terminalCopyDialogTitle = "複製終端輸出"
    override val terminalCopyLastOutput = "複製最近一條輸出"
    override val terminalCopyAllOutput = "複製全部歷史輸出"
    override val terminalCopyRecentCommands = "依命令複製單條輸出（支援超頁）"
    override val terminalCopyViewFull = "檢視/框選"
    override val terminalCopyLinesCount: (Int) -> String = { "$it 行" }
    override val terminalCopyCopiedNotice: (Int) -> String = { "已複製 $it 行至剪貼簿" }
    override val terminalCopyEmpty = "目前尚無可複製的終端輸出"
    override val terminalCopyFullOutputTitle = "完整輸出（支援自由框選）"
}
