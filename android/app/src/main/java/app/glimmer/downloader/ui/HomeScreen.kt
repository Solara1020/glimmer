package app.glimmer.downloader.ui

import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.glimmer.downloader.AppController
import app.glimmer.downloader.DaySlot
import app.glimmer.downloader.DlTask
import app.glimmer.downloader.Greetings
import app.glimmer.downloader.R
import app.glimmer.downloader.TaskState
import app.glimmer.downloader.clipboardText
import app.glimmer.downloader.ui.theme.Glimmer

/**
 * 首页（MIT 自写）：
 *  - 空态：会上下浮动的汽水泡泡（点一下换一句暖心话）+ 按时段变化的问候与暖心短句（早/下午/傍晚/深夜各一组，同一天固定一句）；
 *  - 有任务：任务卡片（解析中 / 下载进度 / 取消 / 重试 / 完成打开分享）；
 *  - 底部：剪贴板链接提示条 + 大输入框（「只要声音」开关、粘贴 / 发送按钮）。
 */
@Composable
fun HomeScreen() {
    val P = Glimmer
    val ctx = LocalContext.current
    val focus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    var text by rememberSaveable { mutableStateOf("") }
    var audioOnly by rememberSaveable { mutableStateOf(false) }
    var salt by rememberSaveable { mutableIntStateOf(0) }
    val tasks = AppController.tasks
    val hint = AppController.clipboardHint
    val tick = AppController.clockTick
    val slot = remember(tick) { Greetings.slot() }
    val nickname = AppController.nickname
    val hello = if (nickname.isNotBlank()) stringResource(Greetings.helloNamedRes(slot), nickname)
                else stringResource(Greetings.helloRes(slot))
    // 每次进首页 / 点泡泡都换一句（保证和上一句不同）+ 换一条小贴士
    val line = remember(tick, salt) { Greetings.nextLine(ctx, slot) }
    val tip = remember(tick, salt) { Greetings.nextTip(ctx) }
    val haptic = LocalHapticFeedback.current
    val bounce = remember { Animatable(1f) }
    LaunchedEffect(salt) {
        if (salt > 0) {
            runCatching { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
            bounce.snapTo(0.86f)
            bounce.animateTo(1f, spring(dampingRatio = 0.34f, stiffness = Spring.StiffnessMediumLow))
        }
    }

    fun submitText(raw: String) {
        if (AppController.links(raw).isEmpty()) {
            Toast.makeText(
                ctx,
                ctx.getString(if (raw.isBlank()) R.string.toast_clipboard_empty else R.string.toast_no_link),
                Toast.LENGTH_SHORT,
            ).show()
            return
        }
        AppController.submit(raw, audioOnly)
        text = ""
        runCatching { focusManager.clearFocus() }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 10.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BrandMark(26.dp)
            Spacer(Modifier.width(9.dp))
            Text(stringResource(R.string.app_name), fontSize = 21.sp, fontWeight = FontWeight.SemiBold, color = P.text, modifier = Modifier.weight(1f))
            if (tasks.any { it.state == TaskState.DONE || it.state == TaskState.ERROR || it.state == TaskState.CANCELLED }) {
                TextButton(onClick = { AppController.clearFinished() }) {
                    Text(stringResource(R.string.home_clear_finished), color = P.text3, fontSize = 13.sp)
                }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (tasks.isEmpty()) {
                Column(
                    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp),
                    verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    BrandMark(
                        78.dp, bob = true,
                        modifier = Modifier.graphicsLayer { scaleX = bounce.value; scaleY = bounce.value }
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() }, indication = null,
                            ) { salt++ },
                    )
                    Spacer(Modifier.height(16.dp))
                    Text(hello, fontSize = 13.sp, color = P.accent, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp)
                    Spacer(Modifier.height(10.dp))
                    AnimatedContent(
                        targetState = line,
                        transitionSpec = {
                            (fadeIn(tween(360)) + slideInVertically(tween(360)) { it / 14 }) togetherWith fadeOut(tween(180))
                        },
                        label = "greeting",
                    ) { l ->
                        Text(l, fontSize = 25.sp, lineHeight = 35.sp, color = P.text, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(stringResource(R.string.home_hero_sub), fontSize = 13.sp, color = P.text3, textAlign = TextAlign.Center, lineHeight = 19.sp)
                    if (tip.isNotBlank()) {
                        Spacer(Modifier.height(16.dp))
                        AnimatedContent(
                            targetState = tip,
                            transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(160)) },
                            label = "tip",
                        ) { t ->
                            Text(
                                stringResource(R.string.tip_prefix) + " · " + t,
                                fontSize = 12.sp, lineHeight = 17.sp, color = P.accent, textAlign = TextAlign.Center,
                                modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(P.tintAccent).padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                    Spacer(Modifier.height(44.dp))
                }
            } else {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(tasks, key = { it.id }) { t -> TaskCard(t) }
                }
            }
        }
        if (hint.isNotBlank()) {
            ClipboardHintBar(
                text = hint,
                onUse = { AppController.useClipboardHint() },
                onDismiss = { AppController.dismissClipboardHint() },
            )
        }
        Surface(
            shape = RoundedCornerShape(26.dp), color = P.surface,
            border = BorderStroke(1.dp, P.border), shadowElevation = 2.dp,
            modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 8.dp),
        ) {
            Column(Modifier.padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = 10.dp)) {
                BasicTextField(
                    value = text, onValueChange = { text = it }, maxLines = 4,
                    textStyle = TextStyle(fontSize = 16.sp, color = P.text, lineHeight = 22.sp),
                    cursorBrush = SolidColor(P.accent),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    decorationBox = { inner ->
                        Box {
                            if (text.isEmpty()) {
                                Text(stringResource(R.string.home_hint), fontSize = 16.sp, color = P.text4, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            }
                            inner()
                        }
                    },
                )
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier.clip(CircleShape).background(if (audioOnly) P.tintAccent else P.subtle)
                            .clickable { audioOnly = !audioOnly }
                            .padding(start = 10.dp, end = 12.dp, top = 7.dp, bottom = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.MusicNote, null, tint = if (audioOnly) P.accent else P.text3, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(
                            stringResource(R.string.home_audio_only), fontSize = 13.sp,
                            color = if (audioOnly) P.accent else P.text2,
                            fontWeight = if (audioOnly) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    if (text.isBlank()) {
                        RoundIconBtn(Icons.Rounded.ContentPaste, style = "primary", onClick = { submitText(clipboardText(ctx)) })
                    } else {
                        RoundIconBtn(Icons.Rounded.ArrowUpward, style = "accent", onClick = { submitText(text) })
                    }
                }
            }
        }
    }
}

