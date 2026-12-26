package app.glimmer.downloader

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import app.glimmer.downloader.ui.GlimmerApp
import app.glimmer.downloader.ui.theme.GlimmerTheme
import app.glimmer.downloader.ui.theme.isDarkTheme

class MainActivity : ComponentActivity() {
    private val askNotify = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppController.init(application)
        enableEdgeToEdge()
        if (savedInstanceState == null) handleIntent(intent)
        // 安卓 13+ 通知权限：稍微等一下再弹，不打断开场
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            window.decorView.postDelayed({
                if (!isFinishing && !isDestroyed &&
                    checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) runCatching { askNotify.launch(Manifest.permission.POST_NOTIFICATIONS) }
            }, 900)
        }
        setContent {
            val dark = isDarkTheme(AppController.themeMode)
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                            else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            GlimmerTheme(AppController.themeMode, AppController.palette) { GlimmerApp() }
        }
    }

    /** 从抖音/B站等 App「分享 → 拾光」：直接解析并开始下载（小白的默认行为）。 */
    private fun handleIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_SEND && intent.type?.startsWith("text/") == true) {
            val text = intent.getStringExtra(Intent.EXTRA_TEXT) ?: return
            AppController.submit(text)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        AppController.refreshClock()
        window.decorView.postDelayed({ if (!isFinishing && !isDestroyed) AppController.refreshClipboard() }, 600)
    }
}
