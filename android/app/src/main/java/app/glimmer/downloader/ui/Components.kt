package app.glimmer.downloader.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.glimmer.downloader.ui.theme.Glimmer
import java.util.Locale
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/** 拾光的标志：一大两小的汽水泡泡 + 一点光（自绘，MIT）。bob=true 时泡泡轻轻上下浮动，像在冒泡。 */
@Composable
fun BrandMark(size: Dp, color: Color = Glimmer.brand, bob: Boolean = false, modifier: Modifier = Modifier) {
    var t by remember { mutableFloatStateOf(-1f) }
    LaunchedEffect(bob) {
        if (!bob) {
            t = -1f
            return@LaunchedEffect
        }
        val start = withFrameNanos { it }
        while (true) withFrameNanos { now -> t = (now - start) / 1e9f }
    }
    Canvas(modifier.size(size)) { drawMark(color, if (bob) t.coerceAtLeast(0f) else null) }
}

private fun DrawScope.drawMark(color: Color, t: Float?) {
    val s = min(size.width, size.height)
    val T = s / 0.80f
    translate(size.width / 2 - 0.5f * T, size.height / 2 - 0.5f * T) {
        val period = 2.6f
        fun bob(i: Int, amp: Float) = if (t == null) 0f else amp * T * sin(t * 2 * PI.toFloat() / period - i * 1.1f)
        val glow = Color.White.copy(alpha = 0.55f)
        drawCircle(color, 0.255f * T, Offset(0.435f * T, 0.565f * T + bob(0, 0.013f)))
        drawCircle(glow, 0.052f * T, Offset(0.355f * T, 0.470f * T + bob(0, 0.013f)))
        drawCircle(color, 0.115f * T, Offset(0.705f * T, 0.375f * T + bob(1, 0.022f)))
        drawCircle(glow, 0.027f * T, Offset(0.668f * T, 0.338f * T + bob(1, 0.022f)))
        drawCircle(color.copy(alpha = 0.72f), 0.058f * T, Offset(0.700f * T, 0.660f * T + bob(2, 0.03f)))
        drawCircle(color.copy(alpha = 0.42f), 0.036f * T, Offset(0.215f * T, 0.300f * T + bob(3, 0.018f)))
    }
}

/** 圆形图标按钮：ghost（透明）/ soft（浅底）/ primary（主色）/ accent（品牌强调色） */
@Composable
fun RoundIconBtn(
    icon: ImageVector,
    onClick: () -> Unit,
    style: String = "ghost",
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp,
    tint: Color? = null,
    desc: String? = null,
    modifier: Modifier = Modifier,
) {
    val P = Glimmer
    val bg = when (style) {
        "primary" -> P.primary
        "accent" -> P.accent
        "soft" -> P.subtle
        else -> Color.Transparent
    }
    val fg = tint ?: when (style) {
        "primary" -> P.onPrimary
        "accent" -> P.onAccent
        else -> P.text2
    }
    Box(
        modifier.size(size).clip(CircleShape).background(bg)
            .then(if (desc != null) Modifier.semantics { contentDescription = desc } else Modifier)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(iconSize))
    }
}

/** 平台小标签（圆角描边） */
@Composable
fun PlatformTag(name: String) {
    val P = Glimmer
    val shape = RoundedCornerShape(999.dp)
    Text(
        name.ifBlank { "网页" },
        fontSize = 11.sp,
        color = P.text2,
        maxLines = 1,
        modifier = Modifier.clip(shape).border(1.dp, P.border, shape).padding(horizontal = 7.dp, vertical = 1.dp),
    )
}

/** 没有图标的可点击行（带按下感：轻微水波） */
@Composable
fun PlainClickable(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Box(modifier.clickable(interactionSource = source, indication = null, onClick = onClick)) { content() }
}

fun fmtSize(bytes: Long): String {
    if (bytes <= 0) return ""
    val kb = 1024.0
    return when {
        bytes < kb -> "$bytes B"
        bytes < kb * kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
        bytes < kb * kb * kb -> String.format(Locale.US, "%.1f MB", bytes / kb / kb)
        else -> String.format(Locale.US, "%.2f GB", bytes / kb / kb / kb)
    }
}

fun fmtSpeed(bytesPerSec: Double): String {
    if (bytesPerSec <= 0) return ""
    return fmtSize(bytesPerSec.toLong()) + "/s"
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, fontSize = 13.sp, color = Glimmer.text3, fontWeight = FontWeight.Medium, modifier = modifier.padding(start = 6.dp, bottom = 6.dp))
}
