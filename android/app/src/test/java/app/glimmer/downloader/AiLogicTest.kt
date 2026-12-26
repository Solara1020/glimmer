package app.glimmer.downloader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiLogicTest {

    @Test
    fun miniJsonRoundTrip() {
        val original = linkedMapOf<String, Any?>(
            "role" to "assistant",
            "content" to null,
            "n" to 3L,
            "temp" to 0.6,
            "ok" to true,
            "text" to "换行\n引号\"反斜杠\\中文",
            "items" to listOf(1L, "two", false),
        )
        val json = MiniJson.stringify(original)
        @Suppress("UNCHECKED_CAST")
        val back = MiniJson.parse(json) as Map<String, Any?>
        assertEquals("assistant", back["role"])
        assertNull(back["content"])
        assertEquals(3L, back["n"])
        assertEquals(0.6, back["temp"] as Double, 1e-9)
        assertEquals(true, back["ok"])
        assertEquals("换行\n引号\"反斜杠\\中文", back["text"])
        assertEquals(listOf(1L, "two", false), back["items"])
        // 转义与非法输入
        assertEquals("A中", MiniJson.parse("\"\\u0041\\u4e2d\""))
        assertNull(MiniJson.parse("{bad json"))
        assertNull(MiniJson.parse("{\"a\":1} trailing"))
        assertNotNull(MiniJson.parse("[]"))
    }

    @Test
    fun aiClientEndpointAndRequestBody() {
        assertEquals("https://api.openai.com/v1/chat/completions", AiClient.endpoint("https://api.openai.com/v1"))
        assertEquals("https://api.openai.com/v1/chat/completions", AiClient.endpoint("https://api.openai.com/v1/"))
        assertEquals("https://x.test/chat/completions", AiClient.endpoint("https://x.test/chat/completions"))
        val messages = AiClient.chatMessages("sys", listOf("user" to "hi"))
        assertEquals(2, messages.size)
        val tools = AgentTools.schema()
        val withTools = MiniJson.parse(AiClient.requestBody("m", messages, tools)) as Map<*, *>
        assertEquals("m", withTools["model"])
        assertEquals("auto", withTools["tool_choice"])
        assertEquals(4, (withTools["tools"] as List<*>).size)
        val plain = MiniJson.parse(AiClient.requestBody("m", messages, null, maxTokens = 16)) as Map<*, *>
        assertFalse(plain.containsKey("tools"))
        assertEquals(16L, plain["max_tokens"])
    }

    @Test
    fun aiClientParseReply() {
        val body = """{"choices":[{"finish_reason":"tool_calls","message":{"role":"assistant","content":null,"tool_calls":[{"id":"c1","type":"function","function":{"name":"export_audio","arguments":"{\"query\":\"猫\"}"}},{"type":"function","function":{"name":"list_downloads","arguments":""}}]}}]}"""
        val reply = AiClient.parseReplyFull(body)!!
        assertEquals("tool_calls", reply.stopReason)
        assertEquals(2, reply.toolCalls.size)
        assertEquals("c1", reply.toolCalls[0].id)
        assertEquals("export_audio", reply.toolCalls[0].name)
        assertEquals("{\"query\":\"猫\"}", reply.toolCalls[0].arguments)
        assertEquals("call_1", reply.toolCalls[1].id)
        assertEquals("{}", reply.toolCalls[1].arguments)

        val length = AiClient.parseReplyFull("""{"choices":[{"finish_reason":"length","message":{"content":"","tool_calls":[{"id":"x","type":"function","function":{"name":"download_link","arguments":"{\"text\":\"htt"}}]}}]}""")!!
        assertEquals("length", length.stopReason)
        assertEquals(1, length.toolCalls.size)

        val parts = AiClient.parseReplyFull("""{"choices":[{"message":{"content":[{"type":"text","text":"你"},{"type":"text","text":"好"}]}}]}""")!!
        assertEquals("你好", parts.content)
        assertEquals("stop", parts.stopReason)

        assertNull(AiClient.parseReplyFull("not json"))
        assertNull(AiClient.parseReplyFull("""{"choices":[{"message":{"content":null}}]}"""))
        assertNull(AiClient.parseReplyFull("""{"error":{"message":"bad key"}}"""))
    }

    @Test
    fun aiClientErrorsAndToolRejection() {
        assertTrue(AiClient.isToolsRejected(400, """{"error":{"message":"Unsupported parameter: tools"}}"""))
        assertTrue(AiClient.isToolsRejected(422, """{"detail":[{"loc":["body","tools"],"msg":"extra_forbidden"}]}"""))
        assertFalse(AiClient.isToolsRejected(400, """{"error":{"message":"invalid model"}}"""))
        assertFalse(AiClient.isToolsRejected(500, "tools exploded"))
        val auth = AiClient.errorMessage(401, """{"error":{"message":"Incorrect API key provided"}}""")
        assertTrue(auth.contains("401"))
        assertTrue(auth.contains("Incorrect API key provided"))
        assertTrue(AiClient.errorMessage(404, "").contains("404"))
        assertTrue(AiClient.errorMessage(429, "rate limit").contains("rate limit"))
    }

    @Test
    fun agentToolsSchemaAndQueryHint() {
        assertEquals(listOf("download_link", "export_keyframes", "export_audio", "list_downloads"), AgentTools.names)
        val schema = AgentTools.schema()
        val fns = schema.map { ((it["function"] as Map<*, *>)["name"]) as String }
        assertEquals(AgentTools.names, fns)
        val download = (schema[0]["function"] as Map<*, *>)["parameters"] as Map<*, *>
        assertEquals(listOf("text"), download["required"])
        assertEquals("", AgentTools.queryHint("帮我导出关键帧"))
        assertEquals("猫和老鼠", AgentTools.queryHint("帮我导出《猫和老鼠》的音频"))
        assertEquals("猫和老鼠", AgentTools.queryHint("导出 猫和老鼠 的音频"))
        assertFalse(AgentTools.queryHint("把最近一个视频导出音频").contains("最近"))
    }

    @Test
    fun intentRouterRoutesChineseEnglishAndHant() {
        assertEquals(AgentTools.DOWNLOAD, IntentRouter.route("帮我下这个 https://b23.tv/abc")?.first)
        assertEquals(AgentTools.KEYFRAMES, IntentRouter.route("导出最近一个视频的关键帧")?.first)
        assertEquals(AgentTools.AUDIO, IntentRouter.route("把最近下载的视频导出音频")?.first)
        assertEquals(AgentTools.LIST, IntentRouter.route("我最近下载了什么")?.first)
        assertEquals(AgentTools.LIST, IntentRouter.route("下载记录在哪看")?.first)
        // 问句不执行导出类工具
        assertNull(IntentRouter.route("怎么导出音频？"))
        assertNull(IntentRouter.route("如何导出关键帧"))
        // English / 繁體
        assertEquals(AgentTools.KEYFRAMES, IntentRouter.route("Export keyframes from the latest video")?.first)
        assertEquals(AgentTools.AUDIO, IntentRouter.route("Export audio from my latest video")?.first)
        assertEquals(AgentTools.LIST, IntentRouter.route("What did I download recently?")?.first)
        assertNull(IntentRouter.route("How do I export audio in Files?"))
        assertEquals(AgentTools.AUDIO, IntentRouter.route("把最近下載的影片匯出音訊")?.first)
        assertEquals(AgentTools.KEYFRAMES, IntentRouter.route("匯出最近一個影片的關鍵影格")?.first)
        assertEquals(AgentTools.LIST, IntentRouter.route("我最近下載了什麼")?.first)
    }
}
