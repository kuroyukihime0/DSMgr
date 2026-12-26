package com.iky.dsmgr.core.ui.i18n

object StringsDe : DsmgrStrings {
    override val commonRefresh = "Aktualisieren"
    override val commonCancel = "Abbrechen"
    override val commonConfirm = "Bestätigen"
    override val commonClose = "Schließen"
    override val commonDelete = "Löschen"
    override val commonOpen = "Öffnen"
    override val commonAdd = "Hinzufügen"
    override val commonAll = "Alle"
    override val commonRunning = "Läuft"
    override val commonStopped = "Gestoppt"
    override val commonNormal = "Normal"
    override val commonUnknown = "Unbekannt"
    override val commonUser = "Benutzer"
    override val commonSaving = "Speichern..."
    override val commonBackToMore = "Zurück zu Mehr"

    override val tabDashboard = "Übersicht"
    override val tabFiles = "Dateien"
    override val tabDocker = "Container"
    override val tabDownloads = "Downloads"
    override val tabStorage = "Speicher"
    override val tabPackages = "Pakete"
    override val tabVmm = "VMM"
    override val tabLogs = "Protokolle"
    override val tabControlPanel = "Systemsteuerung"
    override val tabSettings = "Mehr"

    override val themeFollowSystem = "System"
    override val themeLight = "Hell"
    override val themeDark = "Dunkel"
    override val languageFollowSystem = "Systemstandard"

    override val errNetworkPrefix = "Netzwerkfehler: "
    override val errSslUntrusted: (host: String) -> String = { host -> "Nicht vertrauenswürdiges SSL-Zertifikat ($host). SSL-Richtlinie prüfen." }
    override val errTwoFactorRequired = "2FA aktiviert. Bitte 6-stelligen OTP-Code eingeben."
    override val errPermissionDenied: (code: Int) -> String = { code -> "Ungültige Zugangsdaten oder fehlende Berechtigung (Code $code)" }
    override val errSessionExpired: (code: Int) -> String = { code -> "Sitzung abgelaufen. Bitte erneut anmelden (Code $code)" }
    override val errApiUnsupported: (apiName: String) -> String = { api -> "API $api nicht unterstützt (DSM-Version oder Pakete prüfen)" }
    override val errServerError: (code: Int, raw: String?) -> String = { code, raw ->
        if (!raw.isNullOrBlank()) "Serverfehler ($code): $raw" else "Serverfehler (Code $code)"
    }

    override val authSavedNodes = "Gespeicherte NAS-Profile"
    override val authDeleteNode = "Profil löschen"
    override val authSubtitle = "Verbindung zu Synology DSM 7.3 / 7.4"
    override val authModeDirect = "IP / Domain"
    override val authModeQuickConnect = "QuickConnect"
    override val authQuickConnectId = "QuickConnect-ID"
    override val authQuickConnectPlaceholder = "z. B. mein-nas"
    override val authServerHost = "Serveradresse"
    override val authPort = "Port"
    override val authUseHttps = "HTTPS-Verschlüsselung verwenden"
    override val authTrustSelfSigned = "Selbstsignierten SSL-Zertifikaten vertrauen (LAN)"
    override val authUsername = "Benutzername"
    override val authPassword = "Passwort"
    override val authShowPassword = "Passwort anzeigen"
    override val authHidePassword = "Passwort verbergen"
    override val authOtpLabel = "2FA-Code (OTP)"
    override val authOtpPlaceholder = "6-stelliger Code"
    override val authRememberDevice = "Dieses Gerät merken (2FA überspringen)"
    override val authVerifyAndLogin = "Bestätigen & Anmelden"
    override val authConnectNas = "Mit NAS verbinden"
    override val authErrOtpEmpty = "Bitte den 6-stelligen OTP-Code eingeben"
    override val authErrQcEmpty = "Bitte eine QuickConnect-ID eingeben"
    override val authErrHostEmpty = "Bitte eine NAS-Adresse (IP oder Domain) eingeben"
    override val authErrPortRange = "Port muss zwischen 1 und 65535 liegen"
    override val authErrCredentialsEmpty = "Bitte Benutzername und Passwort eingeben"

    override val dashTitle = "Übersicht"
    override val dashPollingSubtitle = "Live-Abfrage alle 3 Sek."
    override val dashTabOverview = "Systemübersicht"
    override val dashTabMonitor = "Diagramme & Prozesse"
    override val dashRefreshFailed: (String) -> String = { "Aktualisierung fehlgeschlagen: $it" }
    override val dashSystemSummary: (ramMb: Long, temp: String, uptime: String) -> String = { ram, temp, up -> "RAM: $ram MB  |  Temp: $temp  |  Laufzeit: $up" }
    override val dashResourceMonitor = "Ressourcen-Monitor"
    override val dashCpuUsage = "CPU-Auslastung"
    override val dashCpuDetail: (total: Int, user: Int, sys: Int) -> String = { t, u, s -> "$t% (Benutzer $u% / System $s%)" }
    override val dashMemoryUsage = "Speicherauslastung"
    override val dashDownloadRate = "Download"
    override val dashUploadRate = "Upload"
    override val dashStorageSpace = "Speicher-Volumes"
    override val dashActiveConnections: (Int) -> String = { "Aktive Verbindungen ($it)" }
    override val dashDetectedCapabilities = "Erkannte Pakete & Funktionen"
    override val dashCpuMemTrend = "CPU- & Arbeitsspeicher-Verlauf"
    override val dashNetworkThroughput = "Netzwerkdurchsatz"
    override val dashTaskManagerTitle = "Task-Manager (Top 15 Prozesse)"
    override val dashLoadingProcesses = "Prozessdaten werden geladen..."
    override val dashProcessMeta: (pid: Int, status: String) -> String = { pid, st -> "PID $pid · Status $st" }
    override val dashUptimeDaysHours: (Long, Long) -> String = { d, h -> "${d}T ${h}Std" }
    override val dashUptimeHoursMins: (Long, Long) -> String = { h, m -> "${h}Std ${m}Min" }
    override val dashUptimeMins: (Long) -> String = { m -> "${m}Min" }

