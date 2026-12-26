package com.iky.dsmgr.core.ui.i18n

object StringsEs : DsmgrStrings {
    override val commonRefresh = "Actualizar"
    override val commonCancel = "Cancelar"
    override val commonConfirm = "Confirmar"
    override val commonClose = "Cerrar"
    override val commonDelete = "Eliminar"
    override val commonOpen = "Abrir"
    override val commonAdd = "Añadir"
    override val commonAll = "Todos"
    override val commonRunning = "En ejecución"
    override val commonStopped = "Detenido"
    override val commonNormal = "Normal"
    override val commonUnknown = "Desconocido"
    override val commonUser = "Usuario"
    override val commonSaving = "Guardando..."
    override val commonBackToMore = "Volver a Más"

    override val tabDashboard = "Panel"
    override val tabFiles = "Archivos"
    override val tabDocker = "Contenedores"
    override val tabDownloads = "Descargas"
    override val tabStorage = "Almacenamiento"
    override val tabPackages = "Paquetes"
    override val tabVmm = "VMM"
    override val tabLogs = "Registros"
    override val tabControlPanel = "Panel de control"
    override val tabSettings = "Más"

    override val themeFollowSystem = "Sistema"
    override val themeLight = "Claro"
    override val themeDark = "Oscuro"
    override val languageFollowSystem = "Seguir al sistema"

    override val errNetworkPrefix = "Error de red: "
    override val errSslUntrusted: (host: String) -> String = { host -> "Certificado SSL no confiable ($host). Revisa la política SSL." }
    override val errTwoFactorRequired = "2FA activado. Introduce tu código OTP de 6 dígitos."
    override val errPermissionDenied: (code: Int) -> String = { code -> "Credenciales inválidas o permisos insuficientes (código $code)" }
    override val errSessionExpired: (code: Int) -> String = { code -> "Sesión expirada. Inicia sesión de nuevo (código $code)" }
    override val errApiUnsupported: (apiName: String) -> String = { api -> "API $api no compatible (verifica la versión de DSM o los paquetes)" }
    override val errServerError: (code: Int, raw: String?) -> String = { code, raw ->
        if (!raw.isNullOrBlank()) "Error del servidor ($code): $raw" else "Error del servidor (código $code)"
    }

    override val authSavedNodes = "Nodos NAS guardados"
    override val authDeleteNode = "Eliminar nodo"
    override val authSubtitle = "Conectar con Synology DSM 7.3 / 7.4"
    override val authModeDirect = "IP / Dominio"
    override val authModeQuickConnect = "QuickConnect"
    override val authQuickConnectId = "ID de QuickConnect"
    override val authQuickConnectPlaceholder = "ej. mi-nas-casa"
    override val authServerHost = "Dirección del servidor"
    override val authPort = "Puerto"
    override val authUseHttps = "Usar conexión cifrada HTTPS"
    override val authTrustSelfSigned = "Confiar en certificados SSL autofirmados (LAN)"
    override val authUsername = "Usuario"
    override val authPassword = "Contraseña"
    override val authShowPassword = "Mostrar contraseña"
    override val authHidePassword = "Ocultar contraseña"
    override val authOtpLabel = "Código 2FA (OTP)"
    override val authOtpPlaceholder = "Código de 6 dígitos"
    override val authRememberDevice = "Recordar este dispositivo (omitir 2FA)"
    override val authVerifyAndLogin = "Verificar e iniciar sesión"
    override val authConnectNas = "Conectar al NAS"
    override val authErrOtpEmpty = "Introduce el código OTP de 6 dígitos"
    override val authErrQcEmpty = "Introduce un ID de QuickConnect"
    override val authErrHostEmpty = "Introduce la dirección del NAS (IP o dominio)"
    override val authErrPortRange = "El puerto debe estar entre 1 y 65535"
    override val authErrCredentialsEmpty = "Introduce usuario y contraseña"

    override val dashTitle = "Panel de control"
    override val dashPollingSubtitle = "Muestreo en vivo cada 3 s"
    override val dashTabOverview = "Resumen"
    override val dashTabMonitor = "Gráficos y procesos"
    override val dashRefreshFailed: (String) -> String = { "Error al actualizar: $it" }
    override val dashSystemSummary: (ramMb: Long, temp: String, uptime: String) -> String = { ram, temp, up -> "RAM: $ram MB  |  Temp: $temp  |  Activo: $up" }
    override val dashResourceMonitor = "Monitor de recursos"
    override val dashCpuUsage = "Uso de CPU"
    override val dashCpuDetail: (total: Int, user: Int, sys: Int) -> String = { t, u, s -> "$t% (Usuario $u% / Sist. $s%)" }
    override val dashMemoryUsage = "Uso de memoria"
    override val dashDownloadRate = "Descarga"
    override val dashUploadRate = "Subida"
    override val dashStorageSpace = "Volúmenes"
    override val dashActiveConnections: (Int) -> String = { "Conexiones activas ($it)" }
    override val dashDetectedCapabilities = "Paquetes y capacidades detectadas"
    override val dashCpuMemTrend = "Tendencia de CPU y memoria"
    override val dashNetworkThroughput = "Rendimiento de red"
    override val dashTaskManagerTitle = "Administrador de tareas (Top 15)"
    override val dashLoadingProcesses = "Recopilando procesos..."
    override val dashProcessMeta: (pid: Int, status: String) -> String = { pid, st -> "PID $pid · Estado $st" }
    override val dashUptimeDaysHours: (Long, Long) -> String = { d, h -> "${d}d ${h}h" }
    override val dashUptimeHoursMins: (Long, Long) -> String = { h, m -> "${h}h ${m}m" }
    override val dashUptimeMins: (Long) -> String = { m -> "${m}m" }

