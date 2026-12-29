package com.yinliu.music.ai

import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

enum class MetadataLookupKind { WEB_SEARCH, LOCAL_LIBRARY }

/**
 * One search result or one local-library candidate. Structured music-catalog hits carry
 * title/artist/album; fallback Baidu or Bing hits are raw title/snippet evidence.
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
    val provider: String = "联网检索"
) {
    val usedWebSearch: Boolean get() = kind == MetadataLookupKind.WEB_SEARCH
    val usedLibraryComparison: Boolean get() = kind == MetadataLookupKind.LOCAL_LIBRARY
    val webVerifiedHits: List<MetadataSearchHit>
        get() = if (usedWebSearch && provider.isNotBlank()) hits else emptyList()
    val hasVerifiedHits: Boolean get() = webVerifiedHits.isNotEmpty()
}

/**
 * Pure routing/parsing rules. A usable song-title clue always means direct public catalog/web
 * lookup; comparing the user's library is reserved for files where even title and filename carry
 * no usable name clue.
 */
object MetadataSearchProtocol {
    const val BAIDU_ENDPOINT = "https://www.baidu.com/s"
    const val BING_ENDPOINT = "https://cn.bing.com/search"
    const val ITUNES_ENDPOINT = "https://itunes.apple.com/search"
    const val MAX_RESPONSE_BYTES = 4_000_000
    const val MAX_RESPONSE_CHARS = 4_000_000
    const val MAX_HITS = 8
    const val MAX_QUERIES = 3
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
    private val quotedClue = Regex("[《「『]([^《》「」『』]{1,80})[》」』]")
    private val trackPrefix = Regex("^\\s*[0-9]+(?:\\s*[-._]\\s*[0-9]+)*\\s*[.、:：\\-]?\\s*")
    private val technicalSuffix = Regex("(?i)[\\s_-]+(?:new[ _-]?file|x264|x265|h264|h265|aac|flac|official|audio|video|lyrics?|mv|hd|4k)(?:[\\s_(].*)?$")
    private val genericPartTitles = setOf(
        "正片", "完整版", "高清", "超清", "蓝光", "纯享", "现场", "舞台", "花絮", "预告",
        "mv", "video", "official", "live", "p1", "p2", "完整", "原画"
    )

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

    private fun normalizedLoose(value: String): String = value.lowercase().filter { it.isLetterOrDigit() }

    private fun tidyClue(value: String): String =
        cleaned(value).trim(' ', '-', '—', '/', '|', '，', ',', '。', '.', '、', '：', ':').take(80)

    private fun quotedClues(value: String): List<String> =
        quotedClue.findAll(value).map { tidyClue(it.groupValues[1]) }
            .filter { it.length >= 2 && !looksLikeGenericTitle(it) }.toList()

    /** A numbered/technical part title such as "2-10.愛の残滓_new_file(2)_x264" still names the song. */
    private fun partTitleClues(value: String): List<String> {
        if (value.isBlank()) return emptyList()
        val quoted = quotedClues(value)
        if (quoted.isNotEmpty()) return quoted
        val base = technicalSuffix.replace(trackPrefix.replace(cleaned(value), ""), "")
            .trim(' ', '-', '—', '/', '|', '，', ',', '。', '.', '、')
            .take(80)
        return if (base.length >= 2 && base.lowercase() !in genericPartTitles && !looksLikeGenericTitle(base)) {
            listOf(base)
        } else emptyList()
    }

    /**
     * Uploaders are stored as provisional "artist" tags on downloaded audio. They must never be
     * appended to a catalog query as if they were the song's performer.
     */
    private fun knownArtistClue(source: MetadataSourceInfo): String {
        val artist = cleaned(source.artist)
        if (artist.isBlank() || MetadataProtocol.isMissingArtist(artist) || looksLikeGenericTitle(artist)) return ""
        val key = normalizedLoose(artist)
        if (key.isBlank()) return ""
        val provisional = listOf(source.sourceCreator, source.sourceTitle)
            .map(::normalizedLoose).filter { it.isNotBlank() }
        return if (key in provisional) "" else artist
    }

