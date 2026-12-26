package app.glimmer.downloader

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * 检查更新（MIT 自写）：读取仓库里的 update/latest.json（4 个入口依次尝试，国内优先），
 * 只做「提示 + 打开下载链接 / 发布页」，不在应用内静默安装，也不自动下载 APK。
 */
object Updater {
    data class Info(
        val versionName: String,
        val versionCode: Int,
        val apk: String,
        val size: Long = 0L,
        val sha256: String = "",
        val notes: List<String> = emptyList(),
    )

    const val RELEASE_PAGE = "https://github.com/Solara1020/glimmer/releases/latest"
    private const val APK_BASE = "https://github.com/Solara1020/glimmer/releases/download"
    private const val MIRROR = "https://gh-proxy.com/"

    /** 更新清单入口（按顺序尝试；jsDelivr 国内一般最快） */
    val manifestUrls: List<String> = listOf(
        "https://cdn.jsdelivr.net/gh/Solara1020/glimmer@main/update/latest.json",
        "https://gh-proxy.com/https://raw.githubusercontent.com/Solara1020/glimmer/main/update/latest.json",
        "https://ghproxy.net/https://raw.githubusercontent.com/Solara1020/glimmer/main/update/latest.json",
        "https://raw.githubusercontent.com/Solara1020/glimmer/main/update/latest.json",
    )

    /** 自动检查间隔：24 小时 */
    const val AUTO_CHECK_INTERVAL_MS = 24L * 60 * 60 * 1000

    /** 纯逻辑：latest 的 versionCode 是否比当前大 */
    fun isNewer(latestCode: Int, currentCode: Int): Boolean = latestCode > currentCode

    /** 纯逻辑：是否到了自动检查的时间（开关开着 + 从未检查过或距上次 ≥ 24 小时） */
    fun shouldAutoCheck(enabled: Boolean, nowMs: Long, lastCheckMs: Long): Boolean =
        enabled && (lastCheckMs <= 0L || nowMs - lastCheckMs >= AUTO_CHECK_INTERVAL_MS)

    /** 纯逻辑：是否弹更新提示（比当前新；自动检查跳过用户已忽略的版本；手动检查总会弹） */
    fun shouldPrompt(info: Info, currentCode: Int, manual: Boolean, ignoredCode: Int): Boolean =
        isNewer(info.versionCode, currentCode) && (manual || info.versionCode != ignoredCode)

    /** 纯逻辑：镜像优先的 APK 直链（mirrored=false 为 GitHub 原始链接） */
    fun apkUrl(info: Info, mirrored: Boolean = true): String {
        val raw = "$APK_BASE/v${info.versionName}/${info.apk}"
        return if (mirrored) MIRROR + raw else raw
    }

    /** 解析 latest.json；必填字段缺失时返回 null */
    fun parse(json: String): Info? = runCatching {
        val o = JSONObject(json)
        val name = o.optString("versionName").trim()
        val code = o.optInt("versionCode", 0)
        val apk = o.optString("apk").trim()
        if (name.isEmpty() || code <= 0 || apk.isEmpty()) return null
        val notes = ArrayList<String>()
        val arr = o.optJSONArray("notes")
        if (arr != null) {
            for (i in 0 until arr.length()) {
                val s = arr.optString(i).trim()
                if (s.isNotEmpty()) notes.add(s)
            }
        }
        Info(name, code, apk, o.optLong("size", 0L), o.optString("sha256"), notes)
    }.getOrNull()

    private fun fetchText(url: String): String? = runCatching {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 6000
            readTimeout = 6000
            instanceFollowRedirects = true
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "Glimmer-Updater")
        }
        try {
            if (conn.responseCode !in 200..299) return@runCatching null
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    /**
     * 依次尝试各个入口：发现比当前新的版本立刻返回（不被缓存了旧版本的镜像卡住）；
     * 都不比当前新时返回读到的最高版本（给「已是最新」用）；全部失败返回 null。
     */
    suspend fun fetchLatest(currentCode: Int = 0): Info? = withContext(Dispatchers.IO) {
        var best: Info? = null
        for (u in manifestUrls) {
            val info = fetchText(u)?.let { parse(it) } ?: continue
            if (info.versionCode > currentCode) return@withContext info
            if (best == null || info.versionCode > best.versionCode) best = info
        }
        best
    }
}
