package com.yinliu.music.extension

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TransientErrorTimingTest {
    @Test
    fun shortErrorsStayReadableBeforeFading() {
        assertEquals(3_228L, TransientErrorTiming.holdMillis("A"))
        assertEquals(3_200L + 28L * "网络请求失败，请稍后重试。".length, TransientErrorTiming.holdMillis("  网络请求失败，请稍后重试。  "))
    }

    @Test
    fun longerErrorsHoldLongerButNeverPermanent() {
        val short = TransientErrorTiming.holdMillis("Cookie 保存失败")
        val long = TransientErrorTiming.holdMillis("Cookie 保存失败，请确认系统安全存储可用后重新加密保存，输入内容不会进入日志。")
        assertTrue(long > short)
        assertTrue(long < TransientErrorTiming.HOLD_MAX_MS)
        assertEquals(TransientErrorTiming.HOLD_MAX_MS, TransientErrorTiming.holdMillis("x".repeat(10_000)))
    }

    @Test
    fun bothFadePhasesArePositiveSoExitIsGradual() {
        assertTrue(TransientErrorTiming.ENTER_FADE_MS >= 150)
        assertTrue(TransientErrorTiming.EXIT_FADE_MS >= 400)
    }
}