    private fun candidateBases(source: MetadataSourceInfo): List<String> {
        val out = LinkedHashSet<String>()
        partTitleClues(source.partTitle).forEach { out += it }
        quotedClues(source.title).forEach { out += it }
        quotedClues(source.sourceTitle).forEach { out += it }
        val direct = titleClue(source)
        if (direct != null && !quotedClue.containsMatchIn(direct)) {
            tidyClue(direct).takeIf { it.length >= 2 && !looksLikeGenericTitle(it) }?.let { out += it }
        }
        return out.toList()
    }

    /** True whenever the user's title or filename supplies a name; this takes priority over library comparison. */
    fun usesWebSearch(source: MetadataSourceInfo): Boolean = titleClue(source) != null

    /**
     * Bounded query list for the music-catalog request. Clean song-name clues are extracted from
     * bracketed titles and numbered part titles; a known artist is appended only when it is not
     * just the download's provisional uploader. Description text, audio bytes, file paths and
     * unrelated library entries never enter a query.
     */
    fun buildQueries(source: MetadataSourceInfo): List<String> {
        val bases = candidateBases(source)
        if (bases.isEmpty()) return emptyList()
        val artist = knownArtistClue(source)
        val queries = LinkedHashSet<String>()
        for ((index, base) in bases.withIndex()) {
            val primary = "$base${if (artist.isBlank()) "" else " $artist"}".trim().take(120)
            queries += primary
            if (index == 0 && artist.isNotBlank()) queries += base.take(120)
        }
        return queries.filter { it.isNotBlank() }.take(MAX_QUERIES)
    }

    fun buildQuery(source: MetadataSourceInfo): String = buildQueries(source).firstOrNull().orEmpty()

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

    /**
     * Parse the documented iTunes Search API result list. Unlike a search-engine snippet, each
     * row is a structured catalog record with its own track, performer and release fields.
     */
    fun parseItunes(json: String, storefront: String, max: Int = MAX_HITS): List<MetadataSearchHit> {
        if (json.isBlank()) return emptyList()
        val root = runCatching { AiJson.parse(json, MAX_RESPONSE_CHARS) as? JsonObjectNode }.getOrNull()
            ?: return emptyList()
        val rows = root.entries["results"] as? JsonArrayNode ?: return emptyList()
        val hits = ArrayList<MetadataSearchHit>()
        val seen = HashSet<String>()
        val label = storefront.filter { it.isLetterOrDigit() }.uppercase().ifBlank { "公开目录" }
        for (item in rows.items) {
            val obj = item as? JsonObjectNode ?: continue
            fun field(key: String): String =
                (obj.entries[key] as? JsonStringNode)?.value.orEmpty()
            val title = field("trackName")
            val artist = field("artistName")
            val album = field("collectionName")
            if (title.isBlank() || artist.isBlank()) continue
            addHit(
                hits, seen,
                MetadataSearchHit(
                    title = title,
                    artist = artist,
                    album = album,
                    snippet = "iTunes 公开音乐目录记录（商店：$label）",
                    source = "iTunes $label"
                ),
                max
            )
            if (hits.size >= max) break
        }
        return hits
    }
}

/**
 * Small opt-in HTTPS client. It first queries the public iTunes Search API in the JP and US
 * storefronts using a clean song-name query, then falls back to direct Baidu/Bing HTML search.
 * Only derived title/artist text is sent; audio, paths, API keys and raw descriptions are not.
 */
