package com.iky.dsmgr.core.ui.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import com.iky.dsmgr.core.model.AppLanguage
import com.iky.dsmgr.core.model.AppThemeMode
import com.iky.dsmgr.core.model.DsmError

interface DsmgrStrings {
    // Common
    val commonRefresh: String
    val commonCancel: String
    val commonConfirm: String
    val commonClose: String
    val commonDelete: String
    val commonOpen: String
    val commonAdd: String
    val commonAll: String
    val commonRunning: String
    val commonStopped: String
    val commonNormal: String
    val commonUnknown: String
    val commonUser: String
    val commonSaving: String
    val commonBackToMore: String

    // Navigation Tabs
    val tabDashboard: String
    val tabFiles: String
    val tabDocker: String
    val tabDownloads: String
    val tabStorage: String
    val tabPackages: String
    val tabVmm: String
    val tabLogs: String
    val tabControlPanel: String
    val tabSettings: String

    // Theme & Language
    val themeFollowSystem: String
    val themeLight: String
    val themeDark: String
    val languageFollowSystem: String

    // Errors
    val errNetworkPrefix: String
    val errSslUntrusted: (host: String) -> String
    val errTwoFactorRequired: String
    val errPermissionDenied: (code: Int) -> String
    val errSessionExpired: (code: Int) -> String
    val errApiUnsupported: (apiName: String) -> String
    val errServerError: (code: Int, raw: String?) -> String

    // Auth
    val authSavedNodes: String
    val authDeleteNode: String
    val authSubtitle: String
    val authModeDirect: String
    val authModeQuickConnect: String
    val authQuickConnectId: String
    val authQuickConnectPlaceholder: String
    val authServerHost: String
    val authPort: String
    val authUseHttps: String
    val authTrustSelfSigned: String
    val authUsername: String
    val authPassword: String
    val authShowPassword: String
    val authHidePassword: String
    val authOtpLabel: String
    val authOtpPlaceholder: String
    val authRememberDevice: String
    val authVerifyAndLogin: String
    val authConnectNas: String
    val authErrOtpEmpty: String
    val authErrQcEmpty: String
    val authErrHostEmpty: String
    val authErrPortRange: String
    val authErrCredentialsEmpty: String

    // Dashboard
    val dashTitle: String
    val dashPollingSubtitle: String
    val dashTabOverview: String
    val dashTabMonitor: String
    val dashRefreshFailed: (String) -> String
    val dashSystemSummary: (ramMb: Long, temp: String, uptime: String) -> String
    val dashResourceMonitor: String
    val dashCpuUsage: String
    val dashCpuDetail: (total: Int, user: Int, sys: Int) -> String
    val dashMemoryUsage: String
    val dashDownloadRate: String
    val dashUploadRate: String
    val dashStorageSpace: String
    val dashActiveConnections: (Int) -> String
    val dashDetectedCapabilities: String
    val dashCpuMemTrend: String
    val dashNetworkThroughput: String
    val dashTaskManagerTitle: String
    val dashLoadingProcesses: String
    val dashProcessMeta: (pid: Int, status: String) -> String
    val dashUptimeDaysHours: (Long, Long) -> String
    val dashUptimeHoursMins: (Long, Long) -> String
    val dashUptimeMins: (Long) -> String

