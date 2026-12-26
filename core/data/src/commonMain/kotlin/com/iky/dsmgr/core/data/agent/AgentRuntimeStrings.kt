package com.iky.dsmgr.core.data.agent

import com.iky.dsmgr.core.model.AppLanguage
import kotlinx.serialization.json.JsonObject

internal data class AgentRuntimeStrings(
    val defaultSessionTitle: String,
    val notConfiguredError: String,
    val stoppedGeneration: String,
    val interrupted: String,
    val requestFailed: String,
    val continuePrompt: String,
    val maxRoundsReached: (Int) -> String,
    val manualCompactDone: (String, String) -> String,
    val manualCompactFolded: (String) -> String,
    val manualCompactNotNeeded: (String) -> String,
    val manualCompactFailed: (String) -> String,
    val autoMicroCompacted: (String, String) -> String,
    val autoLlmCompacted: (String, String, String) -> String,
    val autoSingleTurnFolded: (String, String, String) -> String,
    val autoReviewDefaultSafe: String,
    val autoReviewDefaultCaution: String,
    val autoReviewHardGuardrail: (String) -> String,
    val autoReviewOversized: String,
    val autoReviewFallback: (String) -> String,
) {
    companion object {
        fun forLanguage(lang: AppLanguage): AgentRuntimeStrings = when (resolveAgentLanguage(lang)) {
            AppLanguage.ZH_HANS -> ZhHans
            AppLanguage.ZH_HANT -> ZhHant
            AppLanguage.ES -> Es
            AppLanguage.DE -> De
            AppLanguage.EN, AppLanguage.SYSTEM -> En
        }

        private val ZhHans = AgentRuntimeStrings(
            defaultSessionTitle = "新对话",
            notConfiguredError = "请先配置 AI 模型地址与 API Key",
            stoppedGeneration = "已停止生成",
            interrupted = "已中断",
            requestFailed = "请求失败",
            continuePrompt = "请从上次中断处继续完成，不要重复已成功执行的工具调用。",
            maxRoundsReached = { "已达到单次对话最大工具调用轮数（$it 步），请继续追问。" },
            manualCompactDone = { before, after -> "已手动压缩上下文：$before → $after tokens" },
            manualCompactFolded = { saved -> "已折叠较早轮次工具输出，节省约 $saved tokens" },
            manualCompactNotNeeded = { cur -> "当前对话已较精简，暂无需重复压缩（约 $cur tokens）" },
            manualCompactFailed = { msg -> "上下文压缩失败：$msg" },
            autoMicroCompacted = { before, after -> "已自动精简较早轮次工具输出：$before → $after tokens" },
            autoLlmCompacted = { win, before, after -> "上下文接近 $win 窗口上限，已自动压缩早期对话：$before → $after tokens" },
            autoSingleTurnFolded = { win, before, after -> "单轮工具输出接近 $win 窗口上限，已自动折叠较早步骤输出：$before → $after tokens" },
            autoReviewDefaultSafe = "AI 评估为低风险操作，已自动放行",
            autoReviewDefaultCaution = "AI 评估存在一定风险，需手动确认",
            autoReviewHardGuardrail = { detail -> "命中高危安全保护规则（$detail），必须手动确认" },
            autoReviewOversized = "命令或参数内容过长，无法完整自动审核，需手动确认",
            autoReviewFallback = { err -> "AI 自动审核暂不可用（$err），已降级为手动确认" },
        )

        private val ZhHant = AgentRuntimeStrings(
            defaultSessionTitle = "新對話",
            notConfiguredError = "請先設定 AI 模型位址與 API Key",
            stoppedGeneration = "已停止產生",
            interrupted = "已中斷",
            requestFailed = "請求失敗",
            continuePrompt = "請從上次中斷處繼續完成，不要重複已成功執行的工具呼叫。",
            maxRoundsReached = { "已達單次對話最大工具呼叫輪數（$it 步），請繼續追問。" },
            manualCompactDone = { before, after -> "已手動壓縮上下文：$before → $after tokens" },
            manualCompactFolded = { saved -> "已摺疊較早輪次工具輸出，節省約 $saved tokens" },
            manualCompactNotNeeded = { cur -> "目前對話已相當精簡，暫無需重複壓縮（約 $cur tokens）" },
            manualCompactFailed = { msg -> "上下文壓縮失敗：$msg" },
            autoMicroCompacted = { before, after -> "已自動精簡較早輪次工具輸出：$before → $after tokens" },
            autoLlmCompacted = { win, before, after -> "上下文接近 $win 視窗上限，已自動壓縮早期對話：$before → $after tokens" },
            autoSingleTurnFolded = { win, before, after -> "單輪工具輸出接近 $win 視窗上限，已自動摺疊較早步驟輸出：$before → $after tokens" },
            autoReviewDefaultSafe = "AI 評估為低風險操作，已自動放行",
            autoReviewDefaultCaution = "AI 評估存在一定風險，需手動確認",
            autoReviewHardGuardrail = { detail -> "命中高危安全保護規則（$detail），必須手動確認" },
            autoReviewOversized = "指令或參數內容過長，無法完整自動審核，需手動確認",
            autoReviewFallback = { err -> "AI 自動審核暫不可用（$err），已降級為手動確認" },
        )

        private val En = AgentRuntimeStrings(
            defaultSessionTitle = "New Chat",
            notConfiguredError = "Please configure the AI model endpoint and API key first",
            stoppedGeneration = "Generation stopped",
            interrupted = "Interrupted",
            requestFailed = "Request failed",
            continuePrompt = "Please continue from where you were interrupted without repeating already succeeded tool calls.",
            maxRoundsReached = { "Reached maximum tool-calling steps ($it) for this turn. Please continue with a follow-up." },
            manualCompactDone = { before, after -> "Context compacted: $before → $after tokens" },
            manualCompactFolded = { saved -> "Folded earlier tool outputs, saving ~$saved tokens" },
            manualCompactNotNeeded = { cur -> "Conversation is already concise (~$cur tokens); no compaction needed" },
            manualCompactFailed = { msg -> "Context compaction failed: $msg" },
            autoMicroCompacted = { before, after -> "Auto-trimmed older tool outputs: $before → $after tokens" },
            autoLlmCompacted = { win, before, after -> "Approaching $win context limit; auto-compacted earlier turns: $before → $after tokens" },
            autoSingleTurnFolded = { win, before, after -> "Single-turn tool outputs approached $win limit; folded earlier steps: $before → $after tokens" },
            autoReviewDefaultSafe = "Assessed as low-risk by AI reviewer",
            autoReviewDefaultCaution = "Potential risk detected; manual confirmation required",
            autoReviewHardGuardrail = { detail -> "Blocked by high-risk safety guardrail ($detail); manual confirmation required" },
            autoReviewOversized = "Command or arguments exceed safe auto-review size limit; manual confirmation required",
            autoReviewFallback = { err -> "AI review unavailable ($err); switched to manual confirmation" },
        )

        private val Es = AgentRuntimeStrings(
            defaultSessionTitle = "Nuevo chat",
            notConfiguredError = "Configura primero el endpoint del modelo IA y la API Key",
            stoppedGeneration = "Generación detenida",
            interrupted = "Interrumpido",
            requestFailed = "Error en la solicitud",
            continuePrompt = "Continúa desde donde se interrumpió sin repetir las llamadas de herramientas que ya se completaron.",
            maxRoundsReached = { "Se alcanzó el máximo de pasos de herramientas ($it) para este turno. Continúa con otra consulta." },
            manualCompactDone = { before, after -> "Contexto compactado: $before → $after tokens" },
            manualCompactFolded = { saved -> "Se plegaron salidas anteriores de herramientas (~$saved tokens ahorrados)" },
            manualCompactNotNeeded = { cur -> "La conversación ya es concisa (~$cur tokens); no requiere compactación" },
            manualCompactFailed = { msg -> "Error al compactar contexto: $msg" },
            autoMicroCompacted = { before, after -> "Salidas antiguas de herramientas recortadas: $before → $after tokens" },
            autoLlmCompacted = { win, before, after -> "Cerca del límite de $win; turnos anteriores compactados: $before → $after tokens" },
            autoSingleTurnFolded = { win, before, after -> "Salidas del turno cerca del límite $win; pasos previos plegados: $before → $after tokens" },
            autoReviewDefaultSafe = "Evaluado como bajo riesgo por la revisión IA",
            autoReviewDefaultCaution = "Riesgo potencial detectado; requiere confirmación manual",
            autoReviewHardGuardrail = { detail -> "Protección de seguridad activada ($detail); requiere confirmación manual" },
            autoReviewOversized = "El comando o los parámetros son demasiado largos para revisión automática; requiere confirmación manual",
            autoReviewFallback = { err -> "Revisión IA no disponible ($err); confirmación manual requerida" },
        )

        private val De = AgentRuntimeStrings(
            defaultSessionTitle = "Neuer Chat",
            notConfiguredError = "Bitte zuerst KI-Modell-Endpunkt und API-Schlüssel konfigurieren",
            stoppedGeneration = "Generierung gestoppt",
            interrupted = "Unterbrochen",
            requestFailed = "Anfrage fehlgeschlagen",
            continuePrompt = "Bitte fahre an der unterbrochenen Stelle fort, ohne bereits erfolgreich ausgeführte Tool-Aufrufe zu wiederholen.",
            maxRoundsReached = { "Maximale Anzahl an Tool-Schritten ($it) erreicht. Bitte stelle eine Folgefrage." },
            manualCompactDone = { before, after -> "Kontext komprimiert: $before → $after Tokens" },
            manualCompactFolded = { saved -> "Ältere Tool-Ausgaben eingeklappt (~$saved Tokens gespart)" },
            manualCompactNotNeeded = { cur -> "Unterhaltung ist bereits kompakt (~$cur Tokens); keine Komprimierung nötig" },
            manualCompactFailed = { msg -> "Kontext-Komprimierung fehlgeschlagen: $msg" },
            autoMicroCompacted = { before, after -> "Ältere Tool-Ausgaben automatisch gekürzt: $before → $after Tokens" },
            autoLlmCompacted = { win, before, after -> "Nahe dem $win-Limit; frühere Runden komprimiert: $before → $after Tokens" },
            autoSingleTurnFolded = { win, before, after -> "Einzelrunden-Ausgaben nahe $win-Limit; frühere Schritte gekürzt: $before → $after Tokens" },
            autoReviewDefaultSafe = "Von KI-Prüfung als risikoarm eingestuft",
            autoReviewDefaultCaution = "Mögliches Risiko erkannt; manuelle Bestätigung erforderlich",
            autoReviewHardGuardrail = { detail -> "Hochrisiko-Schutzregel ausgelöst ($detail); manuelle Bestätigung erforderlich" },
            autoReviewOversized = "Befehl oder Parameter zu lang für vollständige KI-Prüfung; manuelle Bestätigung erforderlich",
            autoReviewFallback = { err -> "KI-Prüfung nicht verfügbar ($err); manuelle Bestätigung erforderlich" },
        )
    }
}

