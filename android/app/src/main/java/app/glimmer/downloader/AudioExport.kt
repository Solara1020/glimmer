package app.glimmer.downloader

import android.content.Context
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 导出音频（MIT 自写）：把下载好的视频（或音频文件）里的声音原样取出来，不重新编码，存到「Music/Glimmer」。
 * 流程：content:// → 临时文件 → MediaExtractor 判断音轨类型（AAC→.m4a，MP3→.mp3）→
 *       FFmpeg（LGPL 独立可执行）`-vn -c:a copy` 换封装 → 发布到 MediaStore.Audio → 清理临时文件。
 * 随包 FFmpeg 不带编码器：AAC 不会转码成 MP3，只原样取出。
 */
object AudioExport {
    /** 成功返回 true（已保存到 Music/Glimmer） */
    suspend fun export(ctx: Context, item: HistoryItem): Boolean = withContext(Dispatchers.IO) {
        val work = File(ctx.cacheDir, "export_audio").apply { deleteRecursively(); mkdirs() }
        val src = File(work, "src")
        try {
            val uri = Uri.parse(item.uri)
            ctx.contentResolver.openInputStream(uri)?.use { input ->
                src.outputStream().use { out -> input.copyTo(out, 256 * 1024) }
            } ?: return@withContext false
            val mime = audioMime(src) ?: return@withContext false
            val ext = when {
                mime.contains("mp4a", true) || mime.contains("aac", true) -> "m4a"
                mime.contains("mpeg", true) -> "mp3"
                else -> return@withContext false
            }
            val out = File(work, "out.$ext")
            val ok = Engine.exportAudio(ctx, src.absolutePath, out.absolutePath, Engine.ffmpegPath(ctx))
            if (!ok || !out.isFile || out.length() <= 0L) return@withContext false
            MediaStoreSaver.save(ctx, out, item.title.ifBlank { "音频" }, audioOnly = true) != null
        } catch (e: Exception) {
            false
        } finally {
            runCatching { work.deleteRecursively() }
        }
    }

    private fun audioMime(file: File): String? {
        val ex = MediaExtractor()
        return try {
            ex.setDataSource(file.absolutePath)
            (0 until ex.trackCount).mapNotNull { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME) }
                .firstOrNull { it.startsWith("audio/") }
        } catch (e: Exception) {
            null
        } finally {
            runCatching { ex.release() }
        }
    }
}
