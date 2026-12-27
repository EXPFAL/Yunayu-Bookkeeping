package com.expfal.yunayu.domain.util

import java.time.Duration
import java.time.ZoneId
import java.time.ZonedDateTime

/** 每日轻提醒调度：对齐下一个本地 10:00。 */
object DailyTenSchedule {

    fun millisUntilNext10(
        now: ZonedDateTime = ZonedDateTime.now(ZoneId.systemDefault()),
    ): Long {
        var next = now
            .withHour(10)
            .withMinute(0)
            .withSecond(0)
            .withNano(0)
        if (!next.isAfter(now)) {
            next = next.plusDays(1)
        }
        return Duration.between(now, next).toMillis().coerceAtLeast(1L)
    }
}