internal object AgentToolLocalizer {

    fun titleFor(tool: DsmTool, lang: AppLanguage): String {
        val eff = resolveAgentLanguage(lang)
        if (eff == AppLanguage.ZH_HANS) return tool.displayTitle
        return when (eff) {
            AppLanguage.ZH_HANT -> zhHantTitles[tool.name]
            AppLanguage.EN -> enTitles[tool.name]
            AppLanguage.ES -> esTitles[tool.name]
            AppLanguage.DE -> deTitles[tool.name]
            else -> null
        } ?: tool.displayTitle
    }

    fun summaryFor(tool: DsmTool, args: JsonObject, lang: AppLanguage): String {
        val eff = resolveAgentLanguage(lang)
        if (eff == AppLanguage.ZH_HANS) return tool.summaryFor(args)

        val title = titleFor(tool, eff)
        val detail = when (tool.name) {
            "wait_seconds" -> {
                val sec = args.intOr("seconds", 0)
                val reason = args.str("reason")
                if (reason.isNotBlank()) "${sec}s ($reason)" else "${sec}s"
            }
            "get_container_logs" -> args.str("name").ifBlank { args.str("container_name") }.takeIf { it.isNotBlank() }?.let {
                "$it (${args.intOr("limit", 60)})"
            }
            "get_container_detail" -> args.str("name").ifBlank { args.str("container_name") }
            "create_container" -> "${args.str("name")} (${args.str("image")})".trim()
            "control_container" -> "${args.str("action").lowercase()} ${args.str("name").ifBlank { args.str("container_name") }}".trim()
            "get_compose_project", "update_compose_project" -> args.str("project_id")
            "create_compose_project" -> "${args.str("name")} (${args.str("share_path")})".trim()
            "control_compose_project" -> "${args.str("action").lowercase()} ${args.str("project_id")}".trim()
            "manage_docker_image" -> {
                val action = args.str("action").lowercase()
                if (action == "prune") {
                    "prune"
                } else {
                    "$action ${formatImageDisplayRef(args.str("repository"), args.str("tag"))}".trim()
                }
            }
            "check_docker_image_updates" -> if (args.boolOrNull("include_pinned") == true) "all tags" else ""
            "update_docker_image" -> formatImageDisplayRef(args.str("repository"), args.str("tag"))
            "exec_container_shell" -> args.str("container_name")
            "exec_host_shell" -> ""
            "list_files" -> args.str("path").ifBlank { "/" }
            "search_files" -> "${args.str("folder_path")} · ${args.str("pattern")}".trim()
            "view_nas_image" -> args.str("path")
            "read_text_file" -> {
                val path = args.str("path")
                val start = args.intOrNull("start_line")
                val end = args.intOrNull("end_line")
                when {
                    start != null && end != null -> "$path (L$start-$end)"
                    start != null -> "$path (L$start+)"
                    end != null -> "$path (L1-$end)"
                    else -> path
                }
            }
            "edit_text_file", "delete_file" -> args.str("path")
            "write_text_file" -> "${args.str("dest_folder_path").trimEnd('/')}/${args.str("filename")}"
            "create_folder" -> "${args.str("parent_path").trimEnd('/')}/${args.str("name")}"
            "rename_file" -> "${args.str("path")} → ${args.str("new_name")}"
            "copy_or_move_files" -> "${args.str("action").lowercase()} (${args.strList("paths").size}) → ${args.str("dest_folder_path")}".trim()
            "manage_archive" -> when (args.str("action").lowercase()) {
                "compress" -> "compress → ${args.str("dest_file_path")}"
                "extract" -> "extract ${args.str("archive_path")} → ${args.str("dest_folder_path")}"
                else -> args.str("action")
            }
            "empty_recycle_bin" -> args.str("share_path")
            "list_system_processes" -> "${args.str("sort_by").ifBlank { "cpu" }} (${args.intOr("limit", 25).coerceIn(1, 100)})"
            "list_photo_albums" -> args.str("system_category").lowercase()
            "list_photo_folders" -> {
                val sp = args.str("space").ifBlank { "personal" }
                val pid = args.longOrNull("parent_id")
                if (pid != null) "$sp #$pid" else sp
            }
            "list_photos" -> {
                val sys = args.str("system_album")
                val aid = args.longOrNull("album_id")
                val fid = args.longOrNull("folder_id")
                when {
                    sys.isNotBlank() -> sys
                    aid != null -> "album #$aid"
                    fid != null -> "folder #$fid"
                    else -> args.str("space").ifBlank { "personal" }
                }
            }
            "search_photos" -> "${args.str("keyword")} (${args.str("space").ifBlank { "personal" }})"
            "manage_photo_album" -> when (args.str("action").lowercase()) {
                "create" -> "create ${args.str("name")}".trim()
                "add_items" -> "add → #${args.longOrNull("album_id") ?: "?"}"
                else -> args.str("action")
            }
            "get_photo_detail" -> "#${args.longOrNull("photo_id") ?: "?"} (${args.str("space").ifBlank { "personal" }})"
            "view_photo" -> "#${args.longOrNull("photo_id") ?: "?"} (${args.str("space").ifBlank { "personal" }}, ${args.str("quality").ifBlank { "standard" }})"
            "delete_photo" -> {
                val id = args.longOrNull("photo_id") ?: "?"
                val fn = args.str("filename")
                val sp = args.str("space").ifBlank { "personal" }
                if (fn.isNotBlank()) "$fn (#$id, $sp)" else "#$id ($sp)"
            }
            "manage_sharing_link" -> {
                val act = args.str("action").lowercase()
                val target = if (act == "delete") args.str("link_id") else args.str("path")
                "$act $target".trim()
            }
            "control_package" -> "${args.str("action").lowercase()} ${args.str("package_id")}".trim()
            "get_system_logs" -> {
                val limit = args.intOr("limit", 50).coerceIn(1, 200)
                val lvl = args.str("level")
                if (lvl.isNotBlank()) "$lvl ($limit)" else "$limit"
            }
            "control_scheduled_task" -> "${args.str("action").lowercase()} #${args.intOrNull("task_id") ?: "?"}"
            "get_control_panel_info" -> args.str("section").lowercase().takeIf { it.isNotBlank() && it != "all" }.orEmpty()
            "update_ssh_settings" -> {
                val en = args.boolOrNull("enabled") == true
                val port = args.intOrNull("port")?.let { ":$it" }.orEmpty()
                if (en) "SSH ON$port" else "SSH OFF"
            }
            "control_vmm_guest" -> "${args.str("action").lowercase()} ${args.str("guest_id")}".trim()
            "create_download_task" -> args.str("uri").take(50)
            "control_download_task" -> "${args.str("action").lowercase()} ${args.str("task_id")}".trim()
            else -> ""
        }.orEmpty().trim()

        return if (detail.isNotBlank()) "$title · $detail" else title
    }

