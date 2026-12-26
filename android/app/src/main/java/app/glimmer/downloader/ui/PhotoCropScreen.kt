package app.glimmer.downloader.ui

import android.graphics.RectF
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.glimmer.downloader.PhotoCropRequest
import app.glimmer.downloader.R
import kotlin.math.roundToInt

/**
 * 照片主题的第 2 步：手动裁切（MIT 自写）。
 * 裁切框固定成屏幕比例（竖屏宽高比），照片可单指拖动、双指缩放，把喜欢的部分留在框里；
 * 点「完成」把裁切框对应的源图区域交给 AppController 生成主题。
 */
@Composable
fun PhotoCropScreen(req: PhotoCropRequest, onCancel: () -> Unit, onDone: (RectF) -> Unit) {
    val image = remember(req.id) { req.bitmap.asImageBitmap() }
    val srcW = req.bitmap.width.toFloat()
    val srcH = req.bitmap.height.toFloat()
    val aspect = req.aspect.coerceIn(0.3f, 1.2f)

    var zoom by remember(req.id) { mutableFloatStateOf(1f) }
    var pan by remember(req.id) { mutableStateOf(Offset.Zero) }
    var stage by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current
    val padPx = with(density) { 12.dp.toPx() }

    // 裁切框尺寸（像素）：在舞台可用区域内尽量大
    val frameW = if (stage.width > 0 && stage.height > 0) {
        minOf(stage.width - 2f * padPx, (stage.height - 2f * padPx) * aspect).coerceAtLeast(1f)
    } else 1f
    val frameH = frameW / aspect
    val base = if (stage.width > 0 && stage.height > 0) maxOf(frameW / srcW, frameH / srcH) else 1f
    val scale = base * zoom

    fun clampPan(p: Offset, z: Float): Offset {
        val s = base * z
        val maxX = ((srcW * s - frameW) / 2f).coerceAtLeast(0f)
        val maxY = ((srcH * s - frameH) / 2f).coerceAtLeast(0f)
        return Offset(p.x.coerceIn(-maxX, maxX), p.y.coerceIn(-maxY, maxY))
    }

    // 布局变化 / 缩放后把位置夹回裁切框内（照片永远铺满框）
    LaunchedEffect(frameW, frameH, zoom) { pan = clampPan(pan, zoom) }
    BackHandler(onBack = onCancel)

    Box(Modifier.fillMaxSize().background(Color(0xFF0E0C11))) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RoundIconBtn(Icons.Rounded.Close, onCancel, size = 42.dp, iconSize = 22.dp, tint = Color.White)
                Spacer(Modifier.width(6.dp))
                Text(
                    stringResource(R.string.photo_crop_title), color = Color.White, fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f),
                )
                TextButton(onClick = {
                    val shrink = (base * zoom).coerceAtLeast(0.0001f)
                    val cx = srcW / 2f
                    val cy = srcH / 2f
                    val rect = RectF(
                        (cx + (-frameW / 2f - pan.x) / shrink).coerceIn(0f, srcW),
                        (cy + (-frameH / 2f - pan.y) / shrink).coerceIn(0f, srcH),
                        (cx + (frameW / 2f - pan.x) / shrink).coerceIn(0f, srcW),
                        (cy + (frameH / 2f - pan.y) / shrink).coerceIn(0f, srcH),
                    )
                    onDone(rect)
                }) {
                    Text(stringResource(R.string.photo_crop_done), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth().onSizeChanged { stage = it }) {
                Canvas(
                    Modifier.fillMaxSize().pointerInput(frameW, frameH, base) {
                        detectTransformGestures { centroid, panChange, zoomChange, _ ->
                            val oldZoom = zoom
                            val newZoom = (oldZoom * zoomChange).coerceIn(1f, 6f)
                            // 以舞台中心为原点，缩放时让手指下的画面点保持不动
                            val c = centroid - Offset(stage.width / 2f, stage.height / 2f)
                            val np = c + panChange - (c - pan) * (newZoom / oldZoom)
                            pan = clampPan(np, newZoom)
                            zoom = newZoom
                        }
                    },
                ) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val left = cx - frameW / 2f
                    val top = cy - frameH / 2f
                    // 框外压暗
                    val dim = Color.Black.copy(alpha = 0.64f)
                    drawRect(dim, Offset(0f, 0f), Size(size.width, top.coerceAtLeast(0f)))
                    drawRect(dim, Offset(0f, top + frameH), Size(size.width, (size.height - top - frameH).coerceAtLeast(0f)))
                    drawRect(dim, Offset(0f, top), Size(left.coerceAtLeast(0f), frameH))
                    drawRect(dim, Offset(left + frameW, top), Size((size.width - left - frameW).coerceAtLeast(0f), frameH))
                    // 照片
                    clipRect(left, top, left + frameW, top + frameH) {
                        val dw = srcW * scale
                        val dh = srcH * scale
                        val dx = cx + pan.x - dw / 2f
                        val dy = cy + pan.y - dh / 2f
                        drawImage(
                            image = image,
                            dstOffset = IntOffset(dx.roundToInt(), dy.roundToInt()),
                            dstSize = IntSize(dw.roundToInt().coerceAtLeast(1), dh.roundToInt().coerceAtLeast(1)),
                            filterQuality = FilterQuality.Medium,
                        )
                    }
                    // 裁切框描边
                    drawRect(
                        Color.White.copy(alpha = 0.92f), Offset(left, top), Size(frameW, frameH),
                        style = Stroke(width = 2.dp.toPx()),
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.photo_crop_hint), color = Color.White.copy(alpha = 0.78f),
                    fontSize = 12.sp, lineHeight = 18.sp, modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { zoom = 1f; pan = Offset.Zero }) {
                    Text(stringResource(R.string.photo_crop_reset), color = Color.White.copy(alpha = 0.9f), fontSize = 13.sp)
                }
            }
        }
    }
}
