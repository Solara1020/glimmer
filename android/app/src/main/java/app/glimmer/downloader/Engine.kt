package app.glimmer.downloader

import android.content.Context
import com.chaquo.python.Python
import com.chaquo.python.android.AndroidPlatform
import org.json.JSONObject
import java.io.File

/**
 * Python 引擎入口（MIT）。
 * 自写薄桥：解析 / 下载 / 轮询进度都走 chaquopy 调 `engine` 模块（见 src/main/python/engine/ytdlp_engine.py）。
 * 不用 Python 回调 Java（改为 Kotlin 轮询 task_status），跨版本更稳。
 */
internal object Engine {
    @Volatile
    private var started = false

    @Synchronized
    fun ensure(ctx: Context) {
        if (started) return
        if (!Python.isStarted()) Python.start(AndroidPlatform(ctx.applicationContext))
        started = true
    }

    private fun mod(ctx: Context) = Python.getInstance().getModule("engine")

    /** 内置 yt-dlp 版本号；失败返回空串，不抛异常 */
    fun ytdlpVersion(ctx: Context): String = runCatching {
        ensure(ctx)
        mod(ctx).callAttr("ytdlp_version").toString()
    }.getOrDefault("")

    /** 解析链接 → JSON：{ok:true,title,platform,quality,size,...} 或 {ok:false,error} */
    fun parse(ctx: Context, url: String): String = runCatching {
        ensure(ctx)
        mod(ctx).callAttr("parse_json", url).toString()
    }.getOrElse { e ->
        JSONObject().put("ok", false).put("error", "解析引擎出错：" + (e.message ?: "未知错误")).toString()
    }

    fun startDownload(ctx: Context, taskId: String, url: String, audioOnly: Boolean, outDir: String, ffmpegPath: String) {
        ensure(ctx)
        mod(ctx).callAttr(
            "start_download", taskId, url,
            JSONObject().put("audio_only", audioOnly).toString(), outDir, ffmpegPath,
        )
    }

    fun status(ctx: Context, taskId: String): String = runCatching {
        ensure(ctx)
        mod(ctx).callAttr("task_status", taskId).toString()
    }.getOrDefault("{}")

    fun cancel(ctx: Context, taskId: String) {
        runCatching { ensure(ctx); mod(ctx).callAttr("cancel", taskId) }
    }

    fun cleanup(ctx: Context, taskId: String) {
        runCatching { ensure(ctx); mod(ctx).callAttr("cleanup", taskId) }
    }

    /** 导出音频：FFmpeg 原样取音轨（不重新编码）。src/dst 为本地文件路径 */
    fun exportAudio(ctx: Context, src: String, dst: String, ffmpegPath: String): Boolean = runCatching {
        ensure(ctx)
        mod(ctx).callAttr("export_audio", src, dst, ffmpegPath).toBoolean()
    }.getOrDefault(false)

    /** FFmpeg 可执行文件（LGPL-2.1+ 独立可执行，只做换封装/合并）；yt-dlp 的 ffmpeg_location 可以直接传文件路径 */
    fun ffmpegPath(ctx: Context): String = File(ctx.applicationInfo.nativeLibraryDir, "libffmpeg.so").absolutePath
}
