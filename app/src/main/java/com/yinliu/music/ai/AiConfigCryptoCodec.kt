package com.yinliu.music.ai

import java.nio.charset.StandardCharsets
import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal const val AI_CONFIG_SCHEMA_VERSION = 1
internal const val AI_CONFIG_IV_BYTES = 12
internal const val AI_CONFIG_TAG_BITS = 128
internal const val AI_CONFIG_MAX_CIPHERTEXT_BYTES = 64 * 1024
private const val AI_CONFIG_MAX_PAYLOAD_CHARS = 48 * 1024
private const val AI_CONFIG_GC_TRANSFORMATION = "AES/GCM/NoPadding"
private val AI_CONFIG_AAD: ByteArray = "yinliu.ai.config.v1".toByteArray(StandardCharsets.UTF_8)

internal data class EncryptedEnvelope(
    val version: Int,
    val iv: ByteArray,
    val ciphertext: ByteArray
) {
    override fun toString(): String =
        "EncryptedEnvelope(version=$version, iv=${iv.size}B, ciphertext=${ciphertext.size}B)"
}

internal data class AiConfigPayload(
    val schemaVersion: Int = AI_CONFIG_SCHEMA_VERSION,
    val baseUrl: String,
    val apiKey: String,
    val model: String,
    val extraBodyJson: String
) {
    override fun toString(): String =
        "AiConfigPayload(schemaVersion=$schemaVersion, baseUrl=$baseUrl, apiKey=[REDACTED], model=$model, extraBodyJson=[REDACTED])"
}

internal sealed interface ConfigDecodeResult {
    data class Success(val config: AiConfig) : ConfigDecodeResult
    data class Failure(val reason: String) : ConfigDecodeResult
}

/**
 * Pure-Java AES-256-GCM envelope codec. The Android store supplies the Keystore-backed key and
 * [SecureRandom]; this object owns payload serialization, AAD and decryption validation so it can
 * be unit-tested on the JVM without Android framework classes.
 *
 * The schema version is authenticated as AAD. Legacy v1 envelopes are not migrated silently: a
 * version/IV/ciphertext/AAD mismatch is a decode failure, never a crash.
 */
internal object AiConfigCryptoCodec {
    @Throws(GeneralSecurityException::class)
    fun encrypt(key: SecretKey, config: AiConfig, random: SecureRandom): EncryptedEnvelope {
        val payload = AiConfigPayload(
            baseUrl = config.baseUrl,
            apiKey = config.apiKey,
            model = config.model,
            extraBodyJson = config.extraBodyJson
        )
        val plainBytes = AiJson.stringify(serializePayload(payload)).toByteArray(StandardCharsets.UTF_8)
        val iv = ByteArray(AI_CONFIG_IV_BYTES)
        random.nextBytes(iv)
        try {
            val cipher = Cipher.getInstance(AI_CONFIG_GC_TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(AI_CONFIG_TAG_BITS, iv))
            cipher.updateAAD(AI_CONFIG_AAD)
            val ciphertext = cipher.doFinal(plainBytes)
            return EncryptedEnvelope(
                version = AI_CONFIG_SCHEMA_VERSION,
                iv = iv,
                ciphertext = ciphertext
            )
        } finally {
            plainBytes.fill(0)
        }
    }

    fun decrypt(key: SecretKey, envelope: EncryptedEnvelope): ConfigDecodeResult {
        if (envelope.version != AI_CONFIG_SCHEMA_VERSION) {
            return ConfigDecodeResult.Failure("unsupported_version")
        }
        if (envelope.iv.size != AI_CONFIG_IV_BYTES) {
            return ConfigDecodeResult.Failure("invalid_iv")
        }
        if (envelope.ciphertext.size < AI_CONFIG_TAG_BITS / 8 ||
            envelope.ciphertext.size > AI_CONFIG_MAX_CIPHERTEXT_BYTES
        ) {
            return ConfigDecodeResult.Failure("invalid_ciphertext")
        }

        val plainBytes: ByteArray = try {
            val cipher = Cipher.getInstance(AI_CONFIG_GC_TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(AI_CONFIG_TAG_BITS, envelope.iv))
            cipher.updateAAD(AI_CONFIG_AAD)
            cipher.doFinal(envelope.ciphertext)
        } catch (_: GeneralSecurityException) {
            return ConfigDecodeResult.Failure("decrypt_failed")
        } catch (_: IllegalArgumentException) {
            return ConfigDecodeResult.Failure("decrypt_failed")
        }

        try {
            if (plainBytes.size > AI_CONFIG_MAX_CIPHERTEXT_BYTES) {
                return ConfigDecodeResult.Failure("payload_too_large")
            }
            val text = decodeUtf8Strict(plainBytes)
                ?: return ConfigDecodeResult.Failure("invalid_utf8")
            val root = try {
                AiJson.parseObject(text, AI_CONFIG_MAX_PAYLOAD_CHARS)
            } catch (_: JsonParseException) {
                return ConfigDecodeResult.Failure("invalid_payload")
            }
            return decodePayload(root)
        } finally {
            plainBytes.fill(0)
        }
    }

    private fun serializePayload(payload: AiConfigPayload): JsonObjectNode {
        val entries = LinkedHashMap<String, JsonNode>()
        entries["schemaVersion"] = JsonNumberNode(payload.schemaVersion.toString())
        entries["baseUrl"] = JsonStringNode(payload.baseUrl)
        entries["apiKey"] = JsonStringNode(payload.apiKey)
        entries["model"] = JsonStringNode(payload.model)
        entries["extraBodyJson"] = JsonStringNode(payload.extraBodyJson)
        return JsonObjectNode(entries)
    }

    private fun decodePayload(root: JsonObjectNode): ConfigDecodeResult {
        val schema = root.entries["schemaVersion"] as? JsonNumberNode
            ?: return ConfigDecodeResult.Failure("invalid_payload")
        if (schema.raw != AI_CONFIG_SCHEMA_VERSION.toString()) {
            return ConfigDecodeResult.Failure("unsupported_payload_version")
        }
        val baseUrl = (root.entries["baseUrl"] as? JsonStringNode)?.value
            ?: return ConfigDecodeResult.Failure("invalid_payload")
        val apiKey = (root.entries["apiKey"] as? JsonStringNode)?.value
            ?: return ConfigDecodeResult.Failure("invalid_payload")
        val model = (root.entries["model"] as? JsonStringNode)?.value
            ?: return ConfigDecodeResult.Failure("invalid_payload")
        val extraBodyJson = (root.entries["extraBodyJson"] as? JsonStringNode)?.value
            ?: return ConfigDecodeResult.Failure("invalid_payload")

        val normalized = AiConfigRules.normalize(
            AiConfig(
                baseUrl = baseUrl,
                apiKey = apiKey,
                model = model,
                extraBodyJson = extraBodyJson
            )
        ) ?: return ConfigDecodeResult.Failure("invalid_config")
        return ConfigDecodeResult.Success(normalized)
    }
}
