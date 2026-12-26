package com.iky.dsmgr.core.ui.i18n

object StringsEn : DsmgrStrings {
    override val commonRefresh = "Refresh"
    override val commonCancel = "Cancel"
    override val commonConfirm = "Confirm"
    override val commonClose = "Close"
    override val commonDelete = "Delete"
    override val commonOpen = "Open"
    override val commonAdd = "Add"
    override val commonAll = "All"
    override val commonRunning = "Running"
    override val commonStopped = "Stopped"
    override val commonNormal = "Normal"
    override val commonUnknown = "Unknown"
    override val commonUser = "User"
    override val commonSaving = "Saving..."
    override val commonBackToMore = "Back to More"

    override val tabDashboard = "Dashboard"
    override val tabFiles = "Files"
    override val tabDocker = "Containers"
    override val tabDownloads = "Downloads"
    override val tabStorage = "Storage"
    override val tabPackages = "Packages"
    override val tabVmm = "VMM"
    override val tabLogs = "Logs"
    override val tabControlPanel = "Control Panel"
    override val tabSettings = "More"

    override val themeFollowSystem = "System"
    override val themeLight = "Light"
    override val themeDark = "Dark"
    override val languageFollowSystem = "Follow System"

    override val errNetworkPrefix = "Network error: "
    override val errSslUntrusted: (host: String) -> String = { host -> "Untrusted SSL certificate ($host). Check your SSL policy." }
    override val errTwoFactorRequired = "2FA is enabled. Please enter your 6-digit OTP code."
    override val errPermissionDenied: (code: Int) -> String = { code -> "Invalid credentials or insufficient permissions (code $code)" }
    override val errSessionExpired: (code: Int) -> String = { code -> "Session expired. Please sign in again (code $code)" }
    override val errApiUnsupported: (apiName: String) -> String = { api -> "API $api is not supported (check DSM version or installed packages)" }
    override val errServerError: (code: Int, raw: String?) -> String = { code, raw ->
        if (!raw.isNullOrBlank()) "Server error ($code): $raw" else "Server returned error (code $code)"
    }

    override val authSavedNodes = "Saved NAS Profiles"
    override val authDeleteNode = "Delete profile"
    override val authSubtitle = "Connect to Synology DSM 7.3 / 7.4"
    override val authModeDirect = "IP / Domain"
    override val authModeQuickConnect = "QuickConnect"
    override val authQuickConnectId = "QuickConnect ID"
    override val authQuickConnectPlaceholder = "e.g. myhome-nas"
    override val authServerHost = "Server Host"
    override val authPort = "Port"
    override val authUseHttps = "Use HTTPS encryption"
    override val authTrustSelfSigned = "Trust self-signed SSL certificates (LAN)"
    override val authUsername = "Username"
    override val authPassword = "Password"
    override val authShowPassword = "Show password"
    override val authHidePassword = "Hide password"
    override val authOtpLabel = "2FA Code (OTP)"
    override val authOtpPlaceholder = "6-digit code"
    override val authRememberDevice = "Remember this device (skip 2FA next time)"
    override val authVerifyAndLogin = "Verify & Sign In"
    override val authConnectNas = "Connect to NAS"
    override val authErrOtpEmpty = "Please enter the 6-digit OTP code"
    override val authErrQcEmpty = "Please enter a QuickConnect ID"
    override val authErrHostEmpty = "Please enter a NAS host (IP or domain)"
    override val authErrPortRange = "Port must be between 1 and 65535"
    override val authErrCredentialsEmpty = "Please enter username and password"

    override val dashTitle = "Dashboard"
    override val dashPollingSubtitle = "Live polling every 3s"
    override val dashTabOverview = "Overview"
    override val dashTabMonitor = "Charts & Processes"
    override val dashRefreshFailed: (String) -> String = { "Refresh failed: $it" }
    override val dashSystemSummary: (ramMb: Long, temp: String, uptime: String) -> String = { ram, temp, up -> "RAM: $ram MB  |  Temp: $temp  |  Uptime: $up" }
    override val dashResourceMonitor = "Resource Monitor"
    override val dashCpuUsage = "CPU Usage"
    override val dashCpuDetail: (total: Int, user: Int, sys: Int) -> String = { t, u, s -> "$t% (User $u% / Sys $s%)" }
    override val dashMemoryUsage = "Memory Usage"
    override val dashDownloadRate = "Download"
    override val dashUploadRate = "Upload"
    override val dashStorageSpace = "Storage Volumes"
    override val dashActiveConnections: (Int) -> String = { "Active Connections ($it)" }
    override val dashDetectedCapabilities = "Detected Packages & Capabilities"
    override val dashCpuMemTrend = "CPU & Memory Trend"
    override val dashNetworkThroughput = "Network Throughput"
    override val dashTaskManagerTitle = "Task Manager (Top 15 Processes)"
    override val dashLoadingProcesses = "Collecting process metrics..."
    override val dashProcessMeta: (pid: Int, status: String) -> String = { pid, st -> "PID $pid · Status $st" }
    override val dashUptimeDaysHours: (Long, Long) -> String = { d, h -> "${d}d ${h}h" }
    override val dashUptimeHoursMins: (Long, Long) -> String = { h, m -> "${h}h ${m}m" }
    override val dashUptimeMins: (Long) -> String = { m -> "${m}m" }

