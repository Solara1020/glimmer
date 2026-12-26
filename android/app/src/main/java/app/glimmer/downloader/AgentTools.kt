package app.glimmer.downloader

import android.net.Uri
import kotlinx.coroutines.CancellationException

/** 工具执行结果：ok=false 时 text 是给用户看的原因；silent=true 表示不用单独显示（例如同轮重复调用被挡下） */
data class ToolResult(val ok: Boolean, val text: String, val data: Map<String, Any?>? = null, val silent: Boolean = false) {
    /** 交回给模型的 JSON：{ok, isError, text, data?} */
    fun toJson(): String {
        val m = LinkedHashMap<String, Any?>()
        m["ok"] = ok
        m["isError"] = !ok
        m["text"] = text
        if (data != null) m["data"] = data
        return MiniJson.stringify(m)
    }
}

/** 一轮对话里已经执行过哪些工具：模型重复调用时不重复执行（不重复提交同一个链接、不重复导出） */
class AgentSession {
    var downloaded = false
    var exportedKeyframes = false
    var exportedAudio = false
}

/**
 * 小拾的工具层（MIT clean-room 重写）：下载链接 / 导出关键帧 / 导出音频 / 查看已下载的文件。
 *  - 每个工具有名字、说明、JSON Schema 参数（给模型的 function calling 用，见 [schema]）；
 *  - 所有调用只走 [call] 一个入口；任何失败都返回 ok=false + 原因与下一步，不抛异常（取消除外）；
 *  - 实际动作复用 App 自己的下载队列 / 导出实现，不绕开用户可见的任务与文件库。
 */
object AgentTools {
    const val DOWNLOAD = "download_link"
    const val KEYFRAMES = "export_keyframes"
    const val AUDIO = "export_audio"
    const val LIST = "list_downloads"
    val names = listOf(DOWNLOAD, KEYFRAMES, AUDIO, LIST)

    private fun fn(name: String, description: String, props: Map<String, Pair<String, String>>, required: List<String>): Map<String, Any?> {
        val properties = LinkedHashMap<String, Any?>()
        for ((k, v) in props) properties[k] = linkedMapOf("type" to v.first, "description" to v.second)
        val params = LinkedHashMap<String, Any?>()
        params["type"] = "object"
        params["properties"] = properties
        if (required.isNotEmpty()) params["required"] = required
        return linkedMapOf(
            "type" to "function",
            "function" to linkedMapOf("name" to name, "description" to description, "parameters" to params),
        )
    }

    /** OpenAI /chat/completions 的 tools 参数（纯逻辑，可单测） */
    fun schema(): List<Map<String, Any?>> = listOf(
        fn(
            DOWNLOAD,
            "把用户消息里的链接交给 App 解析并下载（自动选最高画质开始下载）。只在用户给了链接或分享文案时调用。",
            mapOf("text" to ("string" to "用户的原始消息（里面要包含链接）")),
            listOf("text"),
        ),
        fn(
            KEYFRAMES,
            "从已经下载好的视频里导出 9 张关键帧图片，保存到相册 Glimmer/Keyframes。",
            mapOf("query" to ("string" to "视频标题或平台里的关键词；留空或说「最近」「刚才」就选最新下载的那个视频")),
            emptyList(),
        ),
        fn(
            AUDIO,
            "从已经下载好的视频（或音频文件）里原样取出音轨，保存到音乐 Glimmer（不重新编码）。",
            mapOf("query" to ("string" to "标题或平台里的关键词；留空或说「最近」「刚才」就选最新下载的那个文件")),
            emptyList(),
        ),
        fn(
            LIST,
            "查看最近下载好的文件（标题、平台、清晰度），用来回答「我下载了什么」「文件在哪」。",
            emptyMap(),
            emptyList(),
        ),
    )

    fun describe(): String = "可用工具：$DOWNLOAD（下载链接）、$KEYFRAMES（导出关键帧）、$AUDIO（导出音频）、$LIST（查看已下载的文件）"

