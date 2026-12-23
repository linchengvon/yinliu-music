package com.yinliu.music.domain

import com.yinliu.music.data.PlaybackHistoryEntity
import com.yinliu.music.data.MonthlyNoteEntity
import com.yinliu.music.data.YearlyNoteEntity
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

/** 设备本地自然月；不依赖 UTC 年/月边界。 */
data class MonthKey(val year: Int, val month: Int) : Comparable<MonthKey> {
    init {
        require(year in 1970..9999) { "年份超出可用范围" }
        require(month in 1..12) { "月份必须在 1 到 12 之间" }
    }

    private val ordinal: Int get() = year * 12 + (month - 1)

    fun plusMonths(months: Int): MonthKey {
        val target = ordinal + months
        return MonthKey(target / 12, target % 12 + 1)
    }

    fun previous(): MonthKey = plusMonths(-1)
    fun next(): MonthKey = plusMonths(1)
    val label: String get() = "$year 年 $month 月"
    val storageKey: String get() = String.format(Locale.ROOT, "%04d-%02d", year, month)

    override fun compareTo(other: MonthKey): Int = ordinal.compareTo(other.ordinal)

    companion object {
        const val MAX_RANGE_MONTHS = 600
        fun from(date: LocalDate): MonthKey = MonthKey(date.year, date.monthValue)
        fun from(yearMonth: YearMonth): MonthKey = MonthKey(yearMonth.year, yearMonth.monthValue)
        fun parse(value: String): MonthKey {
            val parts = value.split('-')
            require(parts.size == 2) { "月份格式应为 YYYY-MM" }
            return MonthKey(parts[0].toInt(), parts[1].toInt())
        }
        fun lastMonths(now: LocalDate, count: Int): Pair<MonthKey, MonthKey> {
            require(count in 1..MAX_RANGE_MONTHS)
            val end = from(now)
            return end.plusMonths(1 - count) to end
        }
    }
}

/** 包含起止两端的自然月范围。 */
data class AnalysisRange(val start: MonthKey, val end: MonthKey) {
    init {
        require(start <= end) { "开始月份不能晚于结束月份" }
        require(monthCount in 1..MonthKey.MAX_RANGE_MONTHS) { "统计区间过长" }
    }

    val monthCount: Int get() = (end.year - start.year) * 12 + end.month - start.month + 1
    val label: String
        get() = when {
            start == end -> "${start.year} 年 ${start.month} 月"
            start.year == end.year -> "${start.year} 年 ${start.month} 月—${end.month} 月"
            else -> "${start.year} 年 ${start.month} 月—${end.year} 年 ${end.month} 月"
        }
    val storageKey: String get() = "${start.storageKey}/${end.storageKey}"

    fun monthKeys(): List<MonthKey> = List(monthCount) { start.plusMonths(it) }
    fun contains(month: MonthKey): Boolean = month >= start && month <= end

    /** 左闭右开的毫秒边界，避免 DST 或闰月时错误多加一天。 */
    fun epochBounds(zone: ZoneId): Pair<Long, Long> {
        val from = ZonedDateTime.of(start.year, start.month, 1, 0, 0, 0, 0, zone).toInstant().toEpochMilli()
        val afterEnd = end.plusMonths(1)
        val to = ZonedDateTime.of(afterEnd.year, afterEnd.month, 1, 0, 0, 0, 0, zone).toInstant().toEpochMilli()
        return from to to
    }

    companion object {
        fun fullYear(year: Int) = AnalysisRange(MonthKey(year, 1), MonthKey(year, 12))
        fun recentSixMonths(now: LocalDate): AnalysisRange {
            val (start, end) = MonthKey.lastMonths(now, 6)
            return AnalysisRange(start, end)
        }
    }
}

data class TrackPlay(val title: String, val artist: String, val plays: Int)
data class ArtistPlay(val artist: String, val plays: Int, val uniqueTracks: Int)
data class MonthlyAggregate(val month: MonthKey, val plays: Int, val uniqueTracks: Int)
data class YearAggregate(val year: Int, val plays: Int, val activeMonths: Int)
data class TimeSlotAggregate(val label: String, val plays: Int)
data class PlaylistAggregate(val name: String, val plays: Int)

/**
 * 只包含所选区间原始事件的聚合；不保留 URI、路径、播放时长或单条时间戳。
 * 所有分布都加总到 totalPlays，未发生的月份/时段计 0，绝不补齐不存在的歌名或歌手。
 */