    override val filesTitle = "File Station"
    override val filesBackParent = "Eine Ebene hoch"
    override val filesCreateFolder = "Neuer Ordner"
    override val filesUploadText = "Textdatei erstellen & hochladen"
    override val filesSharingManage = "Freigabelinks"
    override val filesTransferQueue: (Int) -> String = { "Übertragungen ($it)" }
    override val filesRootBreadcrumb = "Freigegebene Ordner"
    override val filesSearchPlaceholder = "Dateien im aktuellen Ordner filtern..."
    override val filesEmptyDir = "Dieser Ordner ist leer"
    override val filesNoMatch = "Keine passenden Dateien"
    override val filesLoadFailed: (String) -> String = { "Laden fehlgeschlagen: $it" }
    override val filesShareLoadFailed: (String) -> String = { "Freigabelinks konnten nicht geladen werden: $it" }
    override val filesPreviewFailed: (String) -> String = { "Vorschau fehlgeschlagen: $it" }
    override val filesDownloading: (String) -> String = { "\"$it\" wird heruntergeladen..." }
    override val filesDownloadedTo: (String) -> String = { "Gespeichert unter: $it" }
    override val filesDownloadFailed: (String) -> String = { "Download fehlgeschlagen: $it" }
    override val filesShareCreated: (String) -> String = { "Freigabelink: $it" }
    override val filesShareCreateFailed: (String) -> String = { "Freigabelink fehlgeschlagen: $it" }
    override val filesShareDeleteFailed: (String) -> String = { "Löschen des Links fehlgeschlagen: $it" }
    override val filesFolderCreateFailed: (String) -> String = { "Ordner erstellen fehlgeschlagen: $it" }
    override val filesUploading: (String) -> String = { "\"$it\" wird hochgeladen..." }
    override val filesUploaded: (String) -> String = { "\"$it\" hochgeladen" }
    override val filesUploadFailed: (String) -> String = { "Upload fehlgeschlagen: $it" }
    override val filesRenameFailed: (String) -> String = { "Umbenennen fehlgeschlagen: $it" }
    override val filesDeleteFailed: (String) -> String = { "Löschen fehlgeschlagen: $it" }
    override val filesFolderNameLabel = "Ordnername"
    override val filesCreateAction = "Erstellen"
    override val filesRenameTitle = "Umbenennen"
    override val filesNewNameLabel = "Neuer Name"
    override val filesDeleteTitle = "Löschen bestätigen"
    override val filesDeleteConfirm: (String) -> String = { "\"$it\" dauerhaft löschen? Dieser Vorgang kann nicht rückgängig gemacht werden." }
    override val filesUploadDialogTitle = "Textdatei erstellen & hochladen"
    override val filesFileNameLabel = "Dateiname"
    override val filesContentLabel = "Inhalt"
    override val filesUploadAction = "Hochladen"
    override val filesInvalidNameHint = "Name darf weder / \\ \" Steuerzeichen noch . oder .. sein"
    override val filesSharingDialogTitle: (Int) -> String = { "Freigabelinks ($it)" }
    override val filesNoSharingLinks = "Keine Freigabelinks"
    override val filesTransferDialogTitle: (Int) -> String = { "Übertragungswarteschlange ($it)" }
    override val filesNoTransfers = "Keine Übertragungen"
    override val filesClearCompleted = "Abgeschlossene leeren"
    override val filesDirDownload = "Download"
    override val filesDirUpload = "Upload"
    override val filesStatusRunning = "Läuft"
    override val filesStatusCompleted = "Fertig"
    override val filesStatusFailed = "Fehler"
    override val filesSavedAt: (String) -> String = { "Gespeichert: $it" }
    override val filesPreviewTitle: (String) -> String = { "Vorschau: $it" }
    override val filesInspectPath = "Pfad"
    override val filesInspectType = "Typ"
    override val filesTypeFolder = "Ordner"
    override val filesTypeFile = "Datei"
    override val filesInspectSize = "Größe"
    override val filesInspectOwner = "Eigentümer"
    override val filesInspectDesc = "Beschreibung"
    override val filesMenuInspect = "Details"
    override val filesMenuDownload = "Herunterladen"
    override val filesMenuPreview = "Vorschau"
    override val filesMenuEditText = "Text bearbeiten"
    override val filesMenuShare = "Freigabelink erstellen"
    override val filesMenuRename = "Umbenennen"
    override val filesMenuDelete = "Löschen"
    override val filesEditorSearchHint = "Suchen…"
    override val filesEditorReplaceHint = "Ersetzen durch…"
    override val filesEditorReplaceOne = "Ersetzen"
    override val filesEditorReplaceAll = "Alle ersetzen"
    override val filesEditorReplacedCount: (Int) -> String = { "$it Treffer ersetzt" }
    override val filesEditorWrapOn = "Umbruch"
    override val filesEditorWrapOff = "Kein Umbruch"
    override val filesEditorUnsavedTitle = "Ungespeicherte Änderungen"
    override val filesEditorUnsavedMessage = "Beim Schließen gehen Änderungen verloren. Vorher speichern?"
    override val filesEditorDiscard = "Verwerfen"
    override val filesEditorSaveAndExit = "Speichern & Schließen"
    override val filesEditorBinaryError = "Binärdatei erkannt; Textbearbeitung wird nicht unterstützt"
    override val filesEditorTooLargeError = "Datei überschreitet das 2-MB-Limit für den Editor"
    override val filesEditorEncodingError = "Derzeit werden nur UTF-8-Textdateien unterstützt"
    override val filesEditorLinesCount: (Int) -> String = { if (it == 1) "1 Zeile" else "$it Zeilen" }

    override val dockerTitle = "Container Manager"
    override val dockerSubtitle: (running: Int, total: Int) -> String = { r, t -> "Container Manager ($r/$t aktiv)" }
    override val dockerUnsupported = "Container Manager (Docker) ist auf diesem NAS nicht installiert oder aktiviert"
    override val dockerLoadFailed: (String) -> String = { "Container konnten nicht geladen werden: $it" }
    override val dockerLogFailed: (String) -> String = { "Protokolle konnten nicht geladen werden: $it" }
    override val dockerActionFailed: (action: String, name: String, err: String) -> String = { a, n, e -> "$a für \"$n\" fehlgeschlagen: $e" }
    override val dockerActionStart = "Starten"
    override val dockerActionStop = "Stoppen"
    override val dockerActionRestart = "Neustart"
    override val dockerEmpty = "Keine Container gefunden"
    override val dockerViewLogs = "Protokolle anzeigen"
    override val dockerLogsTitle: (String) -> String = { "Protokolle: $it" }
    override val dockerNoLogs = "Keine Protokollausgabe"
    override val dockerRefreshLogs = "Protokolle aktualisieren"

    override val dlTitle = "Download Station"
    override val dlSubtitle: (Int) -> String = { "Download Station ($it Aufgaben)" }
    override val dlFilterActive = "Aktiv"
    override val dlFilterPaused = "Pausiert"
    override val dlFilterFinished = "Abgeschlossen"
    override val dlUnsupported = "Download Station ist auf diesem NAS nicht installiert oder aktiviert"
    override val dlLoadFailed: (String) -> String = { "Aufgaben konnten nicht geladen werden: $it" }
    override val dlOpFailed: (String) -> String = { "Vorgang fehlgeschlagen: $it" }
    override val dlCreateFailed: (String) -> String = { "Aufgabe erstellen fehlgeschlagen: $it" }
    override val dlDeleteFailed: (String) -> String = { "Löschen fehlgeschlagen: $it" }
    override val dlEmpty = "Keine Download-Aufgaben"
    override val dlCreateTitle = "Neue Download-Aufgabe"
    override val dlLinkLabel = "Download-URL"
    override val dlDestLabel = "Zielordner (optional)"
    override val dlDestPlaceholder = "Leer lassen für Standardordner"
    override val dlDeleteTitle = "Download-Aufgabe löschen"
    override val dlDeleteConfirm: (String) -> String = { "\"$it\" aus Download Station entfernen?" }
    override val dlPause = "Pausieren"
    override val dlResume = "Fortsetzen"