    /** 执行一个工具（不抛异常，取消除外） */
    suspend fun call(name: String, args: Map<String, Any?>, session: AgentSession): ToolResult {
        return try {
            when (name) {
                DOWNLOAD -> download(args, session)
                KEYFRAMES -> keyframes(args, session)
                AUDIO -> audio(args, session)
                LIST -> list()
                else -> ToolResult(false, "没有叫「$name」的工具。${describe()}")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ToolResult(false, "工具 $name 出错了：${e.message ?: e.javaClass.simpleName}。可以到「文件」页里手动操作。")
        }
    }

    private fun arg(args: Map<String, Any?>, key: String): String = (args[key] as? String).orEmpty()

    private fun download(args: Map<String, Any?>, session: AgentSession): ToolResult {
        val text = arg(args, "text").ifBlank { arg(args, "url") }.trim()
        val links = LinkRules.links(text)
        if (links.isEmpty()) {
            return ToolResult(false, "没有在消息里找到链接。把完整链接复制过来再发一次（要包含 https:// 开头），比如「帮我下 https://…」。")
        }
        if (session.downloaded) return ToolResult(true, "这条消息里的链接已经交给下载流程了，不重复提交。", silent = true)
        AppController.submit(text)
        session.downloaded = true
        return ToolResult(
            true,
            "已收到 ${links.size} 个链接，正在自动解析并按最高画质下载。进度可以在首页任务卡或通知栏里看。",
            mapOf("links" to links),
        )
    }

    /** 去掉「导出」「关键帧」「帮我」等命令词，剩下的当标题关键词；不足 2 个字就当作没给关键词（选最近一个） */
    private val commandWords = Regex(
        """关键帧|關鍵影格|關鍵幀|九宫格|九宮格|截帧|截圖|截图|封面帧|封面圖|封面图|影格|导出|匯出|提取|保存|儲存|生成|转成|轉成|转换|轉換|下载好的?|下載好的?|音轨|音軌|音訊|音频|聲音|声音|音乐|音樂|背景音乐|背景音樂|mp3|m4a|flac|wav|帮我|幫我|帮忙|幫忙|一下|一个|一個|这个|這個|那个|那個|这条|這條|那条|那條|刚才|剛才|刚刚|剛剛|最近|最新|上一个|上一個|上面的|视频|影片|文件|里的|裡的|的|把|给|給|到|里|裡|相册|相簿|库里|庫裡|我|要|想|能|吗|嗎|吧|呢|了|出来|出來|来|來|my|the|from|latest|recent|last|export|extract|save|audio|sound|keyframes?|key\s*frames?|video|file|files|please|\s+|[，。.!！?？、;；:：「」『』《》()（）"']+""",
        RegexOption.IGNORE_CASE,
    )

    fun queryHint(text: String): String =
        text.replace(commandWords, " ").replace(Regex("""\s+"""), " ").trim().takeIf { it.length >= 2 } ?: ""

    private fun kindOf(item: HistoryItem): String {
        if (item.kind.isNotBlank()) return item.kind
        val mime = runCatching { AppController.appContext().contentResolver.getType(Uri.parse(item.uri)).orEmpty() }.getOrDefault("")
        return when {
            mime.startsWith("video/") -> "video"
            mime.startsWith("audio/") -> "audio"
            mime.startsWith("image/") -> "image"
            else -> "file"
        }
    }

    private fun pick(rawQuery: String, videoOnly: Boolean): Pair<HistoryItem?, String> {
        val recs = AppController.history.filter { item ->
            val k = kindOf(item)
            if (videoOnly) k == "video" else (k == "video" || k == "audio")
        }.sortedByDescending { it.ts }
        if (recs.isEmpty()) {
            return null to if (videoOnly) "还没有下载好的视频。先发一个视频链接，我帮你下好，再导出关键帧。"
            else "还没有下载好的视频或音频。先发一个链接，我帮你下好，再导出音频。"
        }
        val hint = queryHint(rawQuery).lowercase()
        if (hint.isEmpty()) return recs.first() to ""
        val words = hint.split(" ").filter { it.length >= 2 }.ifEmpty { listOf(hint) }
        val hay = { r: HistoryItem -> (r.title + " " + r.platform).lowercase() }
        val hit = recs.firstOrNull { hint in hay(it) } ?: recs.firstOrNull { r -> words.all { w -> w in hay(r) } }
        return hit to if (hit == null) {
            "没找到标题或平台里包含「$hint」的已下载${if (videoOnly) "视频" else "文件"}。可以换个说法（比如「导出最近一个视频的…」），或者到「文件」页菜单里手动导出。"
        } else ""
    }

    private suspend fun keyframes(args: Map<String, Any?>, session: AgentSession): ToolResult {
        if (session.exportedKeyframes) return ToolResult(true, "这条消息里已经导出过关键帧了。", silent = true)
        val (rec, err) = pick(arg(args, "query"), videoOnly = true)
        if (rec == null) return ToolResult(false, err)
        if (AppController.exportBusy.isNotEmpty()) return ToolResult(false, "现在有别的导出任务在跑，等几秒再叫我一次。")
        session.exportedKeyframes = true
        val n = AppController.exportKeyframesAwait(rec)
        return if (n > 0) {
            ToolResult(true, "已从《${rec.title}》导出 $n 张关键帧，保存到相册「Glimmer/Keyframes」里了。", mapOf("title" to rec.title, "count" to n))
        } else {
            ToolResult(false, "导出《${rec.title}》的关键帧失败：文件可能被删了或格式不支持。可以到「文件」页菜单里手动再试一次，或者重新下载。")
        }
    }

    private suspend fun audio(args: Map<String, Any?>, session: AgentSession): ToolResult {
        if (session.exportedAudio) return ToolResult(true, "这条消息里已经导出过音频了。", silent = true)
        val (rec, err) = pick(arg(args, "query"), videoOnly = false)
        if (rec == null) return ToolResult(false, err)
        if (AppController.exportBusy.isNotEmpty()) return ToolResult(false, "现在有别的导出任务在跑，等几秒再叫我一次。")
        session.exportedAudio = true
        val ok = AppController.exportAudioAwait(rec)
        return if (ok) {
            ToolResult(true, "已从《${rec.title}》导出音频，保存到音乐「Glimmer」里了（原音质，不重新编码）。", mapOf("title" to rec.title))
        } else {
            ToolResult(false, "导出《${rec.title}》的音频失败：文件可能没有音轨、已被删除或格式不支持。可以到「文件」页菜单里手动再试一次。")
        }
    }

    private fun list(): ToolResult {
        val recs = AppController.history.sortedByDescending { it.ts }.take(8)
        if (recs.isEmpty()) {
            return ToolResult(true, "现在还没有下载好的文件。发我一个视频链接，我帮你收起来。", mapOf("items" to emptyList<Any?>()))
        }
        val items = recs.map { linkedMapOf<String, Any?>("title" to it.title, "platform" to it.platform, "quality" to it.quality) }
        val lines = recs.mapIndexed { i, r ->
            val meta = listOf(r.platform, r.quality).filter { it.isNotBlank() }.joinToString(" · ")
            "${i + 1}. 《${r.title}》" + if (meta.isEmpty()) "" else " $meta"
        }
        return ToolResult(
            true,
            "最近下载好的文件（${recs.size} 个）：\n" + lines.joinToString("\n") +
                "\n视频在相册「Glimmer」，音频在音乐「Glimmer」，也能在「文件」页里搜索和管理。",
            mapOf("items" to items),
        )
    }
}

/**
 * 本地意图识别（MIT clean-room 重写）：不靠模型，也能把最常见的几句话直接变成工具调用
 * （模型连不上、接口不支持 tools、或还没配 Key 时照样能用）。
 * 只认「明确的命令」；问句（怎么/如何/为什么/…/英文 how/why/what 等）不执行导出类工具，交给模型回答。
 */
object IntentRouter {
    private val linkRe = Regex("""(?i)(?:https?://|magnet:\?xt=urn:|www\.)[^\s，。；、！？）)】》"'<>]+""")
    private val questionRe = Regex(
        """怎么|如何|为什么|为啥|什么|哪里|哪个|哪些|能不能|可不可以|可以吗|吗[?？]?$|呢[?？]?$|怎麼|為什麼|什麼|哪裡|哪個|哪些|嗎[?？]?$|[?？]\s*$|\b(?:how|why|what|where|which|when|who|can|could|should|does|do|is|are)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val keyframeRe = Regex("""关键帧|關鍵影格|關鍵幀|截帧|抽帧|视频截图|封面帧|封面圖|封面图|导出.{0,4}帧|匯出.{0,4}影格|key\s*frames?|keyframes?|export.{0,12}frames?""", RegexOption.IGNORE_CASE)
    private val audioRe = Regex(
        """(?:导出|匯出|提取|保存|儲存|转成?|轉成?|要|来|來).{0,8}(?:音频|音訊|音轨|音軌|声音|聲音|音乐|音樂|mp3|m4a)|(?:音频|音訊|音轨|音軌).{0,4}(?:导出|匯出|提取)|(?:export|extract|save|convert|get|give\s+me).{0,16}(?:audio|sound|music|track|mp3|m4a)|(?:audio|sound|track).{0,8}(?:export|extract)""",
        RegexOption.IGNORE_CASE,
    )
    private val listRe = Regex(
        """下载(?:好|过|完)的.{0,6}(?:文件|视频|东西|在哪|列表|记录)|下载记录|历史记录|最近下载|下载了(?:什么|哪些)|在哪个文件夹|存在哪|保存到哪|保存位置|下載(?:好|過|完)的.{0,6}(?:檔案|影片|東西|在哪|列表|記錄)|下載記錄|歷史記錄|最近下載|下載了(?:什麼|哪些)|存在哪|儲存到哪|儲存位置|(?:what|which).{0,12}download(?:ed)?|recent\s+downloads?|download\s+(?:history|list)|where.{0,24}(?:files?|videos?|saved|stored)|downloaded\s+(?:files?|videos?)""",
        RegexOption.IGNORE_CASE,
    )

    /** 这条消息要不要在本机直接执行工具？返回 (工具名, 参数) 或 null */
    fun route(text: String): Pair<String, Map<String, Any?>>? {
        if (AiClient.extractLinks(text).isNotEmpty()) {
            return AgentTools.DOWNLOAD to mapOf("text" to text)
        }
        val question = questionRe.containsMatchIn(text)
        if (!question) {
            if (keyframeRe.containsMatchIn(text)) return AgentTools.KEYFRAMES to mapOf("query" to text)
            if (audioRe.containsMatchIn(text)) return AgentTools.AUDIO to mapOf("query" to text)
        }
        if (listRe.containsMatchIn(text)) return AgentTools.LIST to emptyMap()
        return null
    }
}
