package com.yinliu.music.ai

/** Stable error categories surfaced to the UI. No raw transport or server exception is exposed. */
enum class SummaryErrorCode(val userMessage: String) {
    NOT_CONFIGURED("尚未配置 AI 服务，请先填写并保存接口地址、API Key 与模型。"),
    INVALID_URL("AI 服务地址无效，请检查是否为受支持的 HTTPS 地址（本地测试仅允许 localhost / 127.0.0.1 的 HTTP）。"),
    NETWORK("无法连接 AI 服务，请检查网络连接或接口地址后重试。"),
    TIMEOUT("AI 服务响应超时，请稍后重试。"),
    UNAUTHORIZED("API Key 无效或无权访问该模型，请检查密钥和模型配置。"),
    RATE_LIMITED("AI 服务请求过于频繁，请稍后重试。"),
    HTTP_ERROR("AI 服务返回错误，请稍后重试。"),
    INVALID_RESPONSE("AI 服务返回了无法识别的内容，请检查接口是否兼容 OpenAI Chat Completions。")
}

/** Result of one explicit [WoleSummaryClient.summarize] call. */
sealed interface SummaryResult {
    data class Success(val content: String) : SummaryResult

    data class Error(
        val code: SummaryErrorCode,
        val message: String,
        val httpStatus: Int? = null
    ) : SummaryResult
}

/**
 * Internal transport failure. `message` is only the error-code name; the user-facing text is in
 * [userMessage]. Raw server bodies and request secrets are never attached.
 */
internal class SummaryException(
    val code: SummaryErrorCode,
    val userMessage: String = code.userMessage,
    val httpStatus: Int? = null,
    val sanitizedServerMessage: String? = null,
    val requestId: String? = null
) : Exception(code.name) {
    fun toUserError(): SummaryResult.Error =
        SummaryResult.Error(code = code, message = userMessage, httpStatus = httpStatus)
}

internal data class SummaryRequest(
    val endpointUrl: String,
    val apiKey: String,
    val bodyJson: String
) {
    override fun toString(): String =
        "SummaryRequest(endpointUrl=$endpointUrl, apiKey=[REDACTED], bodyChars=${bodyJson.length})"
}

internal data class HttpResponseData(
    val statusCode: Int,
    val headers: Map<String, List<String>> = emptyMap(),
    val body: String = ""
)

/**
 * Pure OpenAI-compatible Chat Completions request/response protocol helpers. Nothing in this
 * object opens a socket or touches Android classes, so every rule here is JVM-testable.
 */
internal object SummaryProtocol {
    const val MAX_RESPONSE_BYTES = 1_048_576
    const val MAX_ERROR_BODY_BYTES = 8_192
    const val MAX_SERVER_MESSAGE_CHARS = 200
    private const val MAX_REQUEST_ID_CHARS = 80
    private const val MAX_ERROR_BODY_PARSE_CHARS = 32_768
    private const val MAX_RESPONSE_PARSE_CHARS = MAX_RESPONSE_BYTES

    private val CORE_BODY_KEYS = setOf("model", "messages", "stream")
    private val REQUEST_ID_PATTERN = Regex("^[A-Za-z0-9._:-]+$")
    private val HTML_TAG_REGEX = Regex("<[^>]*>", RegexOption.DOT_MATCHES_ALL)
    private val BEARER_REGEX = Regex("(?i)\\bBearer\\s+[A-Za-z0-9._~+/=-]+")
    private val SK_TOKEN_REGEX = Regex("\\bsk-[A-Za-z0-9._-]{8,}")
    private val NAMED_SECRET_REGEX = Regex(
        "(?i)\\b(api[_-]?key|authorization|access[_-]?token|refresh[_-]?token|token|secret|password)['\"]?\\s*[:=]\\s*['\"]?[^\\s,'\";}]+"
    )
    private val WHITESPACE_REGEX = Regex("\\s+")

