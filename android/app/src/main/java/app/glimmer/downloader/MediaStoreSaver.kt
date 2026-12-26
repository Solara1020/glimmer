package app.glimmer.downloader

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 把下载好的暂存文件发布到系统媒体库（Android 10+ 免存储权限）：
 *  - 视频 → 相册/影片「Movies/Glimmer」（MediaStore.Video）
 *  - 音频 → 「Music/Glimmer」（MediaStore.Audio）
 *  - 图片 → 「Pictures/Glimmer」
 *  - 其它 → 「Download/Glimmer」
 * 写入时先 IS_PENDING=1，写完再置 0；失败会删掉半截条目。
 */
internal object MediaStoreSaver {
    class Saved(val uri: Uri, val size: Long, val kind: String)   // kind: video / audio / image / file

    private val VIDEO_EXT = setOf("mp4", "mkv", "webm", "mov", "m4v", "3gp", "flv", "ts", "avi")
    private val AUDIO_EXT = setOf("m4a", "mp3", "aac", "ogg", "opus", "flac", "wav")
    private val IMAGE_EXT = setOf("jpg", "jpeg", "png", "webp", "gif")

    private fun mimeOf(ext: String): String = when (ext) {
        "mp4", "m4v" -> "video/mp4"
        "webm" -> "video/webm"
        "mkv" -> "video/x-matroska"
        "mov" -> "video/quicktime"
        "3gp" -> "video/3gpp"
        "ts" -> "video/mp2t"
        "flv" -> "video/x-flv"
        "m4a" -> "audio/mp4"
        "mp3" -> "audio/mpeg"
        "aac" -> "audio/aac"
        "opus" -> "audio/opus"
        "ogg" -> "audio/ogg"
        "flac" -> "audio/flac"
        "wav" -> "audio/wav"
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        else -> "application/octet-stream"
    }

    suspend fun save(ctx: Context, file: File, title: String, audioOnly: Boolean): Saved? = withContext(Dispatchers.IO) {
        try {
            val ext = file.extension.lowercase().ifEmpty { "mp4" }
            val mime = mimeOf(ext)
            val isAudio = audioOnly || ext in AUDIO_EXT || mime.startsWith("audio/")
            val isVideo = !isAudio && (ext in VIDEO_EXT || mime.startsWith("video/"))
            val isImage = !isAudio && !isVideo && (ext in IMAGE_EXT || mime.startsWith("image/"))
            val (collection, rel) = when {
                isAudio -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI to Environment.DIRECTORY_MUSIC + "/Glimmer"
                isVideo -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI to Environment.DIRECTORY_MOVIES + "/Glimmer"
                isImage -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI to Environment.DIRECTORY_PICTURES + "/Glimmer"
                else -> MediaStore.Downloads.EXTERNAL_CONTENT_URI to Environment.DIRECTORY_DOWNLOADS + "/Glimmer"
            }
            val display = safeName(title.ifBlank { "Glimmer" }) + "." + ext
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, display)
                put(MediaStore.MediaColumns.MIME_TYPE, mime)
                put(MediaStore.MediaColumns.RELATIVE_PATH, rel)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val resolver = ctx.contentResolver
            val uri = resolver.insert(collection, values) ?: return@withContext null
            var written = 0L
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    file.inputStream().use { input ->
                        val buf = ByteArray(256 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            written += n
                        }
                    }
                } ?: error("openOutputStream returned null")
                val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                resolver.update(uri, done, null, null)
            } catch (e: Exception) {
                runCatching { resolver.delete(uri, null, null) }
                return@withContext null
            }
            Saved(uri, written, if (isAudio) "audio" else if (isVideo) "video" else if (isImage) "image" else "file")
        } catch (e: Exception) {
            null
        }
    }

    /** 导出关键帧：JPEG 存到相册 Glimmer/关键帧（Pictures/Glimmer/关键帧）；返回 uri，失败 null */
    suspend fun saveImage(ctx: Context, bmp: Bitmap, displayName: String, relativeDir: String = "Pictures/Glimmer/Keyframes"): Uri? = withContext(Dispatchers.IO) {
        try {
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                put(MediaStore.MediaColumns.RELATIVE_PATH, relativeDir)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val resolver = ctx.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return@withContext null
            try {
                val ok = resolver.openOutputStream(uri)?.use { out -> bmp.compress(Bitmap.CompressFormat.JPEG, 90, out) } ?: false
                if (!ok) error("jpeg compress failed")
                resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
                uri
            } catch (e: Exception) {
                runCatching { resolver.delete(uri, null, null) }
                null
            }
        } catch (e: Exception) {
            null
        }
    }

    fun safeName(s: String): String {
        val t = s.replace(Regex("[\\\\/:*?\"<>|\\r\\n\\t]"), " ").replace(Regex("\\s+"), " ").trim().trim('.').take(80)
        return t.ifEmpty { "Glimmer" }
    }

    /** 重命名后的显示名：保留旧文件名的扩展名；纯逻辑便于单测 */
    fun renamedDisplayName(oldDisplayName: String?, newTitle: String): String {
        val ext = oldDisplayName.orEmpty().substringAfterLast('.', "").trim()
        val base = safeName(newTitle)
        val okExt = ext.isNotEmpty() && ext.length <= 8 && ext.all { it.isLetterOrDigit() }
        return if (okExt) "$base.$ext" else base
    }

    /**
     * 重命名媒体库里的文件：更新 DISPLAY_NAME（保留原扩展名；MediaStore 会处理实际改名）。
     * 成功返回 uri 字符串（改名后媒体库通常保持同一个 uri），失败返回 null。
     */
    suspend fun rename(ctx: Context, uri: Uri, newTitle: String): String? = withContext(Dispatchers.IO) {
        try {
            val resolver = ctx.contentResolver
            var oldName: String? = null
            resolver.query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) oldName = c.getString(0)
            }
            val display = renamedDisplayName(oldName, newTitle)
            val rows = resolver.update(
                uri,
                ContentValues().apply { put(MediaStore.MediaColumns.DISPLAY_NAME, display) },
                null, null,
            )
            if (rows <= 0) return@withContext null
            uri.toString()
        } catch (e: Exception) {
            null
        }
    }
}