data class IntervalStats(
    val range: AnalysisRange,
    val totalPlays: Int,
    val uniqueTracks: Int,
    val uniqueArtists: Int,
    val activeDays: Int,
    val activeMonths: Int,
    val monthly: List<MonthlyAggregate>,
    val yearly: List<YearAggregate>,
    val topTracks: List<TrackPlay>,
    val topArtists: List<ArtistPlay>,
    val repeatedTrackCount: Int,
    val repeatedPlays: Int,
    val maxSameTrackStreak: Int,
    val maxPlaysInOneDay: Int,
    val peakDay: String?,
    val weekdayPlays: List<Int>,
    val timeOfDay: List<TimeSlotAggregate>,
    val topPlaylists: List<PlaylistAggregate>,
    val repeatSharePercent: Int,
    val topTrackSharePercent: Int
) {
    fun summaryText(): String = buildString {
        if (totalPlays == 0) {
            append(range.label).append("：暂无播放记录。")
            return@buildString
        }
        append(range.label).append(" · 共 ").append(totalPlays).append(" 次播放\n")
        append("曲目 ").append(uniqueTracks).append(" 首 · 歌手 ").append(uniqueArtists)
            .append(" 位 · 活跃 ").append(activeDays).append(" 天 / ").append(activeMonths).append(" 个月\n")
        topTracks.firstOrNull()?.let {
            append("最常听《").append(it.title).append("》— ").append(it.artist)
                .append("（").append(it.plays).append(" 次）\n")
        }
        append("月度：")
        append(monthly.joinToString("、") { "${it.month.month} 月 ${it.plays} 次" })
    }

    /**
     * 无第三方序列化依赖的稳定 JSON。文本中的 < > & 被写成 Unicode 转义，
     * 因而任何歌名/歌手/歌单名都无法伪造提示词的数据分隔标记。
     */
    fun toJson(): String = buildString {
        append("{\"schema\":\"yinliu.interval-stats.v1\",\"timezone\":\"local\",\"range\":{")
        append("\"start\":").append(jsonString(range.start.storageKey))
        append(",\"end\":").append(jsonString(range.end.storageKey))
        append(",\"label\":").append(jsonString(range.label))
        append(",\"monthCount\":").append(range.monthCount).append("},")
        append("\"totals\":{\"plays\":").append(totalPlays)
        append(",\"uniqueTracks\":").append(uniqueTracks)
        append(",\"uniqueArtists\":").append(uniqueArtists)
        append(",\"activeDays\":").append(activeDays)
        append(",\"activeMonths\":").append(activeMonths).append("},")
        append("\"monthly\":[")
        monthly.forEachIndexed { index, item ->
            if (index > 0) append(',')
            append("{\"month\":").append(jsonString(item.month.storageKey))
            append(",\"plays\":").append(item.plays)
            append(",\"uniqueTracks\":").append(item.uniqueTracks).append('}')
        }
        append("],\"yearly\":[")
        yearly.forEachIndexed { index, item ->
            if (index > 0) append(',')
            append("{\"year\":").append(item.year)
            append(",\"plays\":").append(item.plays)
            append(",\"activeMonths\":").append(item.activeMonths).append('}')
        }
        append("],\"topTracks\":[")
        topTracks.forEachIndexed { index, item ->
            if (index > 0) append(',')
            append("{\"title\":").append(jsonString(item.title))
            append(",\"artist\":").append(jsonString(item.artist))
            append(",\"plays\":").append(item.plays).append('}')
        }
        append("],\"topArtists\":[")
        topArtists.forEachIndexed { index, item ->
            if (index > 0) append(',')
            append("{\"artist\":").append(jsonString(item.artist))
            append(",\"plays\":").append(item.plays)
            append(",\"uniqueTracks\":").append(item.uniqueTracks).append('}')
        }
        append("],\"repeat\":{\"repeatedTrackCount\":").append(repeatedTrackCount)
        append(",\"repeatedPlays\":").append(repeatedPlays)
        append(",\"repeatSharePercent\":").append(repeatSharePercent)
        append(",\"topTrackSharePercent\":").append(topTrackSharePercent)
        append(",\"maxSameTrackStreak\":").append(maxSameTrackStreak).append("},")
        append("\"days\":{\"maxPlaysInOneDay\":").append(maxPlaysInOneDay)
        append(",\"peakDay\":").append(peakDay?.let(::jsonString) ?: "null")
        append(",\"activeDays\":").append(activeDays)
        append(",\"weekdayPlays\":[").append(weekdayPlays.joinToString(",")).append("]},")
        append("\"timeOfDay\":[")
        timeOfDay.forEachIndexed { index, item ->
            if (index > 0) append(',')
            append("{\"slot\":").append(jsonString(item.label))
            append(",\"plays\":").append(item.plays).append('}')
        }
        append("],\"playlists\":[")
        topPlaylists.forEachIndexed { index, item ->
            if (index > 0) append(',')
            append("{\"name\":").append(jsonString(item.name))
            append(",\"plays\":").append(item.plays).append('}')
        }
        append("]}")
    }

    private fun jsonString(value: String): String = buildString {
        append('"')
        value.forEach { ch ->
            when (ch) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                '<' -> append("\\u003c")
                '>' -> append("\\u003e")
                '&' -> append("\\u0026")
                '\u2028' -> append("\\u2028")
                '\u2029' -> append("\\u2029")
                else -> if (ch.code < 0x20) append(String.format(Locale.ROOT, "\\u%04x", ch.code)) else append(ch)
            }
        }
        append('"')
    }
}

