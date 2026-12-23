package com.yinliu.music.domain

import com.yinliu.music.data.PlaybackHistoryEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.util.TimeZone

class ListeningStatsTest {
    private val utc = TimeZone.getTimeZone("UTC")
    private val shanghai = TimeZone.getTimeZone("Asia/Shanghai")
    private val newYork = TimeZone.getTimeZone("America/New_York")
    private val losAngeles = TimeZone.getTimeZone("America/Los_Angeles")
    private val kiritimati = TimeZone.getTimeZone("Pacific/Kiritimati")

    private var nextHistoryId = 1L

    private fun millisAt(localDateTime: String, zone: TimeZone = utc): Long =
        LocalDateTime.parse(localDateTime)
            .atZone(ZoneId.of(zone.id))
            .toInstant()
            .toEpochMilli()

    private fun play(
        playedAt: Long,
        songUri: String = "song://a",
        title: String = "A",
        artist: String = "Artist"
    ): PlaybackHistoryEntity {
        val id = nextHistoryId++
        return PlaybackHistoryEntity(
            id = id,
            queueItemId = id,
            songUri = songUri,
            title = title,
            artist = artist,
            album = "Album",
            playlistId = null,
            playlistName = null,
            playedAt = playedAt,
            durationMs = 180_000L
        )
    }

    private fun playsAt(
        playedAt: Long,
        count: Int,
        songUri: String = "song://a"
    ): List<PlaybackHistoryEntity> = List(count) { play(playedAt, songUri = songUri) }

    private fun calculate(
        history: List<PlaybackHistoryEntity>,
        nowMillis: Long,
        zone: TimeZone = utc
    ): ListeningStats = ListeningStatsCalculator.calculate(history, nowMillis, zone)

    @Test
    fun emptyHistoryReturnsZeroCountsAndCompleteZeroFilledBuckets() {
        val now = millisAt("2024-06-15T12:00:00")

        val stats = calculate(emptyList(), now, utc)

        assertEquals(0, stats.todayCount)
        assertEquals(0, stats.monthCount)
        assertEquals(0, stats.yearCount)
        assertEquals(0, stats.totalCount)
        assertEquals(0, stats.maxCount)
        assertEquals(0, stats.dailyMaxCount)
        assertEquals(0, stats.monthlyMaxCount)
        assertEquals(0, stats.yearlyMaxCount)

        assertEquals(14, stats.daily.size)
        assertEquals(
            List(14) { LocalDate.of(2024, 6, 15).minusDays((13 - it).toLong()) },
            stats.daily.map { it.date }
        )
        assertTrue(stats.daily.all { it.count == 0 })

        assertEquals(12, stats.monthly.size)
        assertEquals(
            List(12) { YearMonth.of(2024, 6).minusMonths((11 - it).toLong()) },
            stats.monthly.map { it.yearMonth }
        )
        assertTrue(stats.monthly.all { it.count == 0 })

        assertEquals(
            listOf(
                YearCount(2020, 0),
                YearCount(2021, 0),
                YearCount(2022, 0),
                YearCount(2023, 0),
                YearCount(2024, 0)
            ),
            stats.yearly
        )
    }

    @Test
    fun todayCountsAllPlaysAndLocalMidnightStartsNewDay() {
        val midnight = millisAt("2024-05-15T00:00:00")
        val now = millisAt("2024-05-15T12:00:00")
        val history = listOf(
            play(midnight, "song://at-midnight"),
            play(midnight + 1L, "song://just-after-midnight"),
            play(now, "song://at-now"),
            play(midnight - 1L, "song://yesterday-last-ms")
        )

        val stats = calculate(history, now, utc)

        assertEquals(3, stats.todayCount)
        assertEquals(4, stats.monthCount)
        assertEquals(4, stats.yearCount)
        assertEquals(4, stats.totalCount)
        assertEquals(DayCount(LocalDate.of(2024, 5, 15), 3), stats.daily.last())
        assertEquals(
            DayCount(LocalDate.of(2024, 5, 14), 1),
            stats.daily[stats.daily.lastIndex - 1]
        )
        assertEquals(MonthCount(YearMonth.of(2024, 5), 4), stats.monthly.last())
        assertEquals(YearCount(2024, 4), stats.yearly.last())
        assertEquals(4, stats.maxCount)
    }

