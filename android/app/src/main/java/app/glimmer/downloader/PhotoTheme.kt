package app.glimmer.downloader

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.palette.graphics.Palette
import app.glimmer.downloader.ui.theme.GlimmerPalette
import app.glimmer.downloader.ui.theme.photoPalette
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

/** 照片主题（MIT 自写）：整页铺照片（预先轻模糊）+ 半透明卡片 + 从照片提取的自适应配色。 */
data class PhotoTheme(
    val bgPath: String,
    val isDark: Boolean,      // 照片本身偏暗 → 「跟随系统」时用深色文字样式
    val accentArgb: Int,
    val brandArgb: Int,
    val light: GlimmerPalette,
    val dark: GlimmerPalette,
)

/** 选好照片、等待用户手动裁切（aspect = 裁切框宽高比，按屏幕比例） */
class PhotoCropRequest(val id: String, val bitmap: Bitmap, val aspect: Float)

object PhotoThemeStore {
    private const val PREFS = "settings"
    private const val KEY = "photo_theme"
    private const val DIR = "theme"
    private const val BG_NAME = "photo_bg.jpg"
    private const val MAX_SIDE = 2048
    private const val BG_WIDTH = 540

    fun buildTheme(bgPath: String, isDark: Boolean, accent: Int, brand: Int): PhotoTheme =
        PhotoTheme(bgPath, isDark, accent, brand, photoPalette(accent, brand, false), photoPalette(accent, brand, true))