    override val storageTitle = "Speicher-Manager"
    override val storageEmpty = "Keine Speicherdaten verfügbar"
    override val storageSubtitle = "Volumes, Speicherpools & Laufwerks-S.M.A.R.T."
    override val storageLoadFailed: (String) -> String = { "Speicherinfos konnten nicht geladen werden: $it" }
    override val storageVolumes: (Int) -> String = { "Volumes ($it)" }
    override val storagePools: (Int) -> String = { "Speicherpools ($it)" }
    override val storageRaidType = "RAID-Typ"
    override val storageDisks: (Int) -> String = { "Laufwerke & S.M.A.R.T. ($it)" }
    override val storageDiskMeta: (capacity: String, temp: String, smart: String) -> String = { c, t, s -> "Größe: $c  |  Temp: $t  |  S.M.A.R.T.: $s" }
    override val storageSerial = "Seriennummer"

    override val pkgTitle = "Paket-Zentrum"
    override val pkgSubtitle: (total: Int, running: Int) -> String = { t, r -> "$t installiert ($r aktiv)" }
    override val pkgSearchPlaceholder = "Installierte Pakete durchsuchen..."
    override val pkgLoadFailed: (String) -> String = { "Pakete konnten nicht geladen werden: $it" }
    override val pkgOpFailed: (String) -> String = { "Vorgang fehlgeschlagen: $it" }
    override val pkgEmpty = "Keine passenden Pakete"
    override val pkgVersion = "Version"
    override val pkgStart = "Starten"
    override val pkgStop = "Stoppen"

    override val vmmTitle = "Virtual Machine Manager"
    override val vmmSubtitle: (running: Int, total: Int) -> String = { r, t -> "$r/$t aktiv" }
    override val vmmUnsupported = "Virtual Machine Manager ist auf diesem NAS nicht installiert oder aktiviert"
    override val vmmLoadFailed: (String) -> String = { "VMs konnten nicht geladen werden: $it" }
    override val vmmActionFailed: (action: String, name: String, err: String) -> String = { a, n, e -> "$a für \"$n\" fehlgeschlagen: $e" }
    override val vmmEmpty = "Keine virtuellen Maschinen"
    override val vmmSpec: (vcpu: Int, ramMb: Long) -> String = { c, r -> "Ressourcen: $c vCPU  |  $r MB RAM" }
    override val vmmPowerOn = "Einschalten"
    override val vmmShutdown = "Herunterfahren"
    override val vmmForceOff = "Ausschalten erzwingen"
    override val vmmForceOffTitle = "Ausschalten erzwingen"
    override val vmmForceOffConfirm: (String) -> String = { "VM \"$it\" sofort ausschalten? Ungespeicherte Daten gehen möglicherweise verloren." }
    override val vmmConfirmForceOff = "Erzwingen"

    override val logsTitle = "Protokoll-Center"
    override val logsCount: (Int) -> String = { "$it Einträge" }
    override val logsFilterInfo = "Info"
    override val logsFilterWarn = "Warnung"
    override val logsFilterError = "Fehler"
    override val logsSearchPlaceholder = "Protokolltext oder Benutzer suchen..."
    override val logsLoadFailed: (String) -> String = { "Protokolle konnten nicht geladen werden: $it" }
    override val logsEmpty = "Keine passenden Protokolle"

    override val cpTitle = "Systemsteuerung"
    override val cpTabTasks = "Aufgaben"
    override val cpTabShares = "Ordner"
    override val cpTabUsers = "Benutzer"
    override val cpTabSsh = "SSH"
    override val cpLoadTasksFailed: (String) -> String = { "Aufgaben konnten nicht geladen werden: $it" }
    override val cpLoadSharesFailed: (String) -> String = { "Ordner konnten nicht geladen werden: $it" }
    override val cpLoadUsersFailed: (String) -> String = { "Benutzer konnten nicht geladen werden: $it" }
    override val cpLoadSshFailed: (String) -> String = { "SSH-Einstellungen konnten nicht geladen werden: $it" }
    override val cpEmptyTasks = "Keine geplanten Aufgaben"
    override val cpEmptyShares = "Keine freigegebenen Ordner"
    override val cpEmptyUsers = "Keine Benutzer gefunden"
    override val cpTaskMeta: (owner: String, next: String) -> String = { o, n -> "Eigentümer: $o · Nächste Ausführung: $n" }
    override val cpTaskAction: (String) -> String = { "Aktion: $it" }
    override val cpTaskToggled: (enabled: Boolean, name: String) -> String = { e, n -> "Aufgabe \"$n\" ${if (e) "aktiviert" else "deaktiviert"}" }
    override val cpTaskRunTriggered: (String) -> String = { "Ausführung gestartet: \"$it\"" }
    override val cpTaskRunNow = "Jetzt ausführen"
    override val cpTaskOpFailed: (String) -> String = { "Vorgang fehlgeschlagen: $it" }
    override val cpTaskRunFailed: (String) -> String = { "Ausführung fehlgeschlagen: $it" }
    override val cpBadgeRecycleBin = "Papierkorb"
    override val cpBadgeEncrypted = "Verschlüsselt"
    override val cpShareVolPath = "Volume"
    override val cpEnableSsh = "SSH-Dienst aktivieren"
    override val cpEnableSshDesc = "SSH-Befehlszeilenzugriff auf DSM erlauben"
    override val cpSshPort = "SSH-Port"
    override val cpInvalidPort = "Bitte einen gültigen Port eingeben (1 - 65535)"
    override val cpSshSaved = "SSH-Einstellungen gespeichert"
    override val cpSshSaveFailed: (String) -> String = { "Speichern fehlgeschlagen: $it" }
    override val cpSaveSsh = "SSH-Einstellungen speichern"

    override val settingsTitle = "Mehr & Einstellungen"
    override val settingsCurrentConnection = "Aktuelle Verbindung"
    override val settingsAccountSsl: (user: String, ssl: String) -> String = { u, s -> "Konto: $u  |  SSL: $s" }
    override val settingsToolsTitle = "Verwaltungstools"
    override val settingsToolCpDesc = "Aufgabenplaner, Ordner, Benutzer & SSH"
    override val settingsToolPkgDesc = "Installierte Pakete anzeigen, starten & stoppen"
    override val settingsToolStorageDesc = "Volumes, Speicherpools & Laufwerks-S.M.A.R.T."
    override val settingsToolVmmDesc = "Virtuelle Maschinen überwachen & steuern"
    override val settingsToolLogsDesc = "System- & Verbindungsprotokolle filtern"
    override val settingsThemeTitle = "Erscheinungsbild"
    override val settingsLanguageTitle = "Sprache / Language"
    override val settingsPowerTitle = "Systemstromversorgung"
    override val settingsReboot = "NAS neu starten"
    override val settingsShutdown = "NAS herunterfahren"
    override val settingsRebootConfirm = "Dieses Synology NAS jetzt neu starten? Dienste sind vorübergehend nicht erreichbar."
    override val settingsShutdownConfirm = "Dieses Synology NAS jetzt herunterfahren? Zum Einschalten ist physischer Zugriff oder WOL erforderlich."
    override val settingsPowerSent: (String) -> String = { "Befehl gesendet: $it" }
    override val settingsPowerFailed: (String) -> String = { "Vorgang fehlgeschlagen: $it" }
    override val settingsConfirmExecute = "Ausführen"
    override val settingsLogout = "Trennen & Abmelden"
    override val settingsCacheTitle = "Lokaler Cache"
    override val settingsCacheCalculating = "Wird berechnet..."
    override val settingsCacheClearBtn = "Cache leeren"
    override val settingsCacheClearing = "Wird geleert..."
    override val settingsCacheCleared = "Cache geleert"