    // Files
    val filesTitle: String
    val filesBackParent: String
    val filesCreateFolder: String
    val filesUploadText: String
    val filesSharingManage: String
    val filesTransferQueue: (Int) -> String
    val filesRootBreadcrumb: String
    val filesSearchPlaceholder: String
    val filesEmptyDir: String
    val filesNoMatch: String
    val filesLoadFailed: (String) -> String
    val filesShareLoadFailed: (String) -> String
    val filesPreviewFailed: (String) -> String
    val filesDownloading: (String) -> String
    val filesDownloadedTo: (String) -> String
    val filesDownloadFailed: (String) -> String
    val filesShareCreated: (String) -> String
    val filesShareCreateFailed: (String) -> String
    val filesShareDeleteFailed: (String) -> String
    val filesFolderCreateFailed: (String) -> String
    val filesUploading: (String) -> String
    val filesUploaded: (String) -> String
    val filesUploadFailed: (String) -> String
    val filesRenameFailed: (String) -> String
    val filesDeleteFailed: (String) -> String
    val filesFolderNameLabel: String
    val filesCreateAction: String
    val filesRenameTitle: String
    val filesNewNameLabel: String
    val filesDeleteTitle: String
    val filesDeleteConfirm: (String) -> String
    val filesUploadDialogTitle: String
    val filesFileNameLabel: String
    val filesContentLabel: String
    val filesUploadAction: String
    val filesInvalidNameHint: String
    val filesSharingDialogTitle: (Int) -> String
    val filesNoSharingLinks: String
    val filesTransferDialogTitle: (Int) -> String
    val filesNoTransfers: String
    val filesClearCompleted: String
    val filesDirDownload: String
    val filesDirUpload: String
    val filesStatusRunning: String
    val filesStatusCompleted: String
    val filesStatusFailed: String
    val filesSavedAt: (String) -> String
    val filesPreviewTitle: (String) -> String
    val filesInspectPath: String
    val filesInspectType: String
    val filesTypeFolder: String
    val filesTypeFile: String
    val filesInspectSize: String
    val filesInspectOwner: String
    val filesInspectDesc: String
    val filesMenuInspect: String
    val filesMenuDownload: String
    val filesMenuPreview: String
    val filesMenuEditText: String
    val filesMenuShare: String
    val filesMenuRename: String
    val filesMenuDelete: String
    val filesEditorSearchHint: String
    val filesEditorReplaceHint: String
    val filesEditorReplaceOne: String
    val filesEditorReplaceAll: String
    val filesEditorReplacedCount: (Int) -> String
    val filesEditorWrapOn: String
    val filesEditorWrapOff: String
    val filesEditorUnsavedTitle: String
    val filesEditorUnsavedMessage: String
    val filesEditorDiscard: String
    val filesEditorSaveAndExit: String
    val filesEditorBinaryError: String
    val filesEditorTooLargeError: String
    val filesEditorEncodingError: String
    val filesEditorLinesCount: (Int) -> String

    // Docker
    val dockerTitle: String
    val dockerSubtitle: (running: Int, total: Int) -> String
    val dockerUnsupported: String
    val dockerLoadFailed: (String) -> String
    val dockerLogFailed: (String) -> String
    val dockerActionFailed: (action: String, name: String, err: String) -> String
    val dockerActionStart: String
    val dockerActionStop: String
    val dockerActionRestart: String
    val dockerEmpty: String
    val dockerViewLogs: String
    val dockerLogsTitle: (String) -> String
    val dockerNoLogs: String
    val dockerRefreshLogs: String

    // Download Station
    val dlTitle: String
    val dlSubtitle: (Int) -> String
    val dlFilterActive: String
    val dlFilterPaused: String
    val dlFilterFinished: String
    val dlUnsupported: String
    val dlLoadFailed: (String) -> String
    val dlOpFailed: (String) -> String
    val dlCreateFailed: (String) -> String
    val dlDeleteFailed: (String) -> String
    val dlEmpty: String
    val dlCreateTitle: String
    val dlLinkLabel: String
    val dlDestLabel: String
    val dlDestPlaceholder: String
    val dlDeleteTitle: String
    val dlDeleteConfirm: (String) -> String
    val dlPause: String
    val dlResume: String

    // Storage
    val storageTitle: String
    val storageEmpty: String
    val storageSubtitle: String
    val storageLoadFailed: (String) -> String
    val storageVolumes: (Int) -> String
    val storagePools: (Int) -> String
    val storageRaidType: String
    val storageDisks: (Int) -> String
    val storageDiskMeta: (capacity: String, temp: String, smart: String) -> String
    val storageSerial: String

    // Packages
    val pkgTitle: String
    val pkgSubtitle: (total: Int, running: Int) -> String
    val pkgSearchPlaceholder: String
    val pkgLoadFailed: (String) -> String
    val pkgOpFailed: (String) -> String
    val pkgEmpty: String
    val pkgVersion: String
    val pkgStart: String
    val pkgStop: String

    // VMM
    val vmmTitle: String
    val vmmSubtitle: (running: Int, total: Int) -> String
    val vmmUnsupported: String
    val vmmLoadFailed: (String) -> String
    val vmmActionFailed: (action: String, name: String, err: String) -> String
    val vmmEmpty: String
    val vmmSpec: (vcpu: Int, ramMb: Long) -> String
    val vmmPowerOn: String
    val vmmShutdown: String
    val vmmForceOff: String
    val vmmForceOffTitle: String
    val vmmForceOffConfirm: (String) -> String
    val vmmConfirmForceOff: String

