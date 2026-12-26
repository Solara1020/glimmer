package app.glimmer.downloader.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.glimmer.downloader.AiController
import app.glimmer.downloader.AppController
import app.glimmer.downloader.ChatMsg
import app.glimmer.downloader.R
import app.glimmer.downloader.clipboardText
import app.glimmer.downloader.ui.theme.Glimmer

/**
 * 小拾页（MIT clean-room 自写）：
 *  - 未启用：引导页 + 「去设置开启」；
 *  - 已启用：顶部标题 + 清空；未配好接口时的提示条；欢迎页（示例句可点）；
 *    气泡对话（用户 / 小拾 / 本机提示）、思考中、错误行、输入框（粘贴 / 发送）。
 */
@Composable
fun XiaoshiScreen() {
    val P = Glimmer
    val ctx = LocalContext.current
    val enabled = AiController.enabled
    val configured = AiController.configured
    val busy = AiController.busy
    val error = AiController.error
    val messages = AiController.messages
    var input by rememberSaveable { mutableStateOf("") }
    val focusManager = LocalFocusManager.current
    val listState = rememberLazyListState()

    fun send(raw: String) {
        val t = raw.trim()
        if (t.isEmpty() || busy) return
        AiController.send(t)
        input = ""
        runCatching { focusManager.clearFocus() }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 10.dp, top = 10.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.AutoAwesome, null, tint = P.accent, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.tab_ai), fontSize = 21.sp, fontWeight = FontWeight.SemiBold, color = P.text)
                Text(stringResource(R.string.ai_header_sub), fontSize = 12.sp, color = P.text3)
            }
            if (enabled && messages.isNotEmpty()) {
                TextButton(onClick = { AiController.clearChat() }) {
                    Text(stringResource(R.string.ai_clear), color = P.text3, fontSize = 13.sp)
                }
            }
        }

        if (!enabled) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 30.dp),
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.size(76.dp).clip(CircleShape).background(P.tintAccent), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = P.accent, modifier = Modifier.size(36.dp))
                }
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.ai_off_title), fontSize = 19.sp, fontWeight = FontWeight.SemiBold, color = P.text)
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.ai_off_body), fontSize = 13.sp, lineHeight = 20.sp,
                    color = P.text2, textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(18.dp))
                Surface(
                    shape = RoundedCornerShape(999.dp), color = P.primary,
                    modifier = Modifier.clip(RoundedCornerShape(999.dp)).clickable { AppController.requestSettings() },
                ) {
                    Text(
                        stringResource(R.string.ai_go_settings), color = P.onPrimary, fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                    )
                }
            }
        } else {
            if (!configured) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(14.dp)).background(P.tintAccent)
                        .clickable { AppController.requestSettings() }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Settings, null, tint = P.accent, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(R.string.ai_need_config), fontSize = 12.sp, lineHeight = 17.sp,
                        color = P.accent, modifier = Modifier.weight(1f),
                    )
                }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (messages.isEmpty() && !busy) {
                    WelcomePanel { ex -> send(ex) }
                } else {
                    LaunchedEffect(messages.size, busy) {
                        val n = messages.size + if (busy) 1 else 0
                        if (n > 0) runCatching { listState.animateScrollToItem(n - 1) }
                    }
                    LazyColumn(
                        state = listState, modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        itemsIndexed(messages) { _, m -> ChatBubble(m) }
                        if (busy) item(key = "thinking") { NoteBubble(stringResource(R.string.ai_thinking)) }
                    }
                }
            }
            if (error.isNotBlank()) {
                Text(
                    error, fontSize = 12.sp, lineHeight = 17.sp, color = P.err,
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp),
                )
            }
            Surface(
                shape = RoundedCornerShape(26.dp), color = P.surface,
                border = BorderStroke(1.dp, P.border), shadowElevation = 2.dp,
                modifier = Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 8.dp),
            ) {
                Row(
                    Modifier.padding(start = 16.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicTextField(
                        value = input, onValueChange = { input = it }, maxLines = 4,
                        textStyle = TextStyle(fontSize = 15.sp, color = P.text, lineHeight = 21.sp),
                        cursorBrush = SolidColor(P.accent),
                        modifier = Modifier.weight(1f),
                        decorationBox = { inner ->
                            Box {
                                if (input.isEmpty()) {
                                    Text(
                                        stringResource(R.string.ai_input_hint), fontSize = 15.sp, color = P.text4,
                                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                inner()
                            }
                        },
                    )
                    Spacer(Modifier.width(8.dp))
                    if (input.isBlank()) {
                        RoundIconBtn(Icons.Rounded.ContentPaste, style = "primary", onClick = {
                            val c = clipboardText(ctx)
                            if (c.isNotBlank()) input = c
                        })
                    } else {
                        RoundIconBtn(Icons.Rounded.ArrowUpward, style = "accent", onClick = { send(input) })
                    }
                }
            }
        }
    }
}

@Composable
private fun WelcomePanel(onExample: (String) -> Unit) {
    val P = Glimmer
    val examples = stringArrayResource(R.array.ai_examples)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 26.dp),
        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(64.dp).clip(CircleShape).background(P.tintAccent), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.AutoAwesome, null, tint = P.accent, modifier = Modifier.size(30.dp))
        }
        Spacer(Modifier.height(14.dp))
        Text(stringResource(R.string.ai_welcome_title), fontSize = 21.sp, fontWeight = FontWeight.SemiBold, color = P.text)
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.ai_welcome_body), fontSize = 13.sp, lineHeight = 20.sp,
            color = P.text2, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(18.dp))
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            examples.forEach { ex ->
                Surface(
                    shape = RoundedCornerShape(14.dp), color = P.surface, border = BorderStroke(1.dp, P.border),
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable { onExample(ex) },
                ) {
                    Text(ex, fontSize = 13.sp, color = P.text2, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp))
                }
            }
        }
    }
}

@Composable
private fun ChatBubble(m: ChatMsg) {
    val P = Glimmer
    when (m.role) {
        "user" -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Text(
                m.text, fontSize = 15.sp, lineHeight = 21.sp, color = P.onAccent,
                modifier = Modifier.widthIn(max = 290.dp)
                    .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomEnd = 6.dp, bottomStart = 18.dp))
                    .background(P.accent).padding(horizontal = 13.dp, vertical = 9.dp),
            )
        }
        "assistant" -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
            Text(
                m.text, fontSize = 15.sp, lineHeight = 21.sp, color = P.text,
                modifier = Modifier.widthIn(max = 300.dp)
                    .clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 6.dp))
                    .background(P.surface)
                    .border(1.dp, P.border, RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 6.dp))
                    .padding(horizontal = 13.dp, vertical = 9.dp),
            )
        }
        else -> NoteBubble(m.text)
    }
}

@Composable
private fun NoteBubble(text: String) {
    val P = Glimmer
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        Text(
            text, fontSize = 12.sp, lineHeight = 18.sp, color = P.text3, textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 300.dp).clip(RoundedCornerShape(12.dp))
                .background(P.subtle).padding(horizontal = 11.dp, vertical = 6.dp),
        )
    }
}
