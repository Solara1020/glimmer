package app.glimmer.downloader.ui

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.glimmer.downloader.AppController
import app.glimmer.downloader.PhotoTheme
import app.glimmer.downloader.R
import app.glimmer.downloader.Updater
import app.glimmer.downloader.ui.theme.Glimmer
import app.glimmer.downloader.ui.theme.PHOTO_PALETTE_ID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 应用骨架（MIT 自写）：三页（首页 / 文件 / 设置）+ 顶部小提示 + 首次欢迎引导；
 * 照片主题时在最底层铺照片背景（轻模糊 + 自适应蒙版）；最上层依次是照片裁切、内置播放器。
 */
@Composable
fun GlimmerApp() {
    val P = Glimmer
    var tab by rememberSaveable { mutableStateOf("home") }
    val photo = AppController.photoTheme
    val photoOn = AppController.palette == PHOTO_PALETTE_ID && photo != null
    LaunchedEffect(tab) {
        AppController.homeVisible = tab == "home"
        if (tab == "home") AppController.refreshClock()
        if (tab == "files") AppController.reloadHistory()
    }
    // 「重新解析」等请求回首页；小拾「去设置」跳到设置
    val ht = AppController.homeTick
    LaunchedEffect(ht) { if (ht > 0) tab = "home" }
    val st = AppController.settingsTick
    LaunchedEffect(st) { if (st > 0) tab = "settings" }

    Box(Modifier.fillMaxSize().background(P.bg)) {
        if (photoOn) PhotoBackdrop(photo!!)
        Scaffold(
            containerColor = P.bg,
            bottomBar = {
                NavigationBar(containerColor = P.surface, tonalElevation = 0.dp) {
                    listOf(
                        Triple("home", R.string.tab_home, Icons.Rounded.Home),
                        Triple("ai", R.string.tab_ai, Icons.Rounded.AutoAwesome),
                        Triple("files", R.string.tab_files, Icons.Rounded.Folder),
                        Triple("settings", R.string.tab_settings, Icons.Rounded.Settings),
                    ).forEach { (key, res, icon) ->
                        NavigationBarItem(
                            selected = tab == key,
                            onClick = { tab = key },
                            icon = { Icon(icon, contentDescription = null) },
                            label = { Text(stringResource(res), fontSize = 12.sp) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = P.accent, selectedTextColor = P.accent,
                                indicatorColor = P.tintAccent,
                                unselectedIconColor = P.text3, unselectedTextColor = P.text3,
                            ),
                        )
                    }
                }
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                when (tab) {
                    "ai" -> XiaoshiScreen()
                    "files" -> FilesScreen()
                    "settings" -> SettingsScreen()
                    else -> HomeScreen()
                }
            }
        }
        // 顶部小提示（保存成功 / 导出结果 / 收藏等），3 秒自动消失
        AnimatedVisibility(
            visible = AppController.banner.isNotBlank(),
            enter = fadeIn(tween(180)) + slideInVertically(tween(220)) { -it / 2 },
            exit = fadeOut(tween(220)) + slideOutVertically(tween(220)) { -it / 2 },
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 38.dp, start = 26.dp, end = 26.dp),
        ) {
            Surface(shape = RoundedCornerShape(999.dp), color = P.primary, shadowElevation = 4.dp) {
                Text(
                    AppController.banner, color = P.onPrimary, fontSize = 13.sp, lineHeight = 18.sp,
                    textAlign = TextAlign.Center, maxLines = 2,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
                )
            }
        }
    }
    // 自动 / 手动检查更新共用同一个弹窗：发现新版时展示更新内容与大小；播放器 / 裁切 / 引导打开时先等一等
    val upd = AppController.updateAvailable
    if (upd != null && AppController.nowPlaying == null && AppController.pendingCrop == null && !AppController.showOnboarding) {
        UpdateDialog(upd)
    }
    if (AppController.showOnboarding && AppController.nowPlaying == null && AppController.pendingCrop == null) WelcomeDialog()
    // 照片主题第 2 步：手动裁切
    val crop = AppController.pendingCrop
    if (crop != null) {
        PhotoCropScreen(
            req = crop,
            onCancel = { AppController.cancelPhotoCrop() },
            onDone = { rect -> AppController.confirmPhotoCrop(rect) },
        )
    }
    // 内置播放器（全屏覆盖，返回即停播）
    val playing = AppController.nowPlaying
    if (playing != null) PlayerScreen(playing)
}

/** 发现新版本弹窗：更新说明、安装包大小、「立即下载」（镜像直链 / 浏览器下载）、「稍后再说」、「跳过此版本」 */
@Composable
private fun UpdateDialog(info: Updater.Info) {
    val P = Glimmer
    val ctx = LocalContext.current
    AlertDialog(
        onDismissRequest = { AppController.dismissUpdatePrompt() },
        containerColor = P.surface, shape = RoundedCornerShape(22.dp),
        title = { Text(stringResource(R.string.update_found_title, info.versionName), color = P.text, fontSize = 18.sp) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (info.notes.isNotEmpty()) {
                    Text(stringResource(R.string.update_notes_title), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = P.text2)
                    Spacer(Modifier.height(6.dp))
                    info.notes.forEach { n ->
                        Text("· $n", fontSize = 13.sp, lineHeight = 20.sp, color = P.text2, modifier = Modifier.padding(bottom = 3.dp))
                    }
                    Spacer(Modifier.height(8.dp))
                }
                if (info.size > 0) {
                    Text(stringResource(R.string.update_size, fmtSize(info.size)), fontSize = 12.sp, color = P.text3)
                    Spacer(Modifier.height(8.dp))
                }
                Text(
                    stringResource(R.string.update_release_page), fontSize = 13.sp, color = P.accent, fontWeight = FontWeight.Medium,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp))
                        .clickable { AppController.openUrl(ctx, Updater.RELEASE_PAGE) }
                        .padding(vertical = 4.dp),
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    stringResource(R.string.update_skip_version), fontSize = 12.sp, color = P.text3,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp))
                        .clickable { AppController.skipUpdateVersion() }
                        .padding(vertical = 4.dp),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { AppController.downloadUpdate(info) }) {
                Text(stringResource(R.string.update_now), color = P.accent, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = { AppController.dismissUpdatePrompt() }) {
                Text(stringResource(R.string.update_later), color = P.text2)
            }
        },
    )
}

/** 照片主题背景：预模糊的照片铺满全屏 + 按当前深浅样式加渐变蒙版，保证上面的半透明卡片和文字看得清 */
@Composable
private fun PhotoBackdrop(photo: PhotoTheme) {
    val dark = Glimmer.dark
    val bg by produceState<ImageBitmap?>(initialValue = null, photo.bgPath) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val opts = BitmapFactory.Options().apply { inPreferredConfig = android.graphics.Bitmap.Config.ARGB_8888 }
                BitmapFactory.decodeFile(photo.bgPath, opts)?.asImageBitmap()
            }.getOrNull()
        }
    }
    Box(Modifier.fillMaxSize().background(if (dark) Color(0xFF121016) else Color(0xFFF2EEF4))) {
        val image = bg
        if (image != null) {
            Image(image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        val scrim = if (dark) {
            listOf(Color.Black.copy(alpha = 0.40f), Color(0xFF0C0A10).copy(alpha = 0.66f))
        } else {
            listOf(Color.White.copy(alpha = 0.32f), Color(0xFFF8F4F9).copy(alpha = 0.66f))
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(scrim)))
    }
}