    private val zhHantTitles = mapOf(
        "wait_seconds" to "等待指定時間",
        "get_nas_overview" to "查詢 NAS 概覽與儲存狀態",
        "list_system_processes" to "查詢系統行程",
        "list_containers" to "列出 Docker 容器",
        "get_container_logs" to "檢視容器日誌",
        "get_container_detail" to "檢視容器詳細設定",
        "create_container" to "建立 Docker 容器",
        "control_container" to "控制 Docker 容器",
        "list_compose_projects" to "列出 Compose 專案",
        "get_compose_project" to "讀取 Compose 專案設定",
        "create_compose_project" to "建立並部署 Compose 專案",
        "update_compose_project" to "更新 Compose 專案設定",
        "control_compose_project" to "控制 Compose 專案",
        "list_docker_images" to "列出 Docker 映像檔",
        "check_docker_image_updates" to "檢查 Docker 映像檔更新",
        "update_docker_image" to "一鍵更新 Docker 映像檔並重建",
        "manage_docker_image" to "管理 Docker 映像檔",
        "exec_container_shell" to "容器內執行 Shell 指令",
        "exec_host_shell" to "NAS 主機執行指令",
        "list_files" to "瀏覽 NAS 目錄",
        "search_files" to "遞迴搜尋 NAS 檔案",
        "view_nas_image" to "檢視 NAS 圖片檔案",
        "read_text_file" to "讀取 NAS 文字檔",
        "edit_text_file" to "局部編輯 NAS 文字檔",
        "write_text_file" to "寫入 NAS 文字檔",
        "create_folder" to "新增資料夾",
        "rename_file" to "重新命名檔案/資料夾",
        "copy_or_move_files" to "複製/移動 NAS 檔案",
        "manage_archive" to "壓縮/解壓縮 NAS 檔案",
        "delete_file" to "刪除檔案/資料夾",
        "empty_recycle_bin" to "清空共用資料夾資源回收筒",
        "list_sharing_links" to "列出檔案分享連結",
        "manage_sharing_link" to "管理檔案分享連結",
        "get_storage_health" to "查詢儲存空間與硬碟健康",
        "list_packages" to "列出已安裝套件",
        "control_package" to "控制/升級 DSM 套件",
        "get_system_logs" to "查詢系統日誌",
        "list_scheduled_tasks" to "列出排程任務",
        "control_scheduled_task" to "控制排程任務",
        "get_control_panel_info" to "查詢控制台資訊",
        "clear_dsm_notifications" to "清空 DSM 系統通知",
        "update_ssh_settings" to "修改 SSH / Telnet 設定",
        "list_vmm_guests" to "列出 VMM 虛擬機",
        "control_vmm_guest" to "控制 VMM 虛擬機",
        "list_download_tasks" to "列出 Download Station 任務",
        "create_download_task" to "新增下載任務",
        "control_download_task" to "控制下載任務",
        "list_photo_albums" to "列出相簿與分類",
        "list_photo_folders" to "列出相簿資料夾",
        "list_photos" to "列出相片與影片",
        "search_photos" to "搜尋相簿相片/影片",
        "manage_photo_album" to "管理相簿（新增/加入相片）",
        "get_photo_detail" to "查詢相片詳細資訊",
        "view_photo" to "檢視相片畫面",
        "delete_photo" to "刪除相片/影片",
    )

