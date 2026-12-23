package com.yinliu.music.data

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * v1 → v2：只新增月记、年记与永久报告，保留全部既有歌曲、歌单、队列和播放历史。
 * 升级时直接按本地自然月/年回填已有历史，因此已有用户的统计不会从零开始。
 */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `monthly_listening_notes` (
                `year` INTEGER NOT NULL, `month` INTEGER NOT NULL, `playCount` INTEGER NOT NULL,
                `uniqueTracks` INTEGER NOT NULL, `uniqueArtists` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL,
                PRIMARY KEY(`year`, `month`)
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `yearly_listening_notes` (
                `year` INTEGER NOT NULL, `playCount` INTEGER NOT NULL, `activeMonths` INTEGER NOT NULL,
                `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`year`)
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `analysis_reports` (
                `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `generatedAt` INTEGER NOT NULL,
                `startYear` INTEGER NOT NULL, `startMonth` INTEGER NOT NULL,
                `endYear` INTEGER NOT NULL, `endMonth` INTEGER NOT NULL,
                `intervalLabel` TEXT NOT NULL, `statsJson` TEXT NOT NULL, `summary` TEXT NOT NULL,
                `content` TEXT NOT NULL, `modelName` TEXT NOT NULL, `templateVersion` TEXT NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_analysis_reports_generatedAt` ON `analysis_reports` (`generatedAt`)")
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_analysis_reports_startYear_startMonth_endYear_endMonth` " +
                "ON `analysis_reports` (`startYear`, `startMonth`, `endYear`, `endMonth`)"
        )
        // 仅回填已有原始历史；不会生成空月份/年份，也不会动报告（升级时本来为空）。
        db.execSQL(
            """
            INSERT OR REPLACE INTO `monthly_listening_notes`
                (`year`, `month`, `playCount`, `uniqueTracks`, `uniqueArtists`, `updatedAt`)
            SELECT CAST(strftime('%Y', playedAt / 1000, 'unixepoch', 'localtime') AS INTEGER),
                   CAST(strftime('%m', playedAt / 1000, 'unixepoch', 'localtime') AS INTEGER),
                   COUNT(*), COUNT(DISTINCT songUri), COUNT(DISTINCT artist), MAX(playedAt)
            FROM playback_history
            GROUP BY 1, 2
            """.trimIndent()
        )
        db.execSQL(
            """
            INSERT OR REPLACE INTO `yearly_listening_notes` (`year`, `playCount`, `activeMonths`, `updatedAt`)
            SELECT CAST(strftime('%Y', playedAt / 1000, 'unixepoch', 'localtime') AS INTEGER),
                   COUNT(*),
                   COUNT(DISTINCT CAST(strftime('%m', playedAt / 1000, 'unixepoch', 'localtime') AS INTEGER)),
                   MAX(playedAt)
            FROM playback_history
            GROUP BY 1
            """.trimIndent()
        )
    }
}