@Composable
private fun ClipboardHintBar(text: String, onUse: () -> Unit, onDismiss: () -> Unit) {
    val P = Glimmer
    val host = remember(text) {
        AppController.links(text).firstOrNull()?.let { l ->
            if (l.startsWith("magnet:", true)) "" else runCatching {
                val u = if (l.startsWith("www.", true)) "https://$l" else l
                Uri.parse(u).host?.removePrefix("www.").orEmpty()
            }.getOrDefault("")
        }.orEmpty()
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp).clip(RoundedCornerShape(16.dp))
            .background(P.tintAccent).clickable(onClick = onUse)
            .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Rounded.ContentPaste, null, tint = P.accent, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(8.dp))
        Text(
            if (host.isNotEmpty()) stringResource(R.string.clip_hint_host, host) else stringResource(R.string.clip_hint),
            fontSize = 14.sp, color = P.accent, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
        Text(
            stringResource(R.string.home_download), fontSize = 14.sp, color = P.accent, fontWeight = FontWeight.SemiBold,
            modifier = Modifier.clip(CircleShape).clickable(onClick = onUse).padding(horizontal = 10.dp, vertical = 6.dp),
        )
        RoundIconBtn(Icons.Rounded.Close, onClick = onDismiss, size = 32.dp, iconSize = 16.dp, tint = P.text3)
    }
}

