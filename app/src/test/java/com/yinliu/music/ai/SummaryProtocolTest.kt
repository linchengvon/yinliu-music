package com.yinliu.music.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SummaryProtocolTest {
    private val baseConfig = AiConfig(
        baseUrl = "https://api.example.com/v1",
        apiKey = "sk-test-secret-123456",
        model = "xinle-summary"
    )

    @Test
    fun `builds resolved endpoint json messages and auth inputs`() {
        val config = baseConfig.copy(
            extraBodyJson = """{"temperature":0.3,"top_p":0.9,"stop":["END"],"metadata":{"trace":"x"}}"""
        )
        val request = SummaryProtocol.buildRequest(
            config = config,
            systemPrompt = "系统\"提示\n第二行",
            userPrompt = "用户提示 🎵"
        )

        assertEquals("https://api.example.com/v1/chat/completions", request.endpointUrl)
        assertEquals("sk-test-secret-123456", request.apiKey)
        assertFalse(request.toString().contains("sk-test-secret-123456"))
        assertFalse(request.toString().contains("用户提示"))

        val root = AiJson.parseObject(request.bodyJson, 100_000)
        assertEquals("xinle-summary", (root.entries["model"] as JsonStringNode).value)
        assertEquals(JsonNumberNode("0.3"), root.entries["temperature"])
        assertEquals(JsonNumberNode("0.9"), root.entries["top_p"])
        assertEquals(
            listOf(JsonStringNode("END")),
            (root.entries["stop"] as JsonArrayNode).items
        )
        val metadata = root.entries["metadata"] as JsonObjectNode
        assertEquals(JsonStringNode("x"), metadata.entries["trace"])
        assertEquals(JsonBooleanNode(false), root.entries["stream"])

        val messages = (root.entries["messages"] as JsonArrayNode).items
        assertEquals(2, messages.size)
        val system = messages[0] as JsonObjectNode
        val user = messages[1] as JsonObjectNode
        assertEquals(JsonStringNode("system"), system.entries["role"])
        assertEquals(JsonStringNode("系统\"提示\n第二行"), system.entries["content"])
        assertEquals(JsonStringNode("user"), user.entries["role"])
        assertEquals(JsonStringNode("用户提示 🎵"), user.entries["content"])

        // The serialized body is single-line JSON with correctly escaped prompt strings.
        assertFalse(request.bodyJson.contains("\n"))
        assertFalse(request.bodyJson.contains("\r"))
        assertTrue(request.bodyJson.contains("\\n"))
        assertTrue(request.bodyJson.contains("\\\"提示"))
    }

    @Test
    fun `accepts root v1 and existing chat completions urls`() {
        assertEquals(
            "https://api.example.com/v1/chat/completions",
            SummaryProtocol.buildRequest(baseConfig.copy(baseUrl = "https://api.example.com"), "s", "u").endpointUrl
        )
        assertEquals(
            "https://api.example.com/v1/chat/completions",
            SummaryProtocol.buildRequest(baseConfig.copy(baseUrl = "https://api.example.com/v1/"), "s", "u").endpointUrl
        )
        assertEquals(
            "https://api.example.com/v1/chat/completions",
            SummaryProtocol.buildRequest(
                baseConfig.copy(baseUrl = "https://api.example.com/v1/chat/completions"),
                "s",
                "u"
            ).endpointUrl
        )
    }

    @Test
    fun `rejects invalid configuration and reserved overrides with stable codes`() {
        assertEquals(
            SummaryErrorCode.NOT_CONFIGURED,
            expectBuildError(baseConfig.copy(apiKey = "")).code
        )
        assertEquals(
            SummaryErrorCode.NOT_CONFIGURED,
            expectBuildError(baseConfig.copy(model = "  ")).code
        )
        assertEquals(
            SummaryErrorCode.INVALID_URL,
            expectBuildError(baseConfig.copy(baseUrl = "file:///etc/passwd")).code
        )
        assertEquals(
            SummaryErrorCode.INVALID_URL,
            expectBuildError(baseConfig.copy(baseUrl = "http://example.com/v1")).code
        )
        for (extra in listOf(
            """{"model":"attacker-model"}""",
            """{"messages":[]}""",
            """{"stream":true}""",
            """{"temperature":0.2,"stream":false}"""
        )) {
            val error = expectBuildError(baseConfig.copy(extraBodyJson = extra))
            assertEquals(SummaryErrorCode.NOT_CONFIGURED, error.code)
            assertTrue(error.userMessage.contains("model、messages、stream"))
            assertFalse(error.userMessage.contains("sk-test-secret"))
        }
        val deeplyNested = "{\"a\":" + "[".repeat(40) + "]".repeat(40) + "}"
        for (extra in listOf("[]", "123", "{bad}", deeplyNested)) {
            assertEquals(
                SummaryErrorCode.NOT_CONFIGURED,
                expectBuildError(baseConfig.copy(extraBodyJson = extra)).code
            )
        }
    }

    @Test
    fun `parses string content with unicode escapes and trims outer whitespace`() {
        val body = """{"id":"chatcmpl-1","choices":[{"index":0,"message":{"role":"assistant","content":"  今天播放了 12 首歌，\u4f60\u597d \ud83c\udfb5  "},"finish_reason":"stop"}]}"""
        assertEquals("今天播放了 12 首歌，你好 🎵", SummaryProtocol.parseResponseBody(body))
        assertEquals(
            "ok",
            SummaryProtocol.parseResponseBody("\uFEFF" + """{"choices":[{"message":{"content":"ok"}}]}""")
        )
    }

    @Test
    fun `rejects unexpected response shapes as invalid response without echoing content`() {
        val invalidBodies = listOf(
            "",
            "not json",
            "[]",
            "\"text\"",
            """{"choices":[]}""",
            """{"choices":{}}""",
            """{"choices":[null]}""",
            """{"choices":[1]}""",
            """{"choices":[{"message":null}]}""",
            """{"choices":[{"message":"text"}]}""",
            """{"choices":[{"message":{"content":null}}]}""",
            """{"choices":[{"message":{"content":[{"type":"text","text":"hi"}]}}]}""",
            """{"choices":[{"message":{"content":123}}]}""",
            """{"choices":[{"message":{"content":true}}]}""",
            """{"choices":[{"message":{"content":"   \n\t"}}]}""",
            """{"error":{"message":"bad sk-secret-in-response"}}""",
            """{"choices":[{"message":{"content":"ok"}}]} trailing""",
            """{"choices":[{"message":{"content":"ok"}}],"choices":[]}"""
        )
        invalidBodies.forEach { body ->
            val error = expectInvalidResponse(body)
            assertEquals(SummaryErrorCode.INVALID_RESPONSE, error.code)
            assertTrue(error.userMessage.isNotBlank())
            assertFalse(error.userMessage.contains("sk-secret-in-response"))
        }

        val arrayError = expectInvalidResponse(
            """{"choices":[{"message":{"content":[{"type":"text","text":"hi"}]}}]}"""
        )
        assertTrue(arrayError.userMessage.contains("不是字符串"))
    }

    @Test
    fun `classifies 401 403 and 429 with sanitized server text`() {
        val key = "sk-super-secret-1234567890"
        val body = """{"error":{"message":"Incorrect API key provided: $key. Authorization: Bearer $key; api_key=othersecret123 <b>bad</b>\nsecond line"}}"""
        for (status in listOf(401, 403)) {
            val error = SummaryProtocol.classifyHttpError(
                HttpResponseData(
                    statusCode = status,
                    headers = mapOf("X-Request-ID" to listOf("req_abc-123")),
                    body = body
                ),
                sensitiveValues = listOf(key)
            )
            assertEquals(SummaryErrorCode.UNAUTHORIZED, error.code)
            assertEquals(status, error.httpStatus)
            assertTrue(error.userMessage.startsWith(SummaryErrorCode.UNAUTHORIZED.userMessage))
            assertTrue(error.userMessage.contains("HTTP $status"))
            assertTrue(error.userMessage.contains("req_abc-123"))
            assertFalse(error.userMessage.contains(key))
            assertFalse(error.userMessage.contains("othersecret123"))
            assertFalse(error.userMessage.contains("<b>"))
            assertFalse(error.userMessage.contains("\n"))
            assertTrue(error.userMessage.contains("[REDACTED]"))
            assertEquals("UNAUTHORIZED", error.message)
            assertNotNull(error.sanitizedServerMessage)
            assertFalse(error.sanitizedServerMessage!!.contains(key))
        }

        val rateLimited = SummaryProtocol.classifyHttpError(
            HttpResponseData(
                statusCode = 429,
                headers = mapOf("request-id" to listOf("req-rate-42")),
                body = """{"error":{"message":"Rate limit reached for requests"}}"""
            )
        )
        assertEquals(SummaryErrorCode.RATE_LIMITED, rateLimited.code)
        assertEquals(429, rateLimited.httpStatus)
        assertTrue(rateLimited.userMessage.startsWith(SummaryErrorCode.RATE_LIMITED.userMessage))
        assertTrue(rateLimited.userMessage.contains("Rate limit reached for requests"))
        assertTrue(rateLimited.userMessage.contains("请求 ID：req-rate-42"))
    }

    @Test
    fun `classifies other http statuses and truncates sanitized details`() {
        val html = SummaryProtocol.classifyHttpError(
            HttpResponseData(
                statusCode = 500,
                body = "<html><body>upstream failed sk-abcdefghijk</body></html>"
            )
        )
        assertEquals(SummaryErrorCode.HTTP_ERROR, html.code)
        assertEquals(500, html.httpStatus)
        assertTrue(html.userMessage.contains("服务返回错误"))
        assertTrue(html.userMessage.contains("HTTP 500"))
        assertTrue(html.userMessage.contains("upstream failed"))
        assertFalse(html.userMessage.contains("<"))
        assertFalse(html.userMessage.contains("sk-abcdefghijk"))
        assertTrue(html.userMessage.contains("[REDACTED]"))

        val stringError = SummaryProtocol.classifyHttpError(
            HttpResponseData(statusCode = 400, body = """{"error":"invalid_request_error"}""")
        )
        assertEquals(SummaryErrorCode.HTTP_ERROR, stringError.code)
        assertTrue(stringError.userMessage.contains("invalid_request_error"))

        val long = SummaryProtocol.classifyHttpError(
            HttpResponseData(statusCode = 502, body = "x".repeat(500))
        )
        assertEquals(SummaryErrorCode.HTTP_ERROR, long.code)
        assertNotNull(long.sanitizedServerMessage)
        assertEquals(SummaryProtocol.MAX_SERVER_MESSAGE_CHARS + 1, long.sanitizedServerMessage!!.length)
        assertTrue(long.sanitizedServerMessage!!.endsWith("…"))

        val empty = SummaryProtocol.classifyHttpError(HttpResponseData(statusCode = 418))
        assertEquals(SummaryErrorCode.HTTP_ERROR, empty.code)
        assertEquals("服务返回错误（HTTP 418）", empty.userMessage)
        assertNull(empty.sanitizedServerMessage)
        assertNull(empty.requestId)
    }

    @Test
    fun `ignores unsafe request ids`() {
        val error = SummaryProtocol.classifyHttpError(
            HttpResponseData(
                statusCode = 500,
                headers = mapOf("x-request-id" to listOf("bad id with sk-secret")),
                body = "oops"
            ),
            sensitiveValues = listOf("sk-secret")
        )
        assertNull(error.requestId)
        assertFalse(error.userMessage.contains("sk-secret"))
        assertFalse(error.userMessage.contains("bad id"))
    }

    @Test
    fun `sanitizes bearer tokens, key patterns, markup and control characters`() {
        assertEquals(
            "Bearer [REDACTED]",
            SummaryProtocol.sanitizeServerMessage("Bearer sk-abcdefghijklmnop")
        )
        val named = SummaryProtocol.sanitizeServerMessage("api_key=mysecret123&x=1\nline2", emptyList())
        assertFalse(named.contains("mysecret123"))
        assertTrue(named.contains("api_key=[REDACTED]"))
        assertFalse(named.contains("\n"))

        assertEquals(
            "echo [REDACTED] end",
            SummaryProtocol.sanitizeServerMessage("echo abc+def/123= end", listOf("abc+def/123="))
        )
        assertEquals(
            "secret=[REDACTED]",
            SummaryProtocol.sanitizeServerMessage("secret: topsecret")
        )
        assertEquals(
            "a b c d",
            SummaryProtocol.sanitizeServerMessage("a\u0000b\r\nc\t d")
        )
        assertEquals(
            "hello world",
            SummaryProtocol.sanitizeServerMessage("<div class=\"x\">hello\nworld</div>")
        )
        assertEquals(
            "{\"api_key=[REDACTED]\"}",
            SummaryProtocol.sanitizeServerMessage("""{"api_key":"mysecret"}""")
        )
    }

    private fun expectBuildError(config: AiConfig): SummaryException {
        try {
            SummaryProtocol.buildRequest(config, "system", "user")
        } catch (error: SummaryException) {
            return error
        }
        throw AssertionError("Expected SummaryException")
    }

    private fun expectInvalidResponse(body: String): SummaryException {
        try {
            SummaryProtocol.parseResponseBody(body)
        } catch (error: SummaryException) {
            return error
        }
        throw AssertionError("Expected SummaryException for response")
    }
}
