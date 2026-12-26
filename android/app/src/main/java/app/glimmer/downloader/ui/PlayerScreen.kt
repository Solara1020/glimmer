package app.glimmer.downloader.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import app.glimmer.downloader.AppController
import app.glimmer.downloader.PlayItem
import app.glimmer.downloader.PlayerHub
import app.glimmer.downloader.R
import app.glimmer.downloader.ui.theme.Glimmer
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val SPEEDS = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 2f)

/**
 * 内置播放器（MIT 自写，Media3 ExoPlayer）：
 *  - 播放/暂停、拖动进度、时间、倍速 0.5–2×、静音、横屏全屏、出错重试；
 *  - 视频：回到桌面 / 切到别的 App 自动进入画中画；
 *  - 音频：后台播放 + 通知栏 / 锁屏 / 耳机控制（PlaybackService）；
 *  - 视频画面用 PlayerView（useController=false），控件全部是 Compose 自绘，跟主题走。
 */
@Composable
fun PlayerScreen(item: PlayItem) {
    val P = Glimmer
    val ctx = LocalContext.current
    val activity = remember(ctx) { ctx.findActivity() }
    val pip = AppController.pipMode
    val isLandscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val controller = PlayerHub.controller
    LaunchedEffect(Unit) { PlayerHub.ensureConnected(ctx) }

    // 准备 / 切换媒体：同一个文件不打断当前进度；新文件替换并开始播放
    LaunchedEffect(controller, item.uri) {
        val c = controller ?: return@LaunchedEffect
        val cur = c.currentMediaItem
        if (cur == null || cur.mediaId != item.uri) {
            val md = MediaMetadata.Builder()
                .setTitle(item.title.ifBlank { ctx.getString(R.string.app_name) })
                .setArtist(item.platform.ifBlank { "Glimmer" })
                .build()
            c.setMediaItem(
                MediaItem.Builder().setUri(item.uri).setMediaId(item.uri).setMediaMetadata(md).build(),
            )
            c.prepare()
        }
        c.playWhenReady = true
    }

    fun close() = AppController.closePlayer()
    BackHandler(enabled = !pip) { close() }
    DisposableEffect(Unit) {
        onDispose { runCatching { activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED } }
    }

    // 播放状态轮询（250ms 刷新一次进度；事件也会通过 tick 立即触发重查）
    var pos by remember { mutableLongStateOf(0L) }
    var dur by remember { mutableLongStateOf(0L) }
    var playing by remember { mutableStateOf(false) }
    var buffering by remember { mutableStateOf(true) }
    var ended by remember { mutableStateOf(false) }
    var speed by remember { mutableFloatStateOf(1f) }
    var muted by remember { mutableStateOf(false) }
    var hasError by remember { mutableStateOf(false) }
    val tick = PlayerHub.tick
    LaunchedEffect(controller, tick) {
        while (isActive) {
            val c = controller
            if (c != null) {
                pos = c.currentPosition.coerceAtLeast(0L)
                val d = c.duration
                dur = if (d > 0L && d != C.TIME_UNSET) d else 0L
                playing = c.isPlaying
                val st = c.playbackState
                buffering = st == Player.STATE_BUFFERING
                ended = st == Player.STATE_ENDED
                speed = c.playbackParameters.speed
                muted = c.volume <= 0.001f
                hasError = c.playerError != null
            }
            delay(250)
        }
    }

    // 画中画小窗：只显示画面，不显示任何控件
    if (pip && !item.audio) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            VideoLayer(controller, Modifier.fillMaxSize())
        }
        return
    }

    var controls by remember { mutableStateOf(true) }
    var drag by remember { mutableFloatStateOf(-1f) } // >=0 表示正在拖动进度
    LaunchedEffect(controls, playing, drag, item.audio) {
        if (controls && playing && drag < 0f && !item.audio) {
            delay(3500)
            controls = false
        }
    }

    val bgColor = when {
        !item.audio -> Color.Black
        P.dark -> Color(0xFF15121A)
        else -> Color(0xFFF4F1F6)
    }
    val fg = if (!item.audio) Color.White else P.text
    val fgSoft = if (!item.audio) Color.White.copy(alpha = 0.72f) else P.text3
    val accent = if (!item.audio) Color.White else P.accent

    Box(Modifier.fillMaxSize().background(bgColor)) {
        if (item.audio) {
            AudioArtwork(item, Modifier.fillMaxSize())
        } else {
            VideoLayer(controller, Modifier.fillMaxSize())
            // 点画面显示 / 隐藏控件
            Box(
                Modifier.fillMaxSize().clickable(
                    interactionSource = remember { MutableInteractionSource() }, indication = null,
                ) { controls = !controls },
            )
        }

        AnimatedVisibility(visible = controls, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize()) {
                // 顶部：返回 + 标题
                Row(
                    Modifier.fillMaxWidth().align(Alignment.TopCenter)
                        .background(
                            if (!item.audio) Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.62f), Color.Transparent))
                            else Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent)),
                        )
                        .statusBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RoundIconBtn(Icons.Rounded.ArrowBack, { close() }, size = 42.dp, iconSize = 22.dp, tint = fg)
                    Spacer(Modifier.width(4.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            item.title.ifBlank { stringResource(R.string.app_name) },
                            fontSize = 16.sp, fontWeight = FontWeight.Medium, color = fg,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        if (item.platform.isNotBlank()) {
                            Text(item.platform, fontSize = 12.sp, color = fgSoft, maxLines = 1)
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                }

                // 中间：缓冲 / 错误重试 / 播放结束重播 / 播放暂停
                Box(Modifier.align(Alignment.Center), contentAlignment = Alignment.Center) {
                    when {
                        hasError -> Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 28.dp)) {
                            Text(stringResource(R.string.player_failed), color = fg, fontSize = 14.sp, textAlign = TextAlign.Center, lineHeight = 21.sp)
                            Spacer(Modifier.height(6.dp))
                            TextButton(onClick = {
                                controller?.let { c ->
                                    runCatching { c.seekToDefaultPosition(); c.prepare(); c.playWhenReady = true }
                                }
                            }) { Text(stringResource(R.string.task_retry), color = accent, fontWeight = FontWeight.SemiBold) }
                        }
                        buffering -> CircularProgressIndicator(color = accent, strokeWidth = 3.dp, modifier = Modifier.size(44.dp))
                        ended -> RoundIconBtn(
                            Icons.Rounded.Replay,
                            { controller?.let { c -> c.seekTo(0L); c.playWhenReady = true } },
                            style = "accent", size = 68.dp, iconSize = 34.dp,
                        )
                        else -> RoundIconBtn(
                            if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            {
                                controller?.let { c ->
                                    if (c.isPlaying) c.pause()
                                    else {
                                        if (c.playbackState == Player.STATE_ENDED) c.seekTo(0L)
                                        c.playWhenReady = true
                                    }
                                }
                            },
                            style = "accent", size = 68.dp, iconSize = 36.dp,
                        )
                    }
                }

                // 底部：进度条 + 时间 + 倍速 / 静音 / 全屏
                Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                        .background(
                            if (!item.audio) Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f)))
                            else Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent)),
                        )
                        .navigationBarsPadding().padding(start = 16.dp, end = 10.dp, top = 8.dp, bottom = 6.dp),
                ) {
                    val total = dur.coerceAtLeast(1L)
                    val shown: Long = if (drag >= 0f) drag.toLong() else pos
                    Slider(
                        value = (shown.toFloat() / total).coerceIn(0f, 1f),
                        onValueChange = { v -> drag = v * total },
                        onValueChangeFinished = {
                            if (drag >= 0f) controller?.seekTo(drag.toLong().coerceAtLeast(0L))
                            drag = -1f
                        },
                        enabled = dur > 0L,
                        colors = SliderDefaults.colors(
                            thumbColor = accent,
                            activeTrackColor = accent,
                            inactiveTrackColor = accent.copy(alpha = 0.30f),
                        ),
                        modifier = Modifier.fillMaxWidth().height(30.dp),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            fmtTime(shown) + " / " + fmtTime(dur),
                            fontSize = 12.sp, color = fgSoft,
                        )
                        Spacer(Modifier.weight(1f))
                        // 倍速：点一下切到下一档（0.5 → 0.75 → 1 → 1.25 → 1.5 → 2）
                        val speedIdx = SPEEDS.indexOfFirst { abs(it - speed) < 0.01f }.let { if (it < 0) 2 else it }
                        Box(
                            Modifier.clip(RoundedCornerShape(999.dp))
                                .clickable {
                                    val next = SPEEDS[(speedIdx + 1) % SPEEDS.size]
                                    controller?.setPlaybackSpeed(next)
                                    speed = next
                                }
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                        ) {
                            Text(fmtSpeedLabel(speed), fontSize = 13.sp, color = fg, fontWeight = FontWeight.Medium)
                        }
                        RoundIconBtn(
                            if (muted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                            { controller?.volume = if (muted) 1f else 0f },
                            size = 40.dp, iconSize = 21.dp, tint = fg,
                        )
                        if (!item.audio) {
                            RoundIconBtn(
                                if (isLandscape) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                                {
                                    activity?.requestedOrientation = if (isLandscape) {
                                        ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                                    } else {
                                        ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                    }
                                },
                                size = 40.dp, iconSize = 22.dp, tint = fg,
                            )
                        } else {
                            Spacer(Modifier.width(6.dp))
                        }
                    }
                }
            }
        }

        // 第一次连接 / 准备中（控件隐藏时也要有反馈）
        if (controller == null) {
            CircularProgressIndicator(color = accent, strokeWidth = 3.dp, modifier = Modifier.align(Alignment.Center).size(40.dp))
        }
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun VideoLayer(controller: MediaController?, modifier: Modifier = Modifier) {
    AndroidView(
        factory = { c ->
            PlayerView(c).apply {
                useController = false
                setShutterBackgroundColor(AndroidColor.BLACK)
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                keepScreenOn = true
            }
        },
        update = { it.player = controller },
        onRelease = { it.player = null },
        modifier = modifier,
    )
}