    @Test
    fun yesterdayIsCountedInDailyAndMonthButNotToday() {
        val now = millisAt("2024-05-15T12:00:00")
        val history = listOf(play(millisAt("2024-05-14T23:59:59.999"), "song://yesterday"))

        val stats = calculate(history, now, utc)

        assertEquals(0, stats.todayCount)
        assertEquals(1, stats.monthCount)
        assertEquals(1, stats.yearCount)
        assertEquals(1, stats.totalCount)
        assertEquals(0, stats.daily.last().count)
        assertEquals(
            DayCount(LocalDate.of(2024, 5, 14), 1),
            stats.daily[stats.daily.lastIndex - 1]
        )
        assertEquals(1, stats.monthly.last().count)
        assertEquals(1, stats.yearly.last().count)
        assertEquals(1, stats.maxCount)
    }

    @Test
    fun previousMonthLastMillisecondAndCurrentMonthMidnightUseMonthBoundary() {
        val now = millisAt("2024-05-15T12:00:00")
        val history = listOf(
            play(millisAt("2024-04-30T23:59:59.999"), "song://april"),
            play(millisAt("2024-05-01T00:00:00"), "song://may")
        )

        val stats = calculate(history, now, utc)

        assertEquals(0, stats.todayCount)
        assertEquals(1, stats.monthCount)
        assertEquals(2, stats.yearCount)
        assertEquals(2, stats.totalCount)
        assertTrue(stats.daily.all { it.count == 0 })
        assertEquals(MonthCount(YearMonth.of(2024, 4), 1), stats.monthly[stats.monthly.lastIndex - 1])
        assertEquals(MonthCount(YearMonth.of(2024, 5), 1), stats.monthly.last())
        assertEquals(2, stats.yearly.last().count)
        assertEquals(2, stats.maxCount)
    }

    @Test
    fun lastYearRecordDoesNotCountAsCurrentYearButRemainsInMonthlyAndYearlyBuckets() {
        val now = millisAt("2024-01-15T12:00:00")
        val history = listOf(
            play(millisAt("2023-12-31T23:59:59.999"), "song://last-year"),
            play(millisAt("2024-01-01T00:00:00"), "song://new-year")
        )

        val stats = calculate(history, now, utc)

        assertEquals(0, stats.todayCount)
        assertEquals(1, stats.monthCount)
        assertEquals(1, stats.yearCount)
        assertEquals(2, stats.totalCount)
        assertEquals(MonthCount(YearMonth.of(2023, 12), 1), stats.monthly[stats.monthly.lastIndex - 1])
        assertEquals(MonthCount(YearMonth.of(2024, 1), 1), stats.monthly.last())
        assertEquals(
            listOf(
                YearCount(2020, 0),
                YearCount(2021, 0),
                YearCount(2022, 0),
                YearCount(2023, 1),
                YearCount(2024, 1)
            ),
            stats.yearly
        )
        assertEquals(1, stats.maxCount)
    }

    @Test
    fun leapDayIsCountedInFebruaryAndMovesToYesterdayOnMarchFirst() {
        val feb29Start = millisAt("2024-02-29T00:00:00")
        val feb29End = millisAt("2024-02-29T23:59:59.999")
        val mar01Start = millisAt("2024-03-01T00:00:00")
        val leapDayHistory = listOf(play(feb29Start), play(feb29End))

        val onLeapDay = calculate(leapDayHistory, millisAt("2024-02-29T12:00:00"), utc)

        assertEquals(2, onLeapDay.todayCount)
        assertEquals(2, onLeapDay.monthCount)
        assertEquals(2, onLeapDay.yearCount)
        assertEquals(2, onLeapDay.totalCount)
        assertEquals(DayCount(LocalDate.of(2024, 2, 29), 2), onLeapDay.daily.last())
        assertEquals(MonthCount(YearMonth.of(2024, 2), 2), onLeapDay.monthly.last())
        assertEquals(2, onLeapDay.maxCount)

        val throughMarchFirst = listOf(play(feb29Start), play(feb29End), play(mar01Start))
        val onMarchFirst = calculate(throughMarchFirst, mar01Start, utc)

        assertEquals(1, onMarchFirst.todayCount)
        assertEquals(1, onMarchFirst.monthCount)
        assertEquals(3, onMarchFirst.yearCount)
        assertEquals(3, onMarchFirst.totalCount)
        assertEquals(DayCount(LocalDate.of(2024, 3, 1), 1), onMarchFirst.daily.last())
        assertEquals(
            DayCount(LocalDate.of(2024, 2, 29), 2),
            onMarchFirst.daily[onMarchFirst.daily.lastIndex - 1]
        )
        assertEquals(
            MonthCount(YearMonth.of(2024, 2), 2),
            onMarchFirst.monthly[onMarchFirst.monthly.lastIndex - 1]
        )
        assertEquals(MonthCount(YearMonth.of(2024, 3), 1), onMarchFirst.monthly.last())
        assertEquals(3, onMarchFirst.maxCount)
    }

