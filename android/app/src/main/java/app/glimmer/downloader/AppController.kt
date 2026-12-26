package app.glimmer.downloader

import android.app.Application
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.glimmer.downloader.ui.theme.GlimmerThemes
import app.glimmer.downloader.ui.theme.PHOTO_PALETTE_ID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.util.UUID

enum class TaskState { QUEUED, PARSING, DOWNLOADING, DONE, ERROR, CANCELLED }

/** 一个下载任务（解析 → 下载 → 保存；状态都是 Compose state，界面自动刷新）。 */
class DlTask(val id: String, val url: String, val audioOnly: Boolean) {
    var title by mutableStateOf("")
    var platform by mutableStateOf("")
    var quality by mutableStateOf("")
    var state by mutableStateOf(TaskState.QUEUED)
    var progress by mutableStateOf(0f)
    var speed by mutableStateOf(0.0)
    var eta by mutableStateOf(0)
    var downloaded by mutableStateOf(0L)
    var total by mutableStateOf(0L)
    var phase by mutableStateOf("")          // Python 原始状态：downloading / processing
    var error by mutableStateOf("")
    var uri by mutableStateOf("")
    var size by mutableStateOf(0L)
    var savedKind by mutableStateOf("")      // video / audio / image / file
    val createdAt = System.currentTimeMillis()
}

internal fun clipboardText(ctx: Context): String {
    val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    return cm.primaryClip?.getItemAt(0)?.coerceToText(ctx)?.toString().orEmpty()
}

/**
 * 全局控制器（应用级单例，MIT 自写）：
 *  - 下载队列：submit → 自动解析 → 自动最高画质下载 → 合并 → 发布到 MediaStore → 存历史
 *  - 设置（SharedPreferences）：深浅模式 / 主题配色 / 称呼
 *  - 剪贴板链接提示、收藏/删除/打开/分享
 */
object AppController {
    private lateinit var app: Application
    private lateinit var db: LibraryDb
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var initialized = false

    val tasks = mutableStateListOf<DlTask>()
    val history = mutableStateListOf<HistoryItem>()
    var ytdlpVersion by mutableStateOf("")
    var homeVisible = false

    // 欢迎引导 / 顶部小提示 / 回首页请求 / 导出互斥
    var showOnboarding by mutableStateOf(false)
        private set
    var banner by mutableStateOf("")
        private set
    private var bannerJob: Job? = null
    var homeTick by mutableIntStateOf(0)
        private set
    var settingsTick by mutableIntStateOf(0)
        private set
    var exportBusy by mutableStateOf("")
        private set

    // 内置播放器 / 画中画
    var nowPlaying by mutableStateOf<PlayItem?>(null)
        private set
    var pipMode by mutableStateOf(false)

    // 检查更新：手动 + 自动（启动后延迟 4s，每天最多一次；有新版弹轻提示）
    var appVersionName by mutableStateOf("")
        private set
    var appVersionCode by mutableIntStateOf(0)
        private set
    var autoCheckUpdate by mutableStateOf(true)
        private set
    var lastUpdateCheck by mutableLongStateOf(0L)
        private set
    var updateChecking by mutableStateOf(false)
        private set
    var updateAvailable by mutableStateOf<Updater.Info?>(null)
        private set
    private var ignoredUpdateCode = 0
    private var autoCheckStarted = false

    // 照片主题：已应用的 + 等待裁切的 + 读图/处理中
    var photoTheme by mutableStateOf<PhotoTheme?>(null)
        private set
    var pendingCrop by mutableStateOf<PhotoCropRequest?>(null)
        private set
    var photoBusy by mutableStateOf(false)
        private set

    // 设置
    var themeMode by mutableStateOf("system")      // system / light / dark
        private set
    var palette by mutableStateOf("soda")          // soda / mint / sky / grape / peach / lemon
        private set
    var nickname by mutableStateOf("")
        private set
    var clockTick by mutableStateOf(0)             // onResume +1：刷新时段问候与暖心句
        private set

    // 剪贴板提示
    var clipboardHint by mutableStateOf("")
        private set
    private var clipboardHidden = ""
    private var lastClipRead = 0L

    const val REPO_URL = "https://github.com/Solara1020/glimmer"

