package com.expfal.yunayu.ui.util

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** 将毫秒时间戳格式化为「MM-dd HH:mm」本地时间文本。 */
fun formatTime(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(TIME_FORMAT)

/** 将毫秒时间戳格式化为「HH:mm」本地时刻（用于按天分组的列表行）。 */
fun formatClock(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(CLOCK_FORMAT)

/** 将毫秒时间戳格式化为「yyyy-MM-dd」本地日期。 */
fun formatDate(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(DATE_FORMAT)

/** 提取毫秒时间戳对应的本地日期。 */
fun localDateOf(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): LocalDate =
    Instant.ofEpochMilli(millis).atZone(zoneId).toLocalDate()

/** 按天分组标题：今天 / 昨天 / M 月 d 日（跨年带年份）。 */
fun formatDayHeader(
    millis: Long,
    today: LocalDate = LocalDate.now(),
    zoneId: ZoneId = ZoneId.systemDefault(),
): String {
    val date = localDateOf(millis, zoneId)
    return when (date) {
        today -> "今天"
        today.minusDays(1) -> "昨天"
        else -> if (date.year == today.year) {
            "${date.monthValue} 月 ${date.dayOfMonth} 日"
        } else {
            "${date.year} 年 ${date.monthValue} 月 ${date.dayOfMonth} 日"
        }
    }
}

/** 解析「yyyy-MM-dd」为当天 0 点毫秒时间戳；格式非法时返回 null。 */
fun parseDateToStartOfDayMillis(text: String, zoneId: ZoneId = ZoneId.systemDefault()): Long? =
    runCatching {
        LocalDate.parse(text.trim(), DATE_FORMAT)
            .atStartOfDay(zoneId)
            .toInstant()
            .toEpochMilli()
    }.getOrNull()

private val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm", Locale.US)
private val CLOCK_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.US)
private val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd", Locale.US)