    @Test
    fun nonLeapYearDailyWindowSkipsFebruary29() {
        val now = millisAt("2025-03-01T12:00:00")
        val history = listOf(play(millisAt("2025-02-28T23:59:59.999"), "song://feb-28"))

        val stats = calculate(history, now, utc)

        assertEquals(14, stats.daily.size)
        assertEquals(LocalDate.of(2025, 2, 16), stats.daily.first().date)
        assertEquals(LocalDate.of(2025, 2, 28), stats.daily[stats.daily.lastIndex - 1].date)
        assertEquals(1, stats.daily[stats.daily.lastIndex - 1].count)
        assertEquals(LocalDate.of(2025, 3, 1), stats.daily.last().date)
        assertTrue(stats.daily.none { it.date.monthValue == 2 && it.date.dayOfMonth == 29 })
        assertTrue(stats.daily.zipWithNext().all { (a, b) -> a.date < b.date })
    }

    @Test
    fun exactLocalNewYearMidnightMovesToNewYearBuckets() {
        val now = millisAt("2025-01-01T00:00:00")
        val history = listOf(
            play(now, "song://new-year"),
            play(now - 1L, "song://old-year-last-ms"),
            play(millisAt("2023-06-15T12:00:00"), "song://two-years-ago")
        )

        val stats = calculate(history, now, utc)

        assertEquals(1, stats.todayCount)
        assertEquals(1, stats.monthCount)
        assertEquals(1, stats.yearCount)
        assertEquals(3, stats.totalCount)
        assertEquals(DayCount(LocalDate.of(2025, 1, 1), 1), stats.daily.last())
        assertEquals(
            DayCount(LocalDate.of(2024, 12, 31), 1),
            stats.daily[stats.daily.lastIndex - 1]
        )
        assertEquals(MonthCount(YearMonth.of(2025, 1), 1), stats.monthly.last())
        assertEquals(
            MonthCount(YearMonth.of(2024, 12), 1),
            stats.monthly[stats.monthly.lastIndex - 1]
        )
        assertEquals(
            listOf(
                YearCount(2021, 0),
                YearCount(2022, 0),
                YearCount(2023, 1),
                YearCount(2024, 1),
                YearCount(2025, 1)
            ),
            stats.yearly
        )
        assertEquals(1, stats.maxCount)
    }

    @Test
    fun sameInstantBelongsToDifferentLocalDaysAndMonthsAcrossTimeZones() {
        val playedAt = millisAt("2024-03-31T23:30:00")
        val now = millisAt("2024-04-01T12:00:00")
        val history = listOf(play(playedAt, "song://timezone-boundary"))

        val utcStats = calculate(history, now, utc)

        assertEquals(0, utcStats.todayCount)
        assertEquals(0, utcStats.monthCount)
        assertEquals(1, utcStats.yearCount)
        assertEquals(0, utcStats.daily.last().count)
        assertEquals(
            DayCount(LocalDate.of(2024, 3, 31), 1),
            utcStats.daily[utcStats.daily.lastIndex - 1]
        )
        assertEquals(0, utcStats.monthly.last().count)
        assertEquals(
            MonthCount(YearMonth.of(2024, 3), 1),
            utcStats.monthly[utcStats.monthly.lastIndex - 1]
        )

        val shanghaiStats = calculate(history, now, shanghai)

        assertEquals(1, shanghaiStats.todayCount)
        assertEquals(1, shanghaiStats.monthCount)
        assertEquals(1, shanghaiStats.yearCount)
        assertEquals(DayCount(LocalDate.of(2024, 4, 1), 1), shanghaiStats.daily.last())
        assertEquals(MonthCount(YearMonth.of(2024, 4), 1), shanghaiStats.monthly.last())

        val losAngelesStats = calculate(history, now, losAngeles)

        assertEquals(0, losAngelesStats.todayCount)
        assertEquals(0, losAngelesStats.monthCount)
        assertEquals(1, losAngelesStats.yearCount)
        assertEquals(
            DayCount(LocalDate.of(2024, 3, 31), 1),
            losAngelesStats.daily[losAngelesStats.daily.lastIndex - 1]
        )
    }