    // Logs
    val logsTitle: String
    val logsCount: (Int) -> String
    val logsFilterInfo: String
    val logsFilterWarn: String
    val logsFilterError: String
    val logsSearchPlaceholder: String
    val logsLoadFailed: (String) -> String
    val logsEmpty: String

    // Control Panel
    val cpTitle: String
    val cpTabTasks: String
    val cpTabShares: String
    val cpTabUsers: String
    val cpTabSsh: String
    val cpLoadTasksFailed: (String) -> String
    val cpLoadSharesFailed: (String) -> String
    val cpLoadUsersFailed: (String) -> String
    val cpLoadSshFailed: (String) -> String
    val cpEmptyTasks: String
    val cpEmptyShares: String
    val cpEmptyUsers: String
    val cpTaskMeta: (owner: String, next: String) -> String
    val cpTaskAction: (String) -> String
    val cpTaskToggled: (enabled: Boolean, name: String) -> String
    val cpTaskRunTriggered: (String) -> String
    val cpTaskRunNow: String
    val cpTaskOpFailed: (String) -> String
    val cpTaskRunFailed: (String) -> String
    val cpBadgeRecycleBin: String
    val cpBadgeEncrypted: String
    val cpShareVolPath: String
    val cpEnableSsh: String
    val cpEnableSshDesc: String
    val cpSshPort: String
    val cpInvalidPort: String
    val cpSshSaved: String
    val cpSshSaveFailed: (String) -> String
    val cpSaveSsh: String

    // Settings
    val settingsTitle: String
    val settingsCurrentConnection: String
    val settingsAccountSsl: (user: String, ssl: String) -> String
    val settingsToolsTitle: String
    val settingsToolCpDesc: String
    val settingsToolPkgDesc: String
    val settingsToolStorageDesc: String
    val settingsToolVmmDesc: String
    val settingsToolLogsDesc: String
    val settingsThemeTitle: String
    val settingsLanguageTitle: String
    val settingsPowerTitle: String
    val settingsReboot: String
    val settingsShutdown: String
    val settingsRebootConfirm: String
    val settingsShutdownConfirm: String
    val settingsPowerSent: (String) -> String
    val settingsPowerFailed: (String) -> String
    val settingsConfirmExecute: String
    val settingsLogout: String
    val settingsCacheTitle: String
    val settingsCacheCalculating: String
    val settingsCacheClearBtn: String
    val settingsCacheClearing: String
    val settingsCacheCleared: String

    // App Update
    val updateSectionTitle: String
    val updateCurrentVersion: (String) -> String
    val updateAutoCheckLabel: String
    val updateAutoCheckDesc: String
    val updateCheckNow: String
    val updateChecking: String
    val updateUpToDate: (String) -> String
    val updateCheckFailed: (String) -> String
    val updateDialogTitle: (String) -> String
    val updateNoReleaseNotes: String
    val updateDownloadAndInstall: String
    val updateGoToDownload: String
    val updateIgnoreVersion: String
    val updateLater: String
    val updateDownloading: (percent: Int?) -> String
    val updateInstallerLaunched: String
    val updateDownloadAndExport: String
    val updateExportPickerLaunched: String
    val updateInstallFailed: (String) -> String

    val tabOps: String
    val opsHubSubtitle: String
    val opsGroupCompute: String
    val opsGroupStorage: String
    val opsGroupSystem: String
    val opsSwitchTool: String
    val opsQuickLaunch: String
    val opsToolDockerDesc: String
    val opsToolDownloadsDesc: String

    val authDefaultBadge: String
    val authSetDefault: String
    val authUnsetDefault: String
    val authAutoConnecting: (String) -> String

