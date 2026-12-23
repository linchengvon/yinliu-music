package com.yinliu.music.data

import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.provider.MediaStore
import com.mpatric.mp3agic.ID3v1Tag
import com.mpatric.mp3agic.ID3v23Tag
import com.mpatric.mp3agic.Mp3File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import kotlin.coroutines.resume

data class Mp3Tags(
    val title: String?,
    val artist: String?,
    val album: String?,
    val durationMs: Long,
    val artwork: ByteArray? = null
)

/** mp3agic：负责本地 MP3 的标签兜底读取，以及仅修改标题/歌手/专辑的写回。 */
object Mp3Tagger {
    private fun copyUriToFile(context: Context, uri: Uri, file: File) {
        val input = context.contentResolver.openInputStream(uri) ?: throw IOException("无法打开音频输入流")
        input.use { src -> file.outputStream().use { dst -> src.copyTo(dst) } }
    }

    fun read(context: Context, uri: Uri): Mp3Tags? = runCatching {
        val tmp = File.createTempFile("yinliu_read_", ".mp3", context.cacheDir)
        try {
            copyUriToFile(context, uri, tmp)
            val mp3 = Mp3File(tmp)
            val v2 = mp3.id3v2Tag
            val v1 = mp3.id3v1Tag
            fun pick(v2Value: String?, v1Value: String?): String? =
                v2Value?.trim()?.takeIf { it.isNotEmpty() } ?: v1Value?.trim()?.takeIf { it.isNotEmpty() }
            Mp3Tags(pick(v2?.title, v1?.title), pick(v2?.artist, v1?.artist), pick(v2?.album, v1?.album), mp3.lengthInMilliseconds)
        } finally {
            tmp.delete()
        }
    }.getOrNull()

    fun readFile(path: String): Mp3Tags? = runCatching {
        val mp3 = Mp3File(path)
        val v2 = mp3.id3v2Tag
        val v1 = mp3.id3v1Tag
        fun pick(a: String?, b: String?) = a?.trim()?.takeIf { it.isNotEmpty() } ?: b?.trim()?.takeIf { it.isNotEmpty() }
        Mp3Tags(pick(v2?.title, v1?.title), pick(v2?.artist, v1?.artist), pick(v2?.album, v1?.album), mp3.lengthInMilliseconds)
    }.getOrNull()

    private fun writeBytes(context: Context, uri: Uri, source: File) {
        val pfd = context.contentResolver.openFileDescriptor(uri, "wt")
            ?: context.contentResolver.openFileDescriptor(uri, "w")
            ?: throw IOException("系统未授予该文件的写入权限")
        pfd.use { descriptor ->
            FileOutputStream(descriptor.fileDescriptor).use { out ->
                source.inputStream().use { it.copyTo(out) }
                out.flush()
                descriptor.fileDescriptor.sync()
            }
        }
    }

    /** 从 URI 实际读回内容并计算 SHA-256，避免仅凭写入调用返回就宣称恢复成功。 */
    private fun sha256(context: Context, uri: Uri): String {
        val input = context.contentResolver.openInputStream(uri) ?: throw IOException("无法读回音频校验恢复结果")
        return input.use { stream ->
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val n = stream.read(buffer)
                if (n < 0) break
                if (n > 0) digest.update(buffer, 0, n)
            }
            digest.digest().joinToString("") { "%02x".format(it) }
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { stream ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val n = stream.read(buffer)
                if (n < 0) break
                if (n > 0) digest.update(buffer, 0, n)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private suspend fun rescan(context: Context, uri: Uri) {
        if (uri.authority != MediaStore.AUTHORITY) return
        val path = runCatching {
            context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DATA), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: return
        suspendCancellableCoroutine { cont ->
            MediaScannerConnection.scanFile(context, arrayOf(path), arrayOf("audio/mpeg")) { _, _ ->
                if (cont.isActive) cont.resume(Unit)
            }
            cont.invokeOnCancellation { }
        }
    }

    /**
     * 1) URI → 私有缓存；2) mp3agic 修改并另存；3) 重新解析校验；4) 发布回原 URI；
     * 5) MediaScannerConnection.scanFile 重新扫描，使 MediaStore 标签立即刷新。
     * 发布异常时从逐字节备份恢复并用 SHA-256 核验；恢复未确认时保留备份路径供排查。
     * 普通文件描述符写入并非事务：发布阶段被系统中断时仍需用户保留原始文件/授权。
     */
    suspend fun writeBack(context: Context, uri: Uri, title: String, artist: String, album: String): Mp3Tags =
        withContext(Dispatchers.IO) {
            val nonce = System.nanoTime()
            val input = File(context.cacheDir, "yinliu_in_$nonce.mp3")
            val output = File(context.cacheDir, "yinliu_out_$nonce.mp3")
            val backup = File(context.cacheDir, "yinliu_backup_$nonce.mp3")
            var keepBackup = false
            try {
                copyUriToFile(context, uri, input)
                backup.outputStream().use { dst -> input.inputStream().use { it.copyTo(dst) } }
                val mp3 = Mp3File(input)
                val tag = mp3.id3v2Tag ?: ID3v23Tag().also { mp3.id3v2Tag = it }
                tag.title = title
                tag.artist = artist
                tag.album = album
                mp3.save(output.absolutePath)
                val verified = Mp3File(output)
                val vt = verified.id3v2Tag
                if (vt?.title != title || vt.artist != artist || vt.album != album) {
                    throw IOException("写回校验未通过：标签与输入不一致")
                }
                try {
                    writeBytes(context, uri, output)
                } catch (publishError: Exception) {
                    val restored = runCatching {
                        writeBytes(context, uri, backup)
                        if (sha256(context, uri) != sha256(backup)) throw IOException("恢复后的字节校验不一致")
                    }
                    if (restored.isFailure) {
                        keepBackup = true
                        throw IOException("标签写入失败，恢复状态无法确认；原始副本保留在 ${backup.absolutePath}", publishError)
                    }
                    throw IOException("标签写入失败，已恢复并校验原始文件（${publishError.message ?: "写入异常"}）", publishError)
                }
                rescan(context, uri)
                Mp3Tags(vt.title, vt.artist, vt.album, verified.lengthInMilliseconds)
            } finally {
                input.delete(); output.delete(); if (!keepBackup) backup.delete()
            }
        }
}