    override val filesTitle = "File Station"
    override val filesBackParent = "Up one level"
    override val filesCreateFolder = "New folder"
    override val filesUploadText = "Create & upload text file"
    override val filesSharingManage = "Shared links"
    override val filesTransferQueue: (Int) -> String = { "Transfers ($it)" }
    override val filesRootBreadcrumb = "Shared Folders"
    override val filesSearchPlaceholder = "Filter files in current folder..."
    override val filesEmptyDir = "This folder is empty"
    override val filesNoMatch = "No matching files"
    override val filesLoadFailed: (String) -> String = { "Failed to load: $it" }
    override val filesShareLoadFailed: (String) -> String = { "Failed to load shared links: $it" }
    override val filesPreviewFailed: (String) -> String = { "Preview failed: $it" }
    override val filesDownloading: (String) -> String = { "Downloading \"$it\"..." }
    override val filesDownloadedTo: (String) -> String = { "Downloaded to: $it" }
    override val filesDownloadFailed: (String) -> String = { "Download failed: $it" }
    override val filesShareCreated: (String) -> String = { "Share link: $it" }
    override val filesShareCreateFailed: (String) -> String = { "Failed to create share link: $it" }
    override val filesShareDeleteFailed: (String) -> String = { "Failed to delete share link: $it" }
    override val filesFolderCreateFailed: (String) -> String = { "Failed to create folder: $it" }
    override val filesUploading: (String) -> String = { "Uploading \"$it\"..." }
    override val filesUploaded: (String) -> String = { "Uploaded \"$it\"" }
    override val filesUploadFailed: (String) -> String = { "Upload failed: $it" }
    override val filesRenameFailed: (String) -> String = { "Rename failed: $it" }
    override val filesDeleteFailed: (String) -> String = { "Delete failed: $it" }
    override val filesFolderNameLabel = "Folder name"
    override val filesCreateAction = "Create"
    override val filesRenameTitle = "Rename"
    override val filesNewNameLabel = "New name"
    override val filesDeleteTitle = "Confirm Delete"
    override val filesDeleteConfirm: (String) -> String = { "Permanently delete \"$it\"? This action cannot be undone." }
    override val filesUploadDialogTitle = "Create & Upload Text File"
    override val filesFileNameLabel = "File name"
    override val filesContentLabel = "Content"
    override val filesUploadAction = "Upload"
    override val filesInvalidNameHint = "Name cannot contain / \\ \" control chars or be . / .."
    override val filesSharingDialogTitle: (Int) -> String = { "Shared Links ($it)" }
    override val filesNoSharingLinks = "No shared links"
    override val filesTransferDialogTitle: (Int) -> String = { "Transfer Queue ($it)" }
    override val filesNoTransfers = "No transfer history"
    override val filesClearCompleted = "Clear Completed"
    override val filesDirDownload = "Download"
    override val filesDirUpload = "Upload"
    override val filesStatusRunning = "Running"
    override val filesStatusCompleted = "Done"
    override val filesStatusFailed = "Failed"
    override val filesSavedAt: (String) -> String = { "Saved: $it" }
    override val filesPreviewTitle: (String) -> String = { "Preview: $it" }
    override val filesInspectPath = "Path"
    override val filesInspectType = "Type"
    override val filesTypeFolder = "Folder"
    override val filesTypeFile = "File"
    override val filesInspectSize = "Size"
    override val filesInspectOwner = "Owner"
    override val filesInspectDesc = "Description"
    override val filesMenuInspect = "Details"
    override val filesMenuDownload = "Download"
    override val filesMenuPreview = "Preview"
    override val filesMenuEditText = "Edit Text"
    override val filesMenuShare = "Create Share Link"
    override val filesMenuRename = "Rename"
    override val filesMenuDelete = "Delete"
    override val filesEditorSearchHint = "Find…"
    override val filesEditorReplaceHint = "Replace with…"
    override val filesEditorReplaceOne = "Replace"
    override val filesEditorReplaceAll = "Replace All"
    override val filesEditorReplacedCount: (Int) -> String = { "Replaced $it occurrence(s)" }
    override val filesEditorWrapOn = "Wrap"
    override val filesEditorWrapOff = "No Wrap"
    override val filesEditorUnsavedTitle = "Unsaved Changes"
    override val filesEditorUnsavedMessage = "Leaving now will discard your edits. Save before closing?"
    override val filesEditorDiscard = "Discard"
    override val filesEditorSaveAndExit = "Save & Close"
    override val filesEditorBinaryError = "Binary file detected; text editing is not supported"
    override val filesEditorTooLargeError = "File exceeds 2 MB limit for in-app text editing"
    override val filesEditorEncodingError = "Only UTF-8 text files are currently supported"
    override val filesEditorLinesCount: (Int) -> String = { if (it == 1) "1 line" else "$it lines" }

    override val dockerTitle = "Container Manager"
    override val dockerSubtitle: (running: Int, total: Int) -> String = { r, t -> "Container Manager ($r/$t running)" }
    override val dockerUnsupported = "Container Manager (Docker) is not installed or enabled on this NAS"
    override val dockerLoadFailed: (String) -> String = { "Failed to load containers: $it" }
    override val dockerLogFailed: (String) -> String = { "Failed to fetch logs: $it" }
    override val dockerActionFailed: (action: String, name: String, err: String) -> String = { a, n, e -> "Failed to $a \"$n\": $e" }
    override val dockerActionStart = "start"
    override val dockerActionStop = "stop"
    override val dockerActionRestart = "restart"
    override val dockerEmpty = "No containers found"
    override val dockerViewLogs = "View logs"
    override val dockerLogsTitle: (String) -> String = { "Logs: $it" }
    override val dockerNoLogs = "No log output"
    override val dockerRefreshLogs = "Refresh Logs"

    override val dlTitle = "Download Station"
    override val dlSubtitle: (Int) -> String = { "Download Station ($it tasks)" }
    override val dlFilterActive = "Active"
    override val dlFilterPaused = "Paused"
    override val dlFilterFinished = "Finished"
    override val dlUnsupported = "Download Station is not installed or enabled on this NAS"
    override val dlLoadFailed: (String) -> String = { "Failed to load tasks: $it" }
    override val dlOpFailed: (String) -> String = { "Action failed: $it" }
    override val dlCreateFailed: (String) -> String = { "Failed to create task: $it" }
    override val dlDeleteFailed: (String) -> String = { "Failed to delete task: $it" }
    override val dlEmpty = "No download tasks"
    override val dlCreateTitle = "New Download Task"
    override val dlLinkLabel = "Download URL"
    override val dlDestLabel = "Destination (optional)"
    override val dlDestPlaceholder = "Leave blank for default folder"
    override val dlDeleteTitle = "Delete Download Task"
    override val dlDeleteConfirm: (String) -> String = { "Delete \"$it\" from Download Station?" }
    override val dlPause = "Pause"
    override val dlResume = "Resume"