    val dockerTabContainers: String
    val dockerTabProjects: String
    val dockerTabImages: String
    val dockerSearchPlaceholder: String
    val dockerActionForceStop: String
    val dockerActionDelete: String
    val dockerOpenTerminal: String
    fun dockerTerminalEntryTitle(name: String): String
    val dockerTerminalEntryHint: String
    val dockerTerminalDefaultEntry: String
    val dockerTerminalCommandLabel: String
    val dockerTerminalCommandPlaceholder: String
    val dockerTerminalConnect: String
    val dockerTerminalConnecting: String
    val dockerTerminalConnected: String
    val dockerTerminalExited: String
    val dockerTerminalDetached: String
    val dockerTerminalClosed: String
    val dockerTerminalClear: String
    val dockerTerminalReconnect: String
    val dockerTerminalInputPlaceholder: String
    val dockerTerminalSend: String
    val dockerTerminalOccupiedTitle: String
    val dockerTerminalOccupiedMessage: String
    val dockerTerminalForceAttach: String
    val dockerDeleteConfirm: (String) -> String
    val dockerProjectBuildStart: String
    val dockerProjectClean: String
    val dockerProjectEditYaml: String
    val dockerProjectCreate: String
    val dockerProjectNameLabel: String
    val dockerProjectPathLabel: String
    val dockerProjectYamlLabel: String
    val dockerProjectsEmpty: String
    val dockerImagesEmpty: String
    val dockerImagePull: String
    val dockerImagePullHint: String
    val dockerDetailTitle: (String) -> String

    val tabPhotos: String
    val photosTitle: String
    val photosSubtitle: String
    val photosTabPersonal: String
    val photosTabShared: String
    val photosTabAlbums: String
    val photosEmpty: String
    val photosAlbumsEmpty: String
    val photosSystemAlbumsTitle: String
    val photosMyAlbumsTitle: String
    val photosSysRecentlyAdded: String
    val photosSysFavorites: String
    val photosSysPeople: String
    val photosSysConcepts: String
    val photosSysSimilar: String
    val photosSysPlaces: String
    val photosSysTags: String
    val photosSysVideos: String
    val photosLoadMore: String
    val photosDownloadOriginal: String
    val photosSavedTo: (String) -> String
    val photosUnsupported: String
    val photosItemCount: (Int) -> String
    val photosTotalItems: (Int) -> String
    val photosTotalFolders: (Int) -> String
    val photosSimilarGroups: (Int) -> String
    val photosBackToAlbums: String
    val photosViewAll: String
    val photosViewFolders: String
    val photosFoldersEmpty: String
    val photosBackToParent: String
    val photosPrev: String
    val photosNext: String
    val photosViewOriginal: String
    val photosOriginalLoaded: String
    val photosMoreActions: String
    val photosActionInfo: String
    val photosActionDelete: String
    val photosDeleteConfirmTitle: String
    val photosDeleteConfirmBody: (String) -> String
    val photosDeleted: String
    val photosInfoTitle: String
    val photosInfoFilename: String
    val photosInfoPath: String
    val photosInfoSpace: String
    val photosInfoTakenTime: String
    val photosInfoResolution: String
    val photosInfoFileSize: String
    val photosInfoCamera: String
    val photosInfoLens: String
    val photosInfoExposure: String
    val photosInfoLocation: String
    val photosInfoCoordinates: String
    val photosInfoTags: String
    val photosInfoDescription: String
    val photosInfoDuration: String
    val photosInfoCodec: String

