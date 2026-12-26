package app.glimmer.downloader

import android.content.ComponentName
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture

/** 要播放的一个文件：视频或音频（uri 来自 MediaStore / 下载完成）。 */
data class PlayItem(val uri: String, val title: String, val platform: String = "", val audio: Boolean = false)

/**
 * 播放器连接（MIT 自写）：连接 PlaybackService 的 MediaSession，全程只维持一个 MediaController；
 * 界面通过 [tick] 感知播放事件，并按 250ms 轮询进度。
 */
object PlayerHub {
    var controller by mutableStateOf<MediaController?>(null)
        private set
    var tick by mutableIntStateOf(0)
        private set
    private var future: ListenableFuture<MediaController>? = null

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            tick++
        }
    }

    fun ensureConnected(ctx: Context) {
        if (controller != null || future != null) return
        val app = ctx.applicationContext
        val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
        val f = MediaController.Builder(app, token).buildAsync()
        future = f
        f.addListener({
            runCatching {
                val c = f.get()
                c.addListener(listener)
                controller = c
                tick++
            }.onFailure {
                future = null
            }
        }, ContextCompat.getMainExecutor(app))
    }

    /** 停止并清空当前播放（关闭播放器界面时用），通知栏条目随之消失 */
    fun stopAndClear() {
        val c = controller ?: return
        runCatching {
            c.stop()
            c.clearMediaItems()
        }
        tick++
    }
}