    override val storageTitle = "Storage Manager"
    override val storageEmpty = "No storage data available"
    override val storageSubtitle = "Volumes, Storage Pools & Disk S.M.A.R.T. Health"
    override val storageLoadFailed: (String) -> String = { "Failed to load storage info: $it" }
    override val storageVolumes: (Int) -> String = { "Volumes ($it)" }
    override val storagePools: (Int) -> String = { "Storage Pools ($it)" }
    override val storageRaidType = "RAID Type"
    override val storageDisks: (Int) -> String = { "Drives & S.M.A.R.T. ($it)" }
    override val storageDiskMeta: (capacity: String, temp: String, smart: String) -> String = { c, t, s -> "Size: $c  |  Temp: $t  |  S.M.A.R.T.: $s" }
    override val storageSerial = "Serial"

    override val pkgTitle = "Package Center"
    override val pkgSubtitle: (total: Int, running: Int) -> String = { t, r -> "$t installed ($r running)" }
    override val pkgSearchPlaceholder = "Search installed packages..."
    override val pkgLoadFailed: (String) -> String = { "Failed to load packages: $it" }
    override val pkgOpFailed: (String) -> String = { "Action failed: $it" }
    override val pkgEmpty = "No matching packages"
    override val pkgVersion = "Version"
    override val pkgStart = "Start"
    override val pkgStop = "Stop"

    override val vmmTitle = "Virtual Machine Manager"
    override val vmmSubtitle: (running: Int, total: Int) -> String = { r, t -> "$r/$t running" }
    override val vmmUnsupported = "Virtual Machine Manager is not installed or enabled on this NAS"
    override val vmmLoadFailed: (String) -> String = { "Failed to load VMs: $it" }
    override val vmmActionFailed: (action: String, name: String, err: String) -> String = { a, n, e -> "Failed to $a \"$n\": $e" }
    override val vmmEmpty = "No virtual machines"
    override val vmmSpec: (vcpu: Int, ramMb: Long) -> String = { c, r -> "Spec: $c vCPU  |  $r MB RAM" }
    override val vmmPowerOn = "Power On"
    override val vmmShutdown = "Shut Down"
    override val vmmForceOff = "Force Off"
    override val vmmForceOffTitle = "Confirm Force Power Off"
    override val vmmForceOffConfirm: (String) -> String = { "Force power off VM \"$it\"? Unsaved data may be lost." }
    override val vmmConfirmForceOff = "Force Off"

    override val logsTitle = "Log Center"
    override val logsCount: (Int) -> String = { "$it entries" }
    override val logsFilterInfo = "Info"
    override val logsFilterWarn = "Warning"
    override val logsFilterError = "Error"
    override val logsSearchPlaceholder = "Search log messages or username..."
    override val logsLoadFailed: (String) -> String = { "Failed to load logs: $it" }
    override val logsEmpty = "No matching logs"

    override val cpTitle = "Control Panel"
    override val cpTabTasks = "Tasks"
    override val cpTabShares = "Shares"
    override val cpTabUsers = "Users"
    override val cpTabSsh = "SSH"
    override val cpLoadTasksFailed: (String) -> String = { "Failed to load tasks: $it" }
    override val cpLoadSharesFailed: (String) -> String = { "Failed to load shared folders: $it" }
    override val cpLoadUsersFailed: (String) -> String = { "Failed to load users: $it" }
    override val cpLoadSshFailed: (String) -> String = { "Failed to load SSH settings: $it" }
    override val cpEmptyTasks = "No scheduled tasks"
    override val cpEmptyShares = "No shared folders"
    override val cpEmptyUsers = "No users found"
    override val cpTaskMeta: (owner: String, next: String) -> String = { o, n -> "Owner: $o · Next run: $n" }
    override val cpTaskAction: (String) -> String = { "Action: $it" }
    override val cpTaskToggled: (enabled: Boolean, name: String) -> String = { e, n -> "${if (e) "Enabled" else "Disabled"} task \"$n\"" }
    override val cpTaskRunTriggered: (String) -> String = { "Triggered task \"$it\"" }
    override val cpTaskRunNow = "Run Now"
    override val cpTaskOpFailed: (String) -> String = { "Action failed: $it" }
    override val cpTaskRunFailed: (String) -> String = { "Run failed: $it" }
    override val cpBadgeRecycleBin = "Recycle Bin"
    override val cpBadgeEncrypted = "Encrypted"
    override val cpShareVolPath = "Volume"
    override val cpEnableSsh = "Enable SSH Service"
    override val cpEnableSshDesc = "Allow SSH command-line access to DSM"
    override val cpSshPort = "SSH Port"
    override val cpInvalidPort = "Please enter a valid port (1 - 65535)"
    override val cpSshSaved = "SSH settings saved"
    override val cpSshSaveFailed: (String) -> String = { "Save failed: $it" }
    override val cpSaveSsh = "Save SSH Settings"

    override val settingsTitle = "More & Settings"
    override val settingsCurrentConnection = "Current Connection"
    override val settingsAccountSsl: (user: String, ssl: String) -> String = { u, s -> "Account: $u  |  SSL: $s" }
    override val settingsToolsTitle = "Administration Tools"
    override val settingsToolCpDesc = "Task Scheduler, Shared Folders, Users & SSH"
    override val settingsToolPkgDesc = "View, start and stop installed packages"
    override val settingsToolStorageDesc = "Volumes, storage pools & disk S.M.A.R.T."
    override val settingsToolVmmDesc = "Monitor and control virtual machines"
    override val settingsToolLogsDesc = "Filter and search system & connection logs"
    override val settingsThemeTitle = "Appearance"
    override val settingsLanguageTitle = "Language"
    override val settingsPowerTitle = "System Power"
    override val settingsReboot = "Restart NAS"
    override val settingsShutdown = "Shut Down NAS"
    override val settingsRebootConfirm = "Restart this Synology NAS now? Services will be temporarily unavailable."
    override val settingsShutdownConfirm = "Shut down this Synology NAS now? Physical power or WOL is required to wake it."
    override val settingsPowerSent: (String) -> String = { "Command sent: $it" }
    override val settingsPowerFailed: (String) -> String = { "Action failed: $it" }
    override val settingsConfirmExecute = "Confirm"
    override val settingsLogout = "Disconnect & Sign Out"
    override val settingsCacheTitle = "Local Cache"
    override val settingsCacheCalculating = "Calculating..."
    override val settingsCacheClearBtn = "Clear Cache"
    override val settingsCacheClearing = "Clearing..."
    override val settingsCacheCleared = "Cache cleared"

