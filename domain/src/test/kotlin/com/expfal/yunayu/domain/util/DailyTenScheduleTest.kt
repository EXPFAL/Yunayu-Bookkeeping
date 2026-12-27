package com.expfal.yunayu.domain.util

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class DailyTenScheduleTest {

    @Test
    fun `before 10 points to today 10`() {
        val now = ZonedDateTime.of(2026, 12, 27, 9, 0, 0, 0, ZoneId.of("Asia/Shanghai"))
        val delay = DailyTenSchedule.millisUntilNext10(now)
        val target = now.plusNanos(delay * 1_000_000L)
        assertTrue(delay > 0L)
        assertEquals(now.toLocalDate(), target.toLocalDate())
        assertEquals(10, target.hour)
    }

    @Test
    fun `after 10 rolls to next day`() {
        val now = ZonedDateTime.of(2026, 12, 27, 10, 0, 0, 0, ZoneId.of("Asia/Shanghai"))
        val delay = DailyTenSchedule.millisUntilNext10(now)
        val target = now.plusNanos(delay * 1_000_000L)
        assertEquals(now.toLocalDate().plusDays(1), target.toLocalDate())
        assertEquals(10, target.hour)
    }
}
