package com.expfal.yunayu.domain.stats

import com.expfal.yunayu.domain.model.RecentTransaction
import com.expfal.yunayu.domain.model.TransactionType
import com.expfal.yunayu.domain.report.model.CategoryShare
import com.expfal.yunayu.domain.report.model.ReportPeriodType
import com.expfal.yunayu.domain.repository.TransactionRepository
import com.expfal.yunayu.domain.util.TimeWindow
import com.expfal.yunayu.domain.util.TimeWindows
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

/** 近 6 期趋势中的一个柱点。 */
data class PeriodTrendPoint(
    val periodKey: String,
    val shortLabel: String,
    val anchorDate: LocalDate,
    val expenseCents: Long,
    val isSelected: Boolean,
)

/** 单页实时「统计」快照（不落库、不标脏，切换周期即时计算）。 */
data class PeriodStats(
    val periodType: ReportPeriodType,
    val periodKey: String,
    val label: String,
    val anchorDate: LocalDate,
    val windowStartMs: Long,
    val windowEndMs: Long,
    val isCurrentPeriod: Boolean,
    val incomeCents: Long,
    val expenseCents: Long,
    val netCents: Long,
    val dailyAvgExpenseCents: Long,
    val prevExpenseCents: Long,
    val expenseDeltaPercent: Int?,
    val trend: List<PeriodTrendPoint>,
    val categories: List<CategoryShare>,
    val topExpenses: List<RecentTransaction>,
)

/**
 * 实时计算指定周或月的统计数据：收支总览、近 6 期支出趋势、分类占比与本期大额支出 Top 3。
 */
