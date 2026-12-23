package com.yinliu.music.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiConfigRulesTest {
    @Test
    fun `normalizes root v1 and chat completions endpoints idempotently`() {
        assertEquals("https://api.example.com/v1", AiConfigRules.normalizeBaseUrl("  https://API.Example.COM:443/  "))
        assertEquals("https://api.example.com/v1", AiConfigRules.normalizeBaseUrl("https://api.example.com/v1/"))
        assertEquals("https://api.example.com:8443/openai/v1", AiConfigRules.normalizeBaseUrl("https://api.example.com:8443/openai/v1"))
        assertEquals(
            "https://api.example.com/v1/chat/completions",
            AiConfigRules.normalizeBaseUrl("https://api.example.com/v1/chat/completions/")
        )

        assertEquals(
            "https://api.example.com/v1/chat/completions",
            AiConfigRules.resolveChatCompletionsUrl("https://api.example.com")
        )
        assertEquals(
            "https://api.example.com/v1/chat/completions",
            AiConfigRules.resolveChatCompletionsUrl("https://api.example.com/")
        )
        assertEquals(
            "https://api.example.com/v1/chat/completions",
            AiConfigRules.resolveChatCompletionsUrl("https://api.example.com/v1")
        )
        assertEquals(
            "https://api.example.com/v1/chat/completions",
            AiConfigRules.resolveChatCompletionsUrl("https://api.example.com/v1/")
        )
        assertEquals(
            "https://api.example.com/v1/chat/completions",
            AiConfigRules.resolveChatCompletionsUrl("https://api.example.com/v1/chat/completions")
        )
        assertEquals(
            "https://api.example.com/v1/chat/completions",
            AiConfigRules.resolveChatCompletionsUrl("https://api.example.com/v1/chat/completions/")
        )
        assertEquals(
            "https://api.example.com:8443/openai/v1/chat/completions",
            AiConfigRules.resolveChatCompletionsUrl("https://api.example.com:8443/openai/v1")
        )

        val normalized = AiConfigRules.normalizeBaseUrl("https://api.example.com/v1/chat/completions")!!
        assertEquals(normalized, AiConfigRules.normalizeBaseUrl(normalized))
        assertEquals(
            "https://api.example.com/v1/chat/completions",
            AiConfigRules.resolveChatCompletionsUrl(normalized)
        )
    }

    @Test
    fun `allows http only for loopback test hosts and strips default ports`() {
        assertEquals("http://localhost:8080/v1", AiConfigRules.normalizeBaseUrl("http://localhost:8080/v1"))
        assertEquals(
            "http://localhost:8080/v1/chat/completions",
            AiConfigRules.resolveChatCompletionsUrl("http://LOCALHOST:8080")
        )
        assertEquals(
            "http://127.0.0.1:11434/v1/chat/completions",
            AiConfigRules.resolveChatCompletionsUrl("http://127.0.0.1:11434")
        )
        assertEquals("http://localhost/v1", AiConfigRules.normalizeBaseUrl("http://localhost:80/v1"))
        assertEquals("https://api.example.com/v1", AiConfigRules.normalizeBaseUrl("https://api.example.com:443/v1"))
    }

    @Test
    fun `rejects unsafe schemes hosts and malformed urls`() {
        val invalid = listOf(
            "",
            "   ",
            "ftp://example.com/v1",
            "file:///etc/passwd",
            "javascript:alert(1)",
            "data:text/plain,https://example.com/v1",
            "http://example.com/v1",
            "http://localhost.evil.com/v1",
            "http://127.0.0.1.evil.com/v1",
            "http://localhost@evil.com/v1",
            "http://evil.com#@localhost/v1",
            "https://user:pass@example.com/v1",
            "https://example.com/v1?api_key=x",
            "https://example.com/v1#frag",
            "https://example.com/v1/../admin",
            "https://example.com/v1/./chat",
            "https://example.com/v1%2Fchat",
            "https://example.com/v1\\chat",
            "https://example.com/v1/chat|completions",
            "https://[::1]/v1",
            "https://example.com:99999/v1",
            "https://example.com:/v1",
            "https://example.com:abc/v1",
            "https:example.com/v1",
            "https:///v1",
            "https://",
            "https://999.1.1.1/v1",
            "https://256.1.1.1/v1",
            "https://1.2.3/v1",
            "https://-bad.example.com/v1",
            "https://example.com/v1\nX-Injected: 1"
        )
        invalid.forEach { raw ->
            assertNull("should reject: $raw", AiConfigRules.normalizeBaseUrl(raw))
            assertNull("should reject endpoint: $raw", AiConfigRules.resolveChatCompletionsUrl(raw))
        }
    }

    @Test
    fun `normalizes and validates extra body object only`() {
        assertEquals("", AiConfigRules.normalizeExtraBodyJson("   "))
        assertEquals(
            "{\"temperature\":0.7,\"thinking\":{\"type\":\"enabled\"},\"stop\":[\"END\"]}",
            AiConfigRules.normalizeExtraBodyJson(
                " { \"temperature\": 0.7, \"thinking\": {\"type\":\"enabled\"}, \"stop\": [\"END\"] } "
            )
        )
        assertEquals("{}", AiConfigRules.normalizeExtraBodyJson("{}"))

        val invalid = listOf(
            "[]",
            "\"text\"",
            "123",
            "null",
            "true",
            "{\"temperature\":}",
            "{\"a\":1,}",
            "{\"a\":1,\"a\":2}",
            "{\"a\": NaN}",
            "{\"a\": 01}",
            "{\"a\": 1} trailing",
            "{\"a\":\"" + "x".repeat(AiConfigRules.MAX_EXTRA_BODY_CHARS) + "\"}"
        )
        invalid.forEach { raw ->
            assertNull("should reject extra body", AiConfigRules.normalizeExtraBodyJson(raw))
        }

        val deep = "{\"a\":" + "[".repeat(AiConfigRules.MAX_EXTRA_BODY_DEPTH + 2) +
            "]".repeat(AiConfigRules.MAX_EXTRA_BODY_DEPTH + 2) + "}"
        assertNull(AiConfigRules.normalizeExtraBodyJson(deep))
    }

    @Test
    fun `reserved extra body keys cannot override core request fields`() {
        val base = AiConfig("https://api.example.com/v1", "sk-test-123456", "model-a")
        val reserved = listOf(
            "{\"model\":\"attacker-model\"}",
            "{\"messages\":[]}",
            "{\"stream\":true}",
            "{\"temperature\":0.2,\"stream\":false}"
        )
        reserved.forEach { extra ->
            val config = base.copy(extraBodyJson = extra)
            assertNull(AiConfigRules.normalizeExtraBodyJson(extra))
            val message = AiConfigRules.validate(config)
            assertNotNull(message)
            assertTrue(message!!.contains("model、messages、stream"))
            assertNull(AiConfigRules.normalize(config))
        }
    }

    @Test
    fun `validates config fields and normalizes safe copies`() {
        val valid = AiConfig(" https://api.example.com/v1 ", "  sk-test_123-abc  ", " gpt-4o-mini ", " { \"temperature\": 0.4 } ")
        assertNull(AiConfigRules.validate(valid))
        val normalized = AiConfigRules.normalize(valid)
        assertNotNull(normalized)
        assertEquals(
            AiConfig(
                baseUrl = "https://api.example.com/v1",
                apiKey = "sk-test_123-abc",
                model = "gpt-4o-mini",
                extraBodyJson = "{\"temperature\":0.4}"
            ),
            normalized
        )
        assertNull(AiConfigRules.validate(normalized!!))

        assertNotNull(AiConfigRules.validate(valid.copy(baseUrl = "   ")))
        assertTrue(AiConfigRules.validate(valid.copy(baseUrl = "file:///tmp/x"))!!.contains("API 地址无效"))
        assertNotNull(AiConfigRules.validate(valid.copy(apiKey = "")))
        assertNotNull(AiConfigRules.validate(valid.copy(apiKey = "sk-bad key")))
        assertNotNull(AiConfigRules.validate(valid.copy(apiKey = "sk-bad\nX-Test: 1")))
        assertNotNull(AiConfigRules.validate(valid.copy(apiKey = "sk-bad\u0000")))
        assertNotNull(AiConfigRules.validate(valid.copy(model = "")))
        assertNotNull(AiConfigRules.validate(valid.copy(model = "x".repeat(AiConfigRules.MAX_MODEL_LENGTH + 1))))
        assertNotNull(AiConfigRules.validate(valid.copy(model = "bad\nmodel")))
        assertNotNull(AiConfigRules.validate(valid.copy(extraBodyJson = "[]")))
        assertNotNull(AiConfigRules.validate(valid.copy(extraBodyJson = "{\"model\":\"x\"}")))
        assertNull(AiConfigRules.normalize(valid.copy(baseUrl = "http://example.com/v1")))
        assertNull(AiConfigRules.normalize(valid.copy(apiKey = "sk-bad key")))
    }

    @Test
    fun `config toString redacts secrets`() {
        val config = AiConfig(
            baseUrl = "https://api.example.com/v1",
            apiKey = "sk-super-secret-value-123",
            model = "model-a",
            extraBodyJson = "{\"user\":\"private-user-tag\"}"
        )
        val text = config.toString()
        assertFalse(text.contains("sk-super-secret-value-123"))
        assertFalse(text.contains("private-user-tag"))
        assertTrue(text.contains("[REDACTED]"))
        assertTrue(text.contains("https://api.example.com/v1"))
    }
}