/** 纯计算聚合器，便于精确测试自然月、跨年、闰日、DST、零填充和同曲连续统计。 */
object ListeningJournal {
    private val timeSlots = listOf(
        "凌晨（00–05 时）" to (0..5),
        "清晨（06–08 时）" to (6..8),
        "上午（09–11 时）" to (9..11),
        "午后（12–13 时）" to (12..13),
        "下午（14–17 时）" to (14..17),
        "傍晚（18–19 时）" to (18..19),
        "夜晚（20–23 时）" to (20..23)
    )

    fun monthlyNotes(history: List<PlaybackHistoryEntity>, zone: ZoneId = ZoneId.systemDefault()): List<MonthlyNoteEntity> {
        return history.groupBy { val local = Instant.ofEpochMilli(it.playedAt).atZone(zone); MonthKey(local.year, local.monthValue) }
            .map { (month, events) ->
                MonthlyNoteEntity(
                    month.year, month.month, events.size,
                    events.map(::trackIdentity).distinct().size,
                    events.map(::artistName).distinct().size,
                    events.maxOfOrNull { it.playedAt } ?: 0L
                )
            }.sortedWith(compareBy<MonthlyNoteEntity> { it.year }.thenBy { it.month })
    }

    fun yearlyNotes(history: List<PlaybackHistoryEntity>, zone: ZoneId = ZoneId.systemDefault()): List<YearlyNoteEntity> {
        val monthByEvent = history.associateWith { Instant.ofEpochMilli(it.playedAt).atZone(zone).let { local -> local.year to local.monthValue } }
        return history.groupBy { Instant.ofEpochMilli(it.playedAt).atZone(zone).year }
            .map { (year, events) ->
                YearlyNoteEntity(year, events.size, events.map { monthByEvent.getValue(it) }.distinct().size, events.maxOfOrNull { it.playedAt } ?: 0L)
            }.sortedBy { it.year }
    }