    private val enTitles = mapOf(
        "wait_seconds" to "Wait",
        "get_nas_overview" to "Inspect NAS Overview & Storage",
        "list_system_processes" to "List System Processes",
        "list_containers" to "List Docker Containers",
        "get_container_logs" to "Read Container Logs",
        "get_container_detail" to "Inspect Container Details",
        "create_container" to "Create Docker Container",
        "control_container" to "Control Docker Container",
        "list_compose_projects" to "List Compose Projects",
        "get_compose_project" to "Read Compose YAML",
        "create_compose_project" to "Create Compose Project",
        "update_compose_project" to "Update Compose YAML",
        "control_compose_project" to "Control Compose Project",
        "list_docker_images" to "List Docker Images",
        "check_docker_image_updates" to "Check Docker Image Updates",
        "update_docker_image" to "Update Docker Image & Rebuild",
        "manage_docker_image" to "Manage Docker Image",
        "exec_container_shell" to "Run Container Shell Command",
        "exec_host_shell" to "Run NAS Host Command",
        "list_files" to "Browse NAS Directory",
        "search_files" to "Search NAS Files",
        "view_nas_image" to "Inspect NAS Image File",
        "read_text_file" to "Read NAS Text File",
        "edit_text_file" to "Edit NAS Text File",
        "write_text_file" to "Write NAS Text File",
        "create_folder" to "Create Folder",
        "rename_file" to "Rename File / Folder",
        "copy_or_move_files" to "Copy / Move NAS Files",
        "manage_archive" to "Compress / Extract Archive",
        "delete_file" to "Delete File / Folder",
        "empty_recycle_bin" to "Empty Recycle Bin",
        "list_sharing_links" to "List Sharing Links",
        "manage_sharing_link" to "Manage Sharing Link",
        "get_storage_health" to "Inspect Storage & Disk SMART",
        "list_packages" to "List Installed Packages",
        "control_package" to "Control / Upgrade DSM Package",
        "get_system_logs" to "Query DSM System Logs",
        "list_scheduled_tasks" to "List Scheduled Tasks",
        "control_scheduled_task" to "Control Scheduled Task",
        "get_control_panel_info" to "Query Control Panel Info",
        "clear_dsm_notifications" to "Clear DSM Notifications",
        "update_ssh_settings" to "Update SSH / Telnet Settings",
        "list_vmm_guests" to "List VMM Virtual Machines",
        "control_vmm_guest" to "Control VMM Virtual Machine",
        "list_download_tasks" to "List Download Tasks",
        "create_download_task" to "Create Download Task",
        "control_download_task" to "Control Download Task",
        "list_photo_albums" to "List Photo Albums & Categories",
        "list_photo_folders" to "List Photo Folders",
        "list_photos" to "List Photos & Videos",
        "search_photos" to "Search Photos & Videos",
        "manage_photo_album" to "Manage Photo Album",
        "get_photo_detail" to "Inspect Photo Details & EXIF",
        "view_photo" to "Inspect Photo Image",
        "delete_photo" to "Delete Photo / Video",
    )

