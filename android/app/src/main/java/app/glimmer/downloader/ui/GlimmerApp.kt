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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.glimmer.downloader.AppController
import app.glimmer.downloader.PhotoTheme
import app.glimmer.downloader.R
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
    // 「重新解析」等请求回首页
    val ht = AppController.homeTick
    LaunchedEffect(ht) { if (ht > 0) tab = "home" }

    Box(Modifier.fillMaxSize().background(P.bg)) {
        if (photoOn) PhotoBackdrop(photo!!)
        Scaffold(
            containerColor = P.bg,
            bottomBar = {
                NavigationBar(containerColor = P.surface, tonalElevation = 0.dp) {
                    listOf(
                        Triple("home", R.string.tab_home, Icons.Rounded.Home),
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