    fun init(application: Application) {
        if (initialized) return
        initialized = true
        app = application
        db = LibraryDb(application)
        AiController.init(application)
        val p = app.getSharedPreferences("settings", Context.MODE_PRIVATE)
        photoTheme = runCatching { PhotoThemeStore.load(app) }.getOrNull()
        themeMode = p.getString("theme_mode", "system")?.takeIf { it == "system" || it == "light" || it == "dark" } ?: "system"
        palette = p.getString("palette", "soda")?.takeIf {
            (it == PHOTO_PALETTE_ID && photoTheme != null) || GlimmerThemes.exists(it)
        } ?: "soda"
        nickname = p.getString("nickname", "") ?: ""
        showOnboarding = !p.getBoolean("onboarded", false)
        autoCheckUpdate = p.getBoolean("auto_check_update", true)
        lastUpdateCheck = p.getLong("last_update_check", 0L)
        ignoredUpdateCode = p.getInt("ignored_update_code", 0)
        runCatching {
            val pi = app.packageManager.getPackageInfo(app.packageName, 0)
            appVersionName = pi.versionName ?: ""
            appVersionCode = if (Build.VERSION.SDK_INT >= 28) pi.longVersionCode.toInt() else @Suppress("DEPRECATION") pi.versionCode
        }
        scope.launch {
            val v = withContext(Dispatchers.IO) { Engine.ytdlpVersion(app) }
            ytdlpVersion = v
            reloadHistoryNow()
        }
        // 自动检查更新：启动 4 秒后静默查一次（每天最多一次），不阻塞启动
        if (!autoCheckStarted) {
            autoCheckStarted = true
            scope.launch {
                delay(4000)
                if (Updater.shouldAutoCheck(autoCheckUpdate, System.currentTimeMillis(), lastUpdateCheck)) {
                    runUpdateCheck(manual = false)
                }
            }
        }
    }

    // ---------------------------------------------------------------- 检查更新（自动 + 手动）

    fun updateAutoCheckUpdate(on: Boolean) {
        autoCheckUpdate = on
        app.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().putBoolean("auto_check_update", on).apply()
        if (on) {
            scope.launch {
                delay(1200)
                if (Updater.shouldAutoCheck(autoCheckUpdate, System.currentTimeMillis(), lastUpdateCheck)) {
                    runUpdateCheck(manual = false)
                }
            }
        }
    }

    /**
     * 检查更新。manual=true（设置里点「检查更新」）时：失败横幅 / 已是最新横幅 / 始终弹新版窗；
     * manual=false（自动）时：只在发现比当前新且没被忽略的版本时弹窗，其余静默。
     */
    fun runUpdateCheck(manual: Boolean) {
        if (updateChecking || !initialized) return
        updateChecking = true
        scope.launch {
            val info = runCatching { Updater.fetchLatest(appVersionCode) }.getOrNull()
            val now = System.currentTimeMillis()
            lastUpdateCheck = now
            app.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().putLong("last_update_check", now).apply()
            updateChecking = false
            if (info == null) {
                if (manual) notify(app.getString(R.string.update_failed))
                return@launch
            }
            if (Updater.shouldPrompt(info, appVersionCode, manual, ignoredUpdateCode)) {
                updateAvailable = info
            } else if (manual) {
                notify(app.getString(R.string.update_latest))
            }
        }
    }

    /** 弹窗「稍后再说」：关掉本次提示；24 小时后的下次自动检查仍会检查 */
    fun dismissUpdatePrompt() {
        updateAvailable = null
    }

    /** 「跳过此版本，不再自动提醒」：自动检查不再为该版本弹窗（手动检查仍会显示；更新的版本照常提醒） */
    fun skipUpdateVersion() {
        val v = updateAvailable?.versionCode ?: return
        ignoredUpdateCode = v
        app.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().putInt("ignored_update_code", v).apply()
        updateAvailable = null
    }

    /** 立即下载：打开镜像 APK 直链（浏览器下载，用户自己确认安装） */
    fun downloadUpdate(info: Updater.Info) {
        updateAvailable = null
        openUrl(app, Updater.apkUrl(info))
    }

    // ---------------------------------------------------------------- 设置

    fun updateThemeMode(mode: String) {
        themeMode = mode
        app.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().putString("theme_mode", mode).apply()
    }

