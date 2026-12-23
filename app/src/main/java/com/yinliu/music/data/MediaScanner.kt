package com.yinliu.music.data

import android.content.ContentUris
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** 本地文件发现：MediaStore、应用专属 Music 目录与 SAF 目录。扫描结果只写入本地 Room。 */
class MediaScanner(private val context: Context) {
    private val unknownArtist = "未知歌手"
    private val unknownAlbum = "未知专辑"

    private fun isSupportedAudio(name: String): Boolean {
        val lower = name.lowercase()
        return lower.endsWith(".mp3") || lower.endsWith(".m4a")
    }

    private fun withoutExtension(name: String): String = name.substringBeforeLast('.', name)

    /** MP3 由 mp3agic 读取；M4A 的 iTunes 原子由系统元数据解析器读取。 */
    private fun readEmbedded(uri: Uri): Mp3Tags? = runCatching {
        val mmr = MediaMetadataRetriever()
        try {
            mmr.setDataSource(context, uri)
            Mp3Tags(
                title = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.trim()?.takeIf { it.isNotEmpty() },
                artist = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.trim()?.takeIf { it.isNotEmpty() },
                album = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)?.trim()?.takeIf { it.isNotEmpty() },
                durationMs = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L,
                artwork = mmr.embeddedPicture?.takeIf { it.isNotEmpty() }
            )
        } finally {
            mmr.release()
        }
    }.getOrNull()

    private fun readFileMetadata(file: File): Mp3Tags? {
        val byMp3 = if (file.name.lowercase().endsWith(".mp3")) Mp3Tagger.readFile(file.absolutePath) else null
        return byMp3 ?: readEmbedded(Uri.fromFile(file))
    }

    /**
     * Coil 可直接加载 file://；系统媒体库没有收录应用专属目录里的下载文件，所以为内嵌封面建立稳定的本地缓存。
     * 文件名取自音轨标识，不取用户标签；覆盖前比较长度，避免每次扫描反复写同一张图。
     */
    private fun cacheEmbeddedArtwork(key: String, bytes: ByteArray): String? = runCatching {
        val dir = File(context.filesDir, "embedded_artwork").apply { mkdirs() }
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest(key.toByteArray()).joinToString("") { "%02x".format(it) }
        val target = File(dir, "$digest.art")
        if (target.length() != bytes.size.toLong()) target.writeBytes(bytes)
        Uri.fromFile(target).toString()
    }.getOrNull()

    suspend fun scanMediaStore(): List<SongEntity> = withContext(Dispatchers.IO) {
        val result = mutableListOf<SongEntity>()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.RELATIVE_PATH,
            MediaStore.Audio.Media.DATA
        )
        context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            projection,
            null,
            null,
            "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
            val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val relativeCol = cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
            val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
            while (cursor.moveToNext()) {
                val displayName = cursor.getString(nameCol) ?: continue
                if (!isSupportedAudio(displayName)) continue
                val id = cursor.getLong(idCol)
                val uri: Uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                var title = cursor.getString(titleCol)?.trim().orEmpty()
                var artist = cursor.getString(artistCol)?.trim().orEmpty()
                var album = cursor.getString(albumCol)?.trim().orEmpty()
                var duration = cursor.getLong(durationCol)
                val genericTitle = title.isEmpty() || title.equals(withoutExtension(displayName), true)
                val missingArtist = artist.isEmpty() || artist == "<unknown>"
                // MediaStore 有时只存文件名或 <unknown>：MP3 用 ID3 兜底，M4A 用内嵌原子兜底。
                if (genericTitle || missingArtist || album.isEmpty() || album == "<unknown>") {
                    val tags = if (displayName.lowercase().endsWith(".mp3")) Mp3Tagger.read(context, uri) else readEmbedded(uri)
                    if (tags != null) {
                        if (tags.title != null && (genericTitle || title.isEmpty())) title = tags.title
                        if (tags.artist != null && missingArtist) artist = tags.artist
                        if (tags.album != null && (album.isEmpty() || album == "<unknown>")) album = tags.album
                        if (duration <= 0) duration = tags.durationMs
                    }
                }
                val path = cursor.getString(dataCol).orEmpty()
                val folder = when {
                    relativeCol >= 0 && !cursor.getString(relativeCol).isNullOrBlank() ->
                        cursor.getString(relativeCol).trim('/').split('/').lastOrNull()?.ifBlank { null } ?: "Music"
                    path.isNotBlank() -> path.substringBeforeLast('/', "").substringAfterLast('/').ifBlank { "Music" }
                    else -> "Music"
                }
                val albumId = if (cursor.isNull(albumIdCol)) -1L else cursor.getLong(albumIdCol)
                val artwork = if (albumId > 0) {
                    ContentUris.withAppendedId(Uri.parse("content://media/external/audio/albumart"), albumId).toString()
                } else null
                result += SongEntity(
                    uri = uri.toString(),
                    title = title.ifBlank { withoutExtension(displayName) },
                    artist = artist.takeUnless { it.isBlank() || it == "<unknown>" } ?: unknownArtist,
                    album = album.takeUnless { it.isBlank() || it == "<unknown>" } ?: unknownAlbum,
                    durationMs = duration.coerceAtLeast(0),
                    folder = folder,
                    artworkUri = artwork,
                    source = "MediaStore"
                )
            }
        }
        result
    }

    /** 应用专属外部 Music 目录内的音频归本应用直接管理，不需要任何存储权限。 */
    suspend fun scanAppExternalMusic(): List<SongEntity> = withContext(Dispatchers.IO) {
        val root = context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: return@withContext emptyList()
        if (!root.exists()) return@withContext emptyList()
        root.walkTopDown().filter { it.isFile && isSupportedAudio(it.name) }.map { file ->
            val tags = readFileMetadata(file)
            val artwork = tags?.artwork?.let { cacheEmbeddedArtwork(file.absolutePath, it) }
            SongEntity(
                uri = Uri.fromFile(file).toString(),
                title = tags?.title?.takeIf { it.isNotBlank() } ?: withoutExtension(file.name),
                artist = tags?.artist?.takeIf { it.isNotBlank() } ?: unknownArtist,
                album = tags?.album?.takeIf { it.isNotBlank() } ?: unknownAlbum,
                durationMs = tags?.durationMs ?: 0L,
                folder = file.parentFile?.name ?: "Music",
                artworkUri = artwork,
                source = "ExternalFiles"
            )
        }.toList()
    }

    suspend fun scanDevice(): List<SongEntity> = scanMediaStore() + scanAppExternalMusic()

    /** SAF 选择目录；仅遍历该目录下有持久读取权限的音频文件，不索取全盘管理权限。 */
    suspend fun scanDocumentTree(treeUri: Uri): List<SongEntity> = withContext(Dispatchers.IO) {
        val root = DocumentFile.fromTreeUri(context, treeUri) ?: return@withContext emptyList()
        val found = mutableListOf<SongEntity>()
        fun walk(dir: DocumentFile, folderName: String) {
            dir.listFiles().forEach { doc ->
                if (doc.isDirectory) walk(doc, doc.name ?: folderName)
                else if (doc.isFile && doc.name?.let(::isSupportedAudio) == true) {
                    val uri = doc.uri
                    val tags = if (doc.name!!.lowercase().endsWith(".mp3")) Mp3Tagger.read(context, uri) ?: readEmbedded(uri) else readEmbedded(uri)
                    val artwork = tags?.artwork?.let { cacheEmbeddedArtwork(uri.toString(), it) }
                    val duration = tags?.durationMs ?: runCatching {
                        val mmr = android.media.MediaMetadataRetriever()
                        try {
                            mmr.setDataSource(context, uri)
                            mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                        } finally { mmr.release() }
                    }.getOrDefault(0L)
                    found += SongEntity(
                        uri = uri.toString(),
                        title = tags?.title ?: withoutExtension(doc.name!!),
                        artist = tags?.artist ?: unknownArtist,
                        album = tags?.album ?: unknownAlbum,
                        durationMs = duration,
                        folder = folderName,
                        artworkUri = artwork,
                        source = "Document"
                    )
                }
            }
        }
        walk(root, root.name ?: "SAF 文件夹")
        found
    }
}