    /** 启动时读回上次的照片主题；文件不在或数据坏了返回 null */
    fun load(ctx: Context): PhotoTheme? = runCatching {
        val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null) ?: return null
        val o = JSONObject(raw)
        val path = o.optString("bg")
        if (path.isBlank() || !File(path).isFile) return null
        buildTheme(path, o.optBoolean("isDark", true), o.optInt("accent"), o.optInt("brand"))
    }.getOrNull()

    /**
     * 读用户选的照片：自动转正（ImageDecoder / EXIF）、长边缩到 ≤2048、
     * 统一转成 ARGB_8888 软件位图（Palette 与裁切需要读像素）。
     */
    fun loadBitmap(ctx: Context, uri: Uri): Bitmap? = runCatching {
        val raw: Bitmap = if (Build.VERSION.SDK_INT >= 28) {
            val src = ImageDecoder.createSource(ctx.contentResolver, uri)
            ImageDecoder.decodeBitmap(src) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val m = maxOf(info.size.width, info.size.height)
                if (m > MAX_SIDE) decoder.setTargetSampleSize(maxOf(1, m / MAX_SIDE))
            }
        } else {
            val resolver = ctx.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val m = maxOf(bounds.outWidth, bounds.outHeight)
            var sample = 1
            while (m / sample > MAX_SIDE) sample *= 2
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val decoded = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null
            val orientation = runCatching {
                resolver.openInputStream(uri)?.use {
                    android.media.ExifInterface(it).getAttributeInt(
                        android.media.ExifInterface.TAG_ORIENTATION,
                        android.media.ExifInterface.ORIENTATION_NORMAL,
                    )
                } ?: android.media.ExifInterface.ORIENTATION_NORMAL
            }.getOrDefault(android.media.ExifInterface.ORIENTATION_NORMAL)
            applyExif(decoded, orientation)
        }
        if (raw.config != Bitmap.Config.ARGB_8888) raw.copy(Bitmap.Config.ARGB_8888, false) ?: raw else raw
    }.getOrNull()

    private fun applyExif(src: Bitmap, orientation: Int): Bitmap {
        val m = Matrix()
        when (orientation) {
            android.media.ExifInterface.ORIENTATION_ROTATE_90 -> m.postRotate(90f)
            android.media.ExifInterface.ORIENTATION_ROTATE_180 -> m.postRotate(180f)
            android.media.ExifInterface.ORIENTATION_ROTATE_270 -> m.postRotate(270f)
            android.media.ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.postScale(-1f, 1f)
            android.media.ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.postScale(1f, -1f)
            android.media.ExifInterface.ORIENTATION_TRANSPOSE -> { m.postRotate(90f); m.postScale(-1f, 1f) }
            android.media.ExifInterface.ORIENTATION_TRANSVERSE -> { m.postRotate(270f); m.postScale(-1f, 1f) }
            else -> return src
        }
        return runCatching { Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true) }.getOrDefault(src)
    }

    /** 按用户裁切框（源图像素坐标）裁剪源图；太小/失败返回 null */
    fun crop(src: Bitmap, rect: RectF): Bitmap? {
        val x = rect.left.roundToInt().coerceIn(0, (src.width - 1).coerceAtLeast(0))
        val y = rect.top.roundToInt().coerceIn(0, (src.height - 1).coerceAtLeast(0))
        val w = rect.width().roundToInt().coerceIn(1, (src.width - x).coerceAtLeast(1))
        val h = rect.height().roundToInt().coerceIn(1, (src.height - y).coerceAtLeast(1))
        if (w < 8 || h < 8) return null
        return runCatching { Bitmap.createBitmap(src, x, y, w, h) }.getOrNull()
    }

    /** 裁剪 → 取色 → 判断照片明暗 → 生成模糊背景图 → 保存偏好；阻塞调用（在 IO 线程执行） */
    fun createTheme(ctx: Context, source: Bitmap, rect: RectF): PhotoTheme? = runCatching {
        val cropped = crop(source, rect) ?: return null
        val palette = Palette.from(cropped).clearFilters().maximumColorCount(24).generate()
        val vibrant = palette.vibrantSwatch ?: palette.lightVibrantSwatch ?: palette.darkVibrantSwatch
        val muted = palette.mutedSwatch ?: palette.lightMutedSwatch ?: palette.darkMutedSwatch
        val dominant = palette.dominantSwatch
        val accent = (vibrant ?: muted ?: dominant)?.rgb ?: 0xFF3D8BFD.toInt()
        var brand = (dominant ?: muted)?.rgb ?: accent
        if (Color(brand).luminance() < 0.02f) brand = accent
        val isDark = averageLuminance(cropped) < 0.46f

        val small = scaleToWidth(cropped, BG_WIDTH)
        val blurred = boxBlur(small, radius = 12, passes = 2)
        val dir = File(ctx.filesDir, DIR).apply { mkdirs() }
        val bg = File(dir, BG_NAME)
        FileOutputStream(bg).use { out -> blurred.compress(Bitmap.CompressFormat.JPEG, 86, out) }

        val theme = buildTheme(bg.absolutePath, isDark, accent, brand)
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(
            KEY,
            JSONObject()
                .put("bg", bg.absolutePath).put("isDark", isDark)
                .put("accent", accent).put("brand", brand).toString(),
        ).apply()
        theme
    }.getOrNull()

    fun clear(ctx: Context) {
        runCatching { ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY).apply() }
        runCatching { File(File(ctx.filesDir, DIR), BG_NAME).delete() }
    }

    /** 采样平均亮度（0..1，感知权重近似）；偏暗 < 0.46 用深色文字样式 */
    internal fun averageLuminance(bmp: Bitmap): Float {
        val w = bmp.width
        val h = bmp.height
        if (w <= 0 || h <= 0) return 0.5f
        val step = maxOf(1, minOf(w, h) / 64)
        var sum = 0.0
        var n = 0
        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                val c = bmp.getPixel(x, y)
                val r = (c shr 16) and 0xFF
                val g = (c shr 8) and 0xFF
                val b = c and 0xFF
                sum += (0.2126 * r + 0.7152 * g + 0.0722 * b) / 255.0
                n++
                x += step
            }
            y += step
        }
        return if (n > 0) (sum / n).toFloat() else 0.5f
    }

    internal fun scaleToWidth(src: Bitmap, targetW: Int): Bitmap {
        if (src.width <= targetW) return src
        val w = targetW.coerceAtLeast(1)
        val h = (src.height.toLong() * w / src.width.coerceAtLeast(1)).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(src, w, h, true)
    }

    /** 两次可分离盒式模糊（在 540 宽的小图上做，任何机型都很快，不依赖 RenderEffect） */
    internal fun boxBlur(src: Bitmap, radius: Int, passes: Int = 2): Bitmap {
        val w = src.width
        val h = src.height
        val pix = IntArray(w * h)
        src.getPixels(pix, 0, w, 0, 0, w, h)
        val tmp = IntArray(w * h)
        repeat(passes.coerceAtLeast(1)) { blurPass(pix, tmp, w, h, radius.coerceAtLeast(1)) }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pix, 0, w, 0, 0, w, h)
        return out
    }

    private fun blurPass(pix: IntArray, tmp: IntArray, w: Int, h: Int, r: Int) {
        val win = 2 * r + 1
        // 横向
        for (y in 0 until h) {
            val row = y * w
            var a = 0; var rr = 0; var gg = 0; var bb = 0
            for (x in -r..r) {
                val c = pix[row + x.coerceIn(0, w - 1)]
                a += (c ushr 24) and 0xFF; rr += (c shr 16) and 0xFF; gg += (c shr 8) and 0xFF; bb += c and 0xFF
            }
            for (x in 0 until w) {
                tmp[row + x] = ((a / win) shl 24) or ((rr / win) shl 16) or ((gg / win) shl 8) or (bb / win)
                val outC = pix[row + (x - r).coerceIn(0, w - 1)]
                val inC = pix[row + (x + r + 1).coerceIn(0, w - 1)]
                a += ((inC ushr 24) and 0xFF) - ((outC ushr 24) and 0xFF)
                rr += ((inC shr 16) and 0xFF) - ((outC shr 16) and 0xFF)
                gg += ((inC shr 8) and 0xFF) - ((outC shr 8) and 0xFF)
                bb += (inC and 0xFF) - (outC and 0xFF)
            }
        }
        // 纵向（tmp → pix）
        for (x in 0 until w) {
            var a = 0; var rr = 0; var gg = 0; var bb = 0
            for (y in -r..r) {
                val c = tmp[y.coerceIn(0, h - 1) * w + x]
                a += (c ushr 24) and 0xFF; rr += (c shr 16) and 0xFF; gg += (c shr 8) and 0xFF; bb += c and 0xFF
            }
            for (y in 0 until h) {
                pix[y * w + x] = ((a / win) shl 24) or ((rr / win) shl 16) or ((gg / win) shl 8) or (bb / win)
                val outC = tmp[(y - r).coerceIn(0, h - 1) * w + x]
                val inC = tmp[(y + r + 1).coerceIn(0, h - 1) * w + x]
                a += ((inC ushr 24) and 0xFF) - ((outC ushr 24) and 0xFF)
                rr += ((inC shr 16) and 0xFF) - ((outC shr 16) and 0xFF)
                gg += ((inC shr 8) and 0xFF) - ((outC shr 8) and 0xFF)
                bb += (inC and 0xFF) - (outC and 0xFF)
            }
        }
    }
}
