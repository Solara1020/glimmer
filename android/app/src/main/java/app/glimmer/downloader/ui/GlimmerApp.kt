package app.glimmer.downloader.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.glimmer.downloader.AppController
import app.glimmer.downloader.R
import app.glimmer.downloader.ui.theme.Glimmer

/** 三页骨架：首页 / 文件 / 设置（小白无脑，就三块）。 */
@Composable
fun GlimmerApp() {
    val P = Glimmer
    var tab by rememberSaveable { mutableStateOf("home") }
    LaunchedEffect(tab) {
        AppController.homeVisible = tab == "home"
        if (tab == "home") AppController.refreshClock()
        if (tab == "files") AppController.reloadHistory()
    }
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
}
