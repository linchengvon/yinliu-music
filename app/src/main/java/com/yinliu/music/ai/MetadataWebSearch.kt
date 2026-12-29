package com.yinliu.music.ai

import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

enum class MetadataLookupKind { WEB_SEARCH, LOCAL_LIBRARY }

/**
 * One search result or one local-library candidate. Web-search hits are raw title/snippet
 * evidence from Baidu or Bing; only the legacy structured form fills artist and album.
 */
data class MetadataSearchHit(
    val title: String,
    val artist: String = "",
    val album: String = "",
    val snippet: String = "",
    val source: String = ""
)

/**
 * Results actually returned by the selected lookup route. Local-library rows are explicitly NOT
 * web evidence and can never make a proposal auto-writable.
 */
data class MetadataSearchResult(
    val query: String = "",
    val hits: List<MetadataSearchHit> = emptyList(),
    val note: String = "",
    val kind: MetadataLookupKind = MetadataLookupKind.WEB_SEARCH,
    val provider: String = "网页搜索"
) {
    val usedWebSearch: Boolean get() = kind == MetadataLookupKind.WEB_SEARCH
    val usedLibraryComparison: Boolean get() = kind == MetadataLookupKind.LOCAL_LIBRARY
    val webVerifiedHits: List<MetadataSearchHit>
        get() = if (usedWebSearch && provider.isNotBlank()) hits else emptyList()
    val hasVerifiedHits: Boolean get() = webVerifiedHits.isNotEmpty()
}

/**
 * Pure routing/parsing rules. A usable song-title clue always means direct public web search;
 * comparing the user's library is reserved for files where even title and filename carry no
 * usable name clue.
 */
object MetadataSearchProtocol {
    const val BAIDU_ENDPOINT = "https://www.baidu.com/s"
    const val BING_ENDPOINT = "https://cn.bing.com/search"
    const val MAX_RESPONSE_BYTES = 4_000_000
    const val MAX_RESPONSE_CHARS = 4_000_000
    const val MAX_HITS = 4
    const val MAX_TITLE_CHARS = 160
    const val MAX_SNIPPET_CHARS = 560

    private val audioExtension = Regex("\\.(?:mp3|m4a|flac|wav|aac|ogg|opus|amr|mp4|mov|mkv|webm)$", RegexOption.IGNORE_CASE)
    private val genericTitleExact = setOf(
        "audio", "recording", "record", "track", "voice", "voice memo", "memo", "new recording",
        "untitled", "unknown", "unknown title", "<unknown>", "未知歌曲", "未知标题", "录音",
        "语音", "录音文件", "新录音", "未命名"
    )
    private val genericFileTokens = genericTitleExact + setOf("new", "audio", "file", "temp", "tmp", "video", "download")
    private val whitespace = Regex("\\s+")
    private val tokenSeparators = Regex("[\\s\\-_]+")
    private val digits = Regex("[0-9]+")

    private fun cleaned(value: String): String =
        value.trim().replace(audioExtension, "").replace('_', ' ').replace(whitespace, " ").trim()

    /** Names such as Audio, Track 01, 录音 or unknown are not song-title clues. */
    fun looksLikeGenericTitle(value: String): Boolean {
        val text = cleaned(value).lowercase()
        if (text.isBlank() || MetadataProtocol.isMissingTitle(text)) return true
        if (text in genericTitleExact) return true
        if (text.startsWith("录音") || text.startsWith("语音")) return true
        return Regex("^(?:audio|recording|record|track|voice|untitled|unknown)(?:[\\s#\\-]+[0-9]+)?$").matches(text)
    }

    private fun meaningfulFileStem(fileName: String): String? {
        val stem = cleaned(fileName)
        if (stem.isBlank()) return null
        val meaningful = tokenSeparators.split(stem).any { raw ->
            val letters = digits.replace(raw, "")
            letters.length >= 2 && !letters.contains("录音") && !letters.contains("语音") &&
                letters.lowercase() !in genericFileTokens
        }
        return stem.takeIf { meaningful && !looksLikeGenericTitle(it) }
    }

    private fun titleClue(source: MetadataSourceInfo): String? =
        cleaned(source.title).takeIf { it.isNotBlank() && !looksLikeGenericTitle(it) }
            ?: cleaned(source.sourceTitle).takeIf { it.isNotBlank() && !looksLikeGenericTitle(it) }
            ?: meaningfulFileStem(source.fileName)