    // AI Ops Assistant & Markdown
    val agentShortLabel: String
    val agentTitle: String
    val agentWelcomeTitle: String
    val agentWelcomeSubtitle: String
    val agentOpsCardSubtitle: String
    val agentNotConfiguredHint: String
    val agentConfigureBtn: String
    val agentQuickPromptsTitle: String
    val agentQuickPrompts: List<Pair<String, String>>
    val agentSessionsBtn: String
    val agentSessionsCountBtn: (Int) -> String
    val agentModelBtn: String
    val agentClearDesc: String
    val agentClearConfirmTitle: String
    val agentClearConfirmBody: String
    val agentClearConfirmAction: String
    val agentInputPlaceholder: String
    val agentInputQueuePlaceholder: String
    val agentStopDesc: String
    val agentSendDesc: String
    val agentQueueSendDesc: String
    val agentQueueHeader: (Int) -> String
    val agentQueueClearAll: String
    val agentQueueSendNowDesc: String
    val agentQueueEditDesc: String
    val agentQueueDeleteDesc: String
    val agentWaitingApproval: String
    val agentReviewingAction: String
    val agentThinking: String
    val agentRiskDangerousTitle: (String) -> String
    val agentRiskMutationTitle: (String) -> String
    val agentApproveAction: String
    val agentRejectAction: String
    val agentStatusReviewing: String
    val agentStatusRunning: String
    val agentStatusSucceeded: String
    val agentStatusRejected: String
    val agentStatusFailed: String
    val agentStatusPending: String
    val agentApprovalModeMenuHeader: String
    val agentApprovalModeManual: String
    val agentApprovalModeManualTitle: String
    val agentApprovalModeManualDesc: String
    val agentApprovalModeAiReview: String
    val agentApprovalModeAiReviewTitle: String
    val agentApprovalModeAiReviewDesc: String
    val agentApprovalModeFullAuto: String
    val agentApprovalModeFullAutoTitle: String
    val agentApprovalModeFullAutoDesc: String
    val agentApprovalFullAutoConfirmTitle: String
    val agentApprovalFullAutoConfirmBody: String
    val agentApprovalFullAutoConfirmAction: String
    val agentBadgeAiApproved: String
    val agentBadgeFullAuto: String
    val agentAiReviewReasonLabel: (String) -> String
    val agentAiReviewPassedLabel: (String) -> String
    val agentConfigDialogTitle: String
    val agentConfigModelLabel: String
    val agentConfigPopularModelsLabel: String
    val agentConfigApiKeyLabel: String
    val agentConfigContextWindowLabel: String
    val agentConfigContextWindowHint: (String, String) -> String
    val agentConfigContextWindowRangeError: (Int, Int) -> String
    val agentConfigTestBtn: String
    val agentConfigTestOk: (String) -> String
    val agentConfigTestFail: (String) -> String
    val agentConfigCloudKeyHint: String
    val agentSessionsDialogTitle: String
    val agentSessionsNewBtn: String
    val agentSessionsContextSummary: (String, String) -> String
    val agentSessionsCompactionCount: (Int) -> String
    val agentSessionsCompactNowBtn: String
    val agentSessionsSearchPlaceholder: String
    val agentSessionsClearSearchDesc: String
    val agentSessionsListHeader: (Int) -> String
    val agentSessionsSearchHeader: (Int) -> String
    val agentSessionsEmpty: String
    val agentSessionsSearchEmpty: (String) -> String
    val agentSessionsUntitled: String
    val agentSessionsMeta: (Int, String) -> String
    val agentSessionsDeleteTitle: String
    val agentSessionsDeleteBody: (String) -> String
    val agentSessionsDeleteDesc: String
    val agentMarkdownCopy: String
    val agentMarkdownCopied: String
    val agentMarkdownExpandRows: (Int, Int, Int) -> String
    val agentMarkdownCollapseRows: (Int) -> String
    val agentStatsTitle: String
    val agentStatsSourceApi: String
    val agentStatsSourceEst: String
    val agentStatsContextLabel: String
    val agentStatsRoundsLabel: String
    val agentStatsLastTokenLabel: String
    val agentStatsTotalTokenLabel: String
    val agentStatsInOutFormat: (String, String) -> String
    val agentStatsCacheRateLabel: String
    val agentStatsCacheDetail: (String, String) -> String
    val agentStatsToolsLabel: (Int) -> String
    val agentStatsToolsEmpty: String
    val agentSpeedStreaming: (String) -> String
    val agentSpeedLast: (String) -> String
    val agentRetryAction: String
    val agentContinueAction: String
    val dockerAskAi: String
    val dockerAskAiContainerPrompt: (String, String, String) -> String
    val dockerAskAiLogsPrompt: (String, String) -> String

    // v1.5 Common & UX
    val commonCopy: String
    val commonCopied: String
    val commonEdit: String
    val commonSave: String
    val commonAskAi: String
    val commonRetry: String
    val commonClearAll: String
    val commonSelect: String
    val commonSelectAll: String
    val commonSelectedCount: (Int) -> String

    // v1.5 OpsHub & Settings
    val opsBentoDocker: String
    val opsBentoDownloads: String
    val opsBentoStorage: String
    val settingsSslStrict: String
    val settingsSslTofu: String
    val settingsSslTrustAll: String
    val settingsLogoutConfirmBody: (String) -> String

    // v1.5 Dashboard & Notifications
    val dashNotificationsTitle: String
    val dashNotificationsEmpty: String
    val dashNotificationsClearConfirm: String
    val dashProcessLoadFailed: (String) -> String
    val dashAskAiProcessPrompt: (String, Int, String) -> String
    val dashAskAiNotifyPrompt: (String) -> String