    override val updateSectionTitle = "App-Updates"
    override val updateCurrentVersion: (String) -> String = { "Aktuelle Version: v$it" }
    override val updateAutoCheckLabel = "Automatisch nach Updates suchen"
    override val updateAutoCheckDesc = "Beim Start alle 24 Std. still auf GitHub Releases prüfen"
    override val updateCheckNow = "Jetzt nach Updates suchen"
    override val updateChecking = "Suche nach Updates..."
    override val updateUpToDate: (String) -> String = { "Bereits aktuell (v$it)" }
    override val updateCheckFailed: (String) -> String = { "Update-Prüfung fehlgeschlagen: $it" }
    override val updateDialogTitle: (String) -> String = { "Neue Version verfügbar: $it" }
    override val updateNoReleaseNotes = "Dieses Release enthält Verbesserungen und Fehlerbehebungen."
    override val updateDownloadAndInstall = "Herunterladen & Installieren"
    override val updateGoToDownload = "Herunterladen"
    override val updateIgnoreVersion = "Ignorieren"
    override val updateLater = "Später"
    override val updateDownloading: (Int?) -> String = { pct -> if (pct != null) "Wird heruntergeladen ($pct%)..." else "Wird heruntergeladen..." }
    override val updateInstallerLaunched = "Download abgeschlossen. Installer gestartet."
    override val updateDownloadAndExport = "IPA laden & speichern"
    override val updateExportPickerLaunched = "IPA heruntergeladen. Speicherort in „Dateien“ wählen."
    override val updateInstallFailed: (String) -> String = { "Update fehlgeschlagen: $it" }

    override val tabOps = "Ops-Hub"
    override val opsHubSubtitle = "Compute, Speicher & Systembetrieb"
    override val opsGroupCompute = "Compute & Virtualisierung"
    override val opsGroupStorage = "Speicher & Downloads"
    override val opsGroupSystem = "System & Pakete"
    override val opsSwitchTool = "Tool wechseln"
    override val opsQuickLaunch = "Schnellzugriff"
    override val opsToolDockerDesc = "Container & Images verwalten"
    override val opsToolDownloadsDesc = "BT / HTTP-Aufgaben & Warteschlange"

    override val authDefaultBadge = "Standard"
    override val authSetDefault = "Als Standard festlegen"
    override val authUnsetDefault = "Standard entfernen"
    override val authAutoConnecting: (String) -> String = { "Verbinde mit Standard-Node $it..." }

    override val dockerTabContainers = "Container"
    override val dockerTabProjects = "Compose"
    override val dockerTabImages = "Images"
    override val dockerSearchPlaceholder = "Container, Projekte oder Images suchen"
    override val dockerActionForceStop = "Erzwingen"
    override val dockerActionDelete = "Löschen"
    override val dockerOpenTerminal = "Terminal"
    override fun dockerTerminalEntryTitle(name: String) = "Terminal öffnen · $name"
    override val dockerTerminalEntryHint = "Shell auswählen oder eigenen Befehl eingeben (leer für Standardkonsole):"
    override val dockerTerminalDefaultEntry = "Standardkonsole"
    override val dockerTerminalCommandLabel = "Einstiegsbefehl"
    override val dockerTerminalCommandPlaceholder = "z. B. /bin/sh, /bin/bash, ash"
    override val dockerTerminalConnect = "Verbinden"
    override val dockerTerminalConnecting = "Verbinde..."
    override val dockerTerminalConnected = "Verbunden"
    override val dockerTerminalExited = "Prozess beendet"
    override val dockerTerminalDetached = "Von anderem Client übernommen"
    override val dockerTerminalClosed = "Getrennt"
    override val dockerTerminalClear = "Leeren"
    override val dockerTerminalReconnect = "Neu verbinden"
    override val dockerTerminalInputPlaceholder = "Befehl eingeben und Enter drücken..."
    override val dockerTerminalSend = "Senden"
    override val dockerTerminalOccupiedTitle = "Terminal belegt"
    override val dockerTerminalOccupiedMessage = "Diese Terminalsitzung wird bereits von einem anderen Client genutzt. Übernahme erzwingen?"
    override val dockerTerminalForceAttach = "Übernehmen"
    override val dockerDeleteConfirm: (String) -> String = { "\"$it\" wirklich löschen? Dies kann nicht rückgängig gemacht werden." }
    override val dockerProjectBuildStart = "Bauen & Starten"
    override val dockerProjectClean = "Bereinigen"
    override val dockerProjectEditYaml = "YAML bearbeiten"
    override val dockerProjectCreate = "Neues Compose-Projekt"
    override val dockerProjectNameLabel = "Projektname"
    override val dockerProjectPathLabel = "Freigabepfad (z. B. /docker/myapp)"
    override val dockerProjectYamlLabel = "docker-compose.yml Inhalt"
    override val dockerProjectsEmpty = "Keine Compose-Projekte vorhanden"
    override val dockerImagesEmpty = "Keine lokalen Images vorhanden"
    override val dockerImagePull = "Image ziehen"
    override val dockerImagePullHint = "Image-Name (z. B. nginx:latest)"
    override val dockerDetailTitle: (String) -> String = { "Container-Details: $it" }