    /** True whenever the user's title or filename supplies a name; this takes priority over library comparison. */
    fun usesWebSearch(source: MetadataSourceInfo): Boolean = titleClue(source) != null

    /**
     * Direct Baidu/Bing query. Only title-like fields and a known artist are used; uploader,
     * description, audio bytes, file paths and unrelated library entries never enter the query.
     */
    fun buildQuery(source: MetadataSourceInfo): String {
        val title = titleClue(source) ?: return ""
        val artist = source.artist.takeIf { !MetadataProtocol.isMissingArtist(it) }.orEmpty()
        val artistClean = cleaned(artist).takeIf { it.isNotBlank() && !looksLikeGenericTitle(it) }.orEmpty()
        return "$title $artistClean".trim().take(120)
    }

    private fun decodeHtml(value: String): String {
        val numeric = Regex("&#(?:[xX]([0-9a-fA-F]+)|([0-9]+));?")
        val named = Regex("&([a-zA-Z]+);")
        val mapped = mapOf(
            "amp" to "&", "quot" to "\"", "apos" to "'", "lt" to "<", "gt" to ">",
            "nbsp" to " ", "ensp" to " ", "emsp" to " ", "middot" to "·", "hellip" to "…",
            "ldquo" to "“", "rdquo" to "”", "lsquo" to "‘", "rsquo" to "’", "mdash" to "—", "ndash" to "–"
        )
        val withNumbers = numeric.replace(value) { m ->
            val hex = m.groupValues[1]
            val code = if (hex.isNotEmpty()) hex.toIntOrNull(16) else m.groupValues[2].toIntOrNull()
            if (code == null || !Character.isValidCodePoint(code)) m.value else String(Character.toChars(code))
        }
        return named.replace(withNumbers) { m -> mapped[m.groupValues[1].lowercase()] ?: m.value }
    }

    private fun stripHtml(fragment: String): String {
        val withoutBlocks = Regex("(?is)<(script|style|noscript)\\b[^>]*>.*?</\\1>").replace(fragment, " ")
        val withoutComments = Regex("(?s)<!--.*?-->").replace(withoutBlocks, " ")
        val text = Regex("(?s)<[^>]+>").replace(withoutComments, " ")
        return whitespace.replace(decodeHtml(text).replace('\u00A0', ' '), " ").trim()
    }

    private fun addHit(out: MutableList<MetadataSearchHit>, seen: MutableSet<String>, hit: MetadataSearchHit, max: Int) {
        val title = MetadataProtocol.sanitizeSingleLine(hit.title, MAX_TITLE_CHARS)
        if (title.length < 2) return
        val snippet = MetadataProtocol.sanitizeSingleLine(hit.snippet, MAX_SNIPPET_CHARS)
        val key = title.lowercase() + "\u0000" + snippet.take(80).lowercase()
        if (seen.add(key)) out += hit.copy(title = title, snippet = snippet)
        if (out.size >= max.coerceAtLeast(1)) return
    }

    /** Parse real Baidu organic-result blocks (h3 title followed by its visible snippet). */
    fun parseBaidu(html: String, max: Int = MAX_HITS): List<MetadataSearchHit> {
        if (html.isBlank()) return emptyList()
        val document = if (html.length > MAX_RESPONSE_CHARS) html.take(MAX_RESPONSE_CHARS) else html
        val matches = Regex("(?is)<h3\\b[^>]*>(.*?)</h3>").findAll(document).toList()
        val hits = ArrayList<MetadataSearchHit>()
        val seen = HashSet<String>()
        for ((index, match) in matches.withIndex()) {
            val start = match.range.last + 1
            if (start >= document.length) continue
            val next = matches.getOrNull(index + 1)?.range?.first ?: document.length
            val end = minOf(start + 1_400, next, document.length)
            if (end <= start) continue
            val title = stripHtml(match.groupValues[1])
            val snippet = stripHtml(document.substring(start, end))
            addHit(hits, seen, MetadataSearchHit(title, snippet = snippet, source = "百度"), max)
            if (hits.size >= max) break
        }
        return hits
    }

