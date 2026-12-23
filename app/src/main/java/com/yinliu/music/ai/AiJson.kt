package com.yinliu.music.ai

import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets

/**
 * Minimal, strict JSON tree used by the AI module.
 *
 * The module deliberately avoids adding a JSON dependency: this keeps the public and full
 * flavors buildable with the existing dependency set, and lets the protocol logic be exercised
 * by plain JVM unit tests without Android framework stubs.
 */
internal sealed interface JsonNode

internal data class JsonObjectNode(
    val entries: LinkedHashMap<String, JsonNode> = LinkedHashMap()
) : JsonNode

internal data class JsonArrayNode(
    val items: List<JsonNode>
) : JsonNode

internal data class JsonStringNode(val value: String) : JsonNode

internal data class JsonNumberNode(val raw: String) : JsonNode

internal data class JsonBooleanNode(val value: Boolean) : JsonNode

internal data object JsonNullNode : JsonNode

internal class JsonParseException(message: String) : Exception(message)

internal object AiJson {
    const val DEFAULT_MAX_DEPTH = 64

    fun parseObject(text: String, maxChars: Int, maxDepth: Int = DEFAULT_MAX_DEPTH): JsonObjectNode {
        val node = parse(text, maxChars, maxDepth)
        return node as? JsonObjectNode ?: throw JsonParseException("JSON 顶层必须是对象")
    }

    fun parse(text: String, maxChars: Int, maxDepth: Int = DEFAULT_MAX_DEPTH): JsonNode {
        if (text.length > maxChars) throw JsonParseException("JSON 内容过长")
        if (maxDepth < 0) throw JsonParseException("JSON 嵌套层级过深")
        return Parser(text, maxDepth).parseDocument()
    }

    fun stringify(node: JsonNode): String {
        val result = StringBuilder()
        appendNode(node, result)
        return result.toString()
    }

    private fun appendNode(node: JsonNode, out: StringBuilder) {
        when (node) {
            is JsonObjectNode -> {
                out.append('{')
                var first = true
                for ((key, value) in node.entries) {
                    if (!first) out.append(',')
                    first = false
                    appendString(key, out)
                    out.append(':')
                    appendNode(value, out)
                }
                out.append('}')
            }

            is JsonArrayNode -> {
                out.append('[')
                node.items.forEachIndexed { index, item ->
                    if (index > 0) out.append(',')
                    appendNode(item, out)
                }
                out.append(']')
            }

            is JsonStringNode -> appendString(node.value, out)
            is JsonNumberNode -> out.append(node.raw)
            is JsonBooleanNode -> out.append(if (node.value) "true" else "false")
            JsonNullNode -> out.append("null")
        }
    }

    private fun appendString(value: String, out: StringBuilder) {
        out.append('"')
        var index = 0
        while (index < value.length) {
            val char = value[index]
            when (char) {
                '"' -> out.append("\\\"")
                '\\' -> out.append("\\\\")
                '\b' -> out.append("\\b")
                '\u000C' -> out.append("\\f")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '\t' -> out.append("\\t")
                else -> {
                    when {
                        char.code < 0x20 -> {
                            out.append("\\u")
                            out.append(char.code.toString(16).padStart(4, '0'))
                        }

                        isHighSurrogate(char) -> {
                            if (index + 1 < value.length && isLowSurrogate(value[index + 1])) {
                                out.append(char)
                                index += 1
                                out.append(value[index])
                            } else {
                                // Keep the serialized request valid even if a caller supplies a
                                // lone UTF-16 surrogate in a prompt.
                                out.append('\uFFFD')
                            }
                        }

                        isLowSurrogate(char) -> out.append('\uFFFD')
                        else -> out.append(char)
                    }
                }
            }
            index += 1
        }
        out.append('"')
    }

    private class Parser(private val text: String, private val maxDepth: Int) {
        private var index = 0

        fun parseDocument(): JsonNode {
            skipWhitespace()
            val value = parseValue(0)
            skipWhitespace()
            if (index != text.length) fail("JSON 末尾包含多余内容")
            return value
        }

        private fun parseValue(depth: Int): JsonNode {
            if (depth > maxDepth) fail("JSON 嵌套层级过深")
            skipWhitespace()
            if (index >= text.length) fail("JSON 内容不完整")
            return when (val char = text[index]) {
                '{' -> parseObject(depth)
                '[' -> parseArray(depth)
                '"' -> JsonStringNode(parseString())
                't' -> {
                    expectLiteral("true")
                    JsonBooleanNode(true)
                }

                'f' -> {
                    expectLiteral("false")
                    JsonBooleanNode(false)
                }

                'n' -> {
                    expectLiteral("null")
                    JsonNullNode
                }

                else -> if (char == '-' || char in '0'..'9') parseNumber() else fail("JSON 包含非法字符")
            }
        }

        private fun parseObject(depth: Int): JsonObjectNode {
            index += 1 // '{'
            skipWhitespace()
            val entries = LinkedHashMap<String, JsonNode>()
            if (index < text.length && text[index] == '}') {
                index += 1
                return JsonObjectNode(entries)
            }
            while (true) {
                skipWhitespace()
                if (index >= text.length || text[index] != '"') fail("JSON 对象的键必须是字符串")
                val key = parseString()
                skipWhitespace()
                if (index >= text.length || text[index] != ':') fail("JSON 对象缺少冒号")
                index += 1
                val value = parseValue(depth + 1)
                if (entries.containsKey(key)) fail("JSON 对象包含重复键")
                entries[key] = value
                skipWhitespace()
                if (index >= text.length) fail("JSON 对象未闭合")
                when (text[index]) {
                    ',' -> index += 1
                    '}' -> {
                        index += 1
                        return JsonObjectNode(entries)
                    }

                    else -> fail("JSON 对象格式不正确")
                }
            }
        }

