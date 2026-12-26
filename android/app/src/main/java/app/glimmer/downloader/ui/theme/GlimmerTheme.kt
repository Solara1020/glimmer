package app.glimmer.downloader.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import app.glimmer.downloader.PhotoTheme
import app.glimmer.downloader.R

/**
 * Glimmer 配色系统（MIT 自写）：
 * 「晴空汽水」系列 6 套青春配色：汽水粉（默认）/ 薄荷青 / 晴空蓝 / 葡萄汽水 / 蜜桃橘 / 柠檬苏打，
 * 每套都有浅色与深色两版；卡片/边框/选中态等由底色和文字色按比例推导，保证整套协调。
 */
data class GlimmerPalette(
    val dark: Boolean,
    val bg: Color,
    val surface: Color,
    val subtle: Color,
    val border: Color,
    val selected: Color,
    val text: Color,
    val text2: Color,
    val text3: Color,
    val text4: Color,
    val brand: Color,
    val accent: Color,
    val onAccent: Color,
    val tintAccent: Color,
    val primary: Color,
    val onPrimary: Color,
    val ok: Color,
    val err: Color,
)

private fun col(hex: Long) = Color(hex)

private fun make(
    dark: Boolean,
    bg: Long, brand: Long, accent: Long, primary: Long,
    text: Long, text2: Long, text3: Long, text4: Long,
): GlimmerPalette {
    val bgC = col(bg)
    val textC = col(text)
    val surface = if (dark) lerp(bgC, Color.White, 0.06f) else lerp(bgC, Color.White, 0.58f)
    val subtle = lerp(bgC, textC, if (dark) 0.075f else 0.05f)
    val border = lerp(bgC, textC, if (dark) 0.18f else 0.14f)
    val brandC = col(brand)
    return GlimmerPalette(
        dark = dark,
        bg = bgC,
        surface = surface,
        subtle = subtle,
        border = border,
        selected = lerp(bgC, brandC, if (dark) 0.24f else 0.16f),
        text = textC,
        text2 = col(text2),
        text3 = col(text3),
        text4 = col(text4),
        brand = brandC,
        accent = col(accent),
        onAccent = if (dark) col(0xFF211016) else Color.White,
        tintAccent = brandC.copy(alpha = if (dark) 0.24f else 0.14f),
        primary = col(primary),
        onPrimary = if (dark) col(0xFF26151A) else Color.White,
        ok = if (dark) col(0xFF8FD9B6) else col(0xFF1F7A4D),
        err = if (dark) col(0xFFFF8FA3) else col(0xFFC22D4C),
    )
}

/** 一套主题（浅色 + 深色） */
data class GlimmerThemeSpec(val id: String, val nameRes: Int, val light: GlimmerPalette, val dark: GlimmerPalette)

object GlimmerThemes {
    val all: List<GlimmerThemeSpec> = listOf(
        GlimmerThemeSpec(
            "soda", R.string.theme_soda,
            make(false, 0xFFF1FDF8, 0xFFE65F95, 0xFFB72D6B, 0xFF99295A, 0xFF2D1E23, 0xFF504045, 0xFF746469, 0xFF9F9195),
            make(true, 0xFF170D10, 0xFFFF7CAD, 0xFFFF82B2, 0xFFF4E5E9, 0xFFF6EDF0, 0xFFD5C4C9, 0xFFA9959B, 0xFF705E63),
        ),
        GlimmerThemeSpec(
            "mint", R.string.theme_mint,
            make(false, 0xFFF2FDF9, 0xFF29AD8D, 0xFF008064, 0xFF006B55, 0xFF152721, 0xFF34463F, 0xFF5C7068, 0xFF8FA29A),
            make(true, 0xFF0A1310, 0xFF53C5A6, 0xFF6AC7AB, 0xFFD7F0E8, 0xFFEAF2EF, 0xFFC3D2CC, 0xFF93A69F, 0xFF5E706A),
        ),
        GlimmerThemeSpec(
            "sky", R.string.theme_sky,
            make(false, 0xFFF1FCFF, 0xFF21A0E0, 0xFF0074B5, 0xFF006297, 0xFF17252E, 0xFF3A4A55, 0xFF62737E, 0xFF96A6B0),
            make(true, 0xFF0A1217, 0xFF4EB9F8, 0xFF56BEFC, 0xFFD9EDF9, 0xFFEAF1F6, 0xFFC2D0DA, 0xFF90A3B0, 0xFF5C6E7A),
        ),
        GlimmerThemeSpec(
            "grape", R.string.theme_grape,
            make(false, 0xFFFBF8FF, 0xFFA47DE3, 0xFF7B50B9, 0xFF68459B, 0xFF25202E, 0xFF463F52, 0xFF6E667C, 0xFFA29AAD),
            make(true, 0xFF120F17, 0xFFBC98FA, 0xFFC19CFF, 0xFFE8DFFB, 0xFFF1EFF6, 0xFFCEC6DA, 0xFF9C93AB, 0xFF666075),
        ),
        GlimmerThemeSpec(
            "peach", R.string.theme_peach,
            make(false, 0xFFFFF7F1, 0xFFE07144, 0xFFB04613, 0xFF933C15, 0xFF2E1F19, 0xFF4F3E37, 0xFF78655D, 0xFFAD9A92),
            make(true, 0xFF180E0A, 0xFFF88D62, 0xFFFA946C, 0xFFF6E3D8, 0xFFF6EEEB, 0xFFD6C6BF, 0xFFA69289, 0xFF705F58),
        ),
        GlimmerThemeSpec(
            "lemon", R.string.theme_lemon,
            make(false, 0xFFFDFAEF, 0xFFB4911B, 0xFF866700, 0xFF705700, 0xFF282214, 0xFF4A4334, 0xFF726A58, 0xFFA69E8B),
            make(true, 0xFF141007, 0xFFCCAA47, 0xFFCCB061, 0xFFF0E8CF, 0xFFF3F0E9, 0xFFD1CBB8, 0xFF9E9782, 0xFF69634F),
        ),
    )