    /** Parse Bing organic-result list items as the fallback provider. */
    fun parseBing(html: String, max: Int = MAX_HITS): List<MetadataSearchHit> {
        if (html.isBlank()) return emptyList()
        val document = if (html.length > MAX_RESPONSE_CHARS) html.take(MAX_RESPONSE_CHARS) else html
        val blocks = Regex("(?is)<li\\b[^>]*class=\"[^\"]*\\bb_algo\\b[^\"]*\"[^>]*>(.*?)</li>").findAll(document).toList()
        val hits = ArrayList<MetadataSearchHit>()
        val seen = HashSet<String>()
        for (match in blocks) {
            val block = match.groupValues[1]
            val titleHtml = Regex("(?is)<h2\\b[^>]*>(.*?)</h2>").find(block)?.groupValues?.get(1)
                ?: Regex("(?is)<h3\\b[^>]*>(.*?)</h3>").find(block)?.groupValues?.get(1)
                ?: continue
            val snippetHtml = Regex("(?is)<p\\b[^>]*>(.*?)</p>").find(block)?.groupValues?.get(1).orEmpty()
            addHit(hits, seen, MetadataSearchHit(stripHtml(titleHtml), snippet = stripHtml(snippetHtml), source = "必应"), max)
            if (hits.size >= max) break
        }
        return hits
    }
}

/**
 * Small opt-in HTTPS client. With a usable title clue it sends a direct Baidu query and falls back
 * to Bing; there is no music-catalog call. Only derived title/artist text is sent.
 */
class MetadataWebSearchClient(
    private val connectTimeoutMs: Int = 3_500,
    private val readTimeoutMs: Int = 6_000
) {
    private data class Fetched(val html: String? = null, val error: String? = null)

    private fun fetch(url: String): Fetched {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                instanceFollowRedirects = true
                setRequestProperty("Accept", "text/html,application/xhtml+xml")
                setRequestProperty("Accept-Language", "zh-CN,zh;q=0.9")
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 12; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Mobile Safari/537.36 XinleMusic/1.5.0")
            }
            val code = connection.responseCode
            if (code !in 200..299) return Fetched(error = "HTTP $code")
            connection.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(16_384)
                var total = 0
                while (total < MetadataSearchProtocol.MAX_RESPONSE_BYTES) {
                    val requested = minOf(buffer.size, MetadataSearchProtocol.MAX_RESPONSE_BYTES - total)
                    val n = input.read(buffer, 0, requested)
                    if (n < 0) break
                    if (n == 0) continue
                    total += n
                    out.write(buffer, 0, n)
                }
                Fetched(html = out.toString(StandardCharsets.UTF_8.name()))
            }
        } catch (_: Exception) {
            Fetched(error = "网络不可用")
        } finally {
            connection?.disconnect()
        }
    }

    fun search(source: MetadataSourceInfo): MetadataSearchResult {
        val query = MetadataSearchProtocol.buildQuery(source)
        if (query.isBlank()) {
            return MetadataSearchResult(
                query = "", hits = emptyList(),
                note = "缺少可用于网页搜索的歌名或文件名线索，应改查本地曲库",
                kind = MetadataLookupKind.LOCAL_LIBRARY, provider = ""
            )
        }
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
        val failures = ArrayList<String>()

        val baidu = fetch("${MetadataSearchProtocol.BAIDU_ENDPOINT}?wd=$encoded&ie=utf-8")
        val baiduHits = MetadataSearchProtocol.parseBaidu(baidu.html.orEmpty())
        if (baiduHits.isNotEmpty()) {
            return MetadataSearchResult(
                query = query, hits = baiduHits,
                note = "已通过百度网页搜索获取 ${baiduHits.size} 条公开结果",
                kind = MetadataLookupKind.WEB_SEARCH, provider = "百度"
            )
        }
        failures += "百度：" + (baidu.error ?: "未解析到结果")

        val bing = fetch("${MetadataSearchProtocol.BING_ENDPOINT}?q=$encoded&setlang=zh-Hans")
        val bingHits = MetadataSearchProtocol.parseBing(bing.html.orEmpty())
        if (bingHits.isNotEmpty()) {
            return MetadataSearchResult(
                query = query, hits = bingHits,
                note = "百度未返回可用结果，已通过必应网页搜索获取 ${bingHits.size} 条公开结果",
                kind = MetadataLookupKind.WEB_SEARCH, provider = "必应"
            )
        }
        failures += "必应：" + (bing.error ?: "未解析到结果")
        return MetadataSearchResult(
            query = query, hits = emptyList(),
            note = "网页搜索暂不可用或没有返回结果（${failures.joinToString("；")}），本次只能按推断处理",
            kind = MetadataLookupKind.WEB_SEARCH, provider = ""
        )
    }
}

