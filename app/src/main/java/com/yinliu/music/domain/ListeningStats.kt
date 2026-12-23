package com.yinliu.music.domain

import com.yinliu.music.data.PlaybackHistoryEntity
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.TimeZone

/** 某一个本地自然日的播放次数。 */
data class DayCount(
    val date: LocalDate,
    val count: Int
)

/** 某一个本地自然月的播放次数；[yearMonth] 使用 1 月到 12 月的标准月份。 */
data class MonthCount(
    val yearMonth: YearMonth,
    val count: Int
)

/** 某一个本地自然年的播放次数。 */
data class YearCount(
    val year: Int,
    val count: Int
)

/**
 * 听歌历史统计快照。
 *
 * - [todayCount]、[monthCount]、[yearCount] 分别对应当前本地日、月、年。
 * - [daily] 固定 14 项、[monthly] 固定 12 项、[yearly] 固定 5 项，均按时间升序且包含零值。
 * - [totalCount] 是传入历史列表的总行数，包含早于图表窗口的记录。
 * - [maxCount] 是所有图表桶中的最大值，可直接用于柱状图归一化；空历史时为 0。
 */
data class ListeningStats(
    val todayCount: Int,
    val monthCount: Int,
    val yearCount: Int,
    val totalCount: Int,
    val daily: List<DayCount>,
    val monthly: List<MonthCount>,
    val yearly: List<YearCount>
) {
    val dailyMaxCount: Int get() = daily.maxOfOrNull { it.count } ?: 0
    val monthlyMaxCount: Int get() = monthly.maxOfOrNull { it.count } ?: 0
    val yearlyMaxCount: Int get() = yearly.maxOfOrNull { it.count } ?: 0

    /**
     * 所有图表桶中的最大次数。空历史或窗口内没有记录时为 0；
     * 计算柱高比例时请用 `maxOf(1, maxCount)` 作为分母，避免除以零。
     * 若日/月/年图需要各自缩放，可分别使用 [dailyMaxCount]、[monthlyMaxCount]、[yearlyMaxCount]。
     */
    val maxCount: Int get() = maxOf(dailyMaxCount, monthlyMaxCount, yearlyMaxCount)
}

/**
 * 纯 Kotlin/JVM 的听歌统计计算器，不依赖 Android 框架。
 *
 * 计算规则：
 * 1. 每条 [PlaybackHistoryEntity] 按 `playedAt` 在 [timeZone] 下的本地日期归类；
 *    同一首歌的多次播放各占一行、全部计次，不按 `songUri`、标题或歌手去重。
 * 2. 传入列表应当是全量、无重叠页的历史记录；每条记录在每项指标/每个桶中最多累加一次。
 * 3. 日窗口为最近 14 天（含今天），月窗口为最近 12 个月（含本月），年窗口为最近 5 年（含本年）；
 *    三个窗口均包含无记录的零值桶，并按时间升序输出。
 * 4. 本地时间恰为 00:00:00.000 的记录归属新的一天；月末、闰年 2 月 29 日、年末均由
 *    [LocalDate] 的本地日历规则处理，夏令时切换日也按其本地自然日归类。
 */
object ListeningStatsCalculator {
    const val DAILY_BUCKET_COUNT = 14
    const val MONTHLY_BUCKET_COUNT = 12
    const val YEARLY_BUCKET_COUNT = 5

    /**
     * 以 [nowMillis] 所在的本地日期为窗口终点，统计 [history] 中的播放记录。
     *
     * @param history 全量播放历史；每个元素视为一条独立的历史行。
     * @param nowMillis 当前时刻（epoch 毫秒），决定今日/本月/本年以及图表窗口终点。
     * @param timeZone 用于把 epoch 毫秒归属到本地自然日、月、年的时区，默认使用系统时区。
     */
    fun calculate(
        history: List<PlaybackHistoryEntity>,
        nowMillis: Long,
        timeZone: TimeZone = TimeZone.getDefault()
    ): ListeningStats {
        val zoneId = timeZone.toZoneId()
        val today = localDateOf(nowMillis, zoneId)
        val currentMonth = YearMonth.from(today)
        val firstDay = today.minusDays((DAILY_BUCKET_COUNT - 1).toLong())
        val firstMonth = currentMonth.minusMonths((MONTHLY_BUCKET_COUNT - 1).toLong())
        val firstYear = today.year - (YEARLY_BUCKET_COUNT - 1)

        val dailyCounts = IntArray(DAILY_BUCKET_COUNT)
        val monthlyCounts = IntArray(MONTHLY_BUCKET_COUNT)
        val yearlyCounts = IntArray(YEARLY_BUCKET_COUNT)
        var todayCount = 0
        var monthCount = 0
        var yearCount = 0

        for (record in history) {
            val date = localDateOf(record.playedAt, zoneId)

            if (date == today) todayCount++
            if (date.year == today.year && date.monthValue == today.monthValue) monthCount++
            if (date.year == today.year) yearCount++

            val dayIndex = date.toEpochDay() - firstDay.toEpochDay()
            if (dayIndex >= 0L && dayIndex < DAILY_BUCKET_COUNT) {
                dailyCounts[dayIndex.toInt()]++
            }

            val monthIndex = (date.year.toLong() - firstMonth.year) * 12L +
                (date.monthValue - firstMonth.monthValue).toLong()
            if (monthIndex >= 0L && monthIndex < MONTHLY_BUCKET_COUNT) {
                monthlyCounts[monthIndex.toInt()]++
            }

            val yearIndex = date.year - firstYear
            if (yearIndex >= 0 && yearIndex < YEARLY_BUCKET_COUNT) {
                yearlyCounts[yearIndex]++
            }
        }

        val daily = List(DAILY_BUCKET_COUNT) { index ->
            DayCount(
                date = firstDay.plusDays(index.toLong()),
                count = dailyCounts[index]
            )
        }
        val monthly = List(MONTHLY_BUCKET_COUNT) { index ->
            MonthCount(
                yearMonth = firstMonth.plusMonths(index.toLong()),
                count = monthlyCounts[index]
            )
        }
        val yearly = List(YEARLY_BUCKET_COUNT) { index ->
            YearCount(
                year = firstYear + index,
                count = yearlyCounts[index]
            )
        }

        return ListeningStats(
            todayCount = todayCount,
            monthCount = monthCount,
            yearCount = yearCount,
            totalCount = history.size,
            daily = daily,
            monthly = monthly,
            yearly = yearly
        )
    }

    private fun localDateOf(epochMillis: Long, zoneId: ZoneId): LocalDate =
        Instant.ofEpochMilli(epochMillis).atZone(zoneId).toLocalDate()
}
