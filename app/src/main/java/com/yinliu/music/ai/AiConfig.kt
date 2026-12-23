package com.yinliu.music.ai

import java.net.IDN
import java.net.URI
import java.net.URISyntaxException
import java.util.Locale

/**
 * User-supplied OpenAI-compatible endpoint configuration.
 *
 * [toString] intentionally redacts both the API key and extra body. Callers must still avoid
 * logging individual fields.
 */
data class AiConfig(
    val baseUrl: String,
    val apiKey: String,
    val model: String,
    val extraBodyJson: String = ""
) {
    override fun toString(): String =
        "AiConfig(baseUrl=$baseUrl, apiKey=[REDACTED], model=$model, extraBodyJson=[REDACTED])"
}

internal enum class ExtraBodyInvalidReason {
    TOO_LARGE,
    INVALID_JSON,
    NOT_OBJECT,
    RESERVED_KEY
}

internal sealed interface ExtraBodyOutcome {
    data object Empty : ExtraBodyOutcome
    data class Valid(val objectNode: JsonObjectNode) : ExtraBodyOutcome
    data class Invalid(val reason: ExtraBodyInvalidReason) : ExtraBodyOutcome
}

internal fun parseExtraBody(raw: String): ExtraBodyOutcome {
    if (raw.length > AiConfigRules.MAX_EXTRA_BODY_CHARS) {
        return ExtraBodyOutcome.Invalid(ExtraBodyInvalidReason.TOO_LARGE)
    }
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return ExtraBodyOutcome.Empty
    val node = try {
        AiJson.parse(
            text = trimmed,
            maxChars = AiConfigRules.MAX_EXTRA_BODY_CHARS,
            maxDepth = AiConfigRules.MAX_EXTRA_BODY_DEPTH
        )
    } catch (_: JsonParseException) {
        return ExtraBodyOutcome.Invalid(ExtraBodyInvalidReason.INVALID_JSON)
    }
    val objectNode = node as? JsonObjectNode
        ?: return ExtraBodyOutcome.Invalid(ExtraBodyInvalidReason.NOT_OBJECT)
    if (objectNode.entries.keys.any { it in AiConfigRules.RESERVED_EXTRA_BODY_KEYS }) {
        return ExtraBodyOutcome.Invalid(ExtraBodyInvalidReason.RESERVED_KEY)
    }
    return ExtraBodyOutcome.Valid(objectNode)
}

/**
 * Pure validation and normalization helpers. None of these functions perform network I/O or
 * write logs, so they are safe to call from UI validation paths as well as JVM unit tests.
 *
 * URL policy:
 * - HTTPS is required everywhere, except HTTP for `localhost` and `127.0.0.1` so local tests can
 *   run. Android's app-wide `usesCleartextTraffic=false` still applies at runtime.
 * - Userinfo, query strings, fragments, dot segments, non-ASCII/escaped paths and IPv6 literals
 *   are rejected rather than guessed at.
 * - A root URL is normalized to `/v1`; a `/v1` prefix to `/v1`; a URL that already ends in
 *   `/chat/completions` is kept. [resolveChatCompletionsUrl] always returns the final endpoint.
 */
object AiConfigRules {
    const val MAX_BASE_URL_LENGTH = 2048
    const val MAX_API_KEY_LENGTH = 4096
    const val MAX_MODEL_LENGTH = 200
    const val MAX_EXTRA_BODY_CHARS = 32_768
    internal const val MAX_EXTRA_BODY_DEPTH = 32

    val RESERVED_EXTRA_BODY_KEYS: Set<String> = setOf("model", "messages", "stream")

    private val API_KEY_PATTERN = Regex("^[A-Za-z0-9._~+/=-]+$")
    private val HOST_PATTERN = Regex("^[a-z0-9.-]+$")
    private val PATH_SEGMENT_PATTERN = Regex("^[A-Za-z0-9._~-]+$")