@Composable
private fun AudioArtwork(item: PlayItem, modifier: Modifier = Modifier) {
    val P = Glimmer
    Box(modifier.padding(start = 32.dp, end = 32.dp, top = 56.dp, bottom = 170.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier.fillMaxWidth(0.80f).aspectRatio(1f).clip(RoundedCornerShape(28.dp))
                    .background(Brush.linearGradient(listOf(P.brand, P.accent))),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.MusicNote, null, tint = Color.White.copy(alpha = 0.92f), modifier = Modifier.size(96.dp))
            }
            Spacer(Modifier.height(22.dp))
            Text(
                item.title.ifBlank { "Glimmer" }, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = P.text,
                textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            if (item.platform.isNotBlank()) {
                Spacer(Modifier.height(6.dp))
                Text(item.platform, fontSize = 13.sp, color = P.text3)
            }
        }
    }
}

internal fun fmtTime(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val total = ms / 1000L
    val h = total / 3600L
    val m = (total % 3600L) / 60L
    val s = total % 60L
    return if (h > 0L) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    else String.format(Locale.US, "%d:%02d", m, s)
}

internal fun fmtSpeedLabel(speed: Float): String {
    val v = (speed * 100f).roundToInt() / 100f
    return if (abs(v - v.toInt()) < 0.001f) "${v.toInt()}.0×" else "${v}×"
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