    override val filesTitle = "File Station"
    override val filesBackParent = "Subir un nivel"
    override val filesCreateFolder = "Nueva carpeta"
    override val filesUploadText = "Crear y subir texto"
    override val filesSharingManage = "Enlaces compartidos"
    override val filesTransferQueue: (Int) -> String = { "Transferencias ($it)" }
    override val filesRootBreadcrumb = "Carpetas compartidas"
    override val filesSearchPlaceholder = "Filtrar archivos en la carpeta actual..."
    override val filesEmptyDir = "Esta carpeta está vacía"
    override val filesNoMatch = "No se encontraron archivos"
    override val filesLoadFailed: (String) -> String = { "Error al cargar: $it" }
    override val filesShareLoadFailed: (String) -> String = { "Error al cargar enlaces: $it" }
    override val filesPreviewFailed: (String) -> String = { "Error de vista previa: $it" }
    override val filesDownloading: (String) -> String = { "Descargando \"$it\"..." }
    override val filesDownloadedTo: (String) -> String = { "Guardado en: $it" }
    override val filesDownloadFailed: (String) -> String = { "Error al descargar: $it" }
    override val filesShareCreated: (String) -> String = { "Enlace compartido: $it" }
    override val filesShareCreateFailed: (String) -> String = { "Error al crear enlace: $it" }
    override val filesShareDeleteFailed: (String) -> String = { "Error al eliminar enlace: $it" }
    override val filesFolderCreateFailed: (String) -> String = { "Error al crear carpeta: $it" }
    override val filesUploading: (String) -> String = { "Subiendo \"$it\"..." }
    override val filesUploaded: (String) -> String = { "Subido \"$it\"" }
    override val filesUploadFailed: (String) -> String = { "Error al subir: $it" }
    override val filesRenameFailed: (String) -> String = { "Error al renombrar: $it" }
    override val filesDeleteFailed: (String) -> String = { "Error al eliminar: $it" }
    override val filesFolderNameLabel = "Nombre de carpeta"
    override val filesCreateAction = "Crear"
    override val filesRenameTitle = "Renombrar"
    override val filesNewNameLabel = "Nuevo nombre"
    override val filesDeleteTitle = "Confirmar eliminación"
    override val filesDeleteConfirm: (String) -> String = { "¿Eliminar permanentemente \"$it\"? Esta acción no se puede deshacer." }
    override val filesUploadDialogTitle = "Crear y subir archivo de texto"
    override val filesFileNameLabel = "Nombre del archivo"
    override val filesContentLabel = "Contenido"
    override val filesUploadAction = "Subir"
    override val filesInvalidNameHint = "El nombre no puede contener / \\ \" caracteres de control ni ser . o .."
    override val filesSharingDialogTitle: (Int) -> String = { "Enlaces compartidos ($it)" }
    override val filesNoSharingLinks = "Sin enlaces compartidos"
    override val filesTransferDialogTitle: (Int) -> String = { "Cola de transferencias ($it)" }
    override val filesNoTransfers = "Sin historial de transferencias"
    override val filesClearCompleted = "Limpiar completadas"
    override val filesDirDownload = "Descarga"
    override val filesDirUpload = "Subida"
    override val filesStatusRunning = "En curso"
    override val filesStatusCompleted = "Completado"
    override val filesStatusFailed = "Error"
    override val filesSavedAt: (String) -> String = { "Guardado: $it" }
    override val filesPreviewTitle: (String) -> String = { "Vista previa: $it" }
    override val filesInspectPath = "Ruta"
    override val filesInspectType = "Tipo"
    override val filesTypeFolder = "Carpeta"
    override val filesTypeFile = "Archivo"
    override val filesInspectSize = "Tamaño"
    override val filesInspectOwner = "Propietario"
    override val filesInspectDesc = "Descripción"
    override val filesMenuInspect = "Detalles"
    override val filesMenuDownload = "Descargar"
    override val filesMenuPreview = "Vista previa"
    override val filesMenuEditText = "Editar texto"
    override val filesMenuShare = "Crear enlace compartido"
    override val filesMenuRename = "Renombrar"
    override val filesMenuDelete = "Eliminar"
    override val filesEditorSearchHint = "Buscar…"
    override val filesEditorReplaceHint = "Reemplazar con…"
    override val filesEditorReplaceOne = "Reemplazar"
    override val filesEditorReplaceAll = "Reemplazar todo"
    override val filesEditorReplacedCount: (Int) -> String = { "$it coincidencia(s) reemplazada(s)" }
    override val filesEditorWrapOn = "Ajustar"
    override val filesEditorWrapOff = "Sin ajuste"
    override val filesEditorUnsavedTitle = "Cambios sin guardar"
    override val filesEditorUnsavedMessage = "Si cierras ahora perderás tus cambios. ¿Guardar antes de salir?"
    override val filesEditorDiscard = "Descartar"
    override val filesEditorSaveAndExit = "Guardar y cerrar"
    override val filesEditorBinaryError = "Archivo binario detectado; no se admite edición de texto"
    override val filesEditorTooLargeError = "El archivo supera el límite de 2 MB para el editor"
    override val filesEditorEncodingError = "Por ahora solo se admiten archivos de texto UTF-8"
    override val filesEditorLinesCount: (Int) -> String = { if (it == 1) "1 línea" else "$it líneas" }

    override val dockerTitle = "Container Manager"
    override val dockerSubtitle: (running: Int, total: Int) -> String = { r, t -> "Container Manager ($r/$t en ejecución)" }
    override val dockerUnsupported = "Container Manager (Docker) no está instalado o activado en este NAS"
    override val dockerLoadFailed: (String) -> String = { "Error al cargar contenedores: $it" }
    override val dockerLogFailed: (String) -> String = { "Error al obtener registros: $it" }
    override val dockerActionFailed: (action: String, name: String, err: String) -> String = { a, n, e -> "Error al $a \"$n\": $e" }
    override val dockerActionStart = "iniciar"
    override val dockerActionStop = "detener"
    override val dockerActionRestart = "reiniciar"
    override val dockerEmpty = "No hay contenedores"
    override val dockerViewLogs = "Ver registros"
    override val dockerLogsTitle: (String) -> String = { "Registros: $it" }
    override val dockerNoLogs = "Sin registros"
    override val dockerRefreshLogs = "Actualizar registros"

    override val dlTitle = "Download Station"
    override val dlSubtitle: (Int) -> String = { "Download Station ($it tareas)" }
    override val dlFilterActive = "Activas"
    override val dlFilterPaused = "Pausadas"
    override val dlFilterFinished = "Completadas"
    override val dlUnsupported = "Download Station no está instalado o activado en este NAS"
    override val dlLoadFailed: (String) -> String = { "Error al cargar tareas: $it" }
    override val dlOpFailed: (String) -> String = { "Error en la operación: $it" }
    override val dlCreateFailed: (String) -> String = { "Error al crear tarea: $it" }
    override val dlDeleteFailed: (String) -> String = { "Error al eliminar tarea: $it" }
    override val dlEmpty = "No hay tareas de descarga"
    override val dlCreateTitle = "Nueva tarea de descarga"
    override val dlLinkLabel = "URL de descarga"
    override val dlDestLabel = "Destino (opcional)"
    override val dlDestPlaceholder = "Dejar vacío para la carpeta predeterminada"
    override val dlDeleteTitle = "Eliminar tarea"
    override val dlDeleteConfirm: (String) -> String = { "¿Eliminar \"$it\" de Download Station?" }
    override val dlPause = "Pausar"
    override val dlResume = "Reanudar"