    override val tabPhotos = "Fotos"
    override val photosTitle = "Synology Photos"
    override val photosSubtitle = "Persönliche Mediathek, freigegebener Bereich & Alben"
    override val photosTabPersonal = "Persönlich"
    override val photosTabShared = "Freigegeben"
    override val photosTabAlbums = "Alben"
    override val photosEmpty = "Keine Fotos oder Videos gefunden"
    override val photosAlbumsEmpty = "Keine Alben gefunden"
    override val photosSystemAlbumsTitle = "Systemalben"
    override val photosMyAlbumsTitle = "Meine Alben"
    override val photosSysRecentlyAdded = "Zuletzt hinzugefügt"
    override val photosSysFavorites = "Favoriten"
    override val photosSysPeople = "Personen"
    override val photosSysConcepts = "Themen"
    override val photosSysSimilar = "Ähnliche Elemente"
    override val photosSysPlaces = "Orte"
    override val photosSysTags = "Tags"
    override val photosSysVideos = "Videos"
    override val photosLoadMore = "Mehr laden"
    override val photosDownloadOriginal = "Original laden"
    override val photosSavedTo: (String) -> String = { "Gespeichert unter: $it" }
    override val photosUnsupported = "Synology Photos ist auf diesem NAS nicht installiert oder aktiviert"
    override val photosItemCount: (Int) -> String = { "$it Elemente" }
    override val photosTotalItems: (Int) -> String = { "$it Elemente" }
    override val photosTotalFolders: (Int) -> String = { "$it Ordner" }
    override val photosSimilarGroups: (Int) -> String = { "$it ähnliche Gruppen" }
    override val photosBackToAlbums = "Zurück zu Alben"
    override val photosViewAll = "Alle Fotos"
    override val photosViewFolders = "Ordner"
    override val photosFoldersEmpty = "Keine Ordner gefunden"
    override val photosBackToParent = "Zurück"
    override val photosPrev = "Zurück"
    override val photosNext = "Weiter"
    override val photosViewOriginal = "Original ansehen"
    override val photosOriginalLoaded = "Original"
    override val photosMoreActions = "Weitere Aktionen"
    override val photosActionInfo = "Details anzeigen"
    override val photosActionDelete = "Löschen"
    override val photosDeleteConfirmTitle = "Element löschen"
    override val photosDeleteConfirmBody: (String) -> String = { "„$it“ vom NAS löschen? Es wird in den Papierkorb verschoben oder dauerhaft entfernt." }
    override val photosDeleted = "Gelöscht"
    override val photosInfoTitle = "Details"
    override val photosInfoFilename = "Dateiname"
    override val photosInfoPath = "Pfad"
    override val photosInfoSpace = "Bereich"
    override val photosInfoTakenTime = "Aufnahmedatum"
    override val photosInfoResolution = "Auflösung"
    override val photosInfoFileSize = "Dateigröße"
    override val photosInfoCamera = "Kamera"
    override val photosInfoLens = "Objektiv"
    override val photosInfoExposure = "Belichtung"
    override val photosInfoLocation = "Ort"
    override val photosInfoCoordinates = "Koordinaten"
    override val photosInfoTags = "Tags"
    override val photosInfoDescription = "Beschreibung"
    override val photosInfoDuration = "Dauer"
    override val photosInfoCodec = "Codec"