    override val updateSectionTitle = "App Updates"
    override val updateCurrentVersion: (String) -> String = { "Current version: v$it" }
    override val updateAutoCheckLabel = "Auto-check for updates"
    override val updateAutoCheckDesc = "Silently check GitHub Releases every 24 hours on launch"
    override val updateCheckNow = "Check for Updates"
    override val updateChecking = "Checking for updates..."
    override val updateUpToDate: (String) -> String = { "You are up to date (v$it)" }
    override val updateCheckFailed: (String) -> String = { "Update check failed: $it" }
    override val updateDialogTitle: (String) -> String = { "New Version Available: $it" }
    override val updateNoReleaseNotes = "This release includes improvements and bug fixes."
    override val updateDownloadAndInstall = "Download & Install"
    override val updateGoToDownload = "Download"
    override val updateIgnoreVersion = "Ignore Version"
    override val updateLater = "Later"
    override val updateDownloading: (Int?) -> String = { pct -> if (pct != null) "Downloading update ($pct%)..." else "Downloading update..." }
    override val updateInstallerLaunched = "Download complete. System installer launched."
    override val updateDownloadAndExport = "Download & Save IPA"
    override val updateExportPickerLaunched = "IPA downloaded. Choose where to save in Files."
    override val updateInstallFailed: (String) -> String = { "Update failed: $it" }

    override val tabOps = "Ops Hub"
    override val opsHubSubtitle = "Compute, storage & system operations"
    override val opsGroupCompute = "Compute & Virtualization"
    override val opsGroupStorage = "Storage & Transfers"
    override val opsGroupSystem = "System & Packages"
    override val opsSwitchTool = "Switch tool"
    override val opsQuickLaunch = "Quick Ops Tools"
    override val opsToolDockerDesc = "Manage containers, images & runtime"
    override val opsToolDownloadsDesc = "BT / HTTP tasks & download queue"

    override val authDefaultBadge = "Default"
    override val authSetDefault = "Set as default"
    override val authUnsetDefault = "Remove default"
    override val authAutoConnecting: (String) -> String = { "Connecting to default node $it..." }

    override val dockerTabContainers = "Containers"
    override val dockerTabProjects = "Compose"
    override val dockerTabImages = "Images"
    override val dockerSearchPlaceholder = "Search containers, projects or images"
    override val dockerActionForceStop = "Force Stop"
    override val dockerActionDelete = "Delete"
    override val dockerOpenTerminal = "Terminal"
    override fun dockerTerminalEntryTitle(name: String) = "Open Terminal · $name"
    override val dockerTerminalEntryHint = "Choose a preset shell or enter a custom command (leave empty for default console):"
    override val dockerTerminalDefaultEntry = "Default Console"
    override val dockerTerminalCommandLabel = "Entrypoint Command"
    override val dockerTerminalCommandPlaceholder = "e.g. /bin/sh, /bin/bash, ash"
    override val dockerTerminalConnect = "Connect"
    override val dockerTerminalConnecting = "Connecting..."
    override val dockerTerminalConnected = "Connected"
    override val dockerTerminalExited = "Process exited"
    override val dockerTerminalDetached = "Taken over by another client"
    override val dockerTerminalClosed = "Disconnected"
    override val dockerTerminalClear = "Clear"
    override val dockerTerminalReconnect = "Reconnect"
    override val dockerTerminalInputPlaceholder = "Type command and press Enter..."
    override val dockerTerminalSend = "Send"
    override val dockerTerminalOccupiedTitle = "Terminal In Use"
    override val dockerTerminalOccupiedMessage = "This terminal session is currently attached by another client. Force take over?"
    override val dockerTerminalForceAttach = "Take Over"
    override val dockerDeleteConfirm: (String) -> String = { "Delete \"$it\"? This action cannot be undone." }
    override val dockerProjectBuildStart = "Build & Start"
    override val dockerProjectClean = "Clean"
    override val dockerProjectEditYaml = "Edit YAML"
    override val dockerProjectCreate = "New Compose Project"
    override val dockerProjectNameLabel = "Project Name"
    override val dockerProjectPathLabel = "Shared Folder Path (e.g. /docker/myapp)"
    override val dockerProjectYamlLabel = "docker-compose.yml"
    override val dockerProjectsEmpty = "No Compose projects found"
    override val dockerImagesEmpty = "No local images found"
    override val dockerImagePull = "Pull Image"
    override val dockerImagePullHint = "Image name (e.g. nginx:latest)"
    override val dockerDetailTitle: (String) -> String = { "Container Details: $it" }