    /**
     * Returns a canonical base URL suitable for storage/display, or `null` when invalid.
     * Calling this function repeatedly is idempotent, and [resolveChatCompletionsUrl] returns the
     * same endpoint before and after normalization.
     */
    fun normalizeBaseUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.length > MAX_BASE_URL_LENGTH) return null
        if (trimmed.any { it.code < 0x21 || it.code > 0x7E || it == '\\' }) return null

        val uri = try {
            URI(trimmed)
        } catch (_: URISyntaxException) {
            return null
        }
        val scheme = uri.scheme?.lowercase(Locale.ROOT) ?: return null
        if (scheme != "https" && scheme != "http") return null
        if (uri.isOpaque || uri.rawUserInfo != null || uri.rawQuery != null || uri.rawFragment != null) {
            return null
        }
        val authority = uri.rawAuthority ?: return null
        if (authority.endsWith(":")) return null

        val rawHost = uri.host ?: return null
        val host = normalizeHost(rawHost) ?: return null
        val port = uri.port
        if (port != -1 && port !in 1..65535) return null
        if (scheme == "http" && host != "localhost" && host != "127.0.0.1") return null

        val segments = (uri.rawPath ?: "").split('/').filter { it.isNotEmpty() }
        if (segments.any { it == "." || it == ".." || !PATH_SEGMENT_PATTERN.matches(it) }) {
            return null
        }
        val normalizedSegments = if (segments.isEmpty()) listOf("v1") else segments

        val defaultPort = if (scheme == "https") 443 else 80
        return buildString {
            append(scheme).append("://").append(host)
            if (port != -1 && port != defaultPort) append(':').append(port)
            append('/').append(normalizedSegments.joinToString("/"))
        }
    }

    /**
     * Resolves the final chat-completions endpoint. The result is `null` for an invalid URL; no
     * request is made here.
     */
    fun resolveChatCompletionsUrl(rawBaseUrl: String): String? {
        val normalized = normalizeBaseUrl(rawBaseUrl) ?: return null
        return if (normalized.endsWith("/chat/completions")) {
            normalized
        } else {
            "$normalized/chat/completions"
        }
    }

    /**
     * Returns `""` for blank input, compact canonical JSON for a valid, non-conflicting object,
     * or `null` for arrays/scalars/invalid JSON/duplicate keys/reserved top-level keys.
     */
    fun normalizeExtraBodyJson(raw: String): String? {
        return when (val outcome = parseExtraBody(raw)) {
            ExtraBodyOutcome.Empty -> ""
            is ExtraBodyOutcome.Valid -> AiJson.stringify(outcome.objectNode)
            is ExtraBodyOutcome.Invalid -> null
        }
    }

    /**
     * Returns a Chinese validation message for the first invalid field, or `null` when valid.
     * The message never includes the API key or the extra-body content.
     */
    fun validate(config: AiConfig): String? {
        val base = config.baseUrl.trim()
        if (base.isEmpty()) return "请填写 API 地址"
        if (base.length > MAX_BASE_URL_LENGTH || normalizeBaseUrl(base) == null) {
            return "API 地址无效：仅支持 HTTPS（仅 localhost / 127.0.0.1 的本地测试可用 HTTP），且不能包含账号、查询参数、片段或非法路径"
        }

        val key = config.apiKey.trim()
        if (key.isEmpty()) return "请填写 API Key"
        if (!isValidApiKey(key)) {
            return "API Key 格式不正确：不能包含空格或换行，仅支持常见 Bearer 令牌字符"
        }

        val model = config.model.trim()
        if (model.isEmpty()) return "请填写模型名称"
        if (!isValidModel(model)) return "模型名称格式不正确或过长"

        return when (val outcome = parseExtraBody(config.extraBodyJson)) {
            ExtraBodyOutcome.Empty, is ExtraBodyOutcome.Valid -> null
            is ExtraBodyOutcome.Invalid -> when (outcome.reason) {
                ExtraBodyInvalidReason.TOO_LARGE -> "高级参数过长（最多 $MAX_EXTRA_BODY_CHARS 个字符）"
                ExtraBodyInvalidReason.INVALID_JSON -> "高级参数必须是合法的 JSON 对象"
                ExtraBodyInvalidReason.NOT_OBJECT -> "高级参数必须是 JSON 对象（例如 {\"temperature\":0.7}）"
                ExtraBodyInvalidReason.RESERVED_KEY -> "高级参数不能覆盖核心字段：model、messages、stream"
            }
        }
    }

    /**
     * Returns a trimmed, canonicalized copy, or `null` if any field is invalid. Never throws for
     * malformed user input.
     */
    fun normalize(config: AiConfig): AiConfig? {
        val base = normalizeBaseUrl(config.baseUrl) ?: return null
        val key = config.apiKey.trim()
        if (!isValidApiKey(key)) return null
        val model = config.model.trim()
        if (!isValidModel(model)) return null
        val extra = normalizeExtraBodyJson(config.extraBodyJson) ?: return null
        return AiConfig(
            baseUrl = base,
            apiKey = key,
            model = model,
            extraBodyJson = extra
        )
    }

    private fun isValidApiKey(key: String): Boolean =
        key.length in 1..MAX_API_KEY_LENGTH && API_KEY_PATTERN.matches(key)

    private fun isValidModel(model: String): Boolean {
        if (model.isEmpty() || model.length > MAX_MODEL_LENGTH) return false
        return model.none { char ->
            char.code < 0x20 || char.code == 0x7F || char.code in 0x80..0x9F
        }
    }

    private fun normalizeHost(rawHost: String): String? {
        if (rawHost.isEmpty()) return null
        if (rawHost.any {
                it.code < 0x21 || it.code > 0x7E ||
                    it == ':' || it == '%' || it == '[' || it == ']' || it == '\\'
            }
        ) {
            return null
        }
        val lower = rawHost.lowercase(Locale.ROOT)
        val ascii = try {
            IDN.toASCII(lower, IDN.USE_STD3_ASCII_RULES).lowercase(Locale.ROOT)
        } catch (_: IllegalArgumentException) {
            return null
        }
        if (ascii.isEmpty() || ascii.length > 253 || !HOST_PATTERN.matches(ascii)) return null

        val labels = ascii.split('.')
        if (labels.any { it.isEmpty() || it.length > 63 || it.first() == '-' || it.last() == '-' }) {
            return null
        }
        if (labels.all { label -> label.all { it in '0'..'9' } }) {
            if (labels.size != 4) return null
            if (labels.any { it.length > 1 && it[0] == '0' }) return null
            if (labels.any { (it.toIntOrNull() ?: -1) !in 0..255 }) return null
        }
        return ascii
    }
}
