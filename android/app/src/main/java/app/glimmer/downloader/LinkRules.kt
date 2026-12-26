package app.glimmer.downloader

import java.net.URI

/** 纯 Kotlin 规则（不依赖 Android，方便单测）：从分享文案里找链接、取域名。 */
object LinkRules {
    private val LINK_RE = Regex("""(?i)(?:https?://|magnet:\?xt=urn:|www\.)[^\s，。；、！？）)】》」"'<>]+""")

    fun links(text: String): List<String> = LINK_RE.findAll(text)
        .map { it.value.trimEnd('.', ',', ';', ':', '!', '?') }
        .filter { it.isNotBlank() }
        .distinct()
        .toList()

    /** 链接的域名（去掉 www.）；magnet 或解析失败返回空串 */
    fun hostOf(link: String): String = runCatching {
        if (link.startsWith("magnet:", true)) return ""
        val u = URI(if (link.startsWith("www.", true)) "https://$link" else link)
        (u.host ?: "").removePrefix("www.")
    }.getOrDefault("")
}
