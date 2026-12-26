package app.glimmer.downloader

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 导出关键帧（MIT 自写）：从下载好的视频里按时间均匀取 9 帧（最近的关键帧 / I 帧），
 * 最长边缩到 ≤1280，存成 JPG 到相册 Pictures/Glimmer/Keyframes/<标题>_01.jpg…。
 * 用系统自带的 MediaMetadataRetriever（会自动按旋转信息把画面转正），不依赖 FFmpeg 图片编码器。
 */
object Keyframes {
    const val COUNT = 9
    const val MAX_SIDE = 1280

    /** 取帧时间点（微秒）：平均分 count 段，每段中间取一个 */
    fun times(durationMs: Long, count: Int = COUNT): List<Long> {
        if (durationMs <= 0 || count <= 0) return emptyList()
        return (0 until count).map { i -> ((i + 0.5) * durationMs / count * 1000.0).toLong() }
    }

    /** 返回成功保存的张数；0 表示失败（不是视频 / 取不到画面 / 保存失败） */
    suspend fun export(ctx: Context, item: HistoryItem): Int = withContext(Dispatchers.IO) {
        val uri = runCatching { Uri.parse(item.uri) }.getOrNull() ?: return@withContext 0
        val retriever = MediaMetadataRetriever()
        val frames = ArrayList<Bitmap>()
        try {
            retriever.setDataSource(ctx, uri)
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val ts = times(duration).ifEmpty { listOf(0L) }
            for (t in ts) {
                val bmp = runCatching { retriever.getFrameAtTime(t, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) }.getOrNull() ?: continue
                frames.add(scale(bmp))
            }
        } catch (e: Exception) {
            // 不是视频或文件损坏
        } finally {
            runCatching { retriever.release() }
        }
        if (frames.isEmpty()) return@withContext 0
        val safe = MediaStoreSaver.safeName(item.title.ifBlank { "视频" })
        var saved = 0
        try {
            frames.forEachIndexed { i, bmp ->
                val name = "%s_%02d.jpg".format(safe, i + 1)
                if (MediaStoreSaver.saveImage(ctx, bmp, name) != null) saved++
            }
        } finally {
            frames.forEach { runCatching { it.recycle() } }
        }
        saved
    }

    private fun scale(bmp: Bitmap): Bitmap {
        val w = bmp.width
        val h = bmp.height
        val longSide = max(w, h)
        if (longSide <= MAX_SIDE) return bmp
        val k = MAX_SIDE.toFloat() / longSide
        val out = Bitmap.createScaledBitmap(bmp, (w * k).roundToInt().coerceAtLeast(1), (h * k).roundToInt().coerceAtLeast(1), true)
        if (out !== bmp) bmp.recycle()
        return out
    }
}
