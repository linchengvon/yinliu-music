package com.yinliu.music.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.Assume.assumeTrue

class MetadataSearchProtocolTest {
    @Test fun parsesOnlyRealTextHitsDeduplicatesAndBounds() {
        val json = """
            {"resultCount":5,"results":[
              {"trackName":"晴天","artistName":"周杰伦","collectionName":"叶惠美","previewUrl":"https://audio.example/should-not-be-used"},
              {"trackName":"晴天","artistName":"周杰伦","collectionName":"叶惠美"},
              {"trackName":"晴天 (钢琴版)","artistName":"CIP Music","collectionName":"Piano"},
              {"trackName":"缺歌手","collectionName":"专辑"},
              {"trackName":"第三首","artistName":"歌手","collectionName":""}
            ]}
        """.trimIndent()
        val hits = MetadataSearchProtocol.parseItunes(json)
        assertEquals(listOf("晴天", "晴天 (钢琴版)", "第三首"), hits.map { it.title })
        assertEquals("周杰伦", hits[0].artist)
        assertFalse(hits.joinToString().contains("audio.example"))
    }

    @Test fun malformedOrOversizedCatalogRepliesYieldNoEvidence() {
        assertTrue(MetadataSearchProtocol.parseItunes("not json").isEmpty())
        assertTrue(MetadataSearchProtocol.parseItunes("""{"results":"wrong"}""").isEmpty())
        assertTrue(MetadataSearchProtocol.parseItunes("{".repeat(MetadataSearchProtocol.MAX_RESPONSE_CHARS + 1)).isEmpty())
        assertFalse(MetadataSearchResult().hasVerifiedHits)
    }

    @Test fun queryUsesOnlyBoundedTitleAndKnownArtistOrFilenameFallback() {
        val fromTitle = MetadataSourceInfo(fileName = "abc.mp3", title = "晴天", artist = "周杰伦", album = "未知专辑")
        assertEquals("晴天 周杰伦", MetadataSearchProtocol.buildQuery(fromTitle))
        val fromFile = MetadataSourceInfo(fileName = "demo_song.mp3", title = "Audio", artist = "未知歌手")
        assertEquals("demo song", MetadataSearchProtocol.buildQuery(fromFile))
        assertEquals("", MetadataSearchProtocol.buildQuery(MetadataSourceInfo(fileName = "audio.m4a", title = "录音", artist = "unknown")))
    }

    @Test fun optInLiveCatalogLookupReturnsActualTypedHits() {
        assumeTrue(System.getenv("LIVE_METADATA_SEARCH") == "true")
        val source = MetadataSourceInfo(fileName = "unknown.mp3", title = "晴天", artist = "周杰伦", album = "未知专辑")
        val result = MetadataWebSearchClient().search(source)
        assertTrue("live lookup should return at least one real hit: ${result.note}", result.hasVerifiedHits)
        assertTrue(result.hits.all { it.title.isNotBlank() && it.artist.isNotBlank() })
        assertTrue(result.note.contains("iTunes Search API"))
    }
}