    override val tabPhotos = "Photos"
    override val photosTitle = "Synology Photos"
    override val photosSubtitle = "Personal library, shared space & albums"
    override val photosTabPersonal = "Personal"
    override val photosTabShared = "Shared"
    override val photosTabAlbums = "Albums"
    override val photosEmpty = "No photos or videos found"
    override val photosAlbumsEmpty = "No albums found"
    override val photosSystemAlbumsTitle = "Smart Albums"
    override val photosMyAlbumsTitle = "My Albums"
    override val photosSysRecentlyAdded = "Recently Added"
    override val photosSysFavorites = "Favorites"
    override val photosSysPeople = "People"
    override val photosSysConcepts = "Subjects"
    override val photosSysSimilar = "Similar Items"
    override val photosSysPlaces = "Places"
    override val photosSysTags = "Tags"
    override val photosSysVideos = "Videos"
    override val photosLoadMore = "Load More"
    override val photosDownloadOriginal = "Download Original"
    override val photosSavedTo: (String) -> String = { "Saved to: $it" }
    override val photosUnsupported = "Synology Photos is not installed or enabled on this NAS"
    override val photosItemCount: (Int) -> String = { "$it items" }
    override val photosTotalItems: (Int) -> String = { "$it items" }
    override val photosTotalFolders: (Int) -> String = { "$it folders" }
    override val photosSimilarGroups: (Int) -> String = { "$it similar groups" }
    override val photosBackToAlbums = "Back to Albums"
    override val photosViewAll = "All Photos"
    override val photosViewFolders = "Folders"
    override val photosFoldersEmpty = "No folders found"
    override val photosBackToParent = "Up"
    override val photosPrev = "Prev"
    override val photosNext = "Next"
    override val photosViewOriginal = "View Original"
    override val photosOriginalLoaded = "Original"
    override val photosMoreActions = "More actions"
    override val photosActionInfo = "Details"
    override val photosActionDelete = "Delete"
    override val photosDeleteConfirmTitle = "Delete Item"
    override val photosDeleteConfirmBody: (String) -> String = { "Delete \"$it\" from your NAS? It will be moved to the Recycle Bin or permanently removed." }
    override val photosDeleted = "Deleted"
    override val photosInfoTitle = "Details"
    override val photosInfoFilename = "Filename"
    override val photosInfoPath = "Path"
    override val photosInfoSpace = "Space"
    override val photosInfoTakenTime = "Date Taken"
    override val photosInfoResolution = "Resolution"
    override val photosInfoFileSize = "File Size"
    override val photosInfoCamera = "Camera"
    override val photosInfoLens = "Lens"
    override val photosInfoExposure = "Exposure"
    override val photosInfoLocation = "Location"
    override val photosInfoCoordinates = "Coordinates"
    override val photosInfoTags = "Tags"
    override val photosInfoDescription = "Description"
    override val photosInfoDuration = "Duration"
    override val photosInfoCodec = "Codec"

