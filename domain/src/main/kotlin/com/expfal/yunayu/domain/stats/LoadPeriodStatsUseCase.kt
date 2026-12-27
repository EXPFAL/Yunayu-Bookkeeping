package com.expfal.yunayu.domain.stats

import com.expfal.yunayu.domain.model.CategoryExpense
import com.expfal.yunayu.domain.model.RecentTransaction
import com.expfal.yunayu.domain.model.Tag
import com.expfal.yunayu.domain.model.TransactionType
import com.expfal.yunayu.domain.report.model.CategoryShare
import com.expfal.yunayu.domain.report.model.ReportPeriodType
import com.expfal.yunayu.domain.repository.TagRepository
import com.expfal.yunayu.domain.repository.TransactionRepository
import com.expfal.yunayu.domain.util.TimeWindow
import com.expfal.yunayu.domain.util.TimeWindows
import kotlinx.coroutines.CancellationException
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

/** 趋势图中的一个柱点（周/月为近 6 期，年为 1–12 月）。 */
data class PeriodTrendPoint(
    val periodKey: String,
    val shortLabel: String,
    val anchorDate: LocalDate,
    val expenseCents: Long,
    val isSelected: Boolean,
)

/** 支出按根类（生活 / 学习 / 娱乐 / 社交 / 未分类）聚合后的占比项。 */
data class RootCategoryShare(
    val rootTagId: Long?,
    val rootName: String,
    val cents: Long,
    val percent: Int,
    val leafTagIds: Set<Long>,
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
    val expenseRootCategories: List<RootCategoryShare> = emptyList(),
    val incomeCategories: List<CategoryShare> = emptyList(),
    val topExpenses: List<RecentTransaction>,
)

/**
 * 实时计算指定周、月或年的统计数据：收支总览、趋势、支出大类/细项占比、收入分类占比与本期大额支出。
 */
class LoadPeriodStatsUseCase(
    private val transactionRepository: TransactionRepository,
    private val tagRepository: TagRepository? = null,
) {

    suspend operator fun invoke(
        periodType: ReportPeriodType,
        anchorDate: LocalDate,
        today: LocalDate = LocalDate.now(),
    ): PeriodStats {
        val normalizedAnchor = normalizeAnchor(periodType, anchorDate)
        val currentAnchor = normalizeAnchor(periodType, today)
        val window = windowFor(periodType, normalizedAnchor)
        val prevWindow = windowFor(periodType, stepAnchor(periodType, normalizedAnchor, -1))

        val totals = transactionRepository.getWindowTotals(window.startInclusiveMs, window.endExclusiveMs)
        val prevTotals = transactionRepository.getWindowTotals(prevWindow.startInclusiveMs, prevWindow.endExclusiveMs)
        val rawExpenseCategories = transactionRepository.getExpenseByCategory(window.startInclusiveMs, window.endExclusiveMs)
        val rawIncomeCategories = transactionRepository.getIncomeByCategory(window.startInclusiveMs, window.endExclusiveMs)
        val periodTransactions = transactionRepository.getBetween(window.startInclusiveMs, window.endExclusiveMs)

        val trend = buildTrend(periodType, normalizedAnchor, today)
        val categories = toCategoryShares(rawExpenseCategories, totals.expenseCents)
        val incomeCategories = toCategoryShares(rawIncomeCategories, totals.incomeCents)
        val expenseRootCategories = buildRootCategoryShares(rawExpenseCategories, totals.expenseCents)
        val topLimit = if (periodType == ReportPeriodType.ANNUAL) ANNUAL_TOP_EXPENSE_LIMIT else TOP_EXPENSE_LIMIT
        val topExpenses = periodTransactions
            .filter { it.type == TransactionType.EXPENSE }
            .sortedWith(compareByDescending<RecentTransaction> { it.amountCents }.thenByDescending { it.occurredAt })
            .take(topLimit)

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
            expenseRootCategories = expenseRootCategories,
            incomeCategories = incomeCategories,
            topExpenses = topExpenses,
        )
    }

    private suspend fun buildTrend(
        periodType: ReportPeriodType,
        selectedAnchor: LocalDate,
        today: LocalDate,
    ): List<PeriodTrendPoint> = if (periodType == ReportPeriodType.ANNUAL) {
        val year = selectedAnchor.year
        (1..12).map { month ->
            val anchor = LocalDate.of(year, month, 1)
            val w = TimeWindows.monthWindow(anchor)
            val t = transactionRepository.getWindowTotals(w.startInclusiveMs, w.endExclusiveMs)
            PeriodTrendPoint(
                periodKey = w.periodKey,
                shortLabel = "${month}月",
                anchorDate = anchor,
                expenseCents = t.expenseCents,
                isSelected = year == today.year && month == today.monthValue,
            )
        }
    } else {
        (-(TREND_LENGTH - 1)..0).map { offset ->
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
    }

    private suspend fun buildRootCategoryShares(
        raw: List<CategoryExpense>,
        totalExpenseCents: Long,
    ): List<RootCategoryShare> {
        if (totalExpenseCents <= 0L) return emptyList()
        val positive = raw.filter { it.cents > 0L }
        if (positive.isEmpty()) return emptyList()
        val allTags = runCatching { tagRepository?.getAll().orEmpty() }
            .onFailure { if (it is CancellationException) throw it }
            .getOrDefault(emptyList())
        val tagById = allTags.associateBy { it.id }

        fun resolveRoot(tagId: Long?): Tag? {
            var current = tagId?.let { tagById[it] } ?: return null
            val visited = hashSetOf(current.id)
            while (current.parentId != null) {
                val parent = tagById[current.parentId] ?: break
                if (!visited.add(parent.id)) break
                current = parent
            }
            return current
        }

        val grouped = linkedMapOf<Long?, Pair<String, MutableList<CategoryExpense>>>()
        positive.forEach { item ->
            val root = resolveRoot(item.tagId)
            val key = root?.id
            val name = root?.name ?: "未分类"
            grouped.getOrPut(key) { name to mutableListOf() }.second.add(item)
        }

        return grouped.entries.map { (rootId, entry) ->
            val (name, items) = entry
            val sumCents = items.sumOf { it.cents }
            val percent = (sumCents * 100.0 / totalExpenseCents).roundToInt().coerceIn(0, 100)
            RootCategoryShare(
                rootTagId = rootId,
                rootName = name,
                cents = sumCents,
                percent = percent,
                leafTagIds = items.mapNotNull { it.tagId }.toSet(),
            )
        }.sortedByDescending { it.cents }
    }

    private fun toCategoryShares(
        raw: List<CategoryExpense>,
        totalCents: Long,
    ): List<CategoryShare> {
        if (totalCents <= 0L) return emptyList()
        return raw
            .filter { it.cents > 0L }
            .sortedByDescending { it.cents }
            .map { item ->
                val share = (item.cents * 100.0 / totalCents).roundToInt().coerceIn(0, 100)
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
            ReportPeriodType.ANNUAL -> if (anchor == currentAnchor) {
                today.dayOfYear.coerceAtLeast(1)
            } else {
                anchor.lengthOfYear()
            }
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
        ReportPeriodType.ANNUAL -> if (anchor == currentAnchor) {
            "今年"
        } else {
            "${anchor.year} 年"
        }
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
        const val ANNUAL_TOP_EXPENSE_LIMIT = 5
    }
}