        private fun parseArray(depth: Int): JsonArrayNode {
            index += 1 // '['
            skipWhitespace()
            val items = ArrayList<JsonNode>()
            if (index < text.length && text[index] == ']') {
                index += 1
                return JsonArrayNode(items)
            }
            while (true) {
                items.add(parseValue(depth + 1))
                skipWhitespace()
                if (index >= text.length) fail("JSON 数组未闭合")
                when (text[index]) {
                    ',' -> index += 1
                    ']' -> {
                        index += 1
                        return JsonArrayNode(items)
                    }

                    else -> fail("JSON 数组格式不正确")
                }
            }
        }

        private fun parseString(): String {
            if (index >= text.length || text[index] != '"') fail("JSON 字符串格式不正确")
            index += 1
            val out = StringBuilder()
            while (index < text.length) {
                val char = text[index]
                index += 1
                when {
                    char == '"' -> return out.toString()
                    char == '\\' -> {
                        if (index >= text.length) fail("JSON 字符串转义不完整")
                        when (val escaped = text[index]) {
                            '"' -> {
                                index += 1
                                out.append('"')
                            }

                            '\\' -> {
                                index += 1
                                out.append('\\')
                            }

                            '/' -> {
                                index += 1
                                out.append('/')
                            }

                            'b' -> {
                                index += 1
                                out.append('\b')
                            }

                            'f' -> {
                                index += 1
                                out.append('\u000C')
                            }

                            'n' -> {
                                index += 1
                                out.append('\n')
                            }

                            'r' -> {
                                index += 1
                                out.append('\r')
                            }

                            't' -> {
                                index += 1
                                out.append('\t')
                            }

                            'u' -> {
                                index += 1
                                val code = parseHex4()
                                when {
                                    isHighSurrogate(code.toChar()) -> {
                                        if (index + 1 >= text.length || text[index] != '\\' || text[index + 1] != 'u') {
                                            fail("JSON Unicode 代理对不完整")
                                        }
                                        index += 2
                                        val low = parseHex4()
                                        if (!isLowSurrogate(low.toChar())) fail("JSON Unicode 代理对不合法")
                                        out.append(code.toChar())
                                        out.append(low.toChar())
                                    }

                                    isLowSurrogate(code.toChar()) -> fail("JSON Unicode 代理对不合法")
                                    else -> out.append(code.toChar())
                                }
                            }

                            else -> fail("JSON 字符串包含非法转义")
                        }
                    }

                    char.code < 0x20 -> fail("JSON 字符串包含未转义控制字符")
                    isHighSurrogate(char) -> {
                        if (index >= text.length || !isLowSurrogate(text[index])) {
                            fail("JSON 字符串包含非法 Unicode 字符")
                        }
                        out.append(char)
                        out.append(text[index])
                        index += 1
                    }

                    isLowSurrogate(char) -> fail("JSON 字符串包含非法 Unicode 字符")
                    else -> out.append(char)
                }
            }
            fail("JSON 字符串未闭合")
        }

        private fun parseHex4(): Int {
            if (index + 4 > text.length) fail("JSON Unicode 转义不完整")
            var value = 0
            repeat(4) {
                val char = text[index]
                index += 1
                val digit = when (char) {
                    in '0'..'9' -> char - '0'
                    in 'a'..'f' -> char - 'a' + 10
                    in 'A'..'F' -> char - 'A' + 10
                    else -> fail("JSON Unicode 转义不合法")
                }
                value = value * 16 + digit
            }
            return value
        }

        private fun parseNumber(): JsonNumberNode {
            val start = index
            if (text[index] == '-') {
                index += 1
                if (index >= text.length) fail("JSON 数字格式不正确")
            }
            if (text[index] == '0') {
                index += 1
                if (index < text.length && text[index] in '0'..'9') fail("JSON 数字格式不正确")
            } else if (text[index] in '1'..'9') {
                while (index < text.length && text[index] in '0'..'9') index += 1
            } else {
                fail("JSON 数字格式不正确")
            }
            if (index < text.length && text[index] == '.') {
                index += 1
                if (index >= text.length || text[index] !in '0'..'9') fail("JSON 数字格式不正确")
                while (index < text.length && text[index] in '0'..'9') index += 1
            }
            if (index < text.length && (text[index] == 'e' || text[index] == 'E')) {
                index += 1
                if (index < text.length && (text[index] == '+' || text[index] == '-')) index += 1
                if (index >= text.length || text[index] !in '0'..'9') fail("JSON 数字格式不正确")
                while (index < text.length && text[index] in '0'..'9') index += 1
            }
            return JsonNumberNode(text.substring(start, index))
        }

        private fun expectLiteral(literal: String) {
            if (index + literal.length > text.length ||
                !text.regionMatches(index, literal, 0, literal.length)
            ) {
                fail("JSON 包含非法字符")
            }
            index += literal.length
        }

        private fun skipWhitespace() {
            while (index < text.length) {
                when (text[index]) {
                    ' ', '\t', '\n', '\r' -> index += 1
                    else -> break
                }
            }
        }

        private fun fail(message: String): Nothing = throw JsonParseException(message)
    }
}

private fun isHighSurrogate(char: Char): Boolean = char.code in 0xD800..0xDBFF

private fun isLowSurrogate(char: Char): Boolean = char.code in 0xDC00..0xDFFF

internal fun decodeUtf8Strict(bytes: ByteArray): String? {
    return try {
        StandardCharsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes))
            .toString()
    } catch (_: CharacterCodingException) {
        null
    }
}
