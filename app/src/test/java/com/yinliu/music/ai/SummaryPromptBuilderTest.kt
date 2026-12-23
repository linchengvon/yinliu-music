package com.yinliu.music.ai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SummaryPromptBuilderTest {
    @Test
    fun `today prompt carries exact local numbers and no-fabrication rules`() {
        val prompts = SummaryPromptBuilder.build(
            SummaryPeriod.TODAY,
            "今日播放 12 次，累计 45 分钟；常听歌手：陈奕迅；最常听歌曲：富士山下"
        )
        assertTrue(prompts.systemPrompt.contains("今日听歌小结"))
        assertTrue(prompts.systemPrompt.contains("只使用"))
        assertTrue(prompts.systemPrompt.contains("不得编造"))
        assertTrue(prompts.systemPrompt.contains("不补造细节"))
        assertTrue(prompts.userPrompt.contains("今日听歌总结"))
        assertTrue(prompts.userPrompt.contains("唯一可用的事实来源"))
        assertTrue(prompts.userPrompt.contains("12"))
        assertTrue(prompts.userPrompt.contains("45"))
        assertTrue(prompts.userPrompt.contains("陈奕迅"))
        assertTrue(prompts.userPrompt.contains("富士山下"))
        assertTrue(prompts.userPrompt.contains("不要编造"))
    }

    @Test
    fun `month and year prompt variants use their own periods`() {
        val month = SummaryPromptBuilder.build(SummaryPeriod.MONTH, "本月播放 320 次，累计 760 分钟")
        assertTrue(month.systemPrompt.contains("月度听歌总结"))
        assertTrue(month.userPrompt.contains("月度听歌总结"))
        assertTrue(month.userPrompt.contains("320"))
        assertTrue(month.userPrompt.contains("760"))

        val year = SummaryPromptBuilder.build(SummaryPeriod.YEAR, "本年播放 4321 次，累计 9876 分钟")
        assertTrue(year.systemPrompt.contains("年度音乐陪伴总结"))
        assertTrue(year.userPrompt.contains("年度听歌总结"))
        assertTrue(year.userPrompt.contains("4321"))
        assertTrue(year.userPrompt.contains("9876"))
        assertFalse(year.userPrompt.contains("月度听歌总结"))
        assertFalse(year.userPrompt.contains("今日听歌总结"))
    }

    @Test
    fun `typed stats include provided values and render missing values as unknown`() {
        val stats = ListeningStats(
            period = SummaryPeriod.MONTH,
            totalPlays = 88,
            totalListeningMinutes = null,
            artistCount = 12,
            trackCount = null,
            topArtists = listOf("歌手甲", " 歌手乙 ", " "),
            topTracks = emptyList()
        )
        val prompts = SummaryPromptBuilder.build(stats)
        assertTrue(prompts.userPrompt.contains("月度听歌总结"))
        assertTrue(prompts.userPrompt.contains("88 次"))
        assertTrue(prompts.userPrompt.contains("12 位"))
        assertTrue(prompts.userPrompt.contains("歌手甲；歌手乙"))
        assertTrue(prompts.userPrompt.contains("累计收听时长：未提供"))
        assertTrue(prompts.userPrompt.contains("收听过的歌曲数：未提供"))
        assertTrue(prompts.userPrompt.contains("常听歌曲（按本地统计顺序）：未提供"))
        assertFalse(prompts.userPrompt.contains("0 分钟"))

        val topTracks = SummaryPromptBuilder.build(
            ListeningStats(
                period = SummaryPeriod.TODAY,
                totalPlays = 0,
                totalListeningMinutes = 0,
                artistCount = 0,
                trackCount = 0,
                topTracks = listOf("歌曲一", "歌曲二")
            )
        )
        assertTrue(topTracks.userPrompt.contains("播放次数：0 次"))
        assertTrue(topTracks.userPrompt.contains("累计收听时长：0 分钟"))
        assertTrue(topTracks.userPrompt.contains("歌曲一；歌曲二"))
        assertTrue(topTracks.userPrompt.contains("常听歌手（按本地统计顺序）：未提供"))
    }

    @Test
    fun `empty stats explicitly forbid inventing details`() {
        val blank = SummaryPromptBuilder.build(SummaryPeriod.YEAR, "   ")
        assertTrue(blank.userPrompt.contains("未提供可用的本地统计数据"))
        assertTrue(blank.userPrompt.contains("不要编造"))
        assertTrue(blank.userPrompt.contains("年度听歌总结"))
        assertTrue(blank.systemPrompt.contains("年度音乐陪伴总结"))

        val emptyTyped = SummaryPromptBuilder.build(ListeningStats(period = SummaryPeriod.YEAR))
        assertTrue(emptyTyped.userPrompt.contains("播放次数：未提供"))
        assertTrue(emptyTyped.userPrompt.contains("累计收听时长：未提供"))
        assertTrue(emptyTyped.userPrompt.contains("收听过的歌手数：未提供"))
        assertTrue(emptyTyped.userPrompt.contains("收听过的歌曲数：未提供"))
        assertTrue(emptyTyped.userPrompt.contains("常听歌手（按本地统计顺序）：未提供"))
        assertTrue(emptyTyped.userPrompt.contains("常听歌曲（按本地统计顺序）：未提供"))
    }

    @Test
    fun `listening stats reject negative values`() {
        assertThrows(IllegalArgumentException::class.java) {
            ListeningStats(period = SummaryPeriod.TODAY, totalPlays = -1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            ListeningStats(period = SummaryPeriod.MONTH, totalListeningMinutes = -5)
        }
        assertThrows(IllegalArgumentException::class.java) {
            ListeningStats(period = SummaryPeriod.YEAR, artistCount = -1)
        }
        assertThrows(IllegalArgumentException::class.java) {
            ListeningStats(period = SummaryPeriod.YEAR, trackCount = -1)
        }
    }
}