    @Test
    fun sameInstantCanFallInDifferentLocalYearsAcrossTimeZones() {
        val playedAt = millisAt("2025-01-01T00:00:00")
        val now = millisAt("2025-01-01T05:00:00")
        val history = listOf(play(playedAt, "song://year-boundary"))

        val utcPlus14Stats = calculate(history, now, kiritimati)

        assertEquals(1, utcPlus14Stats.todayCount)
        assertEquals(1, utcPlus14Stats.yearCount)
        assertEquals(MonthCount(YearMonth.of(2025, 1), 1), utcPlus14Stats.monthly.last())
        assertEquals(YearCount(2025, 1), utcPlus14Stats.yearly.last())

        val utcMinus8Stats = calculate(history, now, losAngeles)

        assertEquals(1, utcMinus8Stats.todayCount)
        assertEquals(1, utcMinus8Stats.yearCount)
        assertEquals(MonthCount(YearMonth.of(2024, 12), 1), utcMinus8Stats.monthly.last())
        assertEquals(YearCount(2024, 1), utcMinus8Stats.yearly.last())
        assertEquals(
            YearCount(2023, 0),
            utcMinus8Stats.yearly[utcMinus8Stats.yearly.lastIndex - 1]
        )
    }

    @Test
    fun repeatedSongsAbcbcAreEachCountedAsSeparatePlays() {
        val base = millisAt("2024-05-15T09:00:00")
        val pattern = listOf("A", "B", "C", "B", "C")
        val history = pattern.mapIndexed { index, name ->
            play(
                playedAt = base + index * 60_000L,
                songUri = "song://$name",
                title = name
            )
        }

        val stats = calculate(history, millisAt("2024-05-15T12:00:00"), utc)

        assertEquals(5, stats.todayCount)
        assertEquals(5, stats.monthCount)
        assertEquals(5, stats.yearCount)
        assertEquals(5, stats.totalCount)
        assertEquals(5, stats.daily.last().count)
        assertEquals(5, stats.monthly.last().count)
        assertEquals(5, stats.yearly.last().count)
        assertEquals(5, stats.maxCount)
    }

    @Test
    fun aSingleHistoryRowIsCountedOnceInEachRelevantBucket() {
        val now = millisAt("2024-05-15T12:00:00")
        val row = play(millisAt("2024-05-15T00:00:00"), "song://single")

        val stats = calculate(listOf(row), now, utc)

        assertEquals(1, stats.todayCount)
        assertEquals(1, stats.monthCount)
        assertEquals(1, stats.yearCount)
        assertEquals(1, stats.totalCount)
        assertEquals(1, stats.daily.sumOf { it.count })
        assertEquals(1, stats.monthly.sumOf { it.count })
        assertEquals(1, stats.yearly.sumOf { it.count })
        assertEquals(1, stats.maxCount)
    }