    override val storageTitle = "Administrador de almacenamiento"
    override val storageEmpty = "No hay datos de almacenamiento"
    override val storageSubtitle = "Volúmenes, grupos de almacenamiento y estado S.M.A.R.T."
    override val storageLoadFailed: (String) -> String = { "Error al cargar almacenamiento: $it" }
    override val storageVolumes: (Int) -> String = { "Volúmenes ($it)" }
    override val storagePools: (Int) -> String = { "Grupos de almacenamiento ($it)" }
    override val storageRaidType = "Tipo RAID"
    override val storageDisks: (Int) -> String = { "Discos y S.M.A.R.T. ($it)" }
    override val storageDiskMeta: (capacity: String, temp: String, smart: String) -> String = { c, t, s -> "Tamaño: $c  |  Temp: $t  |  S.M.A.R.T.: $s" }
    override val storageSerial = "N.º de serie"

    override val pkgTitle = "Centro de paquetes"
    override val pkgSubtitle: (total: Int, running: Int) -> String = { t, r -> "$t instalados ($r en ejecución)" }
    override val pkgSearchPlaceholder = "Buscar paquetes instalados..."
    override val pkgLoadFailed: (String) -> String = { "Error al cargar paquetes: $it" }
    override val pkgOpFailed: (String) -> String = { "Error en la operación: $it" }
    override val pkgEmpty = "Sin paquetes coincidentes"
    override val pkgVersion = "Versión"
    override val pkgStart = "Iniciar"
    override val pkgStop = "Detener"

    override val vmmTitle = "Virtual Machine Manager"
    override val vmmSubtitle: (running: Int, total: Int) -> String = { r, t -> "$r/$t en ejecución" }
    override val vmmUnsupported = "Virtual Machine Manager no está instalado o activado en este NAS"
    override val vmmLoadFailed: (String) -> String = { "Error al cargar máquinas virtuales: $it" }
    override val vmmActionFailed: (action: String, name: String, err: String) -> String = { a, n, e -> "Error al $a \"$n\": $e" }
    override val vmmEmpty = "Sin máquinas virtuales"
    override val vmmSpec: (vcpu: Int, ramMb: Long) -> String = { c, r -> "Recursos: $c vCPU  |  $r MB RAM" }
    override val vmmPowerOn = "Encender"
    override val vmmShutdown = "Apagar"
    override val vmmForceOff = "Forzar apagado"
    override val vmmForceOffTitle = "Confirmar apagado forzado"
    override val vmmForceOffConfirm: (String) -> String = { "¿Forzar apagado de la VM \"$it\"? Los datos no guardados podrían perderse." }
    override val vmmConfirmForceOff = "Forzar apagado"

    override val logsTitle = "Centro de registros"
    override val logsCount: (Int) -> String = { "$it registros" }
    override val logsFilterInfo = "Info"
    override val logsFilterWarn = "Aviso"
    override val logsFilterError = "Error"
    override val logsSearchPlaceholder = "Buscar mensaje o usuario..."
    override val logsLoadFailed: (String) -> String = { "Error al cargar registros: $it" }
    override val logsEmpty = "Sin registros coincidentes"

    override val cpTitle = "Panel de control"
    override val cpTabTasks = "Tareas"
    override val cpTabShares = "Carpetas"
    override val cpTabUsers = "Usuarios"
    override val cpTabSsh = "SSH"
    override val cpLoadTasksFailed: (String) -> String = { "Error al cargar tareas: $it" }
    override val cpLoadSharesFailed: (String) -> String = { "Error al cargar carpetas: $it" }
    override val cpLoadUsersFailed: (String) -> String = { "Error al cargar usuarios: $it" }
    override val cpLoadSshFailed: (String) -> String = { "Error al cargar SSH: $it" }
    override val cpEmptyTasks = "No hay tareas programadas"
    override val cpEmptyShares = "No hay carpetas compartidas"
    override val cpEmptyUsers = "No hay usuarios"
    override val cpTaskMeta: (owner: String, next: String) -> String = { o, n -> "Propietario: $o · Próxima ejecución: $n" }
    override val cpTaskAction: (String) -> String = { "Acción: $it" }
    override val cpTaskToggled: (enabled: Boolean, name: String) -> String = { e, n -> "Tarea \"$n\" ${if (e) "activada" else "desactivada"}" }
    override val cpTaskRunTriggered: (String) -> String = { "Ejecución iniciada: \"$it\"" }
    override val cpTaskRunNow = "Ejecutar ahora"
    override val cpTaskOpFailed: (String) -> String = { "Error en la operación: $it" }
    override val cpTaskRunFailed: (String) -> String = { "Error al ejecutar: $it" }
    override val cpBadgeRecycleBin = "Papelera"
    override val cpBadgeEncrypted = "Cifrada"
    override val cpShareVolPath = "Volumen"
    override val cpEnableSsh = "Habilitar servicio SSH"
    override val cpEnableSshDesc = "Permitir acceso por línea de comandos SSH a DSM"
    override val cpSshPort = "Puerto SSH"
    override val cpInvalidPort = "Introduce un puerto válido (1 - 65535)"
    override val cpSshSaved = "Configuración SSH guardada"
    override val cpSshSaveFailed: (String) -> String = { "Error al guardar: $it" }
    override val cpSaveSsh = "Guardar configuración SSH"

    override val settingsTitle = "Más y configuración"
    override val settingsCurrentConnection = "Conexión actual"
    override val settingsAccountSsl: (user: String, ssl: String) -> String = { u, s -> "Cuenta: $u  |  SSL: $s" }
    override val settingsToolsTitle = "Herramientas de administración"
    override val settingsToolCpDesc = "Programador de tareas, carpetas, usuarios y SSH"
    override val settingsToolPkgDesc = "Ver, iniciar y detener paquetes instalados"
    override val settingsToolStorageDesc = "Volúmenes, grupos y estado S.M.A.R.T."
    override val settingsToolVmmDesc = "Supervisar y controlar máquinas virtuales"
    override val settingsToolLogsDesc = "Filtrar registros del sistema y conexiones"
    override val settingsThemeTitle = "Apariencia"
    override val settingsLanguageTitle = "Idioma / Language"
    override val settingsPowerTitle = "Energía del sistema"
    override val settingsReboot = "Reiniciar NAS"
    override val settingsShutdown = "Apagar NAS"
    override val settingsRebootConfirm = "¿Reiniciar este NAS Synology ahora? Los servicios se interrumpirán temporalmente."
    override val settingsShutdownConfirm = "¿Apagar este NAS Synology ahora? Necesitarás el botón físico o WOL para encenderlo."
    override val settingsPowerSent: (String) -> String = { "Comando enviado: $it" }
    override val settingsPowerFailed: (String) -> String = { "Error en la operación: $it" }
    override val settingsConfirmExecute = "Confirmar"
    override val settingsLogout = "Desconectar y cerrar sesión"
    override val settingsCacheTitle = "Caché local"
    override val settingsCacheCalculating = "Calculando..."
    override val settingsCacheClearBtn = "Borrar caché"
    override val settingsCacheClearing = "Borrando..."
    override val settingsCacheCleared = "Caché borrada"

