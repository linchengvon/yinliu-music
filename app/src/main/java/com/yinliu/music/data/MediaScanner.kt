package com.yinliu.music.data

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 本地文件发现：MediaStore 索引 + SAF 目录选择。扫描结果只写入本地 Room。 */
class MediaScanner(private val context: Context) {
    private val unknownArtist = "未知歌手"
    private val unknownAlbum = "未知专辑"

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
                if (!displayName.lowercase().endsWith(".mp3")) continue
                val id = cursor.getLong(idCol)
                val uri: Uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                var title = cursor.getString(titleCol)?.trim().orEmpty()
                var artist = cursor.getString(artistCol)?.trim().orEmpty()
                var album = cursor.getString(albumCol)?.trim().orEmpty()
                var duration = cursor.getLong(durationCol)
                val genericTitle = title.isEmpty() || title.equals(displayName.removeSuffix(".mp3"), true)
                val missingArtist = artist.isEmpty() || artist == "<unknown>"
                // MediaStore 有时只存文件名或 <unknown>：此时用 mp3agic 读取 ID3 兜底。
                if (genericTitle || missingArtist || album.isEmpty() || album == "<unknown>") {
                    val tags = Mp3Tagger.read(context, uri)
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
                    title = title.ifBlank { displayName.removeSuffix(".mp3") },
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

    /** SAF 选择目录；仅遍历该目录下有持久读取权限的 .mp3，不索取全盘管理权限。 */
    suspend fun scanDocumentTree(treeUri: Uri): List<SongEntity> = withContext(Dispatchers.IO) {
        val root = DocumentFile.fromTreeUri(context, treeUri) ?: return@withContext emptyList()
        val found = mutableListOf<SongEntity>()
        fun walk(dir: DocumentFile, folderName: String) {
            dir.listFiles().forEach { doc ->
                if (doc.isDirectory) walk(doc, doc.name ?: folderName)
                else if (doc.isFile && doc.name?.lowercase()?.endsWith(".mp3") == true) {
                    val uri = doc.uri
                    val tags = Mp3Tagger.read(context, uri)
                    val duration = tags?.durationMs ?: runCatching {
                        val mmr = android.media.MediaMetadataRetriever()
                        try {
                            mmr.setDataSource(context, uri)
                            mmr.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                        } finally { mmr.release() }
                    }.getOrDefault(0L)
                    found += SongEntity(
                        uri = uri.toString(),
                        title = tags?.title ?: doc.name!!.removeSuffix(".mp3"),
                        artist = tags?.artist ?: unknownArtist,
                        album = tags?.album ?: unknownAlbum,
                        durationMs = duration,
                        folder = folderName,
                        artworkUri = null,
                        source = "Document"
                    )
                }
            }
        }
        walk(root, root.name ?: "SAF 文件夹")
        found
    }
}
