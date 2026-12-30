package com.yinliu.music.playback

import androidx.media3.common.C
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class Id3Mp4CompatibilityTest {
    private fun syncSafe(value: Int): ByteArray =
        byteArrayOf(
            ((value shr 21) and 0x7F).toByte(),
            ((value shr 14) and 0x7F).toByte(),
            ((value shr 7) and 0x7F).toByte(),
            (value and 0x7F).toByte()
        )

    private fun id3Tag(version: Int, payloadSize: Int, flags: Int = 0): ByteArray =
        "ID3".toByteArray() + byteArrayOf(version.toByte(), 0, flags.toByte()) + syncSafe(payloadSize) + ByteArray(payloadSize)

    private fun byteStream(vararg parts: ByteArray): ByteArray = ByteArrayOutputStream().apply {
        parts.forEach(::write)
    }.toByteArray()

    private fun mdatOrFtyp(type: String = "ftyp"): ByteArray =
        byteArrayOf(0, 0, 0, 0x24) + type.toByteArray() + ByteArray(32)

    private fun offset(bytes: ByteArray): Long =
        Id3Mp4PrefixDetector.findPayloadOffset(ByteArrayInputStream(bytes))

    @Test
    fun id3v23PrefixedMp4ReportsExactPayloadOffset() {
        val tag = id3Tag(version = 3, payloadSize = 1039)
        val bytes = byteStream(tag, mdatOrFtyp())
        assertEquals(1049L, offset(bytes))
    }

    @Test
    fun id3v24FooterIsIncludedInPayloadOffset() {
        val tag = id3Tag(version = 4, payloadSize = 1039, flags = 0x10) + ByteArray(10)
        assertEquals(1059L, offset(byteStream(tag, mdatOrFtyp())))
    }

    @Test
    fun consecutiveId3TagsBeforeMp4AreSkipped() {
        val first = id3Tag(version = 3, payloadSize = 10)
        val second = id3Tag(version = 4, payloadSize = 20)
        assertEquals((first.size + second.size).toLong(), offset(byteStream(first, second, mdatOrFtyp())))
    }

    @Test
    fun fourId3TagsAreSupportedAndFiveFallBackToDefault() {
        val tags = Array(4) { id3Tag(version = 3, payloadSize = 10) }
        assertEquals((tags.sumOf { it.size }).toLong(), offset(byteStream(*tags, mdatOrFtyp())))

        val fiveTags = Array(5) { id3Tag(version = 3, payloadSize = 10) }
        assertEquals(0L, offset(byteStream(*fiveTags, mdatOrFtyp())))
    }

    @Test
    fun id3PrefixedRealMp3StaysOnDefaultPath() {
        val tag = id3Tag(version = 3, payloadSize = 10)
        val bytes = byteStream(tag, byteArrayOf(0xFF.toByte(), 0xFB.toByte(), 0x90.toByte(), 0x64.toByte()) + ByteArray(32))
        assertEquals(0L, offset(bytes))
    }

    @Test
    fun plainMp3PlainMp4AndEmptyInputStayOnDefaultPath() {
        assertEquals(0L, offset(ByteArray(0)))
        assertEquals(0L, offset(byteArrayOf(0xFF.toByte(), 0xFB.toByte(), 0x90.toByte()) + ByteArray(32)))
        assertEquals(0L, offset(mdatOrFtyp()))
    }

    @Test
    fun malformedOrTruncatedId3ReturnsZero() {
        val header = "ID3".toByteArray() + byteArrayOf(3, 0, 0, 0x80.toByte(), 0, 0, 1)
        assertEquals(0L, offset(header + mdatOrFtyp()))
        assertEquals(0L, offset(byteArrayOf(0x49, 0x44, 0x33, 0x03)))
        assertEquals(0L, offset(id3Tag(version = 3, payloadSize = 100) + ByteArray(20)))
    }

    @Test
    fun nonFtypBoxesAfterId3StayOnDefaultPath() {
        assertEquals(0L, offset(byteStream(id3Tag(version = 3, payloadSize = 10), mdatOrFtyp("free"))))
        assertEquals(0L, offset(byteStream(id3Tag(version = 3, payloadSize = 10), byteArrayOf(0, 0, 0, 4, 0x66, 0x74, 0x79, 0x70))))
    }

    @Test
    fun shiftedRangeMovesStartAndPreservesRequestedLength() {
        val shifted = Id3Mp4DataSourceResolver.shiftedRange(position = 12, length = 100, payloadOffset = 49)
        assertEquals(61L, shifted.position)
        assertEquals(100L, shifted.length)
    }

    @Test
    fun shiftedRangeKeepsKnownLengthSmallerThanPrefix() {
        val shifted = Id3Mp4DataSourceResolver.shiftedRange(position = 0, length = 30, payloadOffset = 1049)
        assertEquals(1049L, shifted.position)
        assertEquals(30L, shifted.length)
    }

    @Test
    fun shiftedRangeKeepsUnknownLengthAndIgnoresZeroOffset() {
        val shifted = Id3Mp4DataSourceResolver.shiftedRange(7, C.LENGTH_UNSET.toLong(), 1049)
        assertEquals(1056L, shifted.position)
        assertEquals(C.LENGTH_UNSET.toLong(), shifted.length)
        assertEquals(ShiftedRange(7, C.LENGTH_UNSET.toLong()),
            Id3Mp4DataSourceResolver.shiftedRange(7, C.LENGTH_UNSET.toLong(), 0))
    }
}
