package app.glimmer.downloader

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException

/**
 * 与 OpenAI 兼容接口打交道（MIT 自写）：
 *  - 请求拼装、回复解析（说的话 + tool_calls + finish_reason）、报错翻译、tools 被拒判定都做成纯函数，方便单测；
 *  - 实际网络请求走 HttpURLConnection（IO 线程），Key 只放在请求头里，不发往别处。
 */
object AiClient {
    data class ToolCall(val id: String, val name: String, val arguments: String)
    data class Reply(val content: String, val toolCalls: List<ToolCall>, val stopReason: String = "stop")

    /** 接口不认 tools 参数（400/422）时抛这个，调用方退回普通对话 */
    class ToolsRejected(message: String) : Exception(message)

    fun extractLinks(text: String): List<String> = LinkRules.links(text)

    /** 用户填的接口地址 → 完整 /chat/completions 地址（已含 /chat/completions 的原样保留） */
    fun endpoint(baseUrl: String): String {
        val b = baseUrl.trim().trimEnd('/')
        return if (b.endsWith("/chat/completions")) b else "$b/chat/completions"
    }

    fun chatMessages(system: String, history: List<Pair<String, String>>): List<Map<String, Any?>> {
        val out = ArrayList<Map<String, Any?>>()
        if (system.isNotBlank()) out.add(linkedMapOf("role" to "system", "content" to system))
        for ((role, text) in history) out.add(linkedMapOf("role" to role, "content" to text))
        return out
    }

    /** 请求体（纯逻辑）：tools 为 null 时不带工具；maxTokens>0 时带 max_tokens */
    fun requestBody(
        model: String,
        messages: List<Map<String, Any?>>,
        tools: List<Map<String, Any?>>? = null,
        maxTokens: Int = 0,
        temperature: Double = 0.6,
    ): String {
        val root = LinkedHashMap<String, Any?>()
        root["model"] = model
        root["messages"] = messages
        root["stream"] = false
        root["temperature"] = temperature
        if (maxTokens > 0) root["max_tokens"] = maxTokens
        if (tools != null) {
            root["tools"] = tools
            root["tool_choice"] = "auto"
        }
        return MiniJson.stringify(root)
    }

    /** 解析 /chat/completions 的返回：说的话 + 要调用的工具 + finish_reason；都不是有效内容时返回 null */
    fun parseReplyFull(body: String): Reply? {
        val root = MiniJson.parse(body) as? Map<*, *> ?: return null
        val choices = root["choices"] as? List<*> ?: return null
        val first = choices.firstOrNull() as? Map<*, *> ?: return null
        val msg = first["message"] as? Map<*, *>
        val content: String = when (val c = msg?.get("content")) {
            is String -> c
            is List<*> -> c.joinToString("") { part -> ((part as? Map<*, *>)?.get("text") as? String).orEmpty() }
            else -> (first["text"] as? String).orEmpty()
        }
        val calls = ArrayList<ToolCall>()
        (msg?.get("tool_calls") as? List<*>)?.forEachIndexed { idx, raw ->
            val c = raw as? Map<*, *> ?: return@forEachIndexed
            val fn = c["function"] as? Map<*, *> ?: return@forEachIndexed
            val name = (fn["name"] as? String).orEmpty().trim()
            if (name.isEmpty()) return@forEachIndexed
            val id = (c["id"] as? String).orEmpty().ifEmpty { "call_$idx" }
            val arguments = when (val a = fn["arguments"]) {
                is String -> a.ifEmpty { "{}" }
                null -> "{}"
                else -> MiniJson.stringify(a)
            }
            calls.add(ToolCall(id, name, arguments))
        }
        if (content.isBlank() && calls.isEmpty()) return null
        val stop = (first["finish_reason"] as? String).orEmpty()
            .ifEmpty { (msg?.get("stop_reason") as? String).orEmpty() }
            .ifEmpty { "stop" }
        return Reply(content.trim(), calls, stop)
    }

    /** 这次 400/422 是不是接口不认 tools / function 参数 */
    fun isToolsRejected(code: Int, body: String): Boolean =
        (code == 400 || code == 422) &&
            Regex("tool|function|extra_forbidden|unknown field|unsupported|unrecognized", RegexOption.IGNORE_CASE).containsMatchIn(body)

    /** HTTP 报错 → 给用户看的说明（尽量带上接口返回的原因） */
    fun errorMessage(code: Int, body: String): String {
        val said = runCatching {
            val root = MiniJson.parse(body) as? Map<*, *>
            when (val err = root?.get("error")) {
                is Map<*, *> -> (err["message"] as? String).orEmpty()
                is String -> err
                else -> ""
            }
        }.getOrNull().orEmpty().trim().ifEmpty { body.trim().take(140) }
        val head = when (code) {
            400 -> "请求被接口拒绝了（HTTP 400），可能是模型名填错了"
            401, 403 -> "API Key 不对或没有权限（HTTP $code）"
            404 -> "接口地址或模型名不对（HTTP 404），检查地址是不是少了或多了 /v1"
            429 -> "请求太频繁，或者账号额度用完了（HTTP 429）"
            in 500..599 -> "AI 服务那边出错了（HTTP $code），等一会儿再试"
            else -> "请求失败（HTTP $code）"
        }
        return if (said.isEmpty()) head else "$head：$said"
    }

    /** 发一轮带工具的对话（tools=null 即普通对话）；不认 tools 抛 ToolsRejected，其它失败抛 IllegalStateException */
    suspend fun round(
        baseUrl: String,
        apiKey: String,
        model: String,
        messages: List<Map<String, Any?>>,
        tools: List<Map<String, Any?>>?,
        maxTokens: Int = 0,
    ): Reply = withContext(Dispatchers.IO) {
        val (code, text) = post(endpoint(baseUrl), apiKey, requestBody(model, messages, tools, maxTokens))
        if (code !in 200..299) {
            val msg = errorMessage(code, text)
            if (tools != null && isToolsRejected(code, text)) throw ToolsRejected(msg)
            throw IllegalStateException(msg)
        }
        parseReplyFull(text) ?: throw IllegalStateException("AI 返回的内容看不懂（${text.take(120)}）")
    }

    /** 普通对话（测试连接用） */
    suspend fun chat(
        baseUrl: String,
        apiKey: String,
        model: String,
        system: String,
        history: List<Pair<String, String>>,
        maxTokens: Int = 0,
    ): String = withContext(Dispatchers.IO) {
        val (code, text) = post(endpoint(baseUrl), apiKey, requestBody(model, chatMessages(system, history), tools = null, maxTokens = maxTokens))
        if (code !in 200..299) throw IllegalStateException(errorMessage(code, text))
        parseReplyFull(text)?.content?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("AI 返回的内容看不懂（${text.take(120)}）")
    }

    private fun post(url: String, apiKey: String, payload: String): Pair<Int, String> {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15000
            readTimeout = 120000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Authorization", "Bearer $apiKey")
        }
        try {
            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            return code to text
        } catch (e: SocketTimeoutException) {
            throw IllegalStateException("连接超时：检查网络是否通畅，或接口地址是否填错")
        } catch (e: UnknownHostException) {
            throw IllegalStateException("找不到这个接口地址：${e.message ?: url}")
        } catch (e: IllegalStateException) {
            throw e
        } catch (e: Exception) {
            throw IllegalStateException("请求失败：${e.message ?: e.javaClass.simpleName}")
        } finally {
            conn.disconnect()
        }
    }
}
