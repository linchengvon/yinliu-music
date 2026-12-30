package com.yinliu.music.ai

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class MetadataSearchProtocolTest {
    private val baiduHtml = """
        <html><body>
        <h3 class="t"><p>晴天 - 百度百科</p></h3>
        <div><span>2003年周杰伦演唱的流行摇滚歌曲，收录于专辑《叶惠美》。</span></div>
        <h3 class="t"><a href="#">晴天 周杰伦 歌词</a></h3>
        <div>晴天歌词页：作词周杰伦，作曲周杰伦。</div>
        <h3 class="t"><a href="#">晴天 - 百度百科</a></h3>
        <div>2003年周杰伦演唱的流行摇滚歌曲，收录于专辑《叶惠美》。</div>
        <h3 class="t"></h3><div>空标题不算</div>
        </body></html>
    """.trimIndent()

    private val bingHtml = """
        <html><body>
        <li class="b_algo"><h2><a href="#">晴天 - 百度百科</a></h2><p>2003年周杰伦演唱的摇滚歌曲。</p></li>
        <li class="b_algo"><h2><a href="#">晴天歌词</a></h2><p>周杰伦作词作曲并演唱。</p></li>
        </body></html>
    """.trimIndent()

    private val webSource = MetadataSourceInfo(
        fileName = "unknown.mp3", title = "晴天", artist = "周杰伦", album = "未知专辑"
    )

    @Test fun parsesRealBaiduShapeDeduplicatesAndBoundsReturnedResults() {
        val hits = MetadataSearchProtocol.parseBaidu(baiduHtml)
        assertEquals(2, hits.size)
        assertEquals("晴天 - 百度百科", hits[0].title)
        assertTrue(hits[0].snippet.contains("周杰伦"))
        assertTrue(hits[0].snippet.contains("叶惠美"))
        assertEquals("百度", hits[0].source)
        assertTrue(hits[0].artist.isBlank())
        assertEquals(1, MetadataSearchProtocol.parseBaidu(baiduHtml, max = 1).size)
        assertFalse(hits.joinToString().contains("audio.example"))
    }

    @Test fun parsesBingFallbackOrganicBlocks() {
        val hits = MetadataSearchProtocol.parseBing(bingHtml)
        assertEquals(listOf("晴天 - 百度百科", "晴天歌词"), hits.map { it.title })
        assertTrue(hits[0].snippet.contains("周杰伦"))
        assertEquals("必应", hits[0].source)
        assertEquals(1, MetadataSearchProtocol.parseBing(bingHtml, max = 1).size)
    }

    @Test fun malformedOrEmptyRepliesYieldNoEvidence() {
        assertTrue(MetadataSearchProtocol.parseBaidu("").isEmpty())
        assertTrue(MetadataSearchProtocol.parseBaidu("<html>no results</html>").isEmpty())
        assertTrue(MetadataSearchProtocol.parseBing("<ul><li>not organic</li></ul>").isEmpty())
        assertFalse(MetadataSearchResult(kind = MetadataLookupKind.WEB_SEARCH, provider = "").hasWebHit)
        assertNull(MetadataSearchResult(note = "无首条结果").firstWebHit)
    }

    @Test fun cleanQueryUsesSongCluesButNeverProvisionalUploader() {
        val download = MetadataSourceInfo(
            fileName = "BV1pvkXBtEPn_愛の残滓.m4a",
            title = "【听见歌姬】《愛の残滓》/《爱之残渣》（原唱：藍月なくる）",
            artist = "夜雨制作组",
            album = "【听见歌姬】《愛の残滓》/《爱之残渣》（原唱：藍月なくる）",
            sourceTitle = "【听见歌姬】《愛の残滓》/《爱之残渣》（原唱：藍月なくる）",
            sourceCreator = "夜雨制作组",
            partTitle = "2-10.愛の残滓_new_file(2)_x264"
        )
        val queries = MetadataSearchProtocol.buildQueries(download)
        assertEquals(listOf("愛の残滓", "爱之残渣"), queries)
        assertFalse(queries.any { it.contains("夜雨制作组") })
        assertEquals("愛の残滓", MetadataSearchProtocol.buildQuery(download))

        val local = MetadataSourceInfo(
            fileName = "1-晴天_new_file_x264.m4a",
            title = "晴天", artist = "周杰伦", album = "未知专辑"
        )
        assertEquals(listOf("晴天 周杰伦", "晴天"), MetadataSearchProtocol.buildQueries(local))
    }

    @Test fun titleOrFilenameClueAlwaysUsesWebSearchFirst() {
        val fromTitle = MetadataSourceInfo(fileName = "abc.mp3", title = "晴天", artist = "周杰伦", album = "未知专辑")
        assertTrue(MetadataSearchProtocol.usesWebSearch(fromTitle))
        assertEquals("晴天 周杰伦", MetadataSearchProtocol.buildQuery(fromTitle))

        val fromFile = MetadataSourceInfo(fileName = "demo_song.mp3", title = "Audio", artist = "未知歌手")
        assertTrue(MetadataSearchProtocol.usesWebSearch(fromFile))
        assertEquals("demo song", MetadataSearchProtocol.buildQuery(fromFile))

        val fromSourceTitle = MetadataSourceInfo(fileName = "audio_20251229_1234.m4a", title = "录音 2025-12-29", sourceTitle = "夜曲")
        assertTrue(MetadataSearchProtocol.usesWebSearch(fromSourceTitle))
        assertEquals("夜曲", MetadataSearchProtocol.buildQuery(fromSourceTitle))
    }

    @Test fun genericRecordingWithNoNameClueHasNoWebQuery() {
        val source = MetadataSourceInfo(fileName = "audio_20251229_1234.m4a", title = "Audio", artist = "unknown", album = "未知专辑")
        assertFalse(MetadataSearchProtocol.usesWebSearch(source))
        assertEquals("", MetadataSearchProtocol.buildQuery(source))
        assertTrue(MetadataSearchProtocol.looksLikeGenericTitle("录音"))
        assertFalse(MetadataSearchProtocol.looksLikeGenericTitle("夜曲"))
    }

    @Test fun libraryFallbackOnlyRunsWithoutTitleClueAndNeverCountsAsWebEvidence() = runBlocking {
        val catalog = listOf(
            MetadataLibraryEntry("uri://jay1", "晴天", "周杰伦", "叶惠美", "jay1.mp3"),
            MetadataLibraryEntry("uri://jay2", "夜曲", "周杰伦", "十一月的萧邦", "jay2.mp3"),
            MetadataLibraryEntry("uri://other", "晴天", "其他歌手", "其他专辑", "other.mp3")
        )
        val titled = webSource.copy(fileName = "x.mp3")
        var webCalls = 0
        var libraryCalls = 0
        val webHit = MetadataSearchResult(
            query = "晴天 周杰伦", hits = listOf(MetadataSearchHit("晴天 - 百度百科", snippet = "2003年周杰伦演唱的歌曲", source = "百度")),
            kind = MetadataLookupKind.WEB_SEARCH, provider = "百度"
        )
        val webResult = lookupMetadata(titled, loadLibrary = { libraryCalls++; catalog }, searchWeb = { webCalls++; webHit })
        assertTrue(webResult.usedWebSearch)
        assertEquals(1, webCalls)
        assertEquals(0, libraryCalls)
        assertTrue(MetadataLibraryMatcher.match(titled, catalog).isEmpty())

        // Web failure is still not permission to silently replace web search with library comparison.
        val failed = lookupMetadata(titled, loadLibrary = { libraryCalls++; catalog }, searchWeb = { webCalls++; MetadataSearchResult(query = "晴天 周杰伦", provider = "百度", note = "网络不可用") })
        assertFalse(failed.hasWebHit)
        assertEquals(2, webCalls)
        assertEquals(0, libraryCalls)

        val untitled = MetadataSourceInfo(fileName = "audio_20251229_1234.m4a", title = "Audio", artist = "周杰伦", album = "未知专辑")
        val local = lookupMetadata(untitled, searchWeb = { webCalls++; error("web must not run without a title clue") }, loadLibrary = { libraryCalls++; catalog })
        assertTrue(local.usedLibraryComparison)
        assertFalse(local.usedWebSearch)
        assertFalse(local.hasWebHit)
        assertEquals(2, webCalls)
        assertEquals(1, libraryCalls)
        assertEquals(listOf("夜曲", "晴天"), local.hits.map { it.title })
        assertTrue(local.hits.all { it.source == "本地曲库" && it.snippet.startsWith("本地曲库") })

        val localProposal = MetadataProtocol.parseResponse(
            """{"title":"晴天","artist":"周杰伦","album":"叶惠美","confidence":0.99,"evidence":"本地曲库候选1","needsHumanReview":false}""",
            local
        ).getOrThrow()
        assertFalse(localProposal.fromWebLookup)
        assertTrue(localProposal.sourceNote.contains("本地曲库"))
    }

    @Test fun clientUsesBaiduFirstAndReturnsOnlyItsFirstOrganicHit() {
        val urls = ArrayList<String>()
        val client = MetadataWebSearchClient(testFetcher = MetadataHttpFetcher { url, _ ->
            urls += url
            when {
                url.startsWith(MetadataSearchProtocol.BAIDU_ENDPOINT) -> baiduHtml
                url.startsWith(MetadataSearchProtocol.BING_ENDPOINT) -> bingHtml
                else -> error("unexpected lookup endpoint: $url")
            }
        })
        val result = client.search(webSource)
        assertEquals("百度", result.provider)
        assertEquals(1, result.hits.size)
        assertEquals("晴天 - 百度百科", result.firstWebHit?.title)
        assertTrue(result.note.contains("首次命中"))
        val only = urls.single()
        assertTrue(only.startsWith(MetadataSearchProtocol.BAIDU_ENDPOINT))
        assertFalse(only.contains("itunes"))
        assertTrue(result.query.contains("晴天"))
    }

    @Test fun clientFallsBackToBingWhenBaiduHasNoOrganicHit() {
        val urls = ArrayList<String>()
        val client = MetadataWebSearchClient(testFetcher = MetadataHttpFetcher { url, _ ->
            urls += url
            when {
                url.startsWith(MetadataSearchProtocol.BAIDU_ENDPOINT) -> "<html>no results</html>"
                url.startsWith(MetadataSearchProtocol.BING_ENDPOINT) -> bingHtml
                else -> error("unexpected lookup endpoint: $url")
            }
        })
        val result = client.search(webSource)
        assertEquals("必应", result.provider)
        assertEquals(1, result.hits.size)
        assertEquals("晴天 - 百度百科", result.firstWebHit?.title)
        assertEquals(2, urls.size)
        assertTrue(urls[0].startsWith(MetadataSearchProtocol.BAIDU_ENDPOINT))
        assertTrue(urls[1].startsWith(MetadataSearchProtocol.BING_ENDPOINT))
        assertTrue(urls.none { it.contains("itunes") })
    }

    @Test fun clientWritesNoCatalogRequestAndDegradesWhenBothProvidersFail() {
        val urls = ArrayList<String>()
        val client = MetadataWebSearchClient(testFetcher = MetadataHttpFetcher { url, _ ->
            urls += url
            when {
                url.startsWith(MetadataSearchProtocol.BAIDU_ENDPOINT) -> throw IllegalStateException("offline")
                url.startsWith(MetadataSearchProtocol.BING_ENDPOINT) -> "<html>no results</html>"
                else -> error("unexpected lookup endpoint: $url")
            }
        })
        val result = client.search(webSource)
        assertNull(result.firstWebHit)
        assertFalse(result.hasWebHit)
        assertEquals("", result.provider)
        assertTrue(result.hits.isEmpty())
        assertTrue(result.note.contains("未获得首次网页命中"))
        assertTrue(urls.isNotEmpty())
        assertTrue(urls.all {
            it.startsWith(MetadataSearchProtocol.BAIDU_ENDPOINT) ||
                it.startsWith(MetadataSearchProtocol.BING_ENDPOINT)
        })
        assertTrue(urls.none { it.contains("itunes") })
    }

    @Test fun livePublicWebSearchReturnsFirstBaiduOrBingHitOnly() {
        assumeTrue(System.getenv("LIVE_METADATA_SEARCH") == "true")
        val result = MetadataWebSearchClient().search(webSource)
        assertTrue("live search should return a first real result: ${result.note}", result.hasWebHit)
        assertTrue(result.provider == "百度" || result.provider == "必应")
        assertEquals(1, result.hits.size)
        val hit = result.firstWebHit!!
        assertTrue((hit.title + hit.snippet).isNotBlank())
    }
}