class MetadataWebSearchClient(
    private val connectTimeoutMs: Int = 2_800,
    private val readTimeoutMs: Int = 4_800
) {
    private data class Fetched(val body: String? = null, val error: String? = null)

    private fun fetch(url: String, accept: String): Fetched {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                instanceFollowRedirects = true
                setRequestProperty("Accept", accept)
                setRequestProperty("Accept-Language", "zh-CN,zh;q=0.9,ja;q=0.8,en;q=0.7")
                setRequestProperty("User-Agent", "XinleMusic/1.6.2 (Android metadata lookup)")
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
                Fetched(body = out.toString(StandardCharsets.UTF_8.name()))
            }
        } catch (_: Exception) {
            Fetched(error = "网络不可用")
        } finally {
            connection?.disconnect()
        }
    }

    private fun searchItunes(query: String, failures: MutableList<String>): List<MetadataSearchHit> {
        val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
        val hits = ArrayList<MetadataSearchHit>()
        val seen = HashSet<String>()
        for (store in listOf("JP", "US")) {
            val url = "${MetadataSearchProtocol.ITUNES_ENDPOINT}?term=$encoded&media=music&entity=song&limit=5&country=$store"
            val response = fetch(url, "application/json")
            if (response.body == null) {
                failures += "iTunes $store ${response.error ?: "无响应"}"
                continue
            }
            val parsed = MetadataSearchProtocol.parseItunes(response.body, store, MetadataSearchProtocol.MAX_HITS)
            if (parsed.isEmpty()) failures += "iTunes $store 无匹配"
            for (hit in parsed) {
                val key = listOf(hit.title, hit.artist, hit.album, hit.source).joinToString("|").lowercase()
                if (seen.add(key)) hits += hit
                if (hits.size >= MetadataSearchProtocol.MAX_HITS) break
            }
        }
        return hits
    }

    fun search(source: MetadataSourceInfo): MetadataSearchResult {
        val queries = MetadataSearchProtocol.buildQueries(source)
        if (queries.isEmpty()) {
            return MetadataSearchResult(
                query = "", hits = emptyList(),
                note = "缺少可用于联网检索的歌名或文件名线索，应改查本地曲库",
                kind = MetadataLookupKind.LOCAL_LIBRARY, provider = ""
            )
        }
        val failures = ArrayList<String>()

        // One clean query per candidate name; a normal song resolves on the first query.
        for (query in queries) {
            val itunesHits = searchItunes(query, failures)
            if (itunesHits.isNotEmpty()) {
                return MetadataSearchResult(
                    query = query, hits = itunesHits,
                    note = "已通过 iTunes 公开音乐目录（JP/US）获取 ${itunesHits.size} 条可核对曲目记录",
                    kind = MetadataLookupKind.WEB_SEARCH, provider = "iTunes 音乐目录"
                )
            }
        }

        // Fallback only when the structured catalog had no usable hit.
        for (query in queries.take(2)) {
            val encoded = URLEncoder.encode(query, StandardCharsets.UTF_8.name())
            val baidu = fetch("${MetadataSearchProtocol.BAIDU_ENDPOINT}?wd=$encoded&ie=utf-8", "text/html,application/xhtml+xml")
            val baiduHits = MetadataSearchProtocol.parseBaidu(baidu.body.orEmpty())
            if (baiduHits.isNotEmpty()) {
                return MetadataSearchResult(
                    query = query, hits = baiduHits,
                    note = "音乐目录无命中，已通过百度网页搜索获取 ${baiduHits.size} 条公开结果",
                    kind = MetadataLookupKind.WEB_SEARCH, provider = "百度"
                )
            }
            if (baidu.body != null) failures += "百度 ${if (baiduHits.isEmpty()) "无匹配" else "不可用"}"

            val bing = fetch("${MetadataSearchProtocol.BING_ENDPOINT}?q=$encoded&setlang=zh-Hans", "text/html,application/xhtml+xml")
            val bingHits = MetadataSearchProtocol.parseBing(bing.body.orEmpty())
            if (bingHits.isNotEmpty()) {
                return MetadataSearchResult(
                    query = query, hits = bingHits,
                    note = "音乐目录与百度无命中，已通过必应网页搜索获取 ${bingHits.size} 条公开结果",
                    kind = MetadataLookupKind.WEB_SEARCH, provider = "必应"
                )
            }
            if (bing.body == null) failures += "必应 ${bing.error ?: "无响应"}" else failures += "必应无匹配"
        }
        val detail = failures.distinct().take(4).joinToString("；").take(120)
        return MetadataSearchResult(
            query = queries.first(),
            hits = emptyList(),
            note = "联网检索暂不可用或没有返回匹配曲目（$detail），本次只能按推断处理",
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