class LoadPeriodStatsUseCase(
    private val transactionRepository: TransactionRepository,
) {

    suspend operator fun invoke(
        periodType: ReportPeriodType,
        anchorDate: LocalDate,
        today: LocalDate = LocalDate.now(),
    ): PeriodStats {
        require(periodType == ReportPeriodType.WEEKLY || periodType == ReportPeriodType.MONTHLY) {
            "仅支持周/月统计: $periodType"
        }
        val normalizedAnchor = normalizeAnchor(periodType, anchorDate)
        val currentAnchor = normalizeAnchor(periodType, today)
        val window = windowFor(periodType, normalizedAnchor)
        val prevWindow = windowFor(periodType, stepAnchor(periodType, normalizedAnchor, -1))

        val totals = transactionRepository.getWindowTotals(window.startInclusiveMs, window.endExclusiveMs)
        val prevTotals = transactionRepository.getWindowTotals(prevWindow.startInclusiveMs, prevWindow.endExclusiveMs)
        val rawCategories = transactionRepository.getExpenseByCategory(window.startInclusiveMs, window.endExclusiveMs)
        val periodTransactions = transactionRepository.getBetween(window.startInclusiveMs, window.endExclusiveMs)

        val trend = buildTrend(periodType, normalizedAnchor)
        val categories = toCategoryShares(rawCategories, totals.expenseCents)
        val topExpenses = periodTransactions
            .filter { it.type == TransactionType.EXPENSE }
            .sortedWith(compareByDescending<RecentTransaction> { it.amountCents }.thenByDescending { it.occurredAt })
            .take(TOP_EXPENSE_LIMIT)

        val elapsedDays = elapsedDays(periodType, normalizedAnchor, today)
        val dailyAvg = if (totals.expenseCents > 0L) totals.expenseCents / elapsedDays else 0L
        val deltaPercent = computeDeltaPercent(totals.expenseCents, prevTotals.expenseCents)

        return PeriodStats(
            periodType = periodType,
            periodKey = window.periodKey,
            label = formatLabel(periodType, normalizedAnchor, currentAnchor),
            anchorDate = normalizedAnchor,
            windowStartMs = window.startInclusiveMs,
            windowEndMs = window.endExclusiveMs,
            isCurrentPeriod = normalizedAnchor == currentAnchor,
            incomeCents = totals.incomeCents,
            expenseCents = totals.expenseCents,
            netCents = totals.incomeCents - totals.expenseCents,
            dailyAvgExpenseCents = dailyAvg,
            prevExpenseCents = prevTotals.expenseCents,
            expenseDeltaPercent = deltaPercent,
            trend = trend,
            categories = categories,
            topExpenses = topExpenses,
        )
    }

    private suspend fun buildTrend(
        periodType: ReportPeriodType,
        selectedAnchor: LocalDate,
    ): List<PeriodTrendPoint> = (-(TREND_LENGTH - 1)..0).map { offset ->
        val anchor = stepAnchor(periodType, selectedAnchor, offset)
        val w = windowFor(periodType, anchor)
        val t = transactionRepository.getWindowTotals(w.startInclusiveMs, w.endExclusiveMs)
        PeriodTrendPoint(
            periodKey = w.periodKey,
            shortLabel = formatShortLabel(periodType, anchor),
            anchorDate = anchor,
            expenseCents = t.expenseCents,
            isSelected = offset == 0,
        )
    }

    private fun toCategoryShares(
        raw: List<com.expfal.yunayu.domain.model.CategoryExpense>,
        totalExpenseCents: Long,
    ): List<CategoryShare> {
        if (totalExpenseCents <= 0L) return emptyList()
        return raw
            .filter { it.cents > 0L }
            .sortedByDescending { it.cents }
            .map { item ->
                val share = (item.cents * 100.0 / totalExpenseCents).roundToInt().coerceIn(0, 100)
                CategoryShare(
                    tagName = item.tagName ?: "未分类",
                    cents = item.cents,
                    percent = share,
                    tagId = item.tagId,
                )
            }
    }

    private fun elapsedDays(
        periodType: ReportPeriodType,
        anchor: LocalDate,
        today: LocalDate,
    ): Int {
        val currentAnchor = normalizeAnchor(periodType, today)
        return when (periodType) {
            ReportPeriodType.WEEKLY -> if (anchor == currentAnchor) {
                (ChronoUnit.DAYS.between(anchor, today).toInt() + 1).coerceIn(1, 7)
            } else {
                7
            }
            ReportPeriodType.MONTHLY -> if (anchor == currentAnchor) {
                today.dayOfMonth.coerceAtLeast(1)
            } else {
                anchor.lengthOfMonth()
            }
            ReportPeriodType.ANNUAL -> 1
        }
    }

    private fun computeDeltaPercent(current: Long, previous: Long): Int? {
        if (previous <= 0L) return null
        return (((current - previous) * 100.0) / previous).roundToInt()
    }

    private fun normalizeAnchor(periodType: ReportPeriodType, date: LocalDate): LocalDate =
        when (periodType) {
            ReportPeriodType.WEEKLY -> date.with(DayOfWeek.MONDAY)
            ReportPeriodType.MONTHLY -> date.withDayOfMonth(1)
            ReportPeriodType.ANNUAL -> date.withDayOfYear(1)
        }

    private fun stepAnchor(periodType: ReportPeriodType, anchor: LocalDate, delta: Int): LocalDate =
        when (periodType) {
            ReportPeriodType.WEEKLY -> anchor.plusWeeks(delta.toLong())
            ReportPeriodType.MONTHLY -> anchor.plusMonths(delta.toLong())
            ReportPeriodType.ANNUAL -> anchor.plusYears(delta.toLong())
        }

    private fun windowFor(periodType: ReportPeriodType, anchor: LocalDate): TimeWindow =
        when (periodType) {
            ReportPeriodType.WEEKLY -> TimeWindows.weekWindow(anchor)
            ReportPeriodType.MONTHLY -> TimeWindows.monthWindow(anchor)
            ReportPeriodType.ANNUAL -> TimeWindows.yearWindow(anchor.year)
        }

    private fun formatLabel(
        periodType: ReportPeriodType,
        anchor: LocalDate,
        currentAnchor: LocalDate,
    ): String = when (periodType) {
        ReportPeriodType.WEEKLY -> when (anchor) {
            currentAnchor -> "本周"
            currentAnchor.minusWeeks(1) -> "上周"
            else -> {
                val end = anchor.plusDays(6)
                "${anchor.monthValue}/${anchor.dayOfMonth}–${end.monthValue}/${end.dayOfMonth}"
            }
        }
        ReportPeriodType.MONTHLY -> if (anchor == currentAnchor) {
            "本月"
        } else if (anchor.year == currentAnchor.year) {
            "${anchor.monthValue} 月"
        } else {
            "${anchor.year} 年 ${anchor.monthValue} 月"
        }
        ReportPeriodType.ANNUAL -> "${anchor.year} 年"
    }

    private fun formatShortLabel(periodType: ReportPeriodType, anchor: LocalDate): String =
        when (periodType) {
            ReportPeriodType.WEEKLY -> "${anchor.monthValue}/${anchor.dayOfMonth}"
            ReportPeriodType.MONTHLY -> "${anchor.monthValue}月"
            ReportPeriodType.ANNUAL -> "${anchor.year}"
        }

    companion object {
        const val TREND_LENGTH = 6
        const val TOP_EXPENSE_LIMIT = 3
    }
}