    @Test
    fun bucketsHaveStableLengthsAscendingOrderZeroValuesAndCorrectMaxima() {
        val now = millisAt("2024-06-15T12:00:00")
        val history = buildList {
            addAll(playsAt(millisAt("2024-06-15T00:00:00"), 3, "song://today"))
            addAll(playsAt(millisAt("2024-06-10T12:00:00"), 2, "song://june-10"))
            addAll(playsAt(millisAt("2024-06-02T00:00:00"), 1, "song://june-2"))
            addAll(playsAt(millisAt("2024-06-01T23:59:59.999"), 5, "song://june-1"))
            addAll(playsAt(millisAt("2024-05-31T23:59:59.999"), 6, "song://may-31"))
            addAll(playsAt(millisAt("2023-12-31T23:59:59.999"), 7, "song://dec-2023"))
            addAll(playsAt(millisAt("2020-01-01T00:00:00"), 4, "song://jan-2020"))
            addAll(playsAt(millisAt("2019-12-31T23:59:59.999"), 8, "song://dec-2019"))
        }

        val stats = calculate(history, now, utc)

        assertEquals(3, stats.todayCount)
        assertEquals(11, stats.monthCount)
        assertEquals(17, stats.yearCount)
        assertEquals(36, stats.totalCount)

        assertEquals(
            listOf(
                DayCount(LocalDate.of(2024, 6, 2), 1),
                DayCount(LocalDate.of(2024, 6, 3), 0),
                DayCount(LocalDate.of(2024, 6, 4), 0),
                DayCount(LocalDate.of(2024, 6, 5), 0),
                DayCount(LocalDate.of(2024, 6, 6), 0),
                DayCount(LocalDate.of(2024, 6, 7), 0),
                DayCount(LocalDate.of(2024, 6, 8), 0),
                DayCount(LocalDate.of(2024, 6, 9), 0),
                DayCount(LocalDate.of(2024, 6, 10), 2),
                DayCount(LocalDate.of(2024, 6, 11), 0),
                DayCount(LocalDate.of(2024, 6, 12), 0),
                DayCount(LocalDate.of(2024, 6, 13), 0),
                DayCount(LocalDate.of(2024, 6, 14), 0),
                DayCount(LocalDate.of(2024, 6, 15), 3)
            ),
            stats.daily
        )
        assertEquals(14, stats.daily.size)

        assertEquals(
            listOf(
                MonthCount(YearMonth.of(2023, 7), 0),
                MonthCount(YearMonth.of(2023, 8), 0),
                MonthCount(YearMonth.of(2023, 9), 0),
                MonthCount(YearMonth.of(2023, 10), 0),
                MonthCount(YearMonth.of(2023, 11), 0),
                MonthCount(YearMonth.of(2023, 12), 7),
                MonthCount(YearMonth.of(2024, 1), 0),
                MonthCount(YearMonth.of(2024, 2), 0),
                MonthCount(YearMonth.of(2024, 3), 0),
                MonthCount(YearMonth.of(2024, 4), 0),
                MonthCount(YearMonth.of(2024, 5), 6),
                MonthCount(YearMonth.of(2024, 6), 11)
            ),
            stats.monthly
        )
        assertEquals(12, stats.monthly.size)

        assertEquals(
            listOf(
                YearCount(2020, 4),
                YearCount(2021, 0),
                YearCount(2022, 0),
                YearCount(2023, 7),
                YearCount(2024, 17)
            ),
            stats.yearly
        )
        assertEquals(5, stats.yearly.size)

        assertTrue(stats.daily.zipWithNext().all { (a, b) -> a.date < b.date })
        assertTrue(stats.monthly.zipWithNext().all { (a, b) -> a.yearMonth < b.yearMonth })
        assertTrue(stats.yearly.zipWithNext().all { (a, b) -> a.year < b.year })
        assertTrue(stats.daily.any { it.count == 0 })
        assertTrue(stats.monthly.any { it.count == 0 })
        assertTrue(stats.yearly.any { it.count == 0 })

        assertEquals(6, stats.daily.sumOf { it.count })
        assertEquals(24, stats.monthly.sumOf { it.count })
        assertEquals(28, stats.yearly.sumOf { it.count })
        assertEquals(3, stats.dailyMaxCount)
        assertEquals(11, stats.monthlyMaxCount)
        assertEquals(17, stats.yearlyMaxCount)
        assertEquals(17, stats.maxCount)
    }

    @Test
    fun dstTransitionDayStillUsesLocalCalendarBoundaries() {
        val now = millisAt("2024-03-10T12:00:00", newYork)
        val history = listOf(
            play(millisAt("2024-03-10T00:00:00", newYork), "song://dst-today-midnight"),
            play(millisAt("2024-03-09T23:59:59.999", newYork), "song://dst-yesterday-end")
        )

        val stats = calculate(history, now, newYork)

        assertEquals(1, stats.todayCount)
        assertEquals(2, stats.monthCount)
        assertEquals(2, stats.yearCount)
        assertEquals(DayCount(LocalDate.of(2024, 3, 10), 1), stats.daily.last())
        assertEquals(
            DayCount(LocalDate.of(2024, 3, 9), 1),
            stats.daily[stats.daily.lastIndex - 1]
        )

        val nextMidnight = millisAt("2024-03-11T00:00:00", newYork)
        val nextDayStats = calculate(listOf(play(nextMidnight)), nextMidnight, newYork)

        assertEquals(1, nextDayStats.todayCount)
        assertEquals(DayCount(LocalDate.of(2024, 3, 11), 1), nextDayStats.daily.last())
    }
}