    /**
     * Validates configuration, resolves the endpoint and builds the exact JSON body.
     * Extra-body fields are copied first, then the core fields are written last; reserved
     * top-level keys are rejected before merging, so user JSON can never override them.
     */
    @Throws(SummaryException::class)
    fun buildRequest(config: AiConfig, systemPrompt: String, userPrompt: String): SummaryRequest {
        val validationError = AiConfigRules.validate(config)
        if (validationError != null) {
            val rawBaseUrl = config.baseUrl.trim()
            if (rawBaseUrl.isNotEmpty() && AiConfigRules.normalizeBaseUrl(rawBaseUrl) == null) {
                throw SummaryException(SummaryErrorCode.INVALID_URL)
            }
            throw SummaryException(SummaryErrorCode.NOT_CONFIGURED, validationError)
        }
        val endpoint = AiConfigRules.resolveChatCompletionsUrl(config.baseUrl)
            ?: throw SummaryException(SummaryErrorCode.INVALID_URL)
        val extraObject = when (val extra = parseExtraBody(config.extraBodyJson)) {
            ExtraBodyOutcome.Empty -> null
            is ExtraBodyOutcome.Valid -> extra.objectNode
            is ExtraBodyOutcome.Invalid -> {
                val message = when (extra.reason) {
                    ExtraBodyInvalidReason.TOO_LARGE -> "高级参数过长（最多 ${AiConfigRules.MAX_EXTRA_BODY_CHARS} 个字符）"
                    ExtraBodyInvalidReason.INVALID_JSON -> "高级参数必须是合法的 JSON 对象"
                    ExtraBodyInvalidReason.NOT_OBJECT -> "高级参数必须是 JSON 对象"
                    ExtraBodyInvalidReason.RESERVED_KEY -> "高级参数不能覆盖核心字段：model、messages、stream"
                }
                throw SummaryException(SummaryErrorCode.NOT_CONFIGURED, message)
            }
        }

        val merged = LinkedHashMap<String, JsonNode>()
        if (extraObject != null) {
            for ((key, value) in extraObject.entries) {
                if (key in CORE_BODY_KEYS) {
                    throw SummaryException(
                        SummaryErrorCode.NOT_CONFIGURED,
                        "高级参数不能覆盖核心字段：model、messages、stream"
                    )
                }
                merged[key] = value
            }
        }
        merged["model"] = JsonStringNode(config.model.trim())
        merged["messages"] = JsonArrayNode(
            listOf(
                messageNode("system", systemPrompt),
                messageNode("user", userPrompt)
            )
        )
        merged["stream"] = JsonBooleanNode(false)

        return SummaryRequest(
            endpointUrl = endpoint,
            apiKey = config.apiKey.trim(),
            bodyJson = AiJson.stringify(JsonObjectNode(merged))
        )
    }

    /**
     * Parses `choices[0].message.content` when it is a non-blank string. Any deviation becomes an
     * [SummaryErrorCode.INVALID_RESPONSE] error with a safe diagnostic; response content is never
     * included in the error message.
     */
    @Throws(SummaryException::class)
    fun parseResponseBody(body: String): String {
        val normalizedBody = if (body.startsWith("\uFEFF")) body.substring(1) else body
        val root = try {
            AiJson.parseObject(normalizedBody, MAX_RESPONSE_PARSE_CHARS)
        } catch (_: JsonParseException) {
            throw invalidResponse("响应不是有效的 JSON 对象")
        }
        val choices = root.entries["choices"] as? JsonArrayNode
            ?: throw invalidResponse("响应缺少 choices 数组")
        val firstChoice = choices.items.firstOrNull() as? JsonObjectNode
            ?: throw invalidResponse("响应中没有 choices[0] 对象")
        val message = firstChoice.entries["message"] as? JsonObjectNode
            ?: throw invalidResponse("响应缺少 choices[0].message 对象")
        val contentNode = message.entries["content"]
            ?: throw invalidResponse("响应缺少 choices[0].message.content")
        val content = when (contentNode) {
            is JsonStringNode -> contentNode.value
            else -> throw invalidResponse("choices[0].message.content 不是字符串（当前仅支持字符串形式）")
        }
        if (content.isBlank()) {
            throw invalidResponse("choices[0].message.content 为空")
        }
        return content.trim()
    }

    /**
     * Classifies any non-2xx HTTP response. Server text is parsed/extracted, redacted against
     * the supplied secret values and common token patterns, stripped of markup/control characters
     * and truncated before it is appended to a Chinese user-facing message.
     */
    @Throws(SummaryException::class)
    fun classifyHttpError(
        response: HttpResponseData,
        sensitiveValues: Collection<String> = emptyList()
    ): SummaryException {
        val status = response.statusCode
        val rawServerMessage = extractServerMessage(response.body)
        val safeServerMessage = sanitizeServerMessage(rawServerMessage, sensitiveValues)
        val requestId = extractRequestId(response.headers)
        val code = when (status) {
            401, 403 -> SummaryErrorCode.UNAUTHORIZED
            429 -> SummaryErrorCode.RATE_LIMITED
            else -> SummaryErrorCode.HTTP_ERROR
        }

        val details = ArrayList<String>()
        details.add("HTTP $status")
        if (safeServerMessage.isNotEmpty()) details.add(safeServerMessage)
        if (requestId != null) details.add("请求 ID：$requestId")
        val detailText = details.joinToString(" · ")
        val message = when (code) {
            SummaryErrorCode.HTTP_ERROR -> "服务返回错误（$detailText）"
            else -> "${code.userMessage}（$detailText）"
        }
        return SummaryException(
            code = code,
            userMessage = message,
            httpStatus = status,
            sanitizedServerMessage = safeServerMessage.ifEmpty { null },
            requestId = requestId
        )
    }