    override val agentShortLabel = "AI Ops"
    override val agentTitle = "AI Ops Assistant"
    override val agentWelcomeTitle = "DSMgr AI Ops Assistant"
    override val agentWelcomeSubtitle = "54 built-in NAS tools: system/process & disk SMART health, timed wait, Docker/Compose & image updates, container/host shell, file search/read/partial edit, Synology Photos & vision, packages, logs, tasks, VMM & downloads"
    override val agentOpsCardSubtitle = "Inspect NAS health, diagnose container logs, deploy Compose & run controlled shells in natural language"
    override val agentNotConfiguredHint = "Not configured · Tap Model to set up"
    override val agentConfigureBtn = "Configure AI Model (DeepSeek / OpenAI / Gemini / Ollama)"
    override val agentQuickPromptsTitle = "Quick Actions"
    override val agentQuickPrompts = listOf(
        "Inspect NAS & disk health" to "Please inspect CPU, memory, network, storage volumes, and per-disk temperatures/SMART health on my NAS and highlight any risks.",
        "Find unhealthy or heavy containers" to "List all Docker containers, identify stopped or high CPU/RAM containers, and suggest improvements.",
        "Create a Docker Compose stack" to "I want to create a new Docker Compose project under /docker. Please inspect /docker first and ask what service I want to deploy.",
        "Check container error logs" to "List running containers and check recent logs of key containers for errors or warnings.",
    )
    override val agentSessionsBtn = "Chats"
    override val agentSessionsCountBtn: (Int) -> String = { "Chats($it)" }
    override val agentModelBtn = "Model"
    override val agentClearDesc = "Clear conversation"
    override val agentClearConfirmTitle = "Clear Conversation"
    override val agentClearConfirmBody = "Clear all messages and context in the current session? This cannot be undone."
    override val agentClearConfirmAction = "Clear"
    override val agentInputPlaceholder = "Ask your NAS assistant, e.g. check nginx logs for errors..."
    override val agentInputQueuePlaceholder = "Queue a follow-up message to send next..."
    override val agentStopDesc = "Stop"
    override val agentSendDesc = "Send"
    override val agentQueueSendDesc = "Add to queue"
    override val agentQueueHeader: (Int) -> String = { "Queued ($it)" }
    override val agentQueueClearAll = "Clear"
    override val agentQueueSendNowDesc = "Send now"
    override val agentQueueEditDesc = "Edit"
    override val agentQueueDeleteDesc = "Delete"
    override val agentWaitingApproval = "Waiting for your approval..."
    override val agentReviewingAction = "AI is assessing action risk..."
    override val agentThinking = "Thinking and running tools..."
    override val agentRiskDangerousTitle: (String) -> String = { "High-Risk Approval · $it" }
    override val agentRiskMutationTitle: (String) -> String = { "Confirm Action · $it" }
    override val agentApproveAction = "Allow"
    override val agentRejectAction = "Reject"
    override val agentStatusReviewing = "Reviewing"
    override val agentStatusRunning = "Running"
    override val agentStatusSucceeded = "Done"
    override val agentStatusRejected = "Rejected"
    override val agentStatusFailed = "Failed"
    override val agentStatusPending = "Pending"
    override val agentApprovalModeMenuHeader = "Session Approval Mode"
    override val agentApprovalModeManual = "Manual"
    override val agentApprovalModeManualTitle = "Manual Approval"
    override val agentApprovalModeManualDesc = "Require manual confirmation before every mutation or shell command"
    override val agentApprovalModeAiReview = "AI Review"
    override val agentApprovalModeAiReviewTitle = "AI Auto-Review"
    override val agentApprovalModeAiReviewDesc = "Evaluate risk via an isolated LLM call; auto-run safe actions, prompt on risky ones"
    override val agentApprovalModeFullAuto = "Full Auto"
    override val agentApprovalModeFullAutoTitle = "Full Auto-Execute"
    override val agentApprovalModeFullAutoDesc = "Auto-run all tools and commands without confirmation (use with caution)"
    override val agentApprovalFullAutoConfirmTitle = "Enable Full Auto-Execute?"
    override val agentApprovalFullAutoConfirmBody = "All mutating and dangerous actions in this session (including file deletions, container changes, and shell commands) will execute automatically without confirmation. You can switch back at any time above the input box."
    override val agentApprovalFullAutoConfirmAction = "Enable Full Auto"
    override val agentBadgeAiApproved = "AI Reviewed"
    override val agentBadgeFullAuto = "Auto-Run"
    override val agentAiReviewReasonLabel: (String) -> String = { "AI risk check: $it" }
    override val agentAiReviewPassedLabel: (String) -> String = { "AI approved: $it" }
    override val agentConfigDialogTitle = "AI Model Config (OpenAI-Compatible)"
    override val agentConfigModelLabel = "Model Name"
    override val agentConfigPopularModelsLabel = "Popular models (tap to fill, or type a custom name above)"
    override val agentConfigApiKeyLabel = "API Key (optional for local Ollama)"
    override val agentConfigContextWindowLabel = "Context Window (tokens, default 272000)"
    override val agentConfigContextWindowHint: (String, String) -> String = { compactAt, toolMax ->
        "Auto-compacts at 80% (~$compactAt); single tool output capped at 50% (~$toolMax)"
    }
    override val agentConfigContextWindowRangeError: (Int, Int) -> String = { min, max ->
        "Enter a valid value: $min ~ $max"
    }
    override val agentConfigTestBtn = "Test Connection"
    override val agentConfigTestOk: (String) -> String = { "Connected (reply: $it)" }
    override val agentConfigTestFail: (String) -> String = { "Connection failed: $it" }
    override val agentConfigCloudKeyHint = "An API key is required for cloud model endpoints"
    override val agentSessionsDialogTitle = "Sessions & Context"
    override val agentSessionsNewBtn = "New"
    override val agentSessionsContextSummary: (String, String) -> String = { used, total -> "Context: $used / $total" }
    override val agentSessionsCompactionCount: (Int) -> String = { "Compacted $it time(s) in this session" }
    override val agentSessionsCompactNowBtn = "Compact Context Now"
    override val agentSessionsSearchPlaceholder = "Search session titles or messages..."
    override val agentSessionsClearSearchDesc = "Clear search"
    override val agentSessionsListHeader: (Int) -> String = { "Local SQLite Sessions (per NAS, $it total)" }
    override val agentSessionsSearchHeader: (Int) -> String = { "Search results: $it matching session(s)" }
    override val agentSessionsEmpty = "No saved sessions yet"
    override val agentSessionsSearchEmpty: (String) -> String = { "No sessions matching \"$it\"" }
    override val agentSessionsUntitled = "New Chat"
    override val agentSessionsMeta: (Int, String) -> String = { count, tokens -> "$count messages · ~$tokens tokens" }
    override val agentSessionsDeleteTitle = "Delete Session"
    override val agentSessionsDeleteBody: (String) -> String = { "Delete session \"$it\"? This cannot be undone." }
    override val agentSessionsDeleteDesc = "Delete session"
    override val agentMarkdownCopy = "Copy"
    override val agentMarkdownCopied = "Copied ✓"
    override val agentMarkdownExpandRows: (Int, Int, Int) -> String = { step, rem, total ->
        "Show $step more rows ($rem remaining / $total total)"
    }
    override val agentMarkdownCollapseRows: (Int) -> String = { "Collapse table ($it rows)" }
    override val agentStatsTitle = "Session Details"
    override val agentStatsSourceApi = "API usage"
    override val agentStatsSourceEst = "Estimated"
    override val agentStatsContextLabel = "Context Window"
    override val agentStatsRoundsLabel = "Request Rounds"
    override val agentStatsLastTokenLabel = "Last Turn Tokens"
    override val agentStatsTotalTokenLabel = "Total Tokens"
    override val agentStatsInOutFormat: (String, String) -> String = { i, o -> "In $i · Out $o" }
    override val agentStatsCacheRateLabel = "Cache Hit Rate"
    override val agentStatsCacheDetail: (String, String) -> String = { pct, cached -> "$pct ($cached cached)" }
    override val agentStatsToolsLabel: (Int) -> String = { "Tools Called ($it total)" }
    override val agentStatsToolsEmpty = "No tools called in this session"
    override val agentSpeedStreaming: (String) -> String = { "Streaming · $it tok/s" }
    override val agentSpeedLast: (String) -> String = { "Last speed · $it tok/s" }
    override val agentRetryAction = "Retry"
    override val agentContinueAction = "Continue"
    override val dockerAskAi = "AI Diagnose"
    override val dockerAskAiContainerPrompt: (String, String, String) -> String = { name, image, status ->
        "Please diagnose container $name (image $image, status $status), inspect its recent logs and config, and suggest fixes if needed."
    }
    override val dockerAskAiLogsPrompt: (String, String) -> String = { name, snippet ->
        "Please analyze the recent logs of container $name for errors or anomalies and suggest fixes:\n```\n$snippet\n```"
    }

    override val commonCopy = "Copy"
    override val commonCopied = "Copied"
    override val commonEdit = "Edit"
    override val commonSave = "Save"
    override val commonAskAi = "Ask AI"
    override val commonRetry = "Retry"
    override val commonClearAll = "Clear All"
    override val commonSelect = "Select"
    override val commonSelectAll = "Select All"
    override val commonSelectedCount: (Int) -> String = { "$it selected" }

    override val opsBentoDocker = "Containers"
    override val opsBentoDownloads = "BT / HTTP"
    override val opsBentoStorage = "RAID / Disk"
    override val settingsSslStrict = "Strict CA Verification"
    override val settingsSslTofu = "Trust on First Use"
    override val settingsSslTrustAll = "Trust Self-Signed"
    override val settingsLogoutConfirmBody: (String) -> String = { "Sign out from $it?" }

    override val dashNotificationsTitle = "DSM Notifications"
    override val dashNotificationsEmpty = "No system notifications"
    override val dashNotificationsClearConfirm = "Clear all DSM system notifications?"
    override val dashProcessLoadFailed: (String) -> String = { "Failed to load processes: $it" }
    override val dashAskAiProcessPrompt: (String, Int, String) -> String = { cmd, cpu, mem ->
        "My NAS process `$cmd` is using CPU $cpu% and RAM $mem. What is it doing and how should I troubleshoot high resource usage?"
    }
    override val dashAskAiNotifyPrompt: (String) -> String = { msg ->
        "Please explain this Synology DSM notification and advise whether action is needed:\n$msg"
    }

