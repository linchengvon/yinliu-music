package com.yinliu.music.data

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        SongEntity::class, PlaylistEntity::class, QueueItemEntity::class, PlaybackHistoryEntity::class,
        MonthlyNoteEntity::class, YearlyNoteEntity::class, AnalysisReportEntity::class
    ],
    version = 2,
    exportSchema = true
)
abstract class MusicDatabase : RoomDatabase() {
    abstract fun songDao(): SongDao
    abstract fun playlistDao(): PlaylistDao
    abstract fun queueDao(): QueueDao
    abstract fun historyDao(): HistoryDao
    abstract fun notesDao(): ListeningNotesDao
    abstract fun reportDao(): AnalysisReportDao
}