    /**
     * Sanitizes untrusted error text. Supplied secret values are replaced verbatim first, then
     * Bearer tokens and common credential-looking substrings are replaced. The result is
     * single-line, control-character-free, at most [MAX_SERVER_MESSAGE_CHARS] characters and may
     * end with an ellipsis.
     */
    fun sanitizeServerMessage(
        raw: String,
        sensitiveValues: Collection<String> = emptyList()
    ): String {
        if (raw.isEmpty()) return ""
        var sanitized = raw
        // Remove the actual key values first, longest first so overlapping fragments cannot remain.
        sensitiveValues.asSequence()
            .filter { it.isNotEmpty() }
            .distinct()
            .sortedByDescending { it.length }
            .forEach { secret ->
                sanitized = sanitized.replace(secret, "[REDACTED]")
            }
        sanitized = BEARER_REGEX.replace(sanitized, "Bearer [REDACTED]")
        sanitized = SK_TOKEN_REGEX.replace(sanitized, "[REDACTED]")
        sanitized = NAMED_SECRET_REGEX.replace(sanitized) { match ->
            "${match.groupValues[1]}=[REDACTED]"
        }
        sanitized = HTML_TAG_REGEX.replace(sanitized, " ")

        val visible = StringBuilder(sanitized.length)
        for (char in sanitized) {
            val code = char.code
            when {
                code < 0x20 || code == 0x7F || code in 0x80..0x9F -> visible.append(' ')
                else -> visible.append(char)
            }
        }
        val singleLine = WHITESPACE_REGEX.replace(visible.toString(), " ").trim()
        if (singleLine.length <= MAX_SERVER_MESSAGE_CHARS) return singleLine
        return singleLine.take(MAX_SERVER_MESSAGE_CHARS).trimEnd() + "…"
    }

    private fun messageNode(role: String, content: String): JsonObjectNode {
        val entries = LinkedHashMap<String, JsonNode>()
        entries["role"] = JsonStringNode(role)
        entries["content"] = JsonStringNode(content)
        return JsonObjectNode(entries)
    }

    private fun extractServerMessage(body: String): String {
        if (body.isBlank()) return ""
        val root = try {
            AiJson.parseObject(body, MAX_ERROR_BODY_PARSE_CHARS)
        } catch (_: JsonParseException) {
            return body
        }
        val errorNode = root.entries["error"]
        val fromError = when (errorNode) {
            is JsonObjectNode -> (errorNode.entries["message"] as? JsonStringNode)?.value
            is JsonStringNode -> errorNode.value
            else -> null
        }
        if (!fromError.isNullOrBlank()) return fromError
        val directMessage = (root.entries["message"] as? JsonStringNode)?.value
        if (!directMessage.isNullOrBlank()) return directMessage
        val detail = (root.entries["detail"] as? JsonStringNode)?.value
        if (!detail.isNullOrBlank()) return detail
        val description = (root.entries["error_description"] as? JsonStringNode)?.value
        if (!description.isNullOrBlank()) return description
        return body
    }

    private fun extractRequestId(headers: Map<String, List<String>>): String? {
        for ((name, values) in headers) {
            if (!name.equals("x-request-id", ignoreCase = true) &&
                !name.equals("request-id", ignoreCase = true)
            ) {
                continue
            }
            val candidate = values.firstOrNull { it.isNotBlank() }?.trim() ?: continue
            if (candidate.length in 1..MAX_REQUEST_ID_CHARS && REQUEST_ID_PATTERN.matches(candidate)) {
                return candidate
            }
        }
        return null
    }

    private fun invalidResponse(detail: String): SummaryException =
        SummaryException(
            code = SummaryErrorCode.INVALID_RESPONSE,
            userMessage = "${SummaryErrorCode.INVALID_RESPONSE.userMessage}（$detail）"
        )
}
