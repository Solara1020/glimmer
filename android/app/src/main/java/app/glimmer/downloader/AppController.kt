package app.glimmer.downloader

import android.app.Application
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.glimmer.downloader.ui.theme.GlimmerThemes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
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

    fun init(application: Application) {
        if (initialized) return
        initialized = true
        app = application
        db = LibraryDb(application)
        val p = app.getSharedPreferences("settings", Context.MODE_PRIVATE)
        themeMode = p.getString("theme_mode", "system")?.takeIf { it == "system" || it == "light" || it == "dark" } ?: "system"
        palette = p.getString("palette", "soda")?.takeIf { GlimmerThemes.exists(it) } ?: "soda"
        nickname = p.getString("nickname", "") ?: ""
        scope.launch {
            val v = withContext(Dispatchers.IO) { Engine.ytdlpVersion(app) }
            ytdlpVersion = v
            reloadHistoryNow()
        }
    }

    // ---------------------------------------------------------------- 设置

    fun updateThemeMode(mode: String) {
        themeMode = mode
        app.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().putString("theme_mode", mode).apply()
    }

    fun updatePalette(id: String) {
        palette = id
        app.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().putString("palette", id).apply()
    }

    fun updateNickname(name: String) {
        nickname = name.trim().take(12)
        app.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().putString("nickname", nickname).apply()
    }

    fun refreshClock() { clockTick++ }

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
                                runCatching { db.add(task.title.ifBlank { "视频" }, task.platform, task.quality, task.uri, task.size) }.getOrNull()
                            }
                            if (item != null) history.add(0, item)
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
        val list = withContext(Dispatchers.IO) { runCatching { db.all() }.getOrDefault(emptyList()) }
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
