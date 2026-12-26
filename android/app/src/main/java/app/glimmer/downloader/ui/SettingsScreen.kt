package app.glimmer.downloader.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.glimmer.downloader.AppController
import app.glimmer.downloader.R
import app.glimmer.downloader.ui.theme.Glimmer
import app.glimmer.downloader.ui.theme.GlimmerThemes

/** 设置（MIT 自写）：外观（深浅 / 6 套配色 / 称呼）、关于（版本 / 引擎 / 开源许可）。 */
@Composable
fun SettingsScreen() {
    val P = Glimmer
    val ctx = LocalContext.current
    var editName by remember { mutableStateOf(false) }
    var showLicense by remember { mutableStateOf(false) }
    val versionName = remember {
        runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "0.1.0"
    }

    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
    ) {
        Text(
            stringResource(R.string.tab_settings), fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = P.text,
            modifier = Modifier.padding(start = 4.dp, top = 14.dp, bottom = 12.dp),
        )
        // ---------------------------------------------------------------- 外观
        SectionTitle(stringResource(R.string.settings_group_look))
        SettingsCard {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Palette, null, tint = P.text2, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.settings_dark_mode), fontSize = 15.sp, color = P.text, modifier = Modifier.weight(1f))
                    Row(Modifier.clip(RoundedCornerShape(12.dp)).border(1.dp, P.border, RoundedCornerShape(12.dp)).padding(3.dp)) {
                        listOf("system" to R.string.mode_system, "light" to R.string.mode_light, "dark" to R.string.mode_dark).forEach { (mode, res) ->
                            val on = AppController.themeMode == mode
                            Box(
                                Modifier.clip(RoundedCornerShape(9.dp)).background(if (on) P.selected else Color.Transparent)
                                    .clickable { AppController.updateThemeMode(mode) }.padding(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Text(stringResource(res), fontSize = 13.sp, color = if (on) P.text else P.text3, fontWeight = if (on) FontWeight.Medium else FontWeight.Normal)
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(P.border))
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.settings_palette), fontSize = 15.sp, color = P.text)
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    GlimmerThemes.all.forEach { spec ->
                        val on = AppController.palette == spec.id
                        val prev = spec.light
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                Modifier.size(44.dp).clip(CircleShape).background(prev.bg)
                                    .border(if (on) 2.dp else 1.dp, if (on) prev.accent else P.border, CircleShape)
                                    .clickable { AppController.updatePalette(spec.id) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(Modifier.size(24.dp).clip(CircleShape).background(prev.brand), contentAlignment = Alignment.Center) {
                                    Box(Modifier.size(10.dp).clip(CircleShape).background(prev.surface))
                                }
                                if (on) {
                                    Box(
                                        Modifier.align(Alignment.BottomEnd).size(16.dp).clip(CircleShape).background(prev.accent)
                                            .border(1.5.dp, prev.bg, CircleShape),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Rounded.Check, null, tint = Color.White, modifier = Modifier.size(10.dp))
                                    }
                                }
                            }
                            Spacer(Modifier.height(5.dp))
                            Text(stringResource(spec.nameRes), fontSize = 11.sp, color = if (on) P.text else P.text3, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal)
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(P.border))
                SettingsRowInner(
                    icon = Icons.Rounded.Edit,
                    title = stringResource(R.string.settings_nickname),
                    subtitle = AppController.nickname.ifBlank { stringResource(R.string.settings_nickname_empty) },
                    onClick = { editName = true },
                )
            }
        }
        Spacer(Modifier.height(18.dp))

        // ---------------------------------------------------------------- 关于
        SectionTitle(stringResource(R.string.settings_group_about))
        SettingsCard {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                SettingsRowInner(
                    icon = Icons.Rounded.Info,
                    title = stringResource(R.string.settings_version),
                    subtitle = "Glimmer ${versionName} · MIT",
                )
                Box(Modifier.fillMaxWidth().height(1.dp).background(P.border))
                SettingsRowInner(
                    icon = Icons.Rounded.Refresh,
                    title = stringResource(R.string.settings_engine),
                    subtitle = if (AppController.ytdlpVersion.isBlank()) stringResource(R.string.engine_loading) else "yt-dlp ${AppController.ytdlpVersion}",
                )
                Box(Modifier.fillMaxWidth().height(1.dp).background(P.border))
                SettingsRowInner(
                    icon = Icons.Rounded.Description,
                    title = stringResource(R.string.settings_license),
                    subtitle = stringResource(R.string.settings_license_sum),
                    onClick = { showLicense = true },
                )
            }
        }
        Spacer(Modifier.height(22.dp))
        Text(
            stringResource(R.string.settings_footer, versionName),
            fontSize = 12.sp, color = P.text3, modifier = Modifier.padding(horizontal = 6.dp).fillMaxWidth(),
        )
        Spacer(Modifier.height(16.dp))
    }

    if (editName) {
        var name by remember { mutableStateOf(AppController.nickname) }
        AlertDialog(
            onDismissRequest = { editName = false },
            containerColor = P.surface, shape = RoundedCornerShape(22.dp),
            title = { Text(stringResource(R.string.settings_nickname_title), color = P.text, fontSize = 18.sp) },
            text = {
                Column {
                    OutlinedTextField(value = name, onValueChange = { name = it.take(12) }, singleLine = true,
                        placeholder = { Text(stringResource(R.string.settings_nickname_hint), color = P.text4) })
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(R.string.settings_nickname_tip), fontSize = 12.sp, color = P.text3)
                }
            },
            confirmButton = { TextButton(onClick = { AppController.updateNickname(name); editName = false }) { Text(stringResource(R.string.common_save), color = P.accent) } },
            dismissButton = { TextButton(onClick = { editName = false }) { Text(stringResource(R.string.common_cancel), color = P.text2) } },
        )
    }
    if (showLicense) {
        AlertDialog(
            onDismissRequest = { showLicense = false },
            containerColor = P.surface, shape = RoundedCornerShape(22.dp),
            title = { Text(stringResource(R.string.settings_license), color = P.text, fontSize = 18.sp) },
            text = { Text(stringResource(R.string.license_body, versionName), color = P.text2, fontSize = 13.sp, lineHeight = 20.sp, modifier = Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = { TextButton(onClick = { showLicense = false }) { Text(stringResource(R.string.common_ok), color = P.accent) } },
        )
    }
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    val P = Glimmer
    Surface(shape = RoundedCornerShape(18.dp), color = P.surface, border = BorderStroke(1.dp, P.border), modifier = Modifier.fillMaxWidth()) {
        content()
    }
}

@Composable
private fun SettingsRowInner(icon: ImageVector, title: String, subtitle: String, onClick: (() -> Unit)? = null) {
    val P = Glimmer
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = P.text2, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, color = P.text)
            if (subtitle.isNotBlank()) Text(subtitle, fontSize = 12.sp, color = P.text3, lineHeight = 17.sp)
        }
    }
}