    // v1.5 Files
    val filesTotalItems: (Int) -> String
    val filesDeleteShareConfirm: (String) -> String
    val filesUploadFile: String
    val filesSortName: String
    val filesSortSize: String
    val filesSortTime: String
    val filesTextSaved: String
    val filesImagePreviewTitle: (String) -> String
    val filesImageTooLarge: String

    // v1.5 Photos
    val photosSearchPlaceholder: String
    val photosPlayVideo: String
    val photosVideoDownloading: String
    val photosVideoPlayFailed: (String) -> String
    val photosBatchDownload: String
    val photosBatchDelete: String
    val photosBatchDeleteConfirm: (Int) -> String
    val photosBatchDownloaded: (Int, Int) -> String
    val photosBatchDeleted: (Int) -> String

    // v1.5 Storage Deep Ops
    val storageSsdCaches: (Int) -> String
    val storageSsdCacheMode: (String) -> String
    val storageDiskLifeRemaining: (Int) -> String
    val storageDiskBadSectors: (Int) -> String
    val storageDiskPowerOnHours: (Int) -> String
    val storageAskAiPrompt: (String) -> String

    // v1.5 Packages Update
    val pkgUpdateAvailable: (String) -> String
    val pkgUpgradeAction: String
    val pkgUpgrading: String
    val pkgUpgradeTriggered: (String) -> String

    // v1.5 Logs AI
    val logsAskAiPrompt: (String, String) -> String

    // v1.5 Polish: Share/Open & Action Feedback
    val commonShareOrOpen: String
    val actionSucceeded: (action: String, target: String) -> String

    // v1.6 File Station Pro
    val filesMenuMove: String
    val filesMenuCopy: String
    val filesMenuCompress: String
    val filesMenuExtract: String
    val filesEmptyRecycleBin: String
    val filesEmptyRecycleBinConfirm: (String) -> String
    val filesRecycleBinEmptied: String
    val filesFolderPickerTitle: (String) -> String
    val filesSelectThisFolder: String
    val filesCompressTitle: String
    val filesCompressNameLabel: String
    val filesTaskRunning: (String) -> String
    val filesRecursiveSearch: String
    val filesRecursiveSearching: String
    val filesUploadingProgress: (done: Int, total: Int, current: String) -> String
    val filesBatchUploaded: (ok: Int, total: Int) -> String

    // v1.6 Photos Pro
    val photosCreateAlbum: String
    val photosAlbumNameLabel: String
    val photosAlbumCreated: (String) -> String
    val photosAddToAlbum: String
    val photosAddToAlbumTitle: String
    val photosAddedToAlbum: (count: Int, album: String) -> String
    val photosUploadAction: String
    val photosUploading: (done: Int, total: Int) -> String
    val photosUploadedSummary: (ok: Int, total: Int) -> String
    val photosServerSearchToggle: String
    val photosServerSearchHint: String
    val photosUnknownDate: String

    // v1.7 Host Shell (Managed SSH-less Host Terminal)
    val tabHostShell: String
    val hostShellTitle: String
    val hostShellSubtitle: String
    val hostShellHeroTitle: String
    val hostShellHeroSubtitle: String
    val hostShellFeatureComposeTitle: String
    val hostShellFeatureComposeDesc: String
    val hostShellFeatureAuthTitle: String
    val hostShellFeatureAuthDesc: String
    val hostShellFeatureSecurityTitle: String
    val hostShellFeatureSecurityDesc: String
    val hostShellDeployConfigSummary: (path: String, image: String) -> String
    val hostShellEditPath: String
    val hostShellSharePathLabel: String
    val hostShellPreviewYaml: String
    val hostShellComposeTitle: String
    val hostShellInstallAndConnect: String
    val hostShellStepPrepareDir: String
    val hostShellStepCreateProject: String
    val hostShellStepBuildStart: String
    val hostShellStepVerifyReady: String
    val hostShellConnectNow: String
    val hostShellWakingContainer: String
    val hostShellStatusStandby: String
    val hostShellVersionBadge: (version: Int, image: String) -> String
    val hostShellUpdateAvailable: (current: Int, latest: Int) -> String
    val hostShellUpgradeNow: String
    val hostShellUpgraded: String
    val hostShellAutoStopTitle: String
    val hostShellAutoStopDesc: String
    val hostShellAutoStoppedNotice: String
    val hostShellAllowAiTitle: String
    val hostShellAllowAiDesc: String
    val hostShellStopNow: String
    val hostShellStoppedNotice: String
    val hostShellMaintenanceTitle: String
    val hostShellViewCompose: String
    val hostShellRebuildAction: String
    val hostShellUninstallAction: String
    val hostShellUninstallConfirm: String
    val hostShellUninstalledNotice: String
    val hostShellUnavailableTitle: String
    val hostShellUnavailableDesc: String
    val hostShellOpenPackages: String
    val hostShellManagedBadge: String
    val hostShellTerminalSubtitle: String
    val terminalAiTakeover: String
    val terminalAiDialogTitle: String
    val terminalAiTargetHost: String
    val terminalAiTargetContainer: (String) -> String
    val terminalAiQuestionLabel: String
    val terminalAiQuestionPlaceholder: String
    val terminalAiDefaultQuestion: String
    val terminalAiSubmit: String
    val terminalAiHostPrompt: (question: String, recentOutput: String) -> String
    val terminalAiContainerPrompt: (container: String, question: String, recentOutput: String) -> String