    private val esTitles = mapOf(
        "wait_seconds" to "Esperar",
        "get_nas_overview" to "Consultar estado del NAS",
        "list_system_processes" to "Listar procesos del sistema",
        "list_containers" to "Listar contenedores Docker",
        "get_container_logs" to "Ver registros del contenedor",
        "get_container_detail" to "Detalles del contenedor",
        "create_container" to "Crear contenedor Docker",
        "control_container" to "Controlar contenedor Docker",
        "list_compose_projects" to "Listar proyectos Compose",
        "get_compose_project" to "Leer YAML de Compose",
        "create_compose_project" to "Crear proyecto Compose",
        "update_compose_project" to "Actualizar YAML de Compose",
        "control_compose_project" to "Controlar proyecto Compose",
        "list_docker_images" to "Listar imágenes Docker",
        "check_docker_image_updates" to "Comprobar actualizaciones de imágenes",
        "update_docker_image" to "Actualizar imagen Docker y reconstruir",
        "manage_docker_image" to "Gestionar imagen Docker",
        "exec_container_shell" to "Ejecutar comando Shell en contenedor",
        "exec_host_shell" to "Ejecutar comando en el host NAS",
        "list_files" to "Explorar directorio NAS",
        "search_files" to "Buscar archivos en NAS",
        "view_nas_image" to "Ver imagen en NAS",
        "read_text_file" to "Leer archivo de texto NAS",
        "edit_text_file" to "Editar archivo de texto NAS",
        "write_text_file" to "Escribir archivo de texto NAS",
        "create_folder" to "Crear carpeta",
        "rename_file" to "Renombrar archivo / carpeta",
        "copy_or_move_files" to "Copiar / mover archivos NAS",
        "manage_archive" to "Comprimir / descomprimir archivo",
        "delete_file" to "Eliminar archivo / carpeta",
        "empty_recycle_bin" to "Vaciar papelera de reciclaje",
        "list_sharing_links" to "Listar enlaces compartidos",
        "manage_sharing_link" to "Gestionar enlace compartido",
        "get_storage_health" to "Salud de almacenamiento y discos",
        "list_packages" to "Listar paquetes instalados",
        "control_package" to "Controlar / actualizar paquete DSM",
        "get_system_logs" to "Consultar registros del sistema",
        "list_scheduled_tasks" to "Listar tareas programadas",
        "control_scheduled_task" to "Controlar tarea programada",
        "get_control_panel_info" to "Consultar Panel de control",
        "clear_dsm_notifications" to "Limpiar notificaciones DSM",
        "update_ssh_settings" to "Modificar configuración SSH / Telnet",
        "list_vmm_guests" to "Listar máquinas virtuales VMM",
        "control_vmm_guest" to "Controlar máquina virtual VMM",
        "list_download_tasks" to "Listar descargas",
        "create_download_task" to "Crear tarea de descarga",
        "control_download_task" to "Controlar tarea de descarga",
        "list_photo_albums" to "Listar álbumes y categorías",
        "list_photo_folders" to "Listar carpetas de fotos",
        "list_photos" to "Listar fotos y vídeos",
        "search_photos" to "Buscar fotos y vídeos",
        "manage_photo_album" to "Gestionar álbum de fotos",
        "get_photo_detail" to "Ver detalles y EXIF de foto",
        "view_photo" to "Ver imagen de foto",
        "delete_photo" to "Eliminar foto / vídeo",
    )

