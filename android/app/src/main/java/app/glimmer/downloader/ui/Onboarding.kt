package app.glimmer.downloader.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.glimmer.downloader.AppController
import app.glimmer.downloader.R
import app.glimmer.downloader.ui.theme.Glimmer

private class ObPage(val icon: ImageVector?, val title: Int, val body: Int)

/** 第一次打开时的 3 页欢迎引导（MIT 自写）：可跳过；设置里可以再看一遍。 */
@Composable
fun WelcomeDialog() {
    val P = Glimmer
    var i by rememberSaveable { mutableIntStateOf(0) }
    val pages = listOf(
        ObPage(null, R.string.ob1_title, R.string.ob1_body),
        ObPage(Icons.Rounded.ContentPaste, R.string.ob2_title, R.string.ob2_body),
        ObPage(Icons.Rounded.Palette, R.string.ob3_title, R.string.ob3_body),
    )
    val last = i == pages.lastIndex
    Dialog(onDismissRequest = { AppController.finishOnboarding() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxWidth(0.92f), shape = RoundedCornerShape(26.dp), color = P.surface) {
            Column(Modifier.padding(start = 22.dp, end = 22.dp, top = 16.dp, bottom = 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BrandMark(24.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.ob_brand), fontSize = 14.sp, color = P.text3, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    TextButton(onClick = { AppController.finishOnboarding() }) {
                        Text(stringResource(R.string.ob_skip), color = P.text3, fontSize = 13.sp)
                    }
                }
                Spacer(Modifier.height(8.dp))
                AnimatedContent(
                    targetState = i,
                    transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(140)) },
                    modifier = Modifier.fillMaxWidth().height(250.dp),
                    label = "ob",
                ) { idx ->
                    val p = pages[idx]
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (p.icon == null) {
                            BrandMark(76.dp, bob = true)
                        } else {
                            Box(Modifier.size(76.dp).clip(CircleShape).background(P.tintAccent), contentAlignment = Alignment.Center) {
                                Icon(p.icon, null, tint = P.accent, modifier = Modifier.size(36.dp))
                            }
                        }
                        Spacer(Modifier.height(18.dp))
                        Text(stringResource(p.title), fontSize = 21.sp, fontWeight = FontWeight.SemiBold, color = P.text, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(10.dp))
                        Text(stringResource(p.body), fontSize = 14.sp, lineHeight = 22.sp, color = P.text2, textAlign = TextAlign.Center)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                        pages.indices.forEach { k ->
                            Box(
                                Modifier.size(if (k == i) 8.dp else 6.dp).clip(CircleShape)
                                    .background(if (k == i) P.accent else P.border),
                            )
                        }
                    }
                    Button(
                        onClick = { if (last) AppController.finishOnboarding() else i++ },
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = P.primary, contentColor = P.onPrimary),
                    ) {
                        Text(stringResource(if (last) R.string.ob_start else R.string.ob_next), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