    // Docker image update detection & one-click update
    val dockerCheckUpdates: String
    val dockerCheckingUpdates: String
    val dockerUpdateAvailableBadge: String
    val dockerUpdateAction: String
    val dockerUpdateAll: (Int) -> String
    val dockerUpdatesFoundSummary: (Int) -> String
    val dockerAllUpToDate: String
    val dockerIncludePinnedTags: String
    val dockerUpdateDialogTitle: String
    val dockerUpdateAffectedProjects: String
    val dockerUpdateAffectedContainers: String
    val dockerUpdateNoAffected: String
    val dockerUpdatePruneOld: String
    val dockerUpdateStart: String
    val dockerUpdateProgressTitle: String
    val dockerUpdatePhasePulling: (String) -> String
    val dockerUpdatePhaseUpgrading: (String) -> String
    val dockerUpdatePhaseRebuilding: (String) -> String
    val dockerUpdatePhaseRecreating: (String) -> String
    val dockerUpdatePhasePruning: String
    val dockerUpdateSucceeded: (String) -> String

    // Terminal output copy & history viewer
    val terminalCopyAction: String
    val terminalCopyDialogTitle: String
    val terminalCopyLastOutput: String
    val terminalCopyAllOutput: String
    val terminalCopyRecentCommands: String
    val terminalCopyViewFull: String
    val terminalCopyLinesCount: (Int) -> String
    val terminalCopyCopiedNotice: (Int) -> String
    val terminalCopyEmpty: String
    val terminalCopyFullOutputTitle: String

    fun themeLabel(mode: AppThemeMode): String = when (mode) {
        AppThemeMode.SYSTEM -> themeFollowSystem
        AppThemeMode.LIGHT -> themeLight
        AppThemeMode.DARK -> themeDark
    }

    fun languageLabel(lang: AppLanguage): String = when (lang) {
        AppLanguage.SYSTEM -> languageFollowSystem
        else -> lang.nativeLabel
    }

    fun errorMessage(error: DsmError): String = when (error) {
        is DsmError.Network -> "$errNetworkPrefix${error.message}"
        is DsmError.SslUntrusted -> errSslUntrusted(error.host)
        is DsmError.TwoFactorRequired -> errTwoFactorRequired
        is DsmError.PermissionDenied -> errPermissionDenied(error.code)
        is DsmError.SessionExpired -> errSessionExpired(error.code)
        is DsmError.ApiUnsupported -> errApiUnsupported(error.apiName)
        is DsmError.ServerError -> errServerError(error.code, error.rawMessage)
    }
}

val LocalStrings = staticCompositionLocalOf<DsmgrStrings> { StringsZhHans }

val strings: DsmgrStrings
    @Composable
    get() = LocalStrings.current

fun resolveStrings(language: AppLanguage): DsmgrStrings {
    val effective = if (language == AppLanguage.SYSTEM) detectSystemLanguage() else language
    return when (effective) {
        AppLanguage.ZH_HANS -> StringsZhHans
        AppLanguage.ZH_HANT -> StringsZhHant
        AppLanguage.EN -> StringsEn
        AppLanguage.ES -> StringsEs
        AppLanguage.DE -> StringsDe
        AppLanguage.SYSTEM -> StringsEn
    }
}
