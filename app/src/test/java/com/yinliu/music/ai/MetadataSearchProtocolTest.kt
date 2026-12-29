package com.yinliu.music.ai

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    @Test fun parsesRealBaiduShapeDeduplicatesAndBoundsReturnedResults() {
        val hits = MetadataSearchProtocol.parseBaidu(baiduHtml)
        assertEquals(2, hits.size)
        assertEquals("晴天 - 百度百科", hits[0].title)
        assertTrue(hits[0].snippet.contains("周杰伦"))
        assertTrue(hits[0].snippet.contains("叶惠美"))
        assertEquals("百度", hits[0].source)
        assertTrue(hits[0].artist.isBlank())
        assertFalse(hits.joinToString().contains("audio.example"))
    }

    @Test fun parsesBingFallbackOrganicBlocks() {
        val hits = MetadataSearchProtocol.parseBing(bingHtml)
        assertEquals(listOf("晴天 - 百度百科", "晴天歌词"), hits.map { it.title })
        assertTrue(hits[0].snippet.contains("周杰伦"))
        assertEquals("必应", hits[0].source)
    }

    @Test fun malformedOrEmptyRepliesYieldNoEvidence() {
        assertTrue(MetadataSearchProtocol.parseBaidu("").isEmpty())
        assertTrue(MetadataSearchProtocol.parseBaidu("<html>no results</html>").isEmpty())
        assertTrue(MetadataSearchProtocol.parseBing("<ul><li>not organic</li></ul>").isEmpty())
        assertFalse(MetadataSearchResult(kind = MetadataLookupKind.WEB_SEARCH, provider = "").hasVerifiedHits)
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
        val titled = MetadataSourceInfo(fileName = "x.mp3", title = "晴天", artist = "周杰伦")
        var webCalls = 0
        var libraryCalls = 0
        val webHit = MetadataSearchResult(
            query = "晴天 周杰伦", hits = listOf(MetadataSearchHit("晴天 - 百度百科", snippet = "2003年周杰伦演唱的歌曲", source = "百度")),
            kind = MetadataLookupKind.WEB_SEARCH, provider = "百度"
        )
        val webResult = lookupMetadata(titled, searchWeb = { webCalls++; webHit }, loadLibrary = { libraryCalls++; catalog })
        assertTrue(webResult.usedWebSearch)
        assertEquals(1, webCalls)
        assertEquals(0, libraryCalls)
        assertTrue(MetadataLibraryMatcher.match(titled, catalog).isEmpty())

        // Web failure is still not permission to silently replace web search with library comparison.
        val failed = lookupMetadata(titled, searchWeb = { webCalls++; MetadataSearchResult(query = "晴天 周杰伦", note = "网络不可用") }, loadLibrary = { libraryCalls++; catalog })
        assertFalse(failed.hasVerifiedHits)
        assertEquals(2, webCalls)
        assertEquals(0, libraryCalls)

        val untitled = MetadataSourceInfo(fileName = "audio_20251229_1234.m4a", title = "Audio", artist = "周杰伦", album = "未知专辑")
        val local = lookupMetadata(untitled, searchWeb = { webCalls++; error("web must not run without a title clue") }, loadLibrary = { libraryCalls++; catalog })
        assertTrue(local.usedLibraryComparison)
        assertFalse(local.usedWebSearch)
        assertFalse(local.hasVerifiedHits)
        assertEquals(2, webCalls)
        assertEquals(1, libraryCalls)
        assertEquals(listOf("夜曲", "晴天"), local.hits.map { it.title })
        assertTrue(local.hits.all { it.source == "本地曲库" && it.snippet.startsWith("本地曲库") })

        val localProposal = MetadataProtocol.parseResponse(
            """{"title":"晴天","artist":"周杰伦","album":"叶惠美","confidence":0.99,"evidence":"本地曲库候选1","source":"本地曲库","needsHumanReview":false}""",
            local
        ).getOrThrow()
        assertTrue(localProposal.inferenceOnly)
        assertTrue(localProposal.needsReview)
        assertFalse(localProposal.autoEligible)
        assertTrue(localProposal.confidence <= 0.49)
    }

    @Test fun livePublicWebSearchReturnsActualBaiduOrBingHits() {
        assumeTrue(System.getenv("LIVE_METADATA_SEARCH") == "true")
        val source = MetadataSourceInfo(fileName = "unknown.mp3", title = "晴天", artist = "周杰伦", album = "未知专辑")
        val result = MetadataWebSearchClient().search(source)
        assertTrue("live search should return real results: ${result.note}", result.hasVerifiedHits)
        assertTrue(result.provider == "百度" || result.provider == "必应")
        assertTrue(result.hits.any { (it.title + it.snippet).contains("周杰伦") })
        assertTrue(result.note.contains("网页搜索"))
    }
}