    override val updateSectionTitle = "Actualizaciones"
    override val updateCurrentVersion: (String) -> String = { "Versión actual: v$it" }
    override val updateAutoCheckLabel = "Buscar actualizaciones automáticamente"
    override val updateAutoCheckDesc = "Comprobar GitHub Releases cada 24 h al iniciar"
    override val updateCheckNow = "Buscar actualizaciones"
    override val updateChecking = "Buscando actualizaciones..."
    override val updateUpToDate: (String) -> String = { "Ya tienes la última versión (v$it)" }
    override val updateCheckFailed: (String) -> String = { "Error al buscar actualizaciones: $it" }
    override val updateDialogTitle: (String) -> String = { "Nueva versión disponible: $it" }
    override val updateNoReleaseNotes = "Esta versión incluye mejoras y correcciones."
    override val updateDownloadAndInstall = "Descargar e instalar"
    override val updateGoToDownload = "Descargar"
    override val updateIgnoreVersion = "Ignorar versión"
    override val updateLater = "Más tarde"
    override val updateDownloading: (Int?) -> String = { pct -> if (pct != null) "Descargando ($pct%)..." else "Descargando..." }
    override val updateInstallerLaunched = "Descarga completa. Instalador abierto."
    override val updateDownloadAndExport = "Descargar y guardar IPA"
    override val updateExportPickerLaunched = "IPA descargado. Elige dónde guardarlo en Archivos."
    override val updateInstallFailed: (String) -> String = { "Error de actualización: $it" }

    override val tabOps = "Centro Ops"
    override val opsHubSubtitle = "Cómputo, almacenamiento y sistema"
    override val opsGroupCompute = "Cómputo y virtualización"
    override val opsGroupStorage = "Almacenamiento y descargas"
    override val opsGroupSystem = "Sistema y paquetes"
    override val opsSwitchTool = "Cambiar herramienta"
    override val opsQuickLaunch = "Accesos rápidos"
    override val opsToolDockerDesc = "Gestionar contenedores e imágenes"
    override val opsToolDownloadsDesc = "Tareas BT / HTTP y cola"

    override val authDefaultBadge = "Predeterminado"
    override val authSetDefault = "Fijar predeterminado"
    override val authUnsetDefault = "Quitar predeterminado"
    override val authAutoConnecting: (String) -> String = { "Conectando al nodo predeterminado $it..." }

    override val dockerTabContainers = "Contenedores"
    override val dockerTabProjects = "Compose"
    override val dockerTabImages = "Imágenes"
    override val dockerSearchPlaceholder = "Buscar contenedores, proyectos o imágenes"
    override val dockerActionForceStop = "Forzar detención"
    override val dockerActionDelete = "Eliminar"
    override val dockerOpenTerminal = "Terminal"
    override fun dockerTerminalEntryTitle(name: String) = "Abrir terminal · $name"
    override val dockerTerminalEntryHint = "Elige un shell o escribe un comando personalizado (vacío para la consola predeterminada):"
    override val dockerTerminalDefaultEntry = "Consola predeterminada"
    override val dockerTerminalCommandLabel = "Comando de entrada"
    override val dockerTerminalCommandPlaceholder = "p. ej. /bin/sh, /bin/bash, ash"
    override val dockerTerminalConnect = "Conectar"
    override val dockerTerminalConnecting = "Conectando..."
    override val dockerTerminalConnected = "Conectado"
    override val dockerTerminalExited = "Proceso finalizado"
    override val dockerTerminalDetached = "Tomado por otro cliente"
    override val dockerTerminalClosed = "Desconectado"
    override val dockerTerminalClear = "Limpiar"
    override val dockerTerminalReconnect = "Reconectar"
    override val dockerTerminalInputPlaceholder = "Escribe un comando y pulsa Enter..."
    override val dockerTerminalSend = "Enviar"
    override val dockerTerminalOccupiedTitle = "Terminal en uso"
    override val dockerTerminalOccupiedMessage = "Esta sesión de terminal está conectada en otro cliente. ¿Forzar toma de control?"
    override val dockerTerminalForceAttach = "Tomar control"
    override val dockerDeleteConfirm: (String) -> String = { "¿Eliminar \"$it\"? Esta acción no se puede deshacer." }
    override val dockerProjectBuildStart = "Compilar e iniciar"
    override val dockerProjectClean = "Limpiar"
    override val dockerProjectEditYaml = "Editar YAML"
    override val dockerProjectCreate = "Nuevo proyecto Compose"
    override val dockerProjectNameLabel = "Nombre del proyecto"
    override val dockerProjectPathLabel = "Ruta compartida (ej. /docker/myapp)"
    override val dockerProjectYamlLabel = "Contenido de docker-compose.yml"
    override val dockerProjectsEmpty = "No hay proyectos Compose"
    override val dockerImagesEmpty = "No hay imágenes locales"
    override val dockerImagePull = "Descargar imagen"
    override val dockerImagePullHint = "Imagen (ej. nginx:latest)"
    override val dockerDetailTitle: (String) -> String = { "Detalles del contenedor: $it" }

