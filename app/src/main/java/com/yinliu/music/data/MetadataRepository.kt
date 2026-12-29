package com.yinliu.music.data

import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.room.withTransaction
import com.yinliu.music.ai.MetadataAction
import com.yinliu.music.ai.MetadataDecision
import com.yinliu.music.ai.MetadataProtocol
import com.yinliu.music.ai.MetadataProposal
import com.yinliu.music.ai.MetadataSourceInfo
import com.yinliu.music.extension.DownloadedAudioTagWriters
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class MetadataApplyResult(val applied: Boolean, val message: String, val candidateId: Long = 0)
data class MetadataUndoResult(val restored: Int, val total: Int, val message: String)

/**
 * Durable AI metadata workflow. Files are rewritten only after an explicit proposal exists;
 * a backup row and candidate status are committed after every successful write.
 */
@Singleton
class MetadataRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: MusicDatabase
) {
    private val candidateDao = db.tagCandidateDao()
    private val backupDao = db.tagBackupDao()
    private val songDao = db.songDao()
    private val historyDao = db.historyDao()
    private val prefs = context.getSharedPreferences("yinliu_metadata", Context.MODE_PRIVATE)

    val candidates: Flow<List<TagCandidateEntity>> = candidateDao.observeAll()
    val activeBackups: Flow<List<TagEditBackupEntity>> = backupDao.observeActive()

    suspend fun getAllCandidates(): List<TagCandidateEntity> = candidateDao.getAll()
    suspend fun getSong(uri: String): SongEntity? = songDao.get(uri)
    /** Read only by the no-title fallback; never sent to a search service. */
    suspend fun getAllSongs(): List<SongEntity> = songDao.getAll()

    fun autoDownloadEnabled(): Boolean = prefs.getBoolean(KEY_AUTO_DOWNLOAD, true)

    suspend fun displayName(uri: String): String = withContext(Dispatchers.IO) {
        runCatching {
            val parsed = Uri.parse(uri)
            if (parsed.scheme == "file") return@runCatching File(parsed.path.orEmpty()).name
            if (parsed.authority == MediaStore.AUTHORITY) {
                context.contentResolver.query(parsed, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) return@runCatching c.getString(0).orEmpty()
                }
            }
            context.contentResolver.query(parsed, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0).orEmpty() else ""
            }.orEmpty()
        }.getOrNull().orEmpty().ifBlank { parsedLast(uri) }
    }

    private fun parsedLast(uri: String): String =
        Uri.parse(uri).lastPathSegment?.substringAfterLast('/').orEmpty()

    suspend fun isMp3(uri: String, displayName: String): Boolean =
        displayName.lowercase().endsWith(".mp3") || parsedLast(uri).lowercase().endsWith(".mp3")

    suspend fun hasApplied(uri: String): Boolean =
        candidateDao.getAll().any { it.songUri == uri && it.status == TagCandidateEntity.STATUS_APPLIED }

    suspend fun recordFailed(
        source: MetadataSourceInfo,
        uri: String,
        origin: String,
        message: String,
        descriptionLimit: Int = 1200
    ): Long {
        val now = System.currentTimeMillis()
        val safe = MetadataProtocol.cleanForStorage(message, 500)
        val existing = candidateDao.getAll().firstOrNull {
            it.songUri == uri && it.origin == origin && it.status == TagCandidateEntity.STATUS_FAILED
        }
        if (existing != null) {
            candidateDao.update(existing.copy(errorMessage = safe, updatedAt = now))
            return existing.id
        }
        return candidateDao.insert(
            TagCandidateEntity(
                origin = origin, songUri = uri, fileName = source.fileName,
                originalTitle = source.title, originalArtist = source.artist, originalAlbum = source.album,
                sourceTitle = source.sourceTitle, sourceCreator = source.sourceCreator,
                sourceDescription = MetadataProtocol.cleanForStorage(source.sourceDescription, descriptionLimit),
                sourcePart = source.partTitle, scanTreeUri = null,
                status = TagCandidateEntity.STATUS_FAILED, errorMessage = safe, createdAt = now, updatedAt = now
            )
        )
    }

    suspend fun saveProposal(
        source: MetadataSourceInfo, uri: String, origin: String, scanTreeUri: String?,
        proposal: MetadataProposal,
        descriptionLimit: Int = 1200
    ): Long {
        val now = System.currentTimeMillis()
        val existing = candidateDao.getAll().firstOrNull {
            it.songUri == uri && it.origin == origin &&
                (it.status == TagCandidateEntity.STATUS_FAILED || it.status == TagCandidateEntity.STATUS_PENDING)
        }
        val entity = TagCandidateEntity(
            id = existing?.id ?: 0, origin = origin, songUri = uri, fileName = source.fileName,
            originalTitle = source.title, originalArtist = source.artist, originalAlbum = source.album,
            sourceTitle = source.sourceTitle, sourceCreator = source.sourceCreator,
            sourceDescription = MetadataProtocol.cleanForStorage(source.sourceDescription, descriptionLimit),
            sourcePart = source.partTitle, scanTreeUri = scanTreeUri,
            proposedTitle = proposal.title, proposedArtist = proposal.artist, proposedAlbum = proposal.album,
            confidence = proposal.confidence, evidence = proposal.evidence, sourceNote = proposal.sourceNote,
            inferenceOnly = proposal.inferenceOnly, needsReview = proposal.needsReview,
            status = TagCandidateEntity.STATUS_PENDING, errorMessage = "", createdAt = now, updatedAt = now
        )
        return if (existing != null) {
            candidateDao.update(entity)
            existing.id
        } else candidateDao.insert(entity)
    }

    suspend fun dismiss(candidateId: Long) {
        candidateDao.setStatus(candidateId, TagCandidateEntity.STATUS_DISMISSED, "", System.currentTimeMillis())
    }

    suspend fun retryFailed(candidateId: Long): TagCandidateEntity? {
        val c = candidateDao.get(candidateId) ?: return null
        if (c.status != TagCandidateEntity.STATUS_FAILED) return null
        candidateDao.delete(candidateId)
        return c
    }

    /**
     * Applies one proposal. Missing fields are filled by default. Existing fields change only
     * when [allowOverwrite] is explicitly true. On write failure the candidate stays retryable
     * and nothing is marked applied; the file writer itself guards partial publication.
     */
    suspend fun applyCandidate(
        candidateId: Long,
        allowOverwrite: Boolean = false,
        operationId: String = UUID.randomUUID().toString(),
        approvedDecision: MetadataDecision? = null
    ): MetadataApplyResult = withContext(Dispatchers.IO) {
        val c = candidateDao.get(candidateId) ?: return@withContext MetadataApplyResult(false, "提案不存在")
        if (c.status == TagCandidateEntity.STATUS_APPLIED) return@withContext MetadataApplyResult(false, "该提案已写入，不会重复覆盖", candidateId)
        if (c.status == TagCandidateEntity.STATUS_DISMISSED) return@withContext MetadataApplyResult(false, "该提案已忽略", candidateId)
        if (c.status == TagCandidateEntity.STATUS_FAILED) return@withContext MetadataApplyResult(false, "这是失败的识别记录，请先重试识别", candidateId)
        if (approvedDecision != null) {
            if (c.origin != TagCandidateEntity.ORIGIN_DOWNLOAD) {
                return@withContext MetadataApplyResult(false, "该写入策略仅适用于下载音频", candidateId)
            }
            if (approvedDecision.action != MetadataAction.APPLY) {
                return@withContext MetadataApplyResult(false, approvedDecision.reason.ifBlank { "该提案未通过写入策略" }, candidateId)
            }
        }
        val proposal = MetadataProposal(c.proposedTitle, c.proposedArtist, c.proposedAlbum, c.confidence, c.evidence, c.sourceNote, c.inferenceOnly, c.needsReview)
        val isLocal = c.origin == TagCandidateEntity.ORIGIN_LOCAL
        val current = if (isLocal) songDao.get(c.songUri) else null
        val baseTitle = current?.title ?: c.originalTitle
        val baseArtist = current?.artist ?: c.originalArtist
        val baseAlbum = current?.album ?: c.originalAlbum
        val decision = approvedDecision
            ?: MetadataProtocol.decide(baseTitle, baseArtist, baseAlbum, proposal, allowOverwrite, autoMode = false)
        if (decision.action != MetadataAction.APPLY) {
            return@withContext MetadataApplyResult(false, decision.reason, candidateId)
        }
        // Local backups use raw on-disk values so undo can restore truly missing fields;
        // downloaded audio originals are whatever the download wrote and are already available here.
        val raw = if (isLocal) runCatching { Mp3Tagger.read(context, Uri.parse(c.songUri)) }.getOrNull() else null
        val originalForBackupTitle = if (raw != null) raw.title.orEmpty() else c.originalTitle
        val originalForBackupArtist = if (raw != null) raw.artist.orEmpty() else c.originalArtist
        val originalForBackupAlbum = if (raw != null) raw.album.orEmpty() else c.originalAlbum
        try {
            writeAudio(c.origin, c.songUri, decision.title, decision.artist, decision.album)
        } catch (e: Exception) {
            val message = MetadataProtocol.cleanForStorage(e.message ?: "文件写入失败", 300)
            return@withContext MetadataApplyResult(false, "写回失败：$message；原标签与提案已保留", candidateId)
        }
        val now = System.currentTimeMillis()
        val updated = c.copy(status = TagCandidateEntity.STATUS_APPLIED, errorMessage = "", updatedAt = now)
        try {
            db.withTransaction {
                backupDao.insert(
                    TagEditBackupEntity(
                        operationId = operationId, origin = c.origin, songUri = c.songUri,
                        originalTitle = originalForBackupTitle,
                        originalArtist = originalForBackupArtist,
                        originalAlbum = originalForBackupAlbum,
                        appliedTitle = decision.title, appliedArtist = decision.artist, appliedAlbum = decision.album,
                        scanTreeUri = c.scanTreeUri, appliedAt = now
                    )
                )
                candidateDao.update(updated)
            }
        } catch (e: Exception) {
            return@withContext MetadataApplyResult(false, "标签已写入文件，但操作记录保存失败：${MetadataProtocol.cleanForStorage(e.message.orEmpty(), 120)}", candidateId)
        }
        MetadataApplyResult(true, "已写入标题、歌手与专辑标签；可撤销本次 AI 补全", candidateId)
    }

    private suspend fun writeAudio(origin: String, uri: String, title: String, artist: String, album: String) {
        val parsed = Uri.parse(uri)
        if (origin == TagCandidateEntity.ORIGIN_DOWNLOAD) {
            val writer = DownloadedAudioTagWriters.currentOrNull() ?: throw IllegalStateException("下载音频写入器未就绪")
            if (!writer.rewrite(uri, title, artist, album)) throw IllegalStateException("音频格式写入校验失败")
        } else {
            Mp3Tagger.writeBack(context, parsed, title, artist, album)
            if (parsed.authority == MediaStore.AUTHORITY) {
                val path = runCatching {
                    context.contentResolver.query(parsed, arrayOf(MediaStore.MediaColumns.DATA), null, null, null)?.use { c ->
                        if (c.moveToFirst()) c.getString(0) else null
                    }
                }.getOrNull()
                if (!path.isNullOrBlank()) MediaScannerConnection.scanFile(context, arrayOf(path), arrayOf("audio/mpeg"), null)
            }
        }
        val displayTitle = title.ifBlank { "未知歌曲" }
        val displayArtist = artist.ifBlank { "未知歌手" }
        val displayAlbum = album.ifBlank { "未知专辑" }
        songDao.updateTags(uri, displayTitle, displayArtist, displayAlbum)
        historyDao.updateTags(uri, displayTitle, displayArtist, displayAlbum)
    }

    /** Restores every still-active row of the most recent AI write operation, newest first. */
    suspend fun undoLastAiCompletion(): MetadataUndoResult = withContext(Dispatchers.IO) {
        val latest = backupDao.latestActive() ?: return@withContext MetadataUndoResult(0, 0, "没有可撤销的 AI 标签写入")
        val rows = backupDao.activeForOperation(latest.operationId)
        var restored = 0
        var failure: String? = null
        for (row in rows.asReversed()) {
            try {
                // Undo restores raw values; an originally absent artist/album is written back empty.
                writeAudio(row.origin, row.songUri, row.originalTitle, row.originalArtist, row.originalAlbum)
                backupDao.markUndone(row.id, System.currentTimeMillis())
                restored++
            } catch (e: Exception) {
                failure = MetadataProtocol.cleanForStorage(e.message ?: e.javaClass.simpleName, 160)
                break
            }
        }
        MetadataUndoResult(
            restored = restored, total = rows.size,
            message = when {
                failure != null -> "已恢复 $restored/${rows.size} 首，随后失败：$failure；未撤销记录仍保留，可重试"
                restored == rows.size -> "已撤销最近一次 AI 补全，恢复 $restored 首歌曲的原始标签"
                else -> "已恢复 $restored/${rows.size} 首"
            }
        )
    }

    companion object {
        const val KEY_AUTO_DOWNLOAD = "auto_download_enrichment"
    }
}
