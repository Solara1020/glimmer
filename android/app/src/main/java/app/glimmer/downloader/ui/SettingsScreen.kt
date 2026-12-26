package app.glimmer.downloader.ui

import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.glimmer.downloader.AiController
import app.glimmer.downloader.AppController
import app.glimmer.downloader.R
import app.glimmer.downloader.ui.theme.Glimmer
import app.glimmer.downloader.ui.theme.GlimmerThemes
import app.glimmer.downloader.ui.theme.PHOTO_PALETTE_ID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** 设置（MIT 自写）：外观（深浅 / 6 套配色 / 称呼）、关于（版本 / 引擎 / 帮助 / 许可 / 推荐 / 源码 / 引导）。 */
@Composable
fun SettingsScreen() {
    val P = Glimmer
    val ctx = LocalContext.current
    var editName by remember { mutableStateOf(false) }
    var showLicense by remember { mutableStateOf(false) }
    var showHelp by remember { mutableStateOf(false) }
    var aiEdit by remember { mutableStateOf("") }
    var aiDraft by remember { mutableStateOf("") }
    val versionName = remember {
        runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull() ?: "0.2.1"
    }
    // 照片主题：系统相册选图（Photo Picker，无需存储权限）→ 手动裁切
    val photo = AppController.photoTheme
    val config = LocalConfiguration.current
    val portraitAspect = remember(config.screenWidthDp, config.screenHeightDp) {
        val w = config.screenWidthDp.toFloat()
        val h = config.screenHeightDp.toFloat()
        if (w > 0f && h > 0f) minOf(w, h) / maxOf(w, h) else 0.5f
    }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) AppController.beginPhotoPick(uri, portraitAspect)
    }
    val launchPick: () -> Unit = {
        if (!AppController.photoBusy) {
            pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }
    }
    val photoThumb by produceState<ImageBitmap?>(initialValue = null, photo?.bgPath) {
        value = if (photo == null) null else withContext(Dispatchers.IO) {
            runCatching {
                val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                BitmapFactory.decodeFile(photo.bgPath, opts)?.asImageBitmap()
            }.getOrNull()
        }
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
                    // 照片主题：选照片 → 手动裁切 → 整页照片背景 + 从照片自适应取色
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        val on = AppController.palette == PHOTO_PALETTE_ID
                        Box(
                            Modifier.size(44.dp).clip(CircleShape)
                                .background(if (photo != null) Color.Transparent else P.subtle)
                                .border(if (on) 2.dp else 1.dp, if (on) P.accent else P.border, CircleShape)
                                .clickable {
                                    if (photo != null) AppController.updatePalette(PHOTO_PALETTE_ID) else launchPick()
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (photo != null) {
                                val th = photoThumb
                                if (th != null) {
                                    Image(th, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize().clip(CircleShape))
                                } else {
                                    Box(Modifier.fillMaxSize().background(P.tintAccent))
                                }
                                if (on) {
                                    Box(
                                        Modifier.align(Alignment.BottomEnd).size(16.dp).clip(CircleShape).background(P.accent)
                                            .border(1.5.dp, P.surface, CircleShape),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Rounded.Check, null, tint = P.onAccent, modifier = Modifier.size(10.dp))
                                    }
                                }
                            } else {
                                Icon(Icons.Rounded.Add, null, tint = P.text2, modifier = Modifier.size(22.dp))
                            }
                        }
                        Spacer(Modifier.height(5.dp))
                        Text(
                            stringResource(if (photo != null) R.string.photo_theme_title else R.string.photo_theme_add),
                            fontSize = 11.sp, color = if (on) P.text else P.text3,
                            fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                }
                if (photo != null) {
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        PhotoActionChip(stringResource(R.string.photo_theme_replace), launchPick)
                        PhotoActionChip(stringResource(R.string.photo_theme_remove)) { AppController.removePhotoTheme() }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(stringResource(R.string.photo_theme_hint), fontSize = 11.sp, lineHeight = 16.sp, color = P.text3)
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

        // ---------------------------------------------------------------- 小拾（AI 助手）
        SectionTitle(stringResource(R.string.settings_group_ai))
        SettingsCard {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 4.dp)) {
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = P.text2, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.settings_ai_enable), fontSize = 15.sp, color = P.text)
                        Text(stringResource(R.string.settings_ai_enable_sum), fontSize = 12.sp, color = P.text3, lineHeight = 17.sp)
                    }
                    Switch(
                        checked = AiController.enabled,
                        onCheckedChange = { AiController.updateEnabled(it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = P.onAccent, checkedTrackColor = P.accent,
                            uncheckedThumbColor = P.text3, uncheckedTrackColor = P.subtle, uncheckedBorderColor = P.border,
                        ),
                    )
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(P.border))
                SettingsRowInner(
                    icon = Icons.Rounded.Link,
                    title = stringResource(R.string.settings_ai_url),
                    subtitle = AiController.baseUrl.ifBlank { stringResource(R.string.settings_ai_url_empty) },
                    onClick = { aiDraft = AiController.baseUrl; aiEdit = "url" },
                )
                Box(Modifier.fillMaxWidth().height(1.dp).background(P.border))
                SettingsRowInner(
                    icon = Icons.Rounded.Key,
                    title = stringResource(R.string.settings_ai_key),
                    subtitle = if (AiController.apiKey.isBlank()) stringResource(R.string.settings_ai_key_empty)
                               else stringResource(R.string.settings_ai_key_set, AiController.apiKey.takeLast(4)),
                    onClick = { aiDraft = AiController.apiKey; aiEdit = "key" },
                )
                Box(Modifier.fillMaxWidth().height(1.dp).background(P.border))
                SettingsRowInner(
                    icon = Icons.Rounded.SmartToy,
                    title = stringResource(R.string.settings_ai_model),
                    subtitle = AiController.model.ifBlank { stringResource(R.string.settings_ai_model_empty) },
                    onClick = { aiDraft = AiController.model; aiEdit = "model" },
                )
                Box(Modifier.fillMaxWidth().height(1.dp).background(P.border))
                SettingsRowInner(
                    icon = Icons.Rounded.Wifi,
                    title = stringResource(R.string.settings_ai_test),
                    subtitle = if (AiController.testBusy) stringResource(R.string.settings_ai_test_busy) else stringResource(R.string.settings_ai_test_sum),
                    onClick = { AiController.test() },
                )
                Box(Modifier.fillMaxWidth().height(1.dp).background(P.border))
                Text(
                    stringResource(R.string.settings_ai_privacy), fontSize = 11.sp, lineHeight = 17.sp, color = P.text3,
                    modifier = Modifier.padding(top = 10.dp, bottom = 10.dp),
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
                    icon = Icons.Rounded.Update,
                    title = stringResource(R.string.settings_check_update),
                    subtitle = when {
                        AppController.updateChecking -> stringResource(R.string.update_checking)
                        AppController.lastUpdateCheck > 0L -> stringResource(R.string.settings_last_check, fmtCheckedAgo(AppController.lastUpdateCheck))
                        else -> stringResource(R.string.settings_check_update_sum)
                    },
                    onClick = { AppController.runUpdateCheck(manual = true) },
                )
                Box(Modifier.fillMaxWidth().height(1.dp).background(P.border))
                // 自动检查更新开关（默认开；启动后每天最多检查一次，发现新版弹轻提示）
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Autorenew, null, tint = P.text2, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.settings_auto_update), fontSize = 15.sp, color = P.text)
                        Text(stringResource(R.string.settings_auto_update_sum), fontSize = 12.sp, color = P.text3, lineHeight = 17.sp)
                    }
                    Switch(
                        checked = AppController.autoCheckUpdate,
                        onCheckedChange = { AppController.updateAutoCheckUpdate(it) },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = P.onAccent, checkedTrackColor = P.accent,
                            uncheckedThumbColor = P.text3, uncheckedTrackColor = P.subtle, uncheckedBorderColor = P.border,
                        ),
                    )
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(P.border))
                SettingsRowInner(
                    icon = Icons.Rounded.Refresh,
                    title = stringResource(R.string.settings_engine),
                    subtitle = if (AppController.ytdlpVersion.isBlank()) stringResource(R.string.engine_loading) else "yt-dlp ${AppController.ytdlpVersion}",
                )
                Box(Modifier.fillMaxWidth().height(1.dp).background(P.border))
                SettingsRowInner(
                    icon = Icons.Rounded.HelpOutline,
                    title = stringResource(R.string.settings_help),
                    subtitle = stringResource(R.string.settings_help_sum),
                    onClick = { showHelp = true },
                )
                Box(Modifier.fillMaxWidth().height(1.dp).background(P.border))
                SettingsRowInner(
                    icon = Icons.Rounded.Description,
                    title = stringResource(R.string.settings_license),
                    subtitle = stringResource(R.string.settings_license_sum),
                    onClick = { showLicense = true },
                )
                Box(Modifier.fillMaxWidth().height(1.dp).background(P.border))
                SettingsRowInner(
                    icon = Icons.Rounded.Share,
                    title = stringResource(R.string.settings_share_app),
                    subtitle = stringResource(R.string.settings_share_app_sum),
                    onClick = { AppController.shareApp(ctx) },
                )
                Box(Modifier.fillMaxWidth().height(1.dp).background(P.border))
                SettingsRowInner(
                    icon = Icons.Rounded.Code,
                    title = stringResource(R.string.settings_source),
                    subtitle = "github.com/Solara1020/glimmer",
                    onClick = { AppController.openRepo(ctx) },
                )
                Box(Modifier.fillMaxWidth().height(1.dp).background(P.border))
                SettingsRowInner(
                    icon = Icons.Rounded.Replay,
                    title = stringResource(R.string.settings_replay),
                    subtitle = stringResource(R.string.settings_replay_sum),
                    onClick = { AppController.replayOnboarding() },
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

    if (aiEdit.isNotEmpty()) {
        val titleRes = when (aiEdit) {
            "url" -> R.string.settings_ai_edit_url_title
            "key" -> R.string.settings_ai_edit_key_title
            else -> R.string.settings_ai_edit_model_title
        }
        val hintRes = when (aiEdit) {
            "url" -> R.string.settings_ai_edit_url_hint
            "key" -> R.string.settings_ai_key_hint
            else -> R.string.settings_ai_edit_model_hint
        }
        AlertDialog(
            onDismissRequest = { aiEdit = "" },
            containerColor = P.surface, shape = RoundedCornerShape(22.dp),
            title = { Text(stringResource(titleRes), color = P.text, fontSize = 18.sp) },
            text = {
                Column {
                    OutlinedTextField(
                        value = aiDraft, onValueChange = { aiDraft = it }, singleLine = true,
                        placeholder = { Text(stringResource(hintRes), color = P.text4) },
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(stringResource(R.string.settings_ai_privacy), fontSize = 11.sp, lineHeight = 17.sp, color = P.text3)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    when (aiEdit) {
                        "url" -> AiController.updateBaseUrl(aiDraft)
                        "key" -> AiController.updateApiKey(aiDraft)
                        else -> AiController.updateModel(aiDraft)
                    }
                    aiEdit = ""
                }) { Text(stringResource(R.string.common_save), color = P.accent) }
            },
            dismissButton = { TextButton(onClick = { aiEdit = "" }) { Text(stringResource(R.string.common_cancel), color = P.text2) } },
        )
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
    if (showHelp) HelpDialog { showHelp = false }
}

/** 上次检查更新是多久以前（24 小时内用相对时间，再早显示日期时间） */
@Composable
private fun fmtCheckedAgo(ts: Long): String {
    val diff = (System.currentTimeMillis() - ts).coerceAtLeast(0L)
    return when {
        diff < 60_000L -> stringResource(R.string.time_just_now)
        diff < 3600_000L -> stringResource(R.string.time_minutes_ago, (diff / 60_000L).toInt())
        diff < 24 * 3600_000L -> stringResource(R.string.time_hours_ago, (diff / 3600_000L).toInt())
        else -> SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(ts))
    }
}