@Composable
private fun TaskCard(t: DlTask) {
    val P = Glimmer
    val ctx = LocalContext.current
    Surface(shape = RoundedCornerShape(20.dp), color = P.surface, border = BorderStroke(1.dp, P.border)) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(P.subtle), contentAlignment = Alignment.Center) {
                    Icon(
                        if (t.audioOnly) Icons.Rounded.MusicNote else Icons.Rounded.Movie, null,
                        tint = P.text2, modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        t.title.ifBlank { if (t.state == TaskState.PARSING) stringResource(R.string.task_parsing) else t.url },
                        fontSize = 15.sp, fontWeight = FontWeight.Medium, color = P.text, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(taskMeta(t), fontSize = 12.sp, color = P.text3, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                when (t.state) {
                    TaskState.PARSING -> RoundIconBtn(Icons.Rounded.Close, { AppController.cancel(t) }, size = 36.dp, iconSize = 18.dp, tint = P.text3, desc = stringResource(R.string.task_cancel))
                    TaskState.QUEUED -> RoundIconBtn(Icons.Rounded.Close, { AppController.cancel(t) }, size = 36.dp, iconSize = 18.dp, tint = P.text3, desc = stringResource(R.string.task_cancel))
                    TaskState.DOWNLOADING -> RoundIconBtn(Icons.Rounded.Close, { AppController.cancel(t) }, size = 36.dp, iconSize = 18.dp, tint = P.text3, desc = stringResource(R.string.task_cancel))
                    TaskState.DONE -> Row {
                        RoundIconBtn(Icons.Rounded.PlayArrow, { AppController.openTask(t) }, size = 36.dp, iconSize = 20.dp, tint = P.accent, desc = stringResource(R.string.task_open))
                        RoundIconBtn(Icons.Rounded.Share, { AppController.shareUri(ctx, t.uri) }, size = 36.dp, iconSize = 18.dp, tint = P.text2, desc = stringResource(R.string.task_share))
                    }
                    TaskState.ERROR, TaskState.CANCELLED -> Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { AppController.retry(t) }) { Text(stringResource(R.string.task_retry), color = P.accent, fontSize = 14.sp) }
                        RoundIconBtn(Icons.Rounded.Close, { AppController.removeFinished(t) }, size = 34.dp, iconSize = 17.dp, tint = P.text3, desc = stringResource(R.string.task_remove))
                    }
                }
            }
            when (t.state) {
                TaskState.DOWNLOADING -> {
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { t.progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                        color = P.brand, trackColor = P.subtle,
                    )
                }
                TaskState.ERROR -> if (t.error.isNotBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Text(t.error, fontSize = 12.sp, color = P.err, lineHeight = 17.sp)
                }
                TaskState.DONE -> {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.task_done_saved, stringResource(kindRes(t.savedKind))),
                        fontSize = 12.sp, color = P.ok,
                    )
                }
                else -> Unit
            }
        }
    }
}

@Composable
private fun taskMeta(t: DlTask): String = when (t.state) {
    TaskState.QUEUED -> stringResource(R.string.task_queued)
    TaskState.PARSING -> stringResource(R.string.task_parsing)
    TaskState.DOWNLOADING -> {
        val parts = ArrayList<String>()
        parts.add("${(t.progress.coerceIn(0f, 1f) * 100).toInt()}%")
        if (t.phase == "processing") {
            parts.add(stringResource(R.string.task_merging))
        } else {
            fmtSpeed(t.speed).takeIf { it.isNotEmpty() }?.let { parts.add(it) }
            fmtSize(t.total).takeIf { it.isNotEmpty() }?.let { parts.add(it) }
        }
        parts.joinToString(" · ")
    }
    TaskState.DONE -> listOfNotNull(
        t.platform.takeIf { it.isNotBlank() },
        t.quality.takeIf { it.isNotBlank() },
        fmtSize(t.size).takeIf { it.isNotEmpty() },
    ).joinToString(" · ").ifEmpty { stringResource(R.string.task_done) }
    TaskState.CANCELLED -> stringResource(R.string.task_cancelled)
    TaskState.ERROR -> listOfNotNull(t.platform.takeIf { it.isNotBlank() }, t.quality.takeIf { it.isNotBlank() }).joinToString(" · ").ifEmpty { t.url }
}

private fun kindRes(kind: String): Int = when (kind) {
    "audio" -> R.string.kind_music
    "file" -> R.string.kind_download
    "image" -> R.string.kind_album
    else -> R.string.kind_album
}