    fun exists(id: String): Boolean = all.any { it.id == id }
    fun byId(id: String): GlimmerThemeSpec = all.firstOrNull { it.id == id } ?: all.first()
}

/** 照片主题在「主题配色」里的固定 id（不在 6 套预设里，由用户照片生成） */
const val PHOTO_PALETTE_ID = "photo"

/** 照片主题的强调色可读性调整（纯逻辑）：深色底上提亮到够亮，浅色底上压暗到够深 */
fun readablePhotoAccent(color: Color, dark: Boolean): Color {
    val minL = if (dark) 0.46f else 0.0f
    val maxL = if (dark) 1.0f else 0.32f
    var out = color
    repeat(18) {
        val l = out.luminance()
        if (l < minL) out = lerp(out, Color.White, 0.18f)
        else if (l > maxL) out = lerp(out, Color.Black, 0.18f)
        else return out
    }
    return out
}

/** 由照片提取的种子色构造「半透明卡片 + 照片背景」的自适应配色（浅色 / 深色各一套） */
fun photoPalette(accentArgb: Int, brandArgb: Int, dark: Boolean): GlimmerPalette {
    val accent = readablePhotoAccent(Color(accentArgb), dark)
    val brand = readablePhotoAccent(Color(brandArgb), dark)
    val onAccent = if (accent.luminance() > 0.45f) col(0xFF1B1419) else Color.White
    return GlimmerPalette(
        dark = dark,
        bg = Color.Transparent,
        surface = if (dark) col(0xFF141218).copy(alpha = 0.82f) else Color.White.copy(alpha = 0.86f),
        subtle = if (dark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.06f),
        border = if (dark) Color.White.copy(alpha = 0.22f) else Color.Black.copy(alpha = 0.14f),
        selected = accent.copy(alpha = if (dark) 0.26f else 0.14f),
        text = if (dark) col(0xFFF8F5FA) else col(0xFF1F1B24),
        text2 = if (dark) col(0xFFDCD7E2) else col(0xFF433D4A),
        text3 = if (dark) col(0xFFB6B0BC) else col(0xFF6E6877),
        text4 = if (dark) col(0xFF938D9A) else col(0xFF9A94A3),
        brand = brand,
        accent = accent,
        onAccent = onAccent,
        tintAccent = brand.copy(alpha = if (dark) 0.26f else 0.15f),
        primary = accent,
        onPrimary = onAccent,
        ok = if (dark) col(0xFF8FD9B6) else col(0xFF1F7A4D),
        err = if (dark) col(0xFFFF8FA3) else col(0xFFC22D4C),
    )
}

val LocalGlimmerPalette = staticCompositionLocalOf { GlimmerThemes.all.first().light }

val Glimmer: GlimmerPalette
    @Composable get() = LocalGlimmerPalette.current

@Composable
fun isDarkTheme(mode: String, paletteId: String = "soda", photo: PhotoTheme? = null): Boolean = when (mode) {
    "dark" -> true
    "light" -> false
    // 照片主题的「跟随系统」= 自适应：照片偏暗用深色样式，照片偏亮用浅色样式
    else -> if (paletteId == PHOTO_PALETTE_ID && photo != null) photo.isDark else isSystemInDarkTheme()
}

@Composable
fun GlimmerTheme(
    mode: String = "system",
    paletteId: String = "soda",
    photo: PhotoTheme? = null,
    content: @Composable () -> Unit,
) {
    val dark = isDarkTheme(mode, paletteId, photo)
    val p = if (paletteId == PHOTO_PALETTE_ID && photo != null) {
        if (dark) photo.dark else photo.light
    } else {
        val spec = remember(paletteId) { GlimmerThemes.byId(paletteId) }
        if (dark) spec.dark else spec.light
    }
    val scheme = remember(p) {
        val base = if (p.dark) darkColorScheme() else lightColorScheme()
        base.copy(
            primary = p.accent,
            onPrimary = p.onAccent,
            primaryContainer = p.tintAccent,
            onPrimaryContainer = p.accent,
            secondary = p.text2,
            onSecondary = p.bg,
            secondaryContainer = p.selected,
            onSecondaryContainer = p.text,
            background = p.bg,
            onBackground = p.text,
            surface = p.surface,
            onSurface = p.text,
            surfaceVariant = p.subtle,
            onSurfaceVariant = p.text3,
            outline = p.border,
            outlineVariant = p.border,
            error = p.err,
        )
    }
    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(LocalGlimmerPalette provides p, content = content)
    }
}