/** 使用帮助：小白问答（每条第一行是标题，后面是说明）。 */
@Composable
private fun HelpDialog(onClose: () -> Unit) {
    val P = Glimmer
    val ctx = LocalContext.current
    val items = remember { runCatching { ctx.resources.getStringArray(R.array.help_items).toList() }.getOrDefault(emptyList()) }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxWidth(0.92f).heightIn(max = 640.dp), shape = RoundedCornerShape(26.dp), color = P.surface) {
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BrandMark(24.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.help_title), fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = P.text, modifier = Modifier.weight(1f))
                    TextButton(onClick = onClose) { Text(stringResource(R.string.common_ok), color = P.accent) }
                }
                Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 6.dp)) {
                    items.forEach { raw ->
                        val parts = raw.split("\n", limit = 2)
                        Text(parts.getOrNull(0).orEmpty(), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = P.text, modifier = Modifier.padding(top = 12.dp))
                        Text(parts.getOrNull(1).orEmpty(), fontSize = 13.sp, lineHeight = 20.sp, color = P.text2, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun PhotoActionChip(text: String, onClick: () -> Unit) {
    val P = Glimmer
    Text(
        text, fontSize = 12.sp, color = P.accent, fontWeight = FontWeight.Medium,
        modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(P.tintAccent)
            .clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 6.dp),
    )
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