data class MetadataLibraryEntry(
    val uri: String,
    val title: String,
    val artist: String = "",
    val album: String = "",
    val fileName: String = ""
)

/**
 * Conservative local fallback used ONLY when there is no usable title or filename clue.
 * It suggests same-artist/same-album library rows for human review; it never claims web evidence.
 */
object MetadataLibraryMatcher {
    private fun normalize(value: String): String =
        value.lowercase().filter { it.isLetterOrDigit() }

    private fun usable(value: String, missing: (String) -> Boolean): String =
        value.trim().takeIf { it.isNotBlank() && !missing(it) }?.let(::normalize).orEmpty()

    fun match(source: MetadataSourceInfo, catalog: List<MetadataLibraryEntry>, max: Int = 3): List<MetadataSearchHit> {
        // Hard ordering guard: library comparison is never allowed while a title clue can be searched.
        if (MetadataSearchProtocol.usesWebSearch(source)) return emptyList()
        val wantedArtist = usable(source.artist, MetadataProtocol::isMissingArtist)
        val wantedAlbum = usable(source.album, MetadataProtocol::isMissingAlbum)
        if (wantedArtist.isBlank() && wantedAlbum.isBlank()) return emptyList()
        data class Ranked(val entry: MetadataLibraryEntry, val score: Int, val reason: String)
        val ranked = ArrayList<Ranked>()
        for (entry in catalog) {
            if (MetadataProtocol.isMissingTitle(entry.title)) continue
            val artist = normalize(entry.artist)
            val album = normalize(entry.album)
            var score = 0
            var artistMatched = false
            var albumMatched = false
            if (wantedArtist.isNotBlank() && artist.isNotBlank() &&
                (artist == wantedArtist || artist.contains(wantedArtist) || wantedArtist.contains(artist))) {
                score += 5
                artistMatched = true
            }
            if (wantedAlbum.isNotBlank() && album.isNotBlank() &&
                (album == wantedAlbum || album.contains(wantedAlbum) || wantedAlbum.contains(album))) {
                score += 4
                albumMatched = true
            }
            if (score >= 4) {
                val reason = when {
                    artistMatched && albumMatched -> "本地曲库：同歌手且同专辑"
                    artistMatched -> "本地曲库：同歌手"
                    else -> "本地曲库：同专辑"
                }
                ranked += Ranked(entry, score, reason)
            }
        }
        return ranked.sortedWith(compareByDescending<Ranked> { it.score }.thenBy { it.entry.title }.thenBy { it.entry.uri })
            .take(max.coerceAtLeast(1))
            .map { MetadataSearchHit(it.entry.title, it.entry.artist, it.entry.album, snippet = it.reason, source = "本地曲库") }
    }
}

/**
 * Single routing entry used by both foreground checks and download post-processing.
 * Public web search runs whenever buildQuery has a title clue; the supplied library loader is
 * invoked only when no clue exists, so unrelated library entries are not read in the normal path.
 */
suspend fun lookupMetadata(
    source: MetadataSourceInfo,
    client: MetadataWebSearchClient = MetadataWebSearchClient(),
    loadLibrary: suspend () -> List<MetadataLibraryEntry>
): MetadataSearchResult = lookupMetadata(source, { client.search(it) }, loadLibrary)

/** Injectable overload so routing order (web first, library only without a clue) is unit-testable. */
suspend fun lookupMetadata(
    source: MetadataSourceInfo,
    searchWeb: (MetadataSourceInfo) -> MetadataSearchResult,
    loadLibrary: suspend () -> List<MetadataLibraryEntry>
): MetadataSearchResult {
    if (MetadataSearchProtocol.usesWebSearch(source)) return searchWeb(source)
    val hits: List<MetadataSearchHit> = MetadataLibraryMatcher.match(source, loadLibrary())
    return MetadataSearchResult(
        query = "", hits = hits,
        note = if (hits.isEmpty()) "没有可搜索的歌名或文件名线索，本地曲库也没有同歌手或同专辑候选；本次只能按推断处理"
        else "未找到可搜索的歌名或文件名线索，已改为比对本地曲库（仅作候选参考，不是网页核验，必须人工确认）",
        kind = MetadataLookupKind.LOCAL_LIBRARY, provider = "本地曲库"
    )
}
