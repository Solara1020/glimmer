package app.glimmer.downloader

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 下载前台服务（dataSync）：
 *  - 下载/解析进行中时显示一条低打扰的进度通知（约 1.4 秒刷新一次，系统通知栏本身会节流）；
 *  - 没有活动任务时自动 stopSelf；
 *  - Android 14+ 在清单里声明了 foregroundServiceType="dataSync"；Android 15 后台 6h/24h 上限由系统处理。
 */
class DownloadService : Service() {
    companion object {
        const val CHANNEL_ID = "glimmer_downloads"
        const val NOTIF_ID = 1001

        fun start(ctx: Context) {
            runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, DownloadService::class.java)) }
        }

        fun stop(ctx: Context) {
            runCatching { ctx.stopService(Intent(ctx, DownloadService::class.java)) }
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var ticker: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
        try {
            val n = buildNotification(getString(R.string.notif_preparing), 0, true)
            if (Build.VERSION.SDK_INT >= 29) startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
            else startForeground(NOTIF_ID, n)
        } catch (e: Exception) {
            stopSelf()
            return
        }
        ensureTicker()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureTicker()
        return START_NOT_STICKY
    }

    private fun ensureTicker() {
        if (ticker?.isActive == true) return
        ticker = scope.launch {
            while (isActive) {
                val t = AppController.activeTask()
                if (t == null) {
                    stopSelf()
                    break
                }
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                val text = when (t.state) {
                    TaskState.PARSING -> getString(R.string.notif_parsing)
                    else -> {
                        val pct = (t.progress.coerceIn(0f, 1f) * 100).toInt()
                        val name = t.title.ifBlank { getString(R.string.app_name) }
                        if (t.title.isNotBlank()) "$name · $pct%" else getString(R.string.notif_preparing)
                    }
                }
                val indeterminate = t.state != TaskState.DOWNLOADING || t.progress <= 0f
                runCatching { nm.notify(NOTIF_ID, buildNotification(text, (t.progress * 1000).toInt(), indeterminate)) }
                delay(700)
            }
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val ch = NotificationChannel(CHANNEL_ID, getString(R.string.notif_channel), NotificationManager.IMPORTANCE_LOW).apply {
                setShowBadge(false)
                enableVibration(false)
                setSound(null, null)
            }
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(ch)
        }
    }

    private fun buildNotification(text: String, progress: Int, indeterminate: Boolean): Notification {
        val pi = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setContentIntent(pi)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .apply { if (indeterminate) setProgress(0, 0, true) else setProgress(1000, progress.coerceIn(0, 1000), false) }
            .build()
    }

    override fun onDestroy() {
        ticker?.cancel()
        scope.cancel()
        super.onDestroy()
    }
}