    override val tabPhotos = "Fotos"
    override val photosTitle = "Synology Photos"
    override val photosSubtitle = "Biblioteca personal, espacio compartido y álbumes"
    override val photosTabPersonal = "Personal"
    override val photosTabShared = "Compartido"
    override val photosTabAlbums = "Álbumes"
    override val photosEmpty = "No hay fotos ni vídeos"
    override val photosAlbumsEmpty = "No hay álbumes"
    override val photosSystemAlbumsTitle = "Álbumes del sistema"
    override val photosMyAlbumsTitle = "Mis álbumes"
    override val photosSysRecentlyAdded = "Recién añadidos"
    override val photosSysFavorites = "Favoritos"
    override val photosSysPeople = "Personas"
    override val photosSysConcepts = "Temas"
    override val photosSysSimilar = "Elementos similares"
    override val photosSysPlaces = "Lugares"
    override val photosSysTags = "Etiquetas"
    override val photosSysVideos = "Vídeos"
    override val photosLoadMore = "Cargar más"
    override val photosDownloadOriginal = "Descargar original"
    override val photosSavedTo: (String) -> String = { "Guardado en: $it" }
    override val photosUnsupported = "Synology Photos no está instalado o habilitado en este NAS"
    override val photosItemCount: (Int) -> String = { "$it elementos" }
    override val photosTotalItems: (Int) -> String = { "$it elementos" }
    override val photosTotalFolders: (Int) -> String = { "$it carpetas" }
    override val photosSimilarGroups: (Int) -> String = { "$it grupos similares" }
    override val photosBackToAlbums = "Volver a álbumes"
    override val photosViewAll = "Todas"
    override val photosViewFolders = "Carpetas"
    override val photosFoldersEmpty = "No hay carpetas"
    override val photosBackToParent = "Subir"
    override val photosPrev = "Anterior"
    override val photosNext = "Siguiente"
    override val photosViewOriginal = "Ver original"
    override val photosOriginalLoaded = "Original"
    override val photosMoreActions = "Más acciones"
    override val photosActionInfo = "Información"
    override val photosActionDelete = "Eliminar"
    override val photosDeleteConfirmTitle = "Eliminar elemento"
    override val photosDeleteConfirmBody: (String) -> String = { "¿Eliminar \"$it\" del NAS? Se moverá a la papelera o se borrará permanentemente." }
    override val photosDeleted = "Eliminado"
    override val photosInfoTitle = "Información detallada"
    override val photosInfoFilename = "Archivo"
    override val photosInfoPath = "Ruta"
    override val photosInfoSpace = "Espacio"
    override val photosInfoTakenTime = "Fecha de captura"
    override val photosInfoResolution = "Resolución"
    override val photosInfoFileSize = "Tamaño"
    override val photosInfoCamera = "Cámara"
    override val photosInfoLens = "Objetivo"
    override val photosInfoExposure = "Exposición"
    override val photosInfoLocation = "Ubicación"
    override val photosInfoCoordinates = "Coordenadas"
    override val photosInfoTags = "Etiquetas"
    override val photosInfoDescription = "Descripción"
    override val photosInfoDuration = "Duración"
    override val photosInfoCodec = "Códec"