    override val agentShortLabel = "KI-Ops"
    override val agentTitle = "KI-NAS-Assistent"
    override val agentWelcomeTitle = "DSMgr KI-Ops-Assistent"
    override val agentWelcomeSubtitle = "54 integrierte NAS-Tools: System/Prozesse & Festplatten-SMART, Wartezeit, Docker/Compose & Image-Updates, Container-/Host-Shell, Dateien & Teilbearbeitung, Synology Photos (mit Bildanalyse), Pakete, Protokolle, Aufgaben, VMM & Downloads"
    override val agentOpsCardSubtitle = "NAS prüfen, Container-Logs analysieren, Compose bereitstellen und kontrolliert Shell-Befehle ausführen"
    override val agentNotConfiguredHint = "Nicht konfiguriert · Modell rechts einstellen"
    override val agentConfigureBtn = "KI-Modell konfigurieren (DeepSeek / OpenAI / Gemini / Ollama)"
    override val agentQuickPromptsTitle = "Schnellbefehle"
    override val agentQuickPrompts = listOf(
        "NAS- & Festplattenzustand prüfen" to "Bitte prüfe CPU, RAM, Netzwerk, Volumes sowie Festplattentemperaturen/SMART meines NAS und fasse Risiken zusammen.",
        "Auffällige Container finden" to "Liste alle Docker-Container auf, identifiziere gestoppte oder ressourcenintensive Container und gib Empfehlungen.",
        "Docker-Compose-Projekt erstellen" to "Ich möchte ein neues Docker-Compose-Projekt unter /docker erstellen. Prüfe zuerst /docker und frage mich nach dem Dienst.",
        "Container-Fehlerlogs prüfen" to "Liste laufende Container auf und prüfe deren aktuelle Logs auf Fehler oder Warnungen.",
    )
    override val agentSessionsBtn = "Chats"
    override val agentSessionsCountBtn: (Int) -> String = { "Chats($it)" }
    override val agentModelBtn = "Modell"
    override val agentClearDesc = "Chat leeren"
    override val agentClearConfirmTitle = "Unterhaltung leeren"
    override val agentClearConfirmBody = "Alle Nachrichten und den Kontext dieser Sitzung löschen? Dies kann nicht rückgängig gemacht werden."
    override val agentClearConfirmAction = "Leeren"
    override val agentInputPlaceholder = "NAS-Aufgabe eingeben, z. B. nginx-Logs auf Fehler prüfen..."
    override val agentInputQueuePlaceholder = "Folgenachricht einreihen (wird danach automatisch gesendet)..."
    override val agentStopDesc = "Stoppen"
    override val agentSendDesc = "Senden"
    override val agentQueueSendDesc = "In Warteschlange einreihen"
    override val agentQueueHeader: (Int) -> String = { "Warteschlange ($it)" }
    override val agentQueueClearAll = "Leeren"
    override val agentQueueSendNowDesc = "Jetzt senden"
    override val agentQueueEditDesc = "Bearbeiten"
    override val agentQueueDeleteDesc = "Löschen"
    override val agentWaitingApproval = "Warte auf Bestätigung..."
    override val agentReviewingAction = "KI prüft das Ausführungsrisiko..."
    override val agentThinking = "Analysiere und führe Tools aus..."
    override val agentRiskDangerousTitle: (String) -> String = { "Hochrisiko-Freigabe · $it" }
    override val agentRiskMutationTitle: (String) -> String = { "Änderung bestätigen · $it" }
    override val agentApproveAction = "Erlauben"
    override val agentRejectAction = "Ablehnen"
    override val agentStatusReviewing = "KI prüft"
    override val agentStatusRunning = "Läuft"
    override val agentStatusSucceeded = "Fertig"
    override val agentStatusRejected = "Abgelehnt"
    override val agentStatusFailed = "Fehlgeschlagen"
    override val agentStatusPending = "Ausstehend"
    override val agentApprovalModeMenuHeader = "Prüfmodus dieser Sitzung"
    override val agentApprovalModeManual = "Manuell"
    override val agentApprovalModeManualTitle = "Vollständig manuell"
    override val agentApprovalModeManualDesc = "Vor jeder Änderung oder jedem Shell-Befehl manuell bestätigen"
    override val agentApprovalModeAiReview = "KI-Prüfung"
    override val agentApprovalModeAiReviewTitle = "KI-Auto-Prüfung"
    override val agentApprovalModeAiReviewDesc = "Isolierte KI-Risikoprüfung; risikoarme Aktionen automatisch, riskante manuell"
    override val agentApprovalModeFullAuto = "Vollautomatisch"
    override val agentApprovalModeFullAutoTitle = "Vollautomatisch ausführen"
    override val agentApprovalModeFullAutoDesc = "Alle Tools und Befehle ohne Rückfrage ausführen (mit Vorsicht nutzen)"
    override val agentApprovalFullAutoConfirmTitle = "Vollautomatisch aktivieren?"
    override val agentApprovalFullAutoConfirmBody = "Alle ändernden und gefährlichen Aktionen dieser Sitzung (inkl. Löschen, Container-Aktionen und Shell-Befehle) werden ohne Bestätigung ausgeführt. Du kannst jederzeit über dem Eingabefeld zurückwechseln."
    override val agentApprovalFullAutoConfirmAction = "Aktivieren"
    override val agentBadgeAiApproved = "KI geprüft"
    override val agentBadgeFullAuto = "Auto"
    override val agentAiReviewReasonLabel: (String) -> String = { "KI-Risikoprüfung: $it" }
    override val agentAiReviewPassedLabel: (String) -> String = { "KI-Freigabe: $it" }
    override val agentConfigDialogTitle = "KI-Modell-Konfiguration (OpenAI-kompatibel)"
    override val agentConfigModelLabel = "Modellname"
    override val agentConfigPopularModelsLabel = "Beliebte Modelle (antippen oder oben frei eingeben)"
    override val agentConfigApiKeyLabel = "API-Schlüssel (optional für lokales Ollama)"
    override val agentConfigContextWindowLabel = "Kontextfenster (Tokens, Standard 272000)"
    override val agentConfigContextWindowHint: (String, String) -> String = { compactAt, toolMax ->
        "Auto-Komprimierung ab 80% (~$compactAt); Einzel-Tool-Limit 50% (~$toolMax)"
    }
    override val agentConfigContextWindowRangeError: (Int, Int) -> String = { min, max ->
        "Gültigen Wert eingeben: $min ~ $max"
    }
    override val agentConfigTestBtn = "Verbindung testen"
    override val agentConfigTestOk: (String) -> String = { "Verbunden (Antwort: $it)" }
    override val agentConfigTestFail: (String) -> String = { "Verbindung fehlgeschlagen: $it" }
    override val agentConfigCloudKeyHint = "Für Cloud-Endpunkte ist ein API-Schlüssel erforderlich"
    override val agentSessionsDialogTitle = "Sitzungen & Kontext"
    override val agentSessionsNewBtn = "Neu"
    override val agentSessionsContextSummary: (String, String) -> String = { used, total -> "Kontext: $used / $total" }
    override val agentSessionsCompactionCount: (Int) -> String = { "In dieser Sitzung $it-mal komprimiert" }
    override val agentSessionsCompactNowBtn = "Kontext jetzt komprimieren"
    override val agentSessionsSearchPlaceholder = "Sitzungstitel oder Nachrichten durchsuchen..."
    override val agentSessionsClearSearchDesc = "Suche löschen"
    override val agentSessionsListHeader: (Int) -> String = { "Lokale SQLite-Sitzungen ($it gesamt)" }
    override val agentSessionsSearchHeader: (Int) -> String = { "Suchergebnisse: $it Sitzung(en)" }
    override val agentSessionsEmpty = "Noch keine Sitzungen gespeichert"
    override val agentSessionsSearchEmpty: (String) -> String = { "Keine Sitzungen für „$it“ gefunden" }
    override val agentSessionsUntitled = "Neuer Chat"
    override val agentSessionsMeta: (Int, String) -> String = { count, tokens -> "$count Nachrichten · ~$tokens Tokens" }
    override val agentSessionsDeleteTitle = "Sitzung löschen"
    override val agentSessionsDeleteBody: (String) -> String = { "Sitzung „$it“ löschen? Dies kann nicht rückgängig gemacht werden." }
    override val agentSessionsDeleteDesc = "Sitzung löschen"
    override val agentMarkdownCopy = "Kopieren"
    override val agentMarkdownCopied = "Kopiert ✓"
    override val agentMarkdownExpandRows: (Int, Int, Int) -> String = { step, rem, total ->
        "$step weitere Zeilen anzeigen ($rem verbleibend / $total gesamt)"
    }
    override val agentMarkdownCollapseRows: (Int) -> String = { "Tabelle einklappen ($it Zeilen)" }
    override val agentStatsTitle = "Sitzungsdetails"
    override val agentStatsSourceApi = "API-Werte"
    override val agentStatsSourceEst = "Geschätzt"
    override val agentStatsContextLabel = "Kontextfenster"
    override val agentStatsRoundsLabel = "Anfragerunden"
    override val agentStatsLastTokenLabel = "Letzte Runde"
    override val agentStatsTotalTokenLabel = "Gesamt-Tokens"
    override val agentStatsInOutFormat: (String, String) -> String = { i, o -> "Ein $i · Aus $o" }
    override val agentStatsCacheRateLabel = "Cache-Trefferquote"
    override val agentStatsCacheDetail: (String, String) -> String = { pct, cached -> "$pct ($cached Cache)" }
    override val agentStatsToolsLabel: (Int) -> String = { "Genutzte Tools ($it)" }
    override val agentStatsToolsEmpty = "Noch keine Tools aufgerufen"
    override val agentSpeedStreaming: (String) -> String = { "Live · $it tok/s" }
    override val agentSpeedLast: (String) -> String = { "Letzte Geschw. · $it tok/s" }
    override val agentRetryAction = "Erneut versuchen"
    override val agentContinueAction = "Fortfahren"
    override val dockerAskAi = "KI-Diagnose"
    override val dockerAskAiContainerPrompt: (String, String, String) -> String = { name, image, status ->
        "Bitte diagnostiziere Container $name (Image $image, Status $status), prüfe aktuelle Logs und gib Lösungsvorschläge."
    }
    override val dockerAskAiLogsPrompt: (String, String) -> String = { name, snippet ->
        "Bitte analysiere die aktuellen Logs von Container $name auf Fehler und schlage Lösungen vor:\n```\n$snippet\n```"
    }

    override val commonCopy = "Kopieren"
    override val commonCopied = "Kopiert"
    override val commonEdit = "Bearbeiten"
    override val commonSave = "Speichern"
    override val commonAskAi = "KI fragen"
    override val commonRetry = "Wiederholen"
    override val commonClearAll = "Alle löschen"
    override val commonSelect = "Auswählen"
    override val commonSelectAll = "Alle"
    override val commonSelectedCount: (Int) -> String = { "$it ausgewählt" }

    override val opsBentoDocker = "Container"
    override val opsBentoDownloads = "BT / HTTP"
    override val opsBentoStorage = "RAID / Laufwerke"
    override val settingsSslStrict = "Strenge CA-Prüfung"
    override val settingsSslTofu = "Bei Erstverbindung vertrauen"
    override val settingsSslTrustAll = "Selbstsignierte zulassen"
    override val settingsLogoutConfirmBody: (String) -> String = { "Von $it abmelden?" }

