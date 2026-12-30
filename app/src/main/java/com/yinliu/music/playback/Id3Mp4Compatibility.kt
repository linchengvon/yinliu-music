package com.yinliu.music.playback

import android.content.Context
import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.ResolvingDataSource
import java.io.InputStream

internal data class ShiftedRange(val position: Long, val length: Long)

/**
 * 有些外部工具会给真正的 MP4/M4A（AAC）音频前面加 ID3v2 标签，却仍使用 .mp3 文件名。
 * 文件内容没有损坏，但 ExoPlayer 的嗅探器会被 ID3 开头误导向 MP3 提取器。
 *
 * 这里只识别“ID3 标签之后紧接 ftyp MP4 盒子”的结构，并记录标签占用的字节数。
 * 播放层据此把 Media3 的逻辑读取位置向后平移；原文件与其他格式均保持不动。
 */
internal object Id3Mp4PrefixDetector {
    private const val MAX_ID3_TAGS = 4

    fun findPayloadOffset(input: InputStream): Long {
        var offset = 0L
        repeat(MAX_ID3_TAGS) {
            val header = readFully(input, 10) ?: return 0L
            if (!isId3Header(header)) {
                return if (isFtypBox(header)) offset else 0L
            }
            val payloadSize = syncSafeSize(header) ?: return 0L
            // ID3v2.4 的 footer 为 10 字节，且不计入标签大小；v2.2/v2.3 没有 footer。
            val footerSize = if (header[3] == 4.toByte() && header[5].toInt() and 0x10 != 0) 10L else 0L
            val remaining = payloadSize + footerSize
            if (!skipFully(input, remaining)) return 0L
            offset += 10L + remaining
        }
        // 最多跳过 MAX_ID3_TAGS 个标签；到达上限后还要确认紧随其后的确实是 ftyp。
        val payloadHeader = readFully(input, 10) ?: return 0L
        return if (isFtypBox(payloadHeader)) offset else 0L
    }

    private fun isId3Header(header: ByteArray): Boolean =
        header[0] == 'I'.code.toByte() &&
            header[1] == 'D'.code.toByte() &&
            header[2] == '3'.code.toByte() &&
            header[3] in 2..4 &&
            header[4] != 0xFF.toByte() &&
            header[6].toInt() and 0x80 == 0 &&
            header[7].toInt() and 0x80 == 0 &&
            header[8].toInt() and 0x80 == 0 &&
            header[9].toInt() and 0x80 == 0

    private fun syncSafeSize(header: ByteArray): Long =
        ((header[6].toInt() and 0x7F).toLong() shl 21) or
            ((header[7].toInt() and 0x7F).toLong() shl 14) or
            ((header[8].toInt() and 0x7F).toLong() shl 7) or
            (header[9].toInt() and 0x7F).toLong()

    private fun isFtypBox(header: ByteArray): Boolean {
        val size = header.copyOfRange(0, 4).fold(0L) { value, byte ->
            (value shl 8) or (byte.toInt() and 0xFF).toLong()
        }
        return size >= 8L &&
            header[4] == 'f'.code.toByte() &&
            header[5] == 't'.code.toByte() &&
            header[6] == 'y'.code.toByte() &&
            header[7] == 'p'.code.toByte()
    }

    private fun readFully(input: InputStream, count: Int): ByteArray? {
        val result = ByteArray(count)
        var read = 0
        while (read < count) {
            val current = input.read(result, read, count - read)
            if (current <= 0) return null
            read += current
        }
        return result
    }

    private fun skipFully(input: InputStream, count: Long): Boolean {
        var remaining = count
        while (remaining > 0) {
            val skipped = input.skip(remaining)
            if (skipped > 0) {
                remaining -= skipped
            } else {
                if (input.read() < 0) return false
                remaining--
            }
        }
        return true
    }
}

/**
 * Media3 的数据源位置是相对原资源起点的；当检测到 ID3 前缀 MP4 时，所有打开和定位请求
 * 都跳过前缀，让默认提取器嗅探和解码器看到真正的 ftyp 起始位置。检测只在读取器线程
 * 打开一个极短的前缀读取流，不复制或改写歌曲，也不影响普通 MP3、M4A 的播放。
 */
@androidx.annotation.OptIn(UnstableApi::class)
internal class Id3Mp4DataSourceResolver(private val context: Context) : ResolvingDataSource.Resolver {
    override fun resolveDataSpec(dataSpec: DataSpec): DataSpec {
        val uri = dataSpec.uri
        if (uri.scheme !in SUPPORTED_SCHEMES) return dataSpec
        val offset = runCatching {
            context.contentResolver.openInputStream(uri)?.use { Id3Mp4PrefixDetector.findPayloadOffset(it) } ?: 0L
        }.getOrDefault(0L)
        return shiftedDataSpec(dataSpec, offset)
    }

    companion object {
        private val SUPPORTED_SCHEMES = setOf("file", "content")

        /** 仅平移起点并保持请求字节数；纯计算便于 JVM 回归测试，不依赖 Android 的 Uri。 */
        fun shiftedRange(position: Long, length: Long, payloadOffset: Long): ShiftedRange {
            if (payloadOffset <= 0) return ShiftedRange(position, length)
            return ShiftedRange(position + payloadOffset, length)
        }

        /** 对普通资源返回原 DataSpec；对可疑前缀 MP4 只平移物理起点。 */
        fun shiftedDataSpec(dataSpec: DataSpec, payloadOffset: Long): DataSpec {
            if (payloadOffset <= 0) return dataSpec
            val range = shiftedRange(dataSpec.position, dataSpec.length, payloadOffset)
            return dataSpec.buildUpon().setPosition(range.position).build()
        }
    }
}