    override val agentShortLabel = "IA Ops"
    override val agentTitle = "Asistente IA de NAS"
    override val agentWelcomeTitle = "Asistente IA DSMgr"
    override val agentWelcomeSubtitle = "54 herramientas NAS integradas: procesos y discos SMART, espera programada, Docker/Compose y actualizaciones, shell de contenedores/host, búsqueda y edición parcial de archivos, Synology Photos (con visión), paquetes, registros, tareas, VMM y descargas"
    override val agentOpsCardSubtitle = "Inspecciona tu NAS, analiza logs de contenedores, despliega Compose y ejecuta shells controlados"
    override val agentNotConfiguredHint = "Sin configurar · Toca Modelo para ajustar"
    override val agentConfigureBtn = "Configurar modelo IA (DeepSeek / OpenAI / Gemini / Ollama)"
    override val agentQuickPromptsTitle = "Accesos rápidos"
    override val agentQuickPrompts = listOf(
        "Revisar salud del NAS y discos" to "Revisa CPU, memoria, red, volúmenes y temperatura/SMART de cada disco en mi NAS y resume cualquier riesgo.",
        "Revisar contenedores con problemas" to "Lista todos los contenedores Docker, identifica los detenidos o con mayor uso de CPU/RAM y sugiere mejoras.",
        "Crear un proyecto Compose" to "Quiero crear un proyecto Docker Compose en /docker. Revisa primero /docker y pregúntame qué servicio desplegar.",
        "Analizar errores en logs" to "Lista los contenedores en ejecución y revisa sus registros recientes en busca de errores.",
    )
    override val agentSessionsBtn = "Chats"
    override val agentSessionsCountBtn: (Int) -> String = { "Chats($it)" }
    override val agentModelBtn = "Modelo"
    override val agentClearDesc = "Limpiar chat"
    override val agentClearConfirmTitle = "Limpiar conversación"
    override val agentClearConfirmBody = "¿Seguro que deseas borrar todos los mensajes y el contexto de esta sesión?"
    override val agentClearConfirmAction = "Limpiar"
    override val agentInputPlaceholder = "Escribe tu consulta NAS, ej.: revisa los logs de nginx..."
    override val agentInputQueuePlaceholder = "Añade un mensaje en cola para enviarlo al terminar..."
    override val agentStopDesc = "Detener"
    override val agentSendDesc = "Enviar"
    override val agentQueueSendDesc = "Añadir a la cola"
    override val agentQueueHeader: (Int) -> String = { "En cola ($it)" }
    override val agentQueueClearAll = "Limpiar"
    override val agentQueueSendNowDesc = "Enviar ahora"
    override val agentQueueEditDesc = "Editar"
    override val agentQueueDeleteDesc = "Eliminar"
    override val agentWaitingApproval = "Esperando tu aprobación..."
    override val agentReviewingAction = "La IA está evaluando el riesgo..."
    override val agentThinking = "Analizando y ejecutando..."
    override val agentRiskDangerousTitle: (String) -> String = { "Aprobación de alto riesgo · $it" }
    override val agentRiskMutationTitle: (String) -> String = { "Confirmar cambio · $it" }
    override val agentApproveAction = "Permitir"
    override val agentRejectAction = "Rechazar"
    override val agentStatusReviewing = "Revisando IA"
    override val agentStatusRunning = "Ejecutando"
    override val agentStatusSucceeded = "Listo"
    override val agentStatusRejected = "Rechazado"
    override val agentStatusFailed = "Error"
    override val agentStatusPending = "Pendiente"
    override val agentApprovalModeMenuHeader = "Modo de aprobación de la sesión"
    override val agentApprovalModeManual = "Manual"
    override val agentApprovalModeManualTitle = "Aprobación manual"
    override val agentApprovalModeManualDesc = "Solicitar confirmación manual antes de cada cambio o comando"
    override val agentApprovalModeAiReview = "Revisión IA"
    override val agentApprovalModeAiReviewTitle = "Revisión automática IA"
    override val agentApprovalModeAiReviewDesc = "Evalúa el riesgo con un modelo aislado; ejecuta lo seguro y confirma lo riesgoso"
    override val agentApprovalModeFullAuto = "Auto total"
    override val agentApprovalModeFullAutoTitle = "Ejecución totalmente automática"
    override val agentApprovalModeFullAutoDesc = "Ejecuta todas las herramientas y comandos sin confirmar (usar con precaución)"
    override val agentApprovalFullAutoConfirmTitle = "¿Activar ejecución totalmente automática?"
    override val agentApprovalFullAutoConfirmBody = "Todas las acciones de cambio y alto riesgo en esta sesión (incluidos borrados, contenedores y comandos Shell) se ejecutarán sin confirmación. Puedes cambiar de modo en cualquier momento."
    override val agentApprovalFullAutoConfirmAction = "Activar"
    override val agentBadgeAiApproved = "Revisado IA"
    override val agentBadgeFullAuto = "Automático"
    override val agentAiReviewReasonLabel: (String) -> String = { "Evaluación IA: $it" }
    override val agentAiReviewPassedLabel: (String) -> String = { "Aprobado por IA: $it" }
    override val agentConfigDialogTitle = "Configuración IA (Compatible OpenAI)"
    override val agentConfigModelLabel = "Nombre del modelo"
    override val agentConfigPopularModelsLabel = "Modelos populares (toca para rellenar o escribe uno personalizado arriba)"
    override val agentConfigApiKeyLabel = "API Key (opcional para Ollama local)"
    override val agentConfigContextWindowLabel = "Ventana de contexto (tokens, por defecto 272000)"
    override val agentConfigContextWindowHint: (String, String) -> String = { compactAt, toolMax ->
        "Compactación automática al 80% (~$compactAt); límite por herramienta 50% (~$toolMax)"
    }
    override val agentConfigContextWindowRangeError: (Int, Int) -> String = { min, max ->
        "Introduce un valor válido: $min ~ $max"
    }
    override val agentConfigTestBtn = "Probar conexión"
    override val agentConfigTestOk: (String) -> String = { "Conectado (respuesta: $it)" }
    override val agentConfigTestFail: (String) -> String = { "Error de conexión: $it" }
    override val agentConfigCloudKeyHint = "Los endpoints en la nube requieren una API Key"
    override val agentSessionsDialogTitle = "Sesiones y contexto"
    override val agentSessionsNewBtn = "Nuevo"
    override val agentSessionsContextSummary: (String, String) -> String = { used, total -> "Contexto: $used / $total" }
    override val agentSessionsCompactionCount: (Int) -> String = { "Compactado $it vez/veces en esta sesión" }
    override val agentSessionsCompactNowBtn = "Compactar contexto ahora"
    override val agentSessionsSearchPlaceholder = "Buscar títulos o mensajes..."
    override val agentSessionsClearSearchDesc = "Borrar búsqueda"
    override val agentSessionsListHeader: (Int) -> String = { "Sesiones SQLite locales ($it en total)" }
    override val agentSessionsSearchHeader: (Int) -> String = { "Resultados: $it sesión(es)" }
    override val agentSessionsEmpty = "Aún no hay sesiones guardadas"
    override val agentSessionsSearchEmpty: (String) -> String = { "No hay sesiones que coincidan con \"$it\"" }
    override val agentSessionsUntitled = "Nuevo chat"
    override val agentSessionsMeta: (Int, String) -> String = { count, tokens -> "$count mensajes · ~$tokens tokens" }
    override val agentSessionsDeleteTitle = "Eliminar sesión"
    override val agentSessionsDeleteBody: (String) -> String = { "¿Eliminar la sesión \"$it\"? Esta acción no se puede deshacer." }
    override val agentSessionsDeleteDesc = "Eliminar sesión"
    override val agentMarkdownCopy = "Copiar"
    override val agentMarkdownCopied = "Copiado ✓"
    override val agentMarkdownExpandRows: (Int, Int, Int) -> String = { step, rem, total ->
        "Mostrar $step filas más ($rem restantes / $total total)"
    }
    override val agentMarkdownCollapseRows: (Int) -> String = { "Contraer tabla ($it filas)" }
    override val agentStatsTitle = "Detalles de la sesión"
    override val agentStatsSourceApi = "Uso API"
    override val agentStatsSourceEst = "Estimado"
    override val agentStatsContextLabel = "Ventana de contexto"
    override val agentStatsRoundsLabel = "Rondas de solicitud"
    override val agentStatsLastTokenLabel = "Último turno"
    override val agentStatsTotalTokenLabel = "Tokens totales"
    override val agentStatsInOutFormat: (String, String) -> String = { i, o -> "Ent $i · Sal $o" }
    override val agentStatsCacheRateLabel = "Tasa de caché"
    override val agentStatsCacheDetail: (String, String) -> String = { pct, cached -> "$pct ($cached en caché)" }
    override val agentStatsToolsLabel: (Int) -> String = { "Herramientas usadas ($it)" }
    override val agentStatsToolsEmpty = "Sin herramientas usadas aún"
    override val agentSpeedStreaming: (String) -> String = { "En vivo · $it tok/s" }
    override val agentSpeedLast: (String) -> String = { "Última vel. · $it tok/s" }
    override val agentRetryAction = "Reintentar"
    override val agentContinueAction = "Continuar"
    override val dockerAskAi = "Diagnóstico IA"
    override val dockerAskAiContainerPrompt: (String, String, String) -> String = { name, image, status ->
        "Diagnostica el contenedor $name (imagen $image, estado $status), revisa sus logs recientes y sugiere soluciones."
    }
    override val dockerAskAiLogsPrompt: (String, String) -> String = { name, snippet ->
        "Analiza los registros recientes del contenedor $name en busca de errores y sugiere soluciones:\n```\n$snippet\n```"
    }

    override val commonCopy = "Copiar"
    override val commonCopied = "Copiado"
    override val commonEdit = "Editar"
    override val commonSave = "Guardar"
    override val commonAskAi = "Preguntar a IA"
    override val commonRetry = "Reintentar"
    override val commonClearAll = "Borrar todo"
    override val commonSelect = "Seleccionar"
    override val commonSelectAll = "Todo"
    override val commonSelectedCount: (Int) -> String = { "$it seleccionados" }

    override val opsBentoDocker = "Contenedores"
    override val opsBentoDownloads = "BT / HTTP"
    override val opsBentoStorage = "RAID / Discos"
    override val settingsSslStrict = "Verificación CA estricta"
    override val settingsSslTofu = "Confiar al primer uso"
    override val settingsSslTrustAll = "Confiar en autofirmados"
    override val settingsLogoutConfirmBody: (String) -> String = { "¿Cerrar sesión en $it?" }

    override val dashNotificationsTitle = "Notificaciones DSM"
    override val dashNotificationsEmpty = "Sin notificaciones del sistema"
    override val dashNotificationsClearConfirm = "¿Borrar todas las notificaciones de DSM?"
    override val dashProcessLoadFailed: (String) -> String = { "Error al cargar procesos: $it" }
    override val dashAskAiProcessPrompt: (String, Int, String) -> String = { cmd, cpu, mem ->
        "El proceso `$cmd` de mi NAS usa CPU $cpu% y RAM $mem. ¿Qué hace y cómo solucionar el alto uso?"
    }
    override val dashAskAiNotifyPrompt: (String) -> String = { msg ->
        "Explica esta notificación de Synology DSM e indica qué acciones tomar:\n$msg"
    }

