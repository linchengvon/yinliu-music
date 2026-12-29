package com.yinliu.music.domain

import com.yinliu.music.data.SongEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioLibraryPolicyTest {
    private fun song(
        uri: String,
        title: String,
        folder: String = "Record",
        source: String = "MediaStore"
    ) = SongEntity(
        uri = uri, title = title, artist = "未知歌手", album = "录音", durationMs = 1000L,
        folder = folder, artworkUri = null, source = source, addedAt = 1L
    )

    private val music = song("content://media/1", "晨光", folder = "Music")
    private val recording1 = song("content://media/2", "新录音 1")
    private val recording2 = song("content://media/3", "新录音 2")
    private val importedRecording = song("content://doc/4", "导入录音", folder = "Record", source = "Document")

    @Test
    fun defaultKeepsAllSourcesAndRecordings() {
        val policy = AudioLibraryPolicy()
        assertTrue(policy.isDefault)
        assertTrue(listOf(music, recording1, recording2, importedRecording).all(policy::allows))
    }

    @Test
    fun excludeSingleSongOnlyHidesThatUriEvenWithSameTitle() {
        val duplicate = recording1.copy(uri = "content://media/999")
        val policy = AudioLibraryPolicy(blockedSongUris = setOf(recording1.uri))
        assertFalse(policy.allows(recording1))
        assertTrue(policy.allows(duplicate))
        assertTrue(policy.allows(recording2))
        assertTrue(policy.allows(music))
    }

    @Test
    fun excludeFolderHidesEverySongInThatSourceFolderOnly() {
        val policy = AudioLibraryPolicy(blockedFolders = setOf(audioFolderKey("MediaStore", "Record")))
        assertFalse(policy.allows(recording1))
        assertFalse(policy.allows(recording2))
        assertTrue(policy.allows(music))
        // 同名文件夹来自不同发现来源，不会被这一条规则误伤。
        assertTrue(policy.allows(importedRecording))
    }

    @Test
    fun whitelistKeepsOnlySelectedFoldersAndIgnoresExcludeLists() {
        val policy = AudioLibraryPolicy(
            mode = AudioFilterMode.WHITELIST,
            blockedSongUris = setOf(music.uri),
            blockedFolders = setOf(audioFolderKey("MediaStore", "Music")),
            allowedFolders = setOf(audioFolderKey("MediaStore", "Music"))
        )
        assertTrue(policy.allows(music))
        assertFalse(policy.allows(recording1))
        assertFalse(policy.allows(recording2))
        assertFalse(policy.allows(importedRecording))
    }

    @Test
    fun emptyWhitelistAllowsNothingAndSwitchingBackRestoresOtherRules() {
        val whitelist = AudioLibraryPolicy(
            mode = AudioFilterMode.WHITELIST,
            blockedSongUris = setOf(recording1.uri),
            blockedFolders = setOf(audioFolderKey("Document", "Record"))
        )
        assertTrue(listOf(music, recording1, recording2, importedRecording).none(whitelist::allows))
        val back = whitelist.copy(mode = AudioFilterMode.EXCLUDE)
        assertTrue(back.allows(music))
        assertTrue(back.allows(recording2))
        assertFalse(back.allows(recording1))
        assertFalse(back.allows(importedRecording))
    }

    @Test
    fun folderKeysSeparateSourcesAndNormalizeFallbacks() {
        assertEquals("MediaStore|Record", audioFolderKey(" MediaStore ", " Record "))
        assertEquals("Record", audioFolderName("MediaStore|Record"))
        assertEquals("未分类", audioFolderName(audioFolderKey("", "  ")))
        assertEquals("Unknown|未分类", audioFolderKey("", " "))
        assertEquals("系统媒体库", audioSourceLabel("MediaStore"))
        assertEquals("应用音乐目录", audioSourceLabel("ExternalFiles"))
        assertEquals("文件夹导入", audioSourceLabel("Document"))
    }

    @Test
    fun normalizationRemovesBlankEntriesWithoutChangingValidOnes() {
        val policy = AudioLibraryPolicy(
            mode = AudioFilterMode.WHITELIST,
            blockedSongUris = setOf(" ", music.uri, recording1.uri),
            blockedFolders = setOf("", audioFolderKey("MediaStore", "Record")),
            allowedFolders = setOf("\t", audioFolderKey("MediaStore", "Music"))
        ).normalized()
        assertEquals(setOf(music.uri, recording1.uri), policy.blockedSongUris)
        assertEquals(setOf("MediaStore|Record"), policy.blockedFolders)
        assertEquals(setOf("MediaStore|Music"), policy.allowedFolders)
        assertTrue(policy.allows(music))
        assertFalse(policy.allows(recording2))
    }
}