    override val dashNotificationsTitle = "DSM-Benachrichtigungen"
    override val dashNotificationsEmpty = "Keine Systembenachrichtigungen"
    override val dashNotificationsClearConfirm = "Alle DSM-Benachrichtigungen löschen?"
    override val dashProcessLoadFailed: (String) -> String = { "Prozesse konnten nicht geladen werden: $it" }
    override val dashAskAiProcessPrompt: (String, Int, String) -> String = { cmd, cpu, mem ->
        "Mein NAS-Prozess `$cmd` nutzt CPU $cpu% und RAM $mem. Was macht er und wie behebe ich hohe Auslastung?"
    }
    override val dashAskAiNotifyPrompt: (String) -> String = { msg ->
        "Bitte erkläre diese Synology DSM-Benachrichtigung und empfiehl Maßnahmen:\n$msg"
    }

    override val filesTotalItems: (Int) -> String = { "$it Einträge" }
    override val filesDeleteShareConfirm: (String) -> String = { "Freigabelink für \"$it\" löschen?" }
    override val filesUploadFile = "Datei hochladen"
    override val filesSortName = "Name"
    override val filesSortSize = "Größe"
    override val filesSortTime = "Geändert"
    override val filesTextSaved = "Datei gespeichert"
    override val filesImagePreviewTitle: (String) -> String = { "Vorschau: $it" }
    override val filesImageTooLarge = "Bild ist größer als 15 MB. Bitte zum Anzeigen herunterladen."

    override val photosSearchPlaceholder = "Nach Dateiname filtern…"
    override val photosPlayVideo = "Video abspielen"
    override val photosVideoDownloading = "Video wird gepuffert…"
    override val photosVideoPlayFailed: (String) -> String = { "Videowiedergabe fehlgeschlagen: $it" }
    override val photosBatchDownload = "Herunterladen"
    override val photosBatchDelete = "Löschen"
    override val photosBatchDeleteConfirm: (Int) -> String = { "$it ausgewählte Elemente dauerhaft löschen?" }
    override val photosBatchDownloaded: (Int, Int) -> String = { ok, total -> "$ok / $total heruntergeladen" }
    override val photosBatchDeleted: (Int) -> String = { "$it Elemente gelöscht" }

    override val storageSsdCaches: (Int) -> String = { "SSD-Caches ($it)" }
    override val storageSsdCacheMode: (String) -> String = { "Modus: $it" }
    override val storageDiskLifeRemaining: (Int) -> String = { "Lebensdauer $it%" }
    override val storageDiskBadSectors: (Int) -> String = { "$it defekte Sektoren" }
    override val storageDiskPowerOnHours: (Int) -> String = { "$it Std." }
    override val storageAskAiPrompt: (String) -> String = { detail ->
        "Bitte diagnostiziere diese Synology Storage Manager-Meldung und gib sichere Empfehlungen:\n$detail"
    }

    override val pkgUpdateAvailable: (String) -> String = { "Update: $it" }
    override val pkgUpgradeAction = "Aktualisieren"
    override val pkgUpgrading = "Aktualisiere…"
    override val pkgUpgradeTriggered: (String) -> String = { "Paket-Update gestartet: $it" }

    override val logsAskAiPrompt: (String, String) -> String = { level, msg ->
        "Bitte erkläre die Ursache dieses Synology [$level]-Logs und Lösungsschritte:\n$msg"
    }

    override val commonShareOrOpen = "Öffnen / Teilen"
    override val actionSucceeded: (String, String) -> String = { action, target -> "$action erfolgreich: $target" }

    override val filesMenuMove = "Verschieben nach…"
    override val filesMenuCopy = "Kopieren nach…"
    override val filesMenuCompress = "Als ZIP komprimieren"
    override val filesMenuExtract = "Entpacken nach…"
    override val filesEmptyRecycleBin = "Papierkorb leeren"
    override val filesEmptyRecycleBinConfirm: (String) -> String = { "Papierkorb in \"$it\" dauerhaft leeren?" }
    override val filesRecycleBinEmptied = "Papierkorb geleert"
    override val filesFolderPickerTitle: (String) -> String = { "Zielordner wählen · $it" }
    override val filesSelectThisFolder = "Diesen Ordner wählen"
    override val filesCompressTitle = "Als ZIP komprimieren"
    override val filesCompressNameLabel = "Archivname"
    override val filesTaskRunning: (String) -> String = { "$it läuft…" }
    override val filesRecursiveSearch = "Rekursiv"
    override val filesRecursiveSearching = "Unterordner werden durchsucht…"
    override val filesUploadingProgress: (Int, Int, String) -> String = { done, total, current -> "Hochladen ($done/$total): $current" }
    override val filesBatchUploaded: (Int, Int) -> String = { ok, total -> "$ok / $total Dateien hochgeladen" }

    override val photosCreateAlbum = "Neues Album"
    override val photosAlbumNameLabel = "Albumname"
    override val photosAlbumCreated: (String) -> String = { "Album \"$it\" erstellt" }
    override val photosAddToAlbum = "Zu Album"
    override val photosAddToAlbumTitle = "Album auswählen"
    override val photosAddedToAlbum: (Int, String) -> String = { count, album -> "$count Elemente zu \"$album\" hinzugefügt" }
    override val photosUploadAction = "Fotos hochladen"
    override val photosUploading: (Int, Int) -> String = { done, total -> "Fotos werden hochgeladen ($done/$total)…" }
    override val photosUploadedSummary: (Int, Int) -> String = { ok, total -> "$ok / $total Fotos hochgeladen" }
    override val photosServerSearchToggle = "Global"
    override val photosServerSearchHint = "Personen, Orte, Tags oder Dateiname…"
    override val photosUnknownDate = "Unbekanntes Datum"