    private val deTitles = mapOf(
        "wait_seconds" to "Warten",
        "get_nas_overview" to "NAS-Übersicht & Speicher prüfen",
        "list_system_processes" to "Systemprozesse auflisten",
        "list_containers" to "Docker-Container auflisten",
        "get_container_logs" to "Container-Logs lesen",
        "get_container_detail" to "Container-Details prüfen",
        "create_container" to "Docker-Container erstellen",
        "control_container" to "Docker-Container steuern",
        "list_compose_projects" to "Compose-Projekte auflisten",
        "get_compose_project" to "Compose-YAML lesen",
        "create_compose_project" to "Compose-Projekt erstellen",
        "update_compose_project" to "Compose-YAML aktualisieren",
        "control_compose_project" to "Compose-Projekt steuern",
        "list_docker_images" to "Docker-Images auflisten",
        "check_docker_image_updates" to "Docker-Image-Updates prüfen",
        "update_docker_image" to "Docker-Image aktualisieren & neu erstellen",
        "manage_docker_image" to "Docker-Image verwalten",
        "exec_container_shell" to "Shell-Befehl im Container ausführen",
        "exec_host_shell" to "Befehl auf dem NAS-Host ausführen",
        "list_files" to "NAS-Verzeichnis durchsuchen",
        "search_files" to "NAS-Dateien rekursiv suchen",
        "view_nas_image" to "NAS-Bilddatei ansehen",
        "read_text_file" to "NAS-Textdatei lesen",
        "edit_text_file" to "NAS-Textdatei teilweise bearbeiten",
        "write_text_file" to "NAS-Textdatei schreiben",
        "create_folder" to "Ordner erstellen",
        "rename_file" to "Datei / Ordner umbenennen",
        "copy_or_move_files" to "NAS-Dateien kopieren / verschieben",
        "manage_archive" to "Archiv komprimieren / entpacken",
        "delete_file" to "Datei / Ordner löschen",
        "empty_recycle_bin" to "Papierkorb leeren",
        "list_sharing_links" to "Freigabelinks auflisten",
        "manage_sharing_link" to "Freigabelink verwalten",
        "get_storage_health" to "Speicher- & Festplatten-SMART prüfen",
        "list_packages" to "Installierte Pakete auflisten",
        "control_package" to "DSM-Paket steuern / aktualisieren",
        "get_system_logs" to "DSM-Systemprotokolle abrufen",
        "list_scheduled_tasks" to "Geplante Aufgaben auflisten",
        "control_scheduled_task" to "Geplante Aufgabe steuern",
        "get_control_panel_info" to "Systemsteuerung abfragen",
        "clear_dsm_notifications" to "DSM-Benachrichtigungen leeren",
        "update_ssh_settings" to "SSH- / Telnet-Einstellungen ändern",
        "list_vmm_guests" to "VMM-VMs auflisten",
        "control_vmm_guest" to "VMM-VM steuern",
        "list_download_tasks" to "Download-Aufgaben auflisten",
        "create_download_task" to "Download-Aufgabe erstellen",
        "control_download_task" to "Download-Aufgabe steuern",
        "list_photo_albums" to "Fotoalben & Kategorien auflisten",
        "list_photo_folders" to "Fotoordner auflisten",
        "list_photos" to "Fotos & Videos auflisten",
        "search_photos" to "Fotos & Videos suchen",
        "manage_photo_album" to "Fotoalbum verwalten",
        "get_photo_detail" to "Foto-Details & EXIF abrufen",
        "view_photo" to "Fotobild ansehen",
        "delete_photo" to "Foto / Video löschen",
    )
}