    override val filesTotalItems: (Int) -> String = { "$it items" }
    override val filesDeleteShareConfirm: (String) -> String = { "Delete share link for \"$it\"? The existing link will stop working immediately." }
    override val filesUploadFile = "Upload File"
    override val filesSortName = "Name"
    override val filesSortSize = "Size"
    override val filesSortTime = "Modified"
    override val filesTextSaved = "File saved"
    override val filesImagePreviewTitle: (String) -> String = { "Preview: $it" }
    override val filesImageTooLarge = "Image exceeds 15 MB. Please download it to view."

    override val photosSearchPlaceholder = "Filter photos or videos by filename…"
    override val photosPlayVideo = "Play Video"
    override val photosVideoDownloading = "Buffering video…"
    override val photosVideoPlayFailed: (String) -> String = { "Video playback failed: $it" }
    override val photosBatchDownload = "Download"
    override val photosBatchDelete = "Delete"
    override val photosBatchDeleteConfirm: (Int) -> String = { "Permanently delete $it selected items? This cannot be undone." }
    override val photosBatchDownloaded: (Int, Int) -> String = { ok, total -> "Downloaded $ok / $total items" }
    override val photosBatchDeleted: (Int) -> String = { "Deleted $it items" }

    override val storageSsdCaches: (Int) -> String = { "SSD Caches ($it)" }
    override val storageSsdCacheMode: (String) -> String = { "Mode: $it" }
    override val storageDiskLifeRemaining: (Int) -> String = { "Life $it%" }
    override val storageDiskBadSectors: (Int) -> String = { "$it bad sectors" }
    override val storageDiskPowerOnHours: (Int) -> String = { "$it h" }
    override val storageAskAiPrompt: (String) -> String = { detail ->
        "Please diagnose this Synology Storage Manager warning and recommend safe recovery steps:\n$detail"
    }

    override val pkgUpdateAvailable: (String) -> String = { "Update: $it" }
    override val pkgUpgradeAction = "Update"
    override val pkgUpgrading = "Updating…"
    override val pkgUpgradeTriggered: (String) -> String = { "Started updating package: $it" }

    override val logsAskAiPrompt: (String, String) -> String = { level, msg ->
        "Please explain the root cause and troubleshooting steps for this Synology [$level] log:\n$msg"
    }

    override val commonShareOrOpen = "Open / Share"
    override val actionSucceeded: (String, String) -> String = { action, target -> "$action succeeded: $target" }

    override val filesMenuMove = "Move to…"
    override val filesMenuCopy = "Copy to…"
    override val filesMenuCompress = "Compress to ZIP"
    override val filesMenuExtract = "Extract to…"
    override val filesEmptyRecycleBin = "Empty Recycle Bin"
    override val filesEmptyRecycleBinConfirm: (String) -> String = { "Permanently empty Recycle Bin in \"$it\"? This cannot be undone." }
    override val filesRecycleBinEmptied = "Recycle Bin emptied"
    override val filesFolderPickerTitle: (String) -> String = { "Select Destination · $it" }
    override val filesSelectThisFolder = "Select This Folder"
    override val filesCompressTitle = "Compress to ZIP"
    override val filesCompressNameLabel = "Archive filename"
    override val filesTaskRunning: (String) -> String = { "Running $it…" }
    override val filesRecursiveSearch = "Recursive"
    override val filesRecursiveSearching = "Searching subfolders…"
    override val filesUploadingProgress: (Int, Int, String) -> String = { done, total, current -> "Uploading ($done/$total): $current" }
    override val filesBatchUploaded: (Int, Int) -> String = { ok, total -> "Uploaded $ok / $total files" }

    override val photosCreateAlbum = "New Album"
    override val photosAlbumNameLabel = "Album name"
    override val photosAlbumCreated: (String) -> String = { "Album \"$it\" created" }
    override val photosAddToAlbum = "Add to Album"
    override val photosAddToAlbumTitle = "Choose Album"
    override val photosAddedToAlbum: (Int, String) -> String = { count, album -> "Added $count items to \"$album\"" }
    override val photosUploadAction = "Upload Photos"
    override val photosUploading: (Int, Int) -> String = { done, total -> "Uploading photos ($done/$total)…" }
    override val photosUploadedSummary: (Int, Int) -> String = { ok, total -> "Uploaded $ok / $total photos" }
    override val photosServerSearchToggle = "Global"
    override val photosServerSearchHint = "Search people, places, tags, or filename…"
    override val photosUnknownDate = "Unknown Date"