    override val tabHostShell = "Host-Shell"
    override val hostShellTitle = "Host-Shell"
    override val hostShellSubtitle = "NAS-Host-Terminal ohne SSH"
    override val hostShellHeroTitle = "Host-Terminal ohne SSH"
    override val hostShellHeroSubtitle = "Direkter Zugriff auf die NAS-Shell über die verschlüsselte DSM-Sitzung ohne Port 22"
    override val hostShellFeatureComposeTitle = "Leichter Compose-Container"
    override val hostShellFeatureComposeDesc = "Erstellt einen einzelnen Alpine-Container (~7 MB) im Container Manager mit Ein-Klick-Upgrade und Duplikatschutz"
    override val hostShellFeatureAuthTitle = "DSM-Kontoauthentifizierung"
    override val hostShellFeatureAuthDesc = "Nutzt Ihre aktive DSM-HTTPS-Sitzung – keine Zusatzpasswörter, offenen Ports oder Reverse-Proxy-Regeln"
    override val hostShellFeatureSecurityTitle = "Minimale Angriffsfläche"
    override val hostShellFeatureSecurityDesc = "Kein Netzwerk (network_mode: none), schreibgeschütztes RootFS und automatischer Stopp beim Beenden"
    override val hostShellDeployConfigSummary: (String, String) -> String = { path, image -> "Pfad: $path · Image: $image" }
    override val hostShellEditPath = "Pfad ändern"
    override val hostShellSharePathLabel = "Compose-Projektpfad"
    override val hostShellPreviewYaml = "Compose-YAML anzeigen"
    override val hostShellComposeTitle = "Compose-Konfiguration"
    override val hostShellInstallAndConnect = "Bereitstellen & verbinden"
    override val hostShellStepPrepareDir = "Freigabeordner vorbereiten"
    override val hostShellStepCreateProject = "Compose-Projekt erstellen"
    override val hostShellStepBuildStart = "Image laden & Container starten"
    override val hostShellStepVerifyReady = "Bereitschaft prüfen"
    override val hostShellConnectNow = "Host-Shell öffnen"
    override val hostShellWakingContainer = "Container wird gestartet…"
    override val hostShellStatusStandby = "Gestoppt · Bereit"
    override val hostShellVersionBadge: (Int, String) -> String = { v, img -> "Vorlage v$v · $img" }
    override val hostShellUpdateAvailable: (Int, Int) -> String = { cur, latest -> "Update verfügbar (v$cur → v$latest)" }
    override val hostShellUpgradeNow = "Aktualisieren"
    override val hostShellUpgraded = "Host-Shell-Container aktualisiert"
    override val hostShellAutoStopTitle = "Beim Beenden automatisch stoppen"
    override val hostShellAutoStopDesc = "Stoppt den Container nach dem Schließen des Terminals automatisch"
    override val hostShellAutoStoppedNotice = "Host-Shell-Container automatisch gestoppt"
    override val hostShellAllowAiTitle = "KI-Assistent Host-Befehle erlauben"
    override val hostShellAllowAiDesc = "Erlaubt dem KI-Assistenten Host-Befehle anzufragen (folgt dem Prüfmodus der aktiven Sitzung, standardmäßig manuell)"
    override val hostShellStopNow = "Container stoppen"
    override val hostShellStoppedNotice = "Host-Shell-Container gestoppt"
    override val hostShellMaintenanceTitle = "Container-Wartung"
    override val hostShellViewCompose = "Compose-YAML anzeigen"
    override val hostShellRebuildAction = "Prüfen / Neu erstellen"
    override val hostShellUninstallAction = "Container entfernen"
    override val hostShellUninstallConfirm = "Den DSMgr Host-Shell-Container (dsmgr-host-shell) und das Compose-Projekt vollständig entfernen?"
    override val hostShellUninstalledNotice = "Host-Shell-Container entfernt"
    override val hostShellUnavailableTitle = "Container Manager erforderlich"
    override val hostShellUnavailableDesc = "Für die Host-Shell ohne SSH werden Synology Container Manager und ein DSM-Administratorkonto benötigt."
    override val hostShellOpenPackages = "Paket-Zentrum öffnen"
    override val hostShellManagedBadge = "DSMgr"
    override val hostShellTerminalSubtitle = "NAS-Host · DSM-Sitzung"
    override val terminalAiTakeover = "KI"
    override val terminalAiDialogTitle = "An KI-Assistent übergeben"
    override val terminalAiTargetHost = "Ziel: NAS-Host (Host-Shell)"
    override val terminalAiTargetContainer: (String) -> String = { "Ziel: Docker-Container \"$it\"" }
    override val terminalAiQuestionLabel = "Wobei soll die KI helfen?"
    override val terminalAiQuestionPlaceholder = "z. B. Fehler analysieren und Lösung vorschlagen (leer = Auto-Analyse)"
    override val terminalAiDefaultQuestion = "Bitte analysiere die letzten Terminal-Befehle und Ausgaben und schlage Lösungen vor."
    override val terminalAiSubmit = "An KI senden"
    override val terminalAiHostPrompt: (String, String) -> String = { q, out ->
        buildString {
            appendLine("Ich arbeite aktuell in der **NAS-Host-Shell** (verwende `exec_host_shell` für weitere Host-Befehle).")
            appendLine()
            appendLine("Anfrage: $q")
            if (out.isNotBlank()) {
                appendLine()
                appendLine("Letzte Terminal-Ausgaben:")
                appendLine("```")
                appendLine(out)
                append("```")
            }
        }
    }
    override val terminalAiContainerPrompt: (String, String, String) -> String = { name, q, out ->
        buildString {
            appendLine("Ich arbeite aktuell im Docker-Container **`$name`** (verwende `exec_container_shell` mit `container_name = \"$name\"`).")
            appendLine()
            appendLine("Anfrage: $q")
            if (out.isNotBlank()) {
                appendLine()
                appendLine("Letzte Terminal-Ausgaben:")
                appendLine("```")
                appendLine(out)
                append("```")
            }
        }
    }

    override val dockerCheckUpdates = "Updates prüfen"
    override val dockerCheckingUpdates = "Image-Updates werden geprüft…"
    override val dockerUpdateAvailableBadge = "Update"
    override val dockerUpdateAction = "Aktualisieren"
    override val dockerUpdateAll: (Int) -> String = { "Alle aktualisieren ($it)" }
    override val dockerUpdatesFoundSummary: (Int) -> String = { "$it Image-Update(s) verfügbar" }
    override val dockerAllUpToDate = "Alle flexiblen Image-Tags sind aktuell"
    override val dockerIncludePinnedTags = "Feste Versionen einbeziehen"
    override val dockerUpdateDialogTitle = "Image aktualisieren & neu erstellen"
    override val dockerUpdateAffectedProjects = "Betroffene Compose-Projekte"
    override val dockerUpdateAffectedContainers = "Betroffene Einzel-Container (Status wird wiederhergestellt)"
    override val dockerUpdateNoAffected = "Keine verknüpften Container oder Projekte; nur Image-Pull."
    override val dockerUpdatePruneOld = "Alte ungenutzte Images (<none>) danach bereinigen"
    override val dockerUpdateStart = "Update starten"
    override val dockerUpdateProgressTitle = "Image wird aktualisiert"
    override val dockerUpdatePhasePulling: (String) -> String = { "Lade aktuelles Image: $it" }
    override val dockerUpdatePhaseUpgrading: (String) -> String = { "DSM-Upgrade läuft: $it" }
    override val dockerUpdatePhaseRebuilding: (String) -> String = { "Erstelle Compose-Projekt neu: $it" }
    override val dockerUpdatePhaseRecreating: (String) -> String = { "Erstelle Container neu: $it" }
    override val dockerUpdatePhasePruning = "Bereinige verwaiste Images…"
    override val dockerUpdateSucceeded: (String) -> String = { "Aktualisiert: $it" }

    override val terminalCopyAction = "Kopieren"
    override val terminalCopyDialogTitle = "Terminal-Ausgabe kopieren"
    override val terminalCopyLastOutput = "Letzte Befehlsausgabe kopieren"
    override val terminalCopyAllOutput = "Gesamte Ausgabe kopieren"
    override val terminalCopyRecentCommands = "Ausgabe nach Befehl kopieren (vollständig)"
    override val terminalCopyViewFull = "Ansehen"
    override val terminalCopyLinesCount: (Int) -> String = { "$it Zeilen" }
    override val terminalCopyCopiedNotice: (Int) -> String = { "$it Zeile(n) kopiert" }
    override val terminalCopyEmpty = "Noch keine Terminal-Ausgabe vorhanden"
    override val terminalCopyFullOutputTitle = "Vollständige Ausgabe (freie Auswahl)"
}