    override val filesTotalItems: (Int) -> String = { "$it elementos" }
    override val filesDeleteShareConfirm: (String) -> String = { "¿Eliminar el enlace compartido de \"$it\"?" }
    override val filesUploadFile = "Subir archivo"
    override val filesSortName = "Nombre"
    override val filesSortSize = "Tamaño"
    override val filesSortTime = "Modificado"
    override val filesTextSaved = "Archivo guardado"
    override val filesImagePreviewTitle: (String) -> String = { "Vista previa: $it" }
    override val filesImageTooLarge = "La imagen supera 15 MB. Descárgala para verla."

    override val photosSearchPlaceholder = "Filtrar por nombre de archivo…"
    override val photosPlayVideo = "Reproducir vídeo"
    override val photosVideoDownloading = "Descargando vídeo…"
    override val photosVideoPlayFailed: (String) -> String = { "Error al reproducir vídeo: $it" }
    override val photosBatchDownload = "Descargar"
    override val photosBatchDelete = "Eliminar"
    override val photosBatchDeleteConfirm: (Int) -> String = { "¿Eliminar permanentemente $it elementos seleccionados?" }
    override val photosBatchDownloaded: (Int, Int) -> String = { ok, total -> "Descargados $ok / $total" }
    override val photosBatchDeleted: (Int) -> String = { "Eliminados $it elementos" }

    override val storageSsdCaches: (Int) -> String = { "Cachés SSD ($it)" }
    override val storageSsdCacheMode: (String) -> String = { "Modo: $it" }
    override val storageDiskLifeRemaining: (Int) -> String = { "Vida $it%" }
    override val storageDiskBadSectors: (Int) -> String = { "$it sectores dañados" }
    override val storageDiskPowerOnHours: (Int) -> String = { "$it h" }
    override val storageAskAiPrompt: (String) -> String = { detail ->
        "Diagnostica esta alerta de Synology Storage Manager y recomienda pasos seguros:\n$detail"
    }

    override val pkgUpdateAvailable: (String) -> String = { "Actualización: $it" }
    override val pkgUpgradeAction = "Actualizar"
    override val pkgUpgrading = "Actualizando…"
    override val pkgUpgradeTriggered: (String) -> String = { "Actualizando paquete: $it" }

    override val logsAskAiPrompt: (String, String) -> String = { level, msg ->
        "Analiza la causa de este registro [$level] de Synology y sugiere soluciones:\n$msg"
    }

    override val commonShareOrOpen = "Abrir / Compartir"
    override val actionSucceeded: (String, String) -> String = { action, target -> "$action completado: $target" }

    override val filesMenuMove = "Mover a…"
    override val filesMenuCopy = "Copiar a…"
    override val filesMenuCompress = "Comprimir en ZIP"
    override val filesMenuExtract = "Extraer en…"
    override val filesEmptyRecycleBin = "Vaciar papelera"
    override val filesEmptyRecycleBinConfirm: (String) -> String = { "¿Vaciar permanentemente la papelera de \"$it\"?" }
    override val filesRecycleBinEmptied = "Papelera vaciada"
    override val filesFolderPickerTitle: (String) -> String = { "Elegir destino · $it" }
    override val filesSelectThisFolder = "Elegir esta carpeta"
    override val filesCompressTitle = "Comprimir en ZIP"
    override val filesCompressNameLabel = "Nombre del archivo"
    override val filesTaskRunning: (String) -> String = { "Ejecutando $it…" }
    override val filesRecursiveSearch = "Recursiva"
    override val filesRecursiveSearching = "Buscando en subcarpetas…"
    override val filesUploadingProgress: (Int, Int, String) -> String = { done, total, current -> "Subiendo ($done/$total): $current" }
    override val filesBatchUploaded: (Int, Int) -> String = { ok, total -> "Subidos $ok / $total archivos" }

    override val photosCreateAlbum = "Nuevo álbum"
    override val photosAlbumNameLabel = "Nombre del álbum"
    override val photosAlbumCreated: (String) -> String = { "Álbum \"$it\" creado" }
    override val photosAddToAlbum = "Añadir a álbum"
    override val photosAddToAlbumTitle = "Elegir álbum"
    override val photosAddedToAlbum: (Int, String) -> String = { count, album -> "$count elementos añadidos a \"$album\"" }
    override val photosUploadAction = "Subir fotos"
    override val photosUploading: (Int, Int) -> String = { done, total -> "Subiendo fotos ($done/$total)…" }
    override val photosUploadedSummary: (Int, Int) -> String = { ok, total -> "Subidas $ok / $total fotos" }
    override val photosServerSearchToggle = "Global"
    override val photosServerSearchHint = "Buscar personas, lugares, etiquetas o archivo…"
    override val photosUnknownDate = "Fecha desconocida"