    override val tabHostShell = "Host Shell"
    override val hostShellTitle = "Host Shell"
    override val hostShellSubtitle = "SSH-less terminal to the NAS host"
    override val hostShellHeroTitle = "SSH-less Host Terminal"
    override val hostShellHeroSubtitle = "Access the NAS host shell over DSM's native encrypted channel without opening port 22"
    override val hostShellFeatureComposeTitle = "Lightweight Managed Compose"
    override val hostShellFeatureComposeDesc = "Deploys a single fixed alpine container (~7 MB) in Container Manager with one-click upgrades, clean uninstall, and duplicate protection"
    override val hostShellFeatureAuthTitle = "Reuses DSM Account Auth"
    override val hostShellFeatureAuthDesc = "Runs over your active DSM HTTPS session — no extra passwords, exposed ports, or reverse-proxy rules needed"
    override val hostShellFeatureSecurityTitle = "Minimal Attack Surface"
    override val hostShellFeatureSecurityDesc = "Network disabled (network_mode: none), read-only rootfs, and optional auto-stop on exit so no privileged container idles"
    override val hostShellDeployConfigSummary: (String, String) -> String = { path, image -> "Path: $path · Image: $image" }
    override val hostShellEditPath = "Edit path"
    override val hostShellSharePathLabel = "Compose project share path"
    override val hostShellPreviewYaml = "Preview Compose YAML"
    override val hostShellComposeTitle = "Managed Compose Config"
    override val hostShellInstallAndConnect = "Deploy & Open Terminal"
    override val hostShellStepPrepareDir = "Prepare shared folder directory"
    override val hostShellStepCreateProject = "Create managed Compose project"
    override val hostShellStepBuildStart = "Pull image & start container"
    override val hostShellStepVerifyReady = "Verify container readiness"
    override val hostShellConnectNow = "Connect Host Shell"
    override val hostShellWakingContainer = "Starting managed container…"
    override val hostShellStatusStandby = "Stopped · Standby"
    override val hostShellVersionBadge: (Int, String) -> String = { v, img -> "Template v$v · $img" }
    override val hostShellUpdateAvailable: (Int, Int) -> String = { cur, latest -> "Template update available (v$cur → v$latest)" }
    override val hostShellUpgradeNow = "Upgrade"
    override val hostShellUpgraded = "Managed container upgraded"
    override val hostShellAutoStopTitle = "Auto-stop container on exit"
    override val hostShellAutoStopDesc = "Stop the managed container automatically after closing the terminal"
    override val hostShellAutoStoppedNotice = "Host-shell container stopped automatically"
    override val hostShellAllowAiTitle = "Allow AI Assistant host commands"
    override val hostShellAllowAiDesc = "Let AI Ops request host shell commands (follows the active session's approval mode; manual by default)"
    override val hostShellStopNow = "Stop container"
    override val hostShellStoppedNotice = "Host-shell container stopped"
    override val hostShellMaintenanceTitle = "Managed Container"
    override val hostShellViewCompose = "View Compose YAML"
    override val hostShellRebuildAction = "Check Update / Rebuild"
    override val hostShellUninstallAction = "Uninstall Container"
    override val hostShellUninstallConfirm = "Uninstall and remove the DSMgr host-shell container (dsmgr-host-shell) and its Compose project?"
    override val hostShellUninstalledNotice = "Host-shell container uninstalled"
    override val hostShellUnavailableTitle = "Container Manager Required"
    override val hostShellUnavailableDesc = "SSH-less Host Shell requires Synology Container Manager and a DSM administrator account."
    override val hostShellOpenPackages = "Open Package Center"
    override val hostShellManagedBadge = "DSMgr"
    override val hostShellTerminalSubtitle = "NAS Host · DSM Session Auth"
    override val terminalAiTakeover = "AI"
    override val terminalAiDialogTitle = "Hand Off to AI Assistant"
    override val terminalAiTargetHost = "Target: NAS Host (Host Shell)"
    override val terminalAiTargetContainer: (String) -> String = { "Target: Docker container \"$it\"" }
    override val terminalAiQuestionLabel = "What should AI help with?"
    override val terminalAiQuestionPlaceholder = "e.g. Diagnose the error and suggest a fix (leave blank to auto-analyze)"
    override val terminalAiDefaultQuestion = "Please analyze the recent terminal commands and output, explain what happened, and suggest troubleshooting or fixes."
    override val terminalAiSubmit = "Send to AI"
    override val terminalAiHostPrompt: (String, String) -> String = { q, out ->
        buildString {
            appendLine("I am currently working in the **NAS Host Shell** (use the `exec_host_shell` tool if you need to run follow-up commands on the host).")
            appendLine()
            appendLine("Request: $q")
            if (out.isNotBlank()) {
                appendLine()
                appendLine("Recent terminal commands & output:")
                appendLine("```")
                appendLine(out)
                append("```")
            }
        }
    }
    override val terminalAiContainerPrompt: (String, String, String) -> String = { name, q, out ->
        buildString {
            appendLine("I am currently working inside Docker container **`$name`** (use the `exec_container_shell` tool with `container_name = \"$name\"` if you need to run follow-up commands).")
            appendLine()
            appendLine("Request: $q")
            if (out.isNotBlank()) {
                appendLine()
                appendLine("Recent terminal commands & output:")
                appendLine("```")
                appendLine(out)
                append("```")
            }
        }
    }

    override val dockerCheckUpdates = "Check Updates"
    override val dockerCheckingUpdates = "Checking image updates…"
    override val dockerUpdateAvailableBadge = "Update"
    override val dockerUpdateAction = "Update"
    override val dockerUpdateAll: (Int) -> String = { "Update All ($it)" }
    override val dockerUpdatesFoundSummary: (Int) -> String = { "$it image update(s) available" }
    override val dockerAllUpToDate = "All floating-tag images are up to date"
    override val dockerIncludePinnedTags = "Include pinned tags"
    override val dockerUpdateDialogTitle = "Update Image & Recreate"
    override val dockerUpdateAffectedProjects = "Compose projects to rebuild"
    override val dockerUpdateAffectedContainers = "Standalone containers to recreate (restores running state)"
    override val dockerUpdateNoAffected = "No linked containers or projects; will only pull the latest image."
    override val dockerUpdatePruneOld = "Prune replaced dangling images (<none>) after update"
    override val dockerUpdateStart = "Start Update"
    override val dockerUpdateProgressTitle = "Updating Image"
    override val dockerUpdatePhasePulling: (String) -> String = { "Pulling latest image: $it" }
    override val dockerUpdatePhaseUpgrading: (String) -> String = { "Upgrading natively via DSM: $it" }
    override val dockerUpdatePhaseRebuilding: (String) -> String = { "Rebuilding Compose project: $it" }
    override val dockerUpdatePhaseRecreating: (String) -> String = { "Recreating container: $it" }
    override val dockerUpdatePhasePruning = "Pruning dangling images…"
    override val dockerUpdateSucceeded: (String) -> String = { "Updated: $it" }

    override val terminalCopyAction = "Copy"
    override val terminalCopyDialogTitle = "Copy Terminal Output"
    override val terminalCopyLastOutput = "Copy Last Command Output"
    override val terminalCopyAllOutput = "Copy All Output"
    override val terminalCopyRecentCommands = "Copy single command output (full scrollback)"
    override val terminalCopyViewFull = "Inspect"
    override val terminalCopyLinesCount: (Int) -> String = { "$it lines" }
    override val terminalCopyCopiedNotice: (Int) -> String = { "Copied $it line(s) to clipboard" }
    override val terminalCopyEmpty = "No terminal output to copy yet"
    override val terminalCopyFullOutputTitle = "Full Output (Free Selection)"
}
