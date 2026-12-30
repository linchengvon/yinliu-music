package com.yinliu.music.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "songs", indices = [Index("title"), Index("artist"), Index("folder")])
data class SongEntity(
    @PrimaryKey val uri: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationMs: Long,
    val folder: String,
    val artworkUri: String?,
    val source: String,
    val addedAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

/**
 * 一次“入队出现”。主键自增且绝不按 songUri 去重：
 * 同一首歌额外插入后会有不同的 id，MediaItem.mediaId 使用的正是这个 id。
 */
@Entity(tableName = "queue_items", indices = [Index(value = ["playlistId", "position"], unique = true)])
data class QueueItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val playlistId: Long,
    val songUri: String,
    val position: Int,
    val addedAt: Long = System.currentTimeMillis()
)

/** 历史只保存当时快照，歌单或队列删除后仍可查看。 */
@Entity(tableName = "playback_history", indices = [Index("playedAt"), Index("songUri")])
data class PlaybackHistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val queueItemId: Long?,
    val songUri: String,
    val title: String,
    val artist: String,
    val album: String,
    val playlistId: Long?,
    val playlistName: String?,
    val playedAt: Long,
    val durationMs: Long
)

data class QueueRow(
    val item: QueueItemEntity,
    val song: SongEntity
) {
    val id: Long get() = item.id
    val occurrence: Int get() = item.position + 1
}

data class PlaylistSummary(
    val playlist: PlaylistEntity,
    val count: Int = 0,
    val totalDurationMs: Long = 0,
    val firstSong: SongEntity? = null
)

data class LibraryStats(val songs: Int = 0, val durationMs: Long = 0, val artists: Int = 0)

/**
 * 月记：按设备本地自然年、自然月聚合的播放次数。
 * 与原始播放历史同一事务更新，独立于 300 条历史列表窗口和临时缓存。
 */
@Entity(tableName = "monthly_listening_notes", primaryKeys = ["year", "month"])
data class MonthlyNoteEntity(
    val year: Int,
    val month: Int,
    val playCount: Int,
    val uniqueTracks: Int,
    val uniqueArtists: Int,
    val updatedAt: Long
)

/** 年记：按本地自然年聚合，包含全年总次数以及真实有播放的月份数。 */
@Entity(tableName = "yearly_listening_notes")
data class YearlyNoteEntity(
    @PrimaryKey val year: Int,
    val playCount: Int,
    val activeMonths: Int,
    val updatedAt: Long
)

/**
 * 永久保存在本机的分析报告。只在 AI 成功返回且数据库写入成功后可查询；
 * 不保存 API Key、请求头、服务地址或音频。初始统计快照保持不变，即使之后删除原始历史。
 */
@Entity(
    tableName = "analysis_reports",
    indices = [Index("generatedAt"), Index("startYear", "startMonth", "endYear", "endMonth")]
)
data class AnalysisReportEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val generatedAt: Long,
    val startYear: Int,
    val startMonth: Int,
    val endYear: Int,
    val endMonth: Int,
    val intervalLabel: String,
    val statsJson: String,
    val summary: String,
    val content: String,
    val modelName: String,
    val templateVersion: String
)

/**
 * AI 标签识别提案。原始元数据、模型建议与证据分开保存；提议绝不直接等于已写入。
 * `status`: PENDING / APPLIED / DISMISSED / FAILED。`origin`: LOCAL / DOWNLOAD。
 */
@Entity(tableName = "tag_candidates", indices = [Index("songUri"), Index("status"), Index("createdAt")])
data class TagCandidateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val origin: String,
    val songUri: String,
    val fileName: String,
    val originalTitle: String,
    val originalArtist: String,
    val originalAlbum: String,
    val sourceTitle: String = "",
    val sourceCreator: String = "",
    val sourceDescription: String = "",
    val sourcePart: String = "",
    val scanTreeUri: String? = null,
    val proposedTitle: String = "",
    val proposedArtist: String = "",
    val proposedAlbum: String = "",
    /** Legacy Room column retained for upgrade compatibility; new rows always store 0.0. */
    val confidence: Double = 0.0,
    val evidence: String = "",
    val sourceNote: String = "",
    /** Legacy-named column: true means no first web hit backed this proposal. */
    val inferenceOnly: Boolean = true,
    /** Legacy Room column retained for upgrade compatibility; new rows always store false. */
    val needsReview: Boolean = false,
    val status: String = STATUS_PENDING,
    val errorMessage: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
) {
    /** True when this proposal was extracted from the app's first direct web lookup. */
    val fromWebLookup: Boolean get() = !inferenceOnly
    /** Real first web hit with complete song/artist and recorded basis; no self-reported score. */
    val autoEligible: Boolean
        get() = status == STATUS_PENDING && fromWebLookup && proposedTitle.isNotBlank() &&
            proposedArtist.isNotBlank() && evidence.isNotBlank()

    companion object {
        const val ORIGIN_LOCAL = "LOCAL"
        const val ORIGIN_DOWNLOAD = "DOWNLOAD"
        const val STATUS_PENDING = "PENDING"
        const val STATUS_APPLIED = "APPLIED"
        const val STATUS_DISMISSED = "DISMISSED"
        const val STATUS_FAILED = "FAILED"
    }
}

/** 每次 AI 写入前的原始标签与写入后的标签；operationId 相同的行可作为一个批次撤销。 */
@Entity(tableName = "tag_edit_backups", indices = [Index("operationId"), Index("undone"), Index("appliedAt")])
data class TagEditBackupEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val operationId: String,
    val origin: String,
    val songUri: String,
    val originalTitle: String,
    val originalArtist: String,
    val originalAlbum: String,
    val appliedTitle: String,
    val appliedArtist: String,
    val appliedAlbum: String,
    val scanTreeUri: String? = null,
    val appliedAt: Long = System.currentTimeMillis(),
    val undone: Boolean = false,
    val undoneAt: Long? = null
)