    fun updatePalette(id: String) {
        if (id == PHOTO_PALETTE_ID) {
            if (photoTheme == null) return
        } else if (!GlimmerThemes.exists(id)) {
            return
        }
        palette = id
        app.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().putString("palette", id).apply()
    }

    fun updateNickname(name: String) {
        nickname = name.trim().take(12)
        app.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().putString("nickname", nickname).apply()
    }

    fun refreshClock() { clockTick++ }

    // ---------------------------------------------------------------- 引导 / 小提示 / 分享 / 导出

    fun finishOnboarding() {
        showOnboarding = false
        app.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().putBoolean("onboarded", true).apply()
    }

    fun replayOnboarding() { showOnboarding = true }

    /** 顶部小提示：3 秒后自动消失 */
    fun notify(msg: String) {
        banner = msg
        bannerJob?.cancel()
        bannerJob = scope.launch {
            delay(3200)
            if (banner == msg) banner = ""
        }
    }

    fun requestHome() { homeTick++ }

    fun requestSettings() { settingsTick++ }

    /** 给工具层（小拾）用的 Application Context */
    internal fun appContext(): Context = app

    fun shareApp(ctx: Context) {
        val text = ctx.getString(R.string.share_app_text, REPO_URL)
        runCatching {
            ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null))
        }
    }

    fun openRepo(ctx: Context) = openUrl(ctx, REPO_URL)

    /** 用浏览器打开链接；没有浏览器时给个提示 */
    fun openUrl(ctx: Context, url: String) {
        runCatching {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { notify(app.getString(R.string.banner_no_browser)) }
    }

    /** 导出音频（FFmpeg 原样取音轨 → Music/Glimmer） */
    fun exportAudio(item: HistoryItem) {
        if (exportBusy.isNotEmpty()) { notify(app.getString(R.string.banner_busy)); return }
        exportBusy = "audio"
        notify(app.getString(R.string.banner_exporting_audio))
        scope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { AudioExport.export(app, item) }.getOrDefault(false) }
            exportBusy = ""
            if (ok) notify(app.getString(R.string.banner_exported_audio))
            else notify(app.getString(R.string.banner_export_failed))
        }
    }

    /** 导出关键帧 9 张（相册 Glimmer/Keyframes） */
    fun exportKeyframes(item: HistoryItem) {
        if (exportBusy.isNotEmpty()) { notify(app.getString(R.string.banner_busy)); return }
        exportBusy = "frames"
        notify(app.getString(R.string.banner_exporting_frames))
        scope.launch {
            val n = withContext(Dispatchers.IO) { runCatching { Keyframes.export(app, item) }.getOrDefault(0) }
            exportBusy = ""
            if (n > 0) notify(app.getString(R.string.banner_exported_frames, n))
            else notify(app.getString(R.string.banner_export_failed))
        }
    }

    fun reparse(item: HistoryItem) {
        if (item.url.isBlank()) { notify(app.getString(R.string.banner_no_url)); return }
        submit(item.url)
        requestHome()
    }

    /** 供小拾工具层等待结果的导出（不弹横幅）；有别的导出在跑返回 false / -1 */
    internal suspend fun exportAudioAwait(item: HistoryItem): Boolean {
        if (exportBusy.isNotEmpty()) return false
        exportBusy = "audio"
        return try {
            withContext(Dispatchers.IO) { runCatching { AudioExport.export(app, item) }.getOrDefault(false) }
        } finally {
            exportBusy = ""
        }
    }

    internal suspend fun exportKeyframesAwait(item: HistoryItem): Int {
        if (exportBusy.isNotEmpty()) return -1
        exportBusy = "frames"
        return try {
            withContext(Dispatchers.IO) { runCatching { Keyframes.export(app, item) }.getOrDefault(0) }
        } finally {
            exportBusy = ""
        }
    }

    // ---------------------------------------------------------------- 照片主题

    /** 相册选好照片后调用：读图（IO）→ 进入手动裁切步骤（aspect = 裁切框宽高比） */
    fun beginPhotoPick(uri: Uri, aspect: Float) {
        if (pendingCrop != null || photoBusy) return
        photoBusy = true
        scope.launch {
            val bmp = withContext(Dispatchers.IO) { runCatching { PhotoThemeStore.loadBitmap(app, uri) }.getOrNull() }
            photoBusy = false
            if (bmp == null) {
                notify(app.getString(R.string.photo_load_failed))
                return@launch
            }
            pendingCrop = PhotoCropRequest(UUID.randomUUID().toString().take(8), bmp, aspect)
        }
    }

    fun cancelPhotoCrop() { pendingCrop = null }

    /** 裁切完成：裁剪 → 取色 → 生成模糊背景 → 应用为当前主题 */
    fun confirmPhotoCrop(rect: RectF) {
        val req = pendingCrop ?: return
        pendingCrop = null
        photoBusy = true
        scope.launch {
            val th = withContext(Dispatchers.IO) {
                runCatching { PhotoThemeStore.createTheme(app, req.bitmap, rect) }.getOrNull()
            }
            photoBusy = false
            if (th == null) {
                notify(app.getString(R.string.photo_theme_failed))
                return@launch
            }
            photoTheme = th
            updatePalette(PHOTO_PALETTE_ID)
            notify(app.getString(R.string.photo_theme_applied))
        }
    }

    /** 移除照片主题：回到默认汽水粉配色，并删掉保存的背景图 */
    fun removePhotoTheme() {
        if (palette == PHOTO_PALETTE_ID) updatePalette("soda")
        photoTheme = null
        pendingCrop = null
        scope.launch(Dispatchers.IO) { runCatching { PhotoThemeStore.clear(app) } }
    }

    // ---------------------------------------------------------------- 内置播放器

    fun playItem(item: PlayItem) {
        pipMode = false
        nowPlaying = item
    }

    /** 文件页点卡片 / 打开：音视频进内置播放器，其它类型仍交给系统 */
    fun openHistory(item: HistoryItem) {
        val kind = item.kind.ifBlank {
            runCatching { app.contentResolver.getType(Uri.parse(item.uri)).orEmpty() }.getOrDefault("")
        }
        val audio = kind == "audio" || kind.startsWith("audio/")
        val video = kind == "video" || kind.startsWith("video/")
        if ((audio || video) && item.uri.isNotBlank()) {
            playItem(PlayItem(item.uri, item.title, item.platform, audio))
        } else {
            openUri(app, item.uri)
        }
    }

    /** 首页任务卡「打开」：音视频进内置播放器，其它类型交给系统 */
    fun openTask(t: DlTask) {
        if (t.uri.isBlank()) return
        val audio = t.audioOnly || t.savedKind == "audio"
        if (audio || t.savedKind == "video") {
            playItem(PlayItem(t.uri, t.title, t.platform, audio))
        } else {
            openUri(app, t.uri)
        }
    }

    fun closePlayer() {
        pipMode = false
        nowPlaying = null
        PlayerHub.stopAndClear()
    }

    /** 重命名：改媒体库 DISPLAY_NAME（保留扩展名）+ 更新本地记录的标题与 uri */
    fun renameHistory(item: HistoryItem, newTitle: String) {
        val clean = MediaStoreSaver.safeName(newTitle)
        if (clean.isBlank() || clean == item.title) return
        scope.launch {
            val newUri = withContext(Dispatchers.IO) {
                runCatching { MediaStoreSaver.rename(app, Uri.parse(item.uri), clean) }.getOrNull()
            }
            if (newUri == null) {
                notify(app.getString(R.string.banner_rename_failed))
                return@launch
            }
            val idx = history.indexOfFirst { it.id == item.id }
            if (idx >= 0) history[idx] = history[idx].copy(title = clean, uri = newUri)
            withContext(Dispatchers.IO) { runCatching { db.updateTitleAndUri(item.id, clean, newUri) } }
            notify(app.getString(R.string.banner_renamed))
        }
    }

    private fun kindLabel(kind: String): String = app.getString(when (kind) {
        "audio" -> R.string.kind_music
        "file" -> R.string.kind_download
        "image" -> R.string.kind_album
        else -> R.string.kind_album
    })

    // ---------------------------------------------------------------- 链接与任务

    fun links(text: String): List<String> = LinkRules.links(text)

    fun submit(raw: String, audioOnly: Boolean = false) {
        val ls = links(raw)
        if (ls.isEmpty()) return
        ls.take(5).forEach { url ->
            tasks.add(0, DlTask(UUID.randomUUID().toString().take(8), url, audioOnly))
        }
        pump()
    }

    fun retry(t: DlTask) {
        if (t.state == TaskState.ERROR || t.state == TaskState.CANCELLED) {
            t.state = TaskState.QUEUED
            t.error = ""; t.progress = 0f; t.speed = 0.0; t.phase = ""
            pump()
        }
    }

    fun removeFinished(t: DlTask) {
        if (t.state == TaskState.DONE || t.state == TaskState.ERROR || t.state == TaskState.CANCELLED) tasks.remove(t)
    }

    fun clearFinished() {
        tasks.removeAll { it.state == TaskState.DONE || it.state == TaskState.ERROR || it.state == TaskState.CANCELLED }
    }

    fun activeTask(): DlTask? = tasks.firstOrNull { it.state == TaskState.PARSING || it.state == TaskState.DOWNLOADING }

    private fun pump() {
        if (activeTask() != null) return
        val next = tasks.lastOrNull { it.state == TaskState.QUEUED } ?: return
        runTask(next)
    }

    private fun runTask(task: DlTask) {
        scope.launch {
            task.state = TaskState.PARSING
            task.error = ""
            task.phase = ""
            DownloadService.start(app)
            val parsed = withContext(Dispatchers.IO) { Engine.parse(app, task.url) }
            if (task.state == TaskState.CANCELLED) { afterTask(); return@launch }
            val o = runCatching { JSONObject(parsed) }.getOrNull()
            if (o == null || !o.optBoolean("ok")) {
                task.state = TaskState.ERROR
                task.error = o?.optString("error")?.ifBlank { null } ?: "解析失败，请重试"
                cleanupTask(task)
                afterTask()
                return@launch
            }
            task.title = o.optString("title")
            task.platform = o.optString("platform")
            task.quality = if (task.audioOnly) "" else o.optString("quality")
            task.total = o.optLong("size", 0L)
            task.state = TaskState.DOWNLOADING
            task.progress = 0.01f
            val outDir = File(app.filesDir, "dl/${task.id}").apply { deleteRecursively(); mkdirs() }
            val started = withContext(Dispatchers.IO) {
                runCatching { Engine.startDownload(app, task.id, task.url, task.audioOnly, outDir.absolutePath, Engine.ffmpegPath(app)) }.isSuccess
            }
            if (!started) {
                task.state = TaskState.ERROR
                task.error = "启动下载引擎失败，请重试"
                cleanupTask(task)
                afterTask()
                return@launch
            }
            while (isActive) {
                delay(350)
                if (task.state == TaskState.CANCELLED) { cleanupTask(task); break }
                val st = runCatching { JSONObject(withContext(Dispatchers.IO) { Engine.status(app, task.id) }) }.getOrNull() ?: JSONObject()
                val s = st.optString("state")
                task.phase = s
                if (st.has("progress")) task.progress = st.optDouble("progress", task.progress.toDouble()).toFloat().coerceIn(0f, 1f)
                if (st.has("speed")) task.speed = st.optDouble("speed", 0.0)
                if (st.has("eta")) task.eta = st.optInt("eta", 0)
                if (st.has("downloaded")) task.downloaded = st.optLong("downloaded", task.downloaded)
                if (st.has("total")) task.total = maxOf(task.total, st.optLong("total", 0L))
                when (s) {
                    "done" -> {
                        val path = st.optString("file")
                        if (st.optString("title").isNotBlank()) task.title = st.optString("title")
                        val file = File(path)
                        val saved = withContext(Dispatchers.IO) {
                            if (file.isFile) MediaStoreSaver.save(app, file, task.title, task.audioOnly) else null
                        }
                        if (saved == null) {
                            task.state = TaskState.ERROR
                            task.error = "保存到相册/下载失败，检查手机剩余空间后再试"
                        } else {
                            task.uri = saved.uri.toString()
                            task.size = saved.size
                            task.savedKind = saved.kind
                            task.progress = 1f
                            task.state = TaskState.DONE
                            val item = withContext(Dispatchers.IO) {
                                runCatching {
                                    db.add(task.title.ifBlank { "视频" }, task.platform, task.quality, task.uri, task.size,
                                        o.optString("webpage_url").ifBlank { task.url }, task.savedKind)
                                }.getOrNull()
                            }
                            if (item != null) history.add(0, item)
                            notify(app.getString(R.string.banner_saved, kindLabel(saved.kind)))
                        }
                        cleanupTask(task)
                        break
                    }
                    "error" -> {
                        task.state = TaskState.ERROR
                        task.error = st.optString("error").ifBlank { "下载失败，请重试" }
                        cleanupTask(task)
                        break
                    }
                    "cancelled" -> {
                        task.state = TaskState.CANCELLED
                        cleanupTask(task)
                        break
                    }
                    "processing" -> { if (task.progress < 0.99f) task.progress = 0.99f }
                }
            }
            afterTask()
        }
    }

    fun cancel(t: DlTask) {
        when (t.state) {
            TaskState.QUEUED -> { t.state = TaskState.CANCELLED; afterTask() }
            TaskState.PARSING -> { t.state = TaskState.CANCELLED }
            TaskState.DOWNLOADING -> {
                t.state = TaskState.CANCELLED
                val id = t.id
                scope.launch(Dispatchers.IO) { runCatching { Engine.cancel(app, id) } }
            }
            else -> Unit
        }
    }

    private fun cleanupTask(t: DlTask) {
        val id = t.id
        scope.launch(Dispatchers.IO) {
            runCatching { Engine.cleanup(app, id) }
            runCatching { File(app.filesDir, "dl/$id").deleteRecursively() }
        }
    }

    private fun afterTask() {
        pump()
        if (activeTask() == null && tasks.none { it.state == TaskState.QUEUED }) DownloadService.stop(app)
    }

    // ---------------------------------------------------------------- 文件库（历史）

    private suspend fun reloadHistoryNow() {
        val list = withContext(Dispatchers.IO) {
            val rows = runCatching { db.all() }.getOrDefault(emptyList())
            // 旧记录没有 kind：按 MIME 补全并写回数据库（只做一次）
            rows.map { item ->
                if (item.kind.isNotBlank()) return@map item
                val mime = runCatching { app.contentResolver.getType(Uri.parse(item.uri)).orEmpty() }.getOrDefault("")
                val k = when {
                    mime.startsWith("audio/") -> "audio"
                    mime.startsWith("video/") -> "video"
                    mime.startsWith("image/") -> "image"
                    else -> "file"
                }
                runCatching { db.setKind(item.id, k) }
                item.copy(kind = k)
            }
        }
        history.clear()
        history.addAll(list)
    }

    fun reloadHistory() {
        if (!initialized) return
        scope.launch { reloadHistoryNow() }
    }

    fun toggleFav(item: HistoryItem) {
        val idx = history.indexOfFirst { it.id == item.id }
        if (idx < 0) return
        val new = item.copy(fav = !item.fav)
        history[idx] = new
        scope.launch(Dispatchers.IO) { runCatching { db.setFav(item.id, new.fav) } }
        notify(app.getString(if (new.fav) R.string.banner_favorited else R.string.banner_unfavorited))
    }

    fun deleteHistory(item: HistoryItem) {
        history.removeAll { it.id == item.id }
        scope.launch(Dispatchers.IO) {
            runCatching { db.delete(item.id) }
            runCatching { app.contentResolver.delete(Uri.parse(item.uri), null, null) }
        }
    }

    fun openUri(ctx: Context, uriStr: String, fallbackMime: String = "video/*") {
        if (uriStr.isBlank()) return
        runCatching {
            val uri = Uri.parse(uriStr)
            val mime = ctx.contentResolver.getType(uri) ?: fallbackMime
            ctx.startActivity(
                Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    fun shareUri(ctx: Context, uriStr: String) {
        if (uriStr.isBlank()) return
        runCatching {
            val uri = Uri.parse(uriStr)
            val mime = ctx.contentResolver.getType(uri) ?: "video/*"
            val send = Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            ctx.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    // ---------------------------------------------------------------- 剪贴板提示

    fun refreshClipboard() {
        if (!homeVisible || !initialized) return
        val now = android.os.SystemClock.elapsedRealtime()
        if (lastClipRead != 0L && now - lastClipRead < 1500) return
        lastClipRead = now
        val text = runCatching { clipboardText(app) }.getOrDefault("").trim()
        clipboardHint = if (text.isEmpty() || text == clipboardHidden || links(text).isEmpty()) "" else text
    }

    fun useClipboardHint() {
        val t = clipboardHint
        clipboardHint = ""
        clipboardHidden = t
        if (t.isNotBlank()) submit(t)
    }

    fun dismissClipboardHint() {
        clipboardHidden = clipboardHint
        clipboardHint = ""
    }
}