    override val tabHostShell = "Terminal Host"
    override val hostShellTitle = "Terminal del host"
    override val hostShellSubtitle = "Terminal del host NAS sin SSH"
    override val hostShellHeroTitle = "Terminal del host sin SSH"
    override val hostShellHeroSubtitle = "Accede a la consola del NAS mediante el canal cifrado de DSM sin abrir el puerto 22"
    override val hostShellFeatureComposeTitle = "Compose ligero gestionado"
    override val hostShellFeatureComposeDesc = "Crea un único contenedor alpine (~7 MB) en Container Manager con actualización en un clic y sin duplicados"
    override val hostShellFeatureAuthTitle = "Autenticación con cuenta DSM"
    override val hostShellFeatureAuthDesc = "Usa tu sesión HTTPS activa de DSM: sin contraseñas extra, puertos abiertos ni proxies adicionales"
    override val hostShellFeatureSecurityTitle = "Superficie de exposición mínima"
    override val hostShellFeatureSecurityDesc = "Sin red (network_mode: none), sistema de archivos de solo lectura y parada automática al salir"
    override val hostShellDeployConfigSummary: (String, String) -> String = { path, image -> "Ruta: $path · Imagen: $image" }
    override val hostShellEditPath = "Editar ruta"
    override val hostShellSharePathLabel = "Ruta del proyecto Compose"
    override val hostShellPreviewYaml = "Ver Compose YAML"
    override val hostShellComposeTitle = "Configuración Compose"
    override val hostShellInstallAndConnect = "Desplegar y abrir terminal"
    override val hostShellStepPrepareDir = "Preparar carpeta compartida"
    override val hostShellStepCreateProject = "Crear proyecto Compose"
    override val hostShellStepBuildStart = "Descargar imagen e iniciar"
    override val hostShellStepVerifyReady = "Verificar disponibilidad"
    override val hostShellConnectNow = "Conectar al terminal del host"
    override val hostShellWakingContainer = "Iniciando contenedor…"
    override val hostShellStatusStandby = "Detenido · En espera"
    override val hostShellVersionBadge: (Int, String) -> String = { v, img -> "Plantilla v$v · $img" }
    override val hostShellUpdateAvailable: (Int, Int) -> String = { cur, latest -> "Actualización disponible (v$cur → v$latest)" }
    override val hostShellUpgradeNow = "Actualizar"
    override val hostShellUpgraded = "Contenedor actualizado"
    override val hostShellAutoStopTitle = "Detener contenedor al salir"
    override val hostShellAutoStopDesc = "Detiene automáticamente el contenedor al cerrar el terminal"
    override val hostShellAutoStoppedNotice = "Contenedor del host detenido automáticamente"
    override val hostShellAllowAiTitle = "Permitir comandos del host a la IA"
    override val hostShellAllowAiDesc = "Permite al asistente IA solicitar comandos en el host (según el modo de aprobación de la sesión; manual por defecto)"
    override val hostShellStopNow = "Detener contenedor"
    override val hostShellStoppedNotice = "Contenedor del host detenido"
    override val hostShellMaintenanceTitle = "Mantenimiento del contenedor"
    override val hostShellViewCompose = "Ver Compose YAML"
    override val hostShellRebuildAction = "Comprobar / Reconstruir"
    override val hostShellUninstallAction = "Desinstalar contenedor"
    override val hostShellUninstallConfirm = "¿Desinstalar y eliminar el contenedor gestionado (dsmgr-host-shell) y su proyecto Compose?"
    override val hostShellUninstalledNotice = "Contenedor del host desinstalado"
    override val hostShellUnavailableTitle = "Container Manager requerido"
    override val hostShellUnavailableDesc = "El terminal del host sin SSH requiere Synology Container Manager y una cuenta de administrador DSM."
    override val hostShellOpenPackages = "Abrir Centro de paquetes"
    override val hostShellManagedBadge = "DSMgr"
    override val hostShellTerminalSubtitle = "Host NAS · Sesión DSM"
    override val terminalAiTakeover = "IA"
    override val terminalAiDialogTitle = "Pasar al asistente IA"
    override val terminalAiTargetHost = "Destino: Host NAS (Host Shell)"
    override val terminalAiTargetContainer: (String) -> String = { "Destino: Contenedor Docker \"$it\"" }
    override val terminalAiQuestionLabel = "¿En qué debe ayudar la IA?"
    override val terminalAiQuestionPlaceholder = "Ej.: Analizar el error y proponer solución (vacío = análisis automático)"
    override val terminalAiDefaultQuestion = "Por favor analiza los comandos y salidas recientes del terminal y sugiere cómo diagnosticar o solucionarlo."
    override val terminalAiSubmit = "Enviar a la IA"
    override val terminalAiHostPrompt: (String, String) -> String = { q, out ->
        buildString {
            appendLine("Estoy trabajando en el **Host Shell del NAS** (usa la herramienta `exec_host_shell` si necesitas ejecutar más comandos en el host).")
            appendLine()
            appendLine("Solicitud: $q")
            if (out.isNotBlank()) {
                appendLine()
                appendLine("Comandos y salida recientes del terminal:")
                appendLine("```")
                appendLine(out)
                append("```")
            }
        }
    }
    override val terminalAiContainerPrompt: (String, String, String) -> String = { name, q, out ->
        buildString {
            appendLine("Estoy trabajando en el contenedor Docker **`$name`** (usa la herramienta `exec_container_shell` con `container_name = \"$name\"`).")
            appendLine()
            appendLine("Solicitud: $q")
            if (out.isNotBlank()) {
                appendLine()
                appendLine("Comandos y salida recientes del terminal:")
                appendLine("```")
                appendLine(out)
                append("```")
            }
        }
    }

    override val dockerCheckUpdates = "Buscar actualizaciones"
    override val dockerCheckingUpdates = "Comprobando actualizaciones…"
    override val dockerUpdateAvailableBadge = "Actualizar"
    override val dockerUpdateAction = "Actualizar"
    override val dockerUpdateAll: (Int) -> String = { "Actualizar todo ($it)" }
    override val dockerUpdatesFoundSummary: (Int) -> String = { "$it imagen(es) con actualización" }
    override val dockerAllUpToDate = "Todas las imágenes flotantes están al día"
    override val dockerIncludePinnedTags = "Incluir versiones fijas"
    override val dockerUpdateDialogTitle = "Actualizar imagen y recrear"
    override val dockerUpdateAffectedProjects = "Proyectos Compose a reconstruir"
    override val dockerUpdateAffectedContainers = "Contenedores a recrear (mantiene estado)"
    override val dockerUpdateNoAffected = "Sin contenedores ni proyectos asociados; solo se descargará la imagen."
    override val dockerUpdatePruneOld = "Limpiar imágenes antiguas (<none>) al finalizar"
    override val dockerUpdateStart = "Iniciar actualización"
    override val dockerUpdateProgressTitle = "Actualizando imagen"
    override val dockerUpdatePhasePulling: (String) -> String = { "Descargando imagen: $it" }
    override val dockerUpdatePhaseUpgrading: (String) -> String = { "Actualizando mediante DSM: $it" }
    override val dockerUpdatePhaseRebuilding: (String) -> String = { "Reconstruyendo proyecto Compose: $it" }
    override val dockerUpdatePhaseRecreating: (String) -> String = { "Recreando contenedor: $it" }
    override val dockerUpdatePhasePruning = "Limpiando imágenes huérfanas…"
    override val dockerUpdateSucceeded: (String) -> String = { "Actualizado: $it" }

    override val terminalCopyAction = "Copiar"
    override val terminalCopyDialogTitle = "Copiar salida del terminal"
    override val terminalCopyLastOutput = "Copiar última salida"
    override val terminalCopyAllOutput = "Copiar todo el historial"
    override val terminalCopyRecentCommands = "Copiar por comando (salida completa)"
    override val terminalCopyViewFull = "Ver"
    override val terminalCopyLinesCount: (Int) -> String = { "$it líneas" }
    override val terminalCopyCopiedNotice: (Int) -> String = { "$it línea(s) copiadas" }
    override val terminalCopyEmpty = "Aún no hay salida del terminal"
    override val terminalCopyFullOutputTitle = "Salida completa (selección libre)"
}
