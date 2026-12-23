package com.yinliu.music.ai

import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiConfigCryptoCodecTest {
    private val random = SecureRandom()

    private fun aesKey(): SecretKey {
        val generator = KeyGenerator.getInstance("AES")
        generator.init(256)
        return generator.generateKey()
    }

    private fun sampleConfig(): AiConfig = AiConfig(
        baseUrl = "https://api.example.com/v1",
        apiKey = "sk-test-secret-1234567890",
        model = "模型-alpha",
        extraBodyJson = "{\"temperature\":0.3,\"metadata\":{\"a\":\"b\"}}"
    )

    @Test
    fun `round trips config with fresh iv and authenticated ciphertext`() {
        val key = aesKey()
        val first = AiConfigCryptoCodec.encrypt(key, sampleConfig(), random)
        val second = AiConfigCryptoCodec.encrypt(key, sampleConfig(), random)

        assertEquals(AI_CONFIG_SCHEMA_VERSION, first.version)
        assertEquals(12, first.iv.size)
        assertEquals(12, AI_CONFIG_IV_BYTES)
        assertEquals(128, AI_CONFIG_TAG_BITS)
        assertTrue(first.ciphertext.size > AI_CONFIG_TAG_BITS / 8)
        assertFalse(first.iv.contentEquals(second.iv))
        assertFalse(first.ciphertext.contentEquals(second.ciphertext))

        val ciphertextText = String(first.ciphertext, StandardCharsets.ISO_8859_1)
        assertFalse(ciphertextText.contains("sk-test-secret-1234567890"))
        assertFalse(ciphertextText.contains("temperature"))
        assertFalse(first.toString().contains("sk-test-secret"))

        val result = AiConfigCryptoCodec.decrypt(key, first)
        assertTrue(result is ConfigDecodeResult.Success)
        assertEquals(sampleConfig(), (result as ConfigDecodeResult.Success).config)

        val secondResult = AiConfigCryptoCodec.decrypt(key, second)
        assertTrue(secondResult is ConfigDecodeResult.Success)
        assertEquals(sampleConfig(), (secondResult as ConfigDecodeResult.Success).config)

        val endpoint = AiConfigRules.resolveChatCompletionsUrl(result.config.baseUrl)
        assertEquals("https://api.example.com/v1/chat/completions", endpoint)
    }

    @Test
    fun `round trips empty extra body`() {
        val key = aesKey()
        val config = sampleConfig().copy(extraBodyJson = "")
        val envelope = AiConfigCryptoCodec.encrypt(key, config, random)
        val result = AiConfigCryptoCodec.decrypt(key, envelope)
        assertTrue(result is ConfigDecodeResult.Success)
        assertEquals(config, (result as ConfigDecodeResult.Success).config)
        assertEquals("", result.config.extraBodyJson)
    }

    @Test
    fun `tampered ciphertext iv version and tag are rejected`() {
        val key = aesKey()
        val envelope = AiConfigCryptoCodec.encrypt(key, sampleConfig(), random)

        val badTag = envelope.ciphertext.copyOf()
        badTag[badTag.lastIndex] = (badTag[badTag.lastIndex].toInt() xor 0x01).toByte()
        assertFailure("decrypt_failed", AiConfigCryptoCodec.decrypt(key, envelope.copy(ciphertext = badTag)))

        val badBody = envelope.ciphertext.copyOf()
        badBody[0] = (badBody[0].toInt() xor 0x01).toByte()
        assertFailure("decrypt_failed", AiConfigCryptoCodec.decrypt(key, envelope.copy(ciphertext = badBody)))

        val badIv = envelope.iv.copyOf()
        badIv[0] = (badIv[0].toInt() xor 0x01).toByte()
        assertFailure("decrypt_failed", AiConfigCryptoCodec.decrypt(key, envelope.copy(iv = badIv)))

        assertFailure("decrypt_failed", AiConfigCryptoCodec.decrypt(aesKey(), envelope))
        assertFailure("unsupported_version", AiConfigCryptoCodec.decrypt(key, envelope.copy(version = 2)))
        assertFailure("invalid_iv", AiConfigCryptoCodec.decrypt(key, envelope.copy(iv = byteArrayOf(1, 2, 3))))
        assertFailure("invalid_iv", AiConfigCryptoCodec.decrypt(key, envelope.copy(iv = ByteArray(16))))
        assertFailure(
            "invalid_ciphertext",
            AiConfigCryptoCodec.decrypt(key, envelope.copy(ciphertext = ByteArray(AI_CONFIG_TAG_BITS / 8 - 1)))
        )
        assertFailure(
            "invalid_ciphertext",
            AiConfigCryptoCodec.decrypt(key, envelope.copy(ciphertext = ByteArray(AI_CONFIG_MAX_CIPHERTEXT_BYTES + 1)))
        )
    }

    @Test
    fun `payload and envelope string forms redact secrets`() {
        val key = "sk-test-secret-1234567890"
        val payload = AiConfigPayload(
            baseUrl = "https://api.example.com/v1",
            apiKey = key,
            model = "model-a",
            extraBodyJson = "{\"user\":\"private-tag\"}"
        )
        val payloadText = payload.toString()
        assertFalse(payloadText.contains(key))
        assertFalse(payloadText.contains("private-tag"))
        assertTrue(payloadText.contains("[REDACTED]"))

        val envelope = EncryptedEnvelope(1, ByteArray(12) { 7 }, ByteArray(32) { 9 })
        assertEquals("EncryptedEnvelope(version=1, iv=12B, ciphertext=32B)", envelope.toString())
        assertFalse(envelope.toString().contains("sk-"))
    }

    private fun assertFailure(expectedReason: String, result: ConfigDecodeResult) {
        assertTrue("Expected failure but got $result", result is ConfigDecodeResult.Failure)
        assertEquals(expectedReason, (result as ConfigDecodeResult.Failure).reason)
        assertFalse(result.reason.contains("sk-"))
    }
}