    fun aggregate(history: List<PlaybackHistoryEntity>, range: AnalysisRange, zone: ZoneId = ZoneId.systemDefault()): IntervalStats {
        val (from, to) = range.epochBounds(zone)
        val selected = history.filter { it.playedAt in from until to }.sortedWith(compareBy<PlaybackHistoryEntity> { it.playedAt }.thenBy { it.id })
        val total = selected.size
        if (total == 0) {
            return emptyStats(range)
        }
        val zoned = selected.map { it to Instant.ofEpochMilli(it.playedAt).atZone(zone) }
        val tracks = selected.groupBy(::trackIdentity)
        val trackLabels = tracks.mapValues { (_, events) -> events.last().let { displayTitle(it) to displayArtist(it) } }
        val artists = selected.groupBy(::artistName)
        val playCountsByMonth = zoned.groupBy { (_, local) -> MonthKey(local.year, local.monthValue) }
        // Include quiet calendar months explicitly so the model can tell “zero” from “missing”.
        val monthly = range.monthKeys().map { month ->
            val events = playCountsByMonth[month].orEmpty()
            MonthlyAggregate(month, events.size, events.map { (event, _) -> trackIdentity(event) }.distinct().size)
        }
        val playCountsByYear = zoned.groupBy { (_, local) -> local.year }
        val yearly = (range.start.year..range.end.year).map { year ->
            val events = playCountsByYear[year].orEmpty()
            YearAggregate(year, events.size, events.map { (_, local) -> local.monthValue }.distinct().size)
        }
        val rankedTracks = tracks.entries.sortedWith(compareByDescending<Map.Entry<String, List<PlaybackHistoryEntity>>> { it.value.size }.thenBy { trackLabels.getValue(it.key).first }.thenBy { it.key })
            .map { (id, events) -> TrackPlay(trackLabels.getValue(id).first, trackLabels.getValue(id).second, events.size) }
        val rankedArtists = artists.entries.sortedWith(compareByDescending<Map.Entry<String, List<PlaybackHistoryEntity>>> { it.value.size }.thenBy { it.key })
            .map { (artist, events) -> ArtistPlay(artist, events.size, events.map(::trackIdentity).distinct().size) }
        val repeated = tracks.values.filter { it.size >= 2 }
        val byteDay = zoned.groupBy { (_, local) -> local.toLocalDate() }
        val busyDay = byteDay.maxWithOrNull(compareBy<Map.Entry<LocalDate, List<Pair<PlaybackHistoryEntity, ZonedDateTime>>>> { it.value.size }.thenByDescending { it.key })
        val weekdays = IntArray(7)
        zoned.forEach { (_, local) -> weekdays[local.dayOfWeek.value - 1]++ }
        val slots = IntArray(timeSlots.size)
        zoned.forEach { (_, local) -> slots[timeSlots.indexOfFirst { local.hour in it.second }]++ }
        val playlists = selected.groupingBy { it.playlistName?.takeIf(String::isNotBlank) ?: "未归类播放" }.eachCount()
            .entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .map { PlaylistAggregate(it.key, it.value) }
        var streak = 1
        var maxStreak = 1
        for (index in 1 until selected.size) {
            if (trackIdentity(selected[index]) == trackIdentity(selected[index - 1])) {
                streak++
                if (streak > maxStreak) maxStreak = streak
            } else {
                streak = 1
            }
        }
        val repeatedPlays = repeated.sumOf { it.size }
        return IntervalStats(
            range = range, totalPlays = total, uniqueTracks = tracks.size, uniqueArtists = artists.size,
            activeDays = byteDay.size, activeMonths = monthly.count { it.plays > 0 }, monthly = monthly, yearly = yearly,
            topTracks = rankedTracks, topArtists = rankedArtists, repeatedTrackCount = repeated.size,
            repeatedPlays = repeatedPlays, maxSameTrackStreak = maxStreak,
            maxPlaysInOneDay = busyDay?.value?.size ?: 0, peakDay = busyDay?.key?.toString(),
            weekdayPlays = weekdays.toList(),
            timeOfDay = timeSlots.mapIndexed { index, (label, _) -> TimeSlotAggregate(label, slots[index]) },
            topPlaylists = playlists, repeatSharePercent = repeatedPlays * 100 / total,
            topTrackSharePercent = (rankedTracks.first().plays * 100) / total
        )
    }

    private fun emptyStats(range: AnalysisRange) = IntervalStats(
        range = range, totalPlays = 0, uniqueTracks = 0, uniqueArtists = 0, activeDays = 0, activeMonths = 0,
        monthly = emptyList(), yearly = emptyList(), topTracks = emptyList(), topArtists = emptyList(),
        repeatedTrackCount = 0, repeatedPlays = 0, maxSameTrackStreak = 0, maxPlaysInOneDay = 0,
        peakDay = null, weekdayPlays = List(7) { 0 },
        timeOfDay = timeSlots.map { TimeSlotAggregate(it.first, 0) }, topPlaylists = emptyList(),
        repeatSharePercent = 0, topTrackSharePercent = 0
    )

    private fun trackIdentity(event: PlaybackHistoryEntity): String =
        event.songUri.takeIf(String::isNotBlank) ?: "${displayTitle(event)}\u0000${displayArtist(event)}"

    private fun displayTitle(event: PlaybackHistoryEntity): String = event.title.trim().takeIf(String::isNotEmpty) ?: "未知歌曲"
    private fun displayArtist(event: PlaybackHistoryEntity): String = event.artist.trim().takeIf(String::isNotEmpty) ?: "未知歌手"
    private fun artistName(event: PlaybackHistoryEntity): String = displayArtist(event)
}
