package com.yinliu.music.ai

import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

data class MetadataSearchHit(
    val title: String,
    val artist: String,
    val album: String
)

/**
 * Results actually returned by the public iTunes Search API. Empty hits are never treated as
 * evidence; the AI layer falls back to explicitly unverified inference.
 */
data class MetadataSearchResult(
    val query: String = "",
    val hits: List<MetadataSearchHit> = emptyList(),
    val note: String = ""
) {
    val hasVerifiedHits: Boolean get() = hits.isNotEmpty()
}

object MetadataSearchProtocol {
    const val ENDPOINT = "https://itunes.apple.com/search"
    const val MAX_RESPONSE_CHARS = 160_000
    const val MAX_HITS = 3

    private val genericTitles = setOf("audio", "recording", "record", "track", "voice", "录音", "未知歌曲", "未知标题", "unknown")

    fun buildQuery(source: MetadataSourceInfo): String {
        fun clean(value: String): String = value.substringBeforeLast('.').replace(Regex("[_]+"), " ")
            .replace(Regex("\\s+"), " ").trim()
        val title = clean(source.title).takeIf { it.isNotBlank() && it.lowercase() !in genericTitles }
            ?: clean(source.sourceTitle).takeIf { it.isNotBlank() }
            ?: clean(source.fileName)
        if (title.isBlank() || title.lowercase() in genericTitles) return ""
        val artist = source.artist.takeIf { !MetadataProtocol.isMissingArtist(it) }.orEmpty()
        return "$title $artist".trim().take(120)
    }

    fun parseItunes(json: String, max: Int = MAX_HITS): List<MetadataSearchHit> {
        if (json.length > MAX_RESPONSE_CHARS) return emptyList()
        val root = runCatching { AiJson.parseObject(json, MAX_RESPONSE_CHARS) }.getOrNull() ?: return emptyList()
        val array = root.entries["results"] as? JsonArrayNode ?: return emptyList()
        val seen = LinkedHashSet<String>()
        val hits = ArrayList<MetadataSearchHit>()
        for (node in array.items) {
            val obj = node as? JsonObjectNode ?: continue
            fun field(name: String): String {
                val value = (obj.entries[name] as? JsonStringNode)?.value.orEmpty()
                return MetadataProtocol.sanitizeSingleLine(value, 160)
            }
            val title = field("trackName")
            val artist = field("artistName")
            val album = field("collectionName")
            if (title.isBlank() || artist.isBlank()) continue
            if (seen.add(title.lowercase() + "\u0000" + artist.lowercase())) {
                hits += MetadataSearchHit(title, artist, album)
                if (hits.size >= max.coerceAtLeast(1)) break
            }
        }
        return hits
    }
}

/**
 * Small, optional HTTPS lookup used only when the user enabled metadata web verification and
 * explicitly started an AI metadata check. It never receives audio bytes, file URIs, API keys,
 * playback history, or unrelated library entries.
 */
class MetadataWebSearchClient(
    private val connectTimeoutMs: Int = 3_500,
    private val readTimeoutMs: Int = 5_000
) {
    fun search(source: MetadataSourceInfo): MetadataSearchResult {
        val query = MetadataSearchProtocol.buildQuery(source)
        if (query.isBlank()) return MetadataSearchResult(query, emptyList(), "缺少可用于联网核对的曲名或文件名")
        var connection: HttpURLConnection? = null
        return try {
            val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
            val url = URL("${MetadataSearchProtocol.ENDPOINT}?term=$encoded&media=music&entity=song&limit=${MetadataSearchProtocol.MAX_HITS}")
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                instanceFollowRedirects = false
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "XinleMusic/1.4.3 metadata-verification")
            }
            if (connection.responseCode !in 200..299) {
                return MetadataSearchResult(query, emptyList(), "联网核对服务返回 HTTP ${connection.responseCode}，本次只能标为推断")
            }
            val body = connection.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(8_192)
                var total = 0
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    total += n
                    if (total > MetadataSearchProtocol.MAX_RESPONSE_CHARS * 2) break
                    out.write(buffer, 0, n)
                }
                out.toString(StandardCharsets.UTF_8.name())
            }
            val hits = MetadataSearchProtocol.parseItunes(body)
            if (hits.isEmpty()) MetadataSearchResult(query, emptyList(), "联网核对未返回匹配曲目，本次只能标为推断")
            else MetadataSearchResult(query, hits, "已从 iTunes Search API 获取 ${hits.size} 条公开候选")
        } catch (_: Exception) {
            MetadataSearchResult(query, emptyList(), "联网核对暂不可用，本次只能标为推断")
        } finally {
            connection?.disconnect()
        }
    }
}
