package com.expfal.yunayu.domain.report

import com.expfal.yunayu.domain.model.CategoryExpense
import com.expfal.yunayu.domain.model.WindowTotals
import com.expfal.yunayu.domain.report.model.ReportPeriodType
import com.expfal.yunayu.domain.report.model.ReportSeriesSnapshot
import com.expfal.yunayu.domain.repository.TransactionRepository

/**
 * 打开报告详情时现算近 N 期序列 / 环比 / 分类增减（不落库）。
 */
class LoadReportSeriesUseCase(
    private val transactionRepository: TransactionRepository,
) {

    suspend operator fun invoke(
        periodType: ReportPeriodType,
        periodKey: String,
        seriesLength: Int = ReportSeriesCalculator.DEFAULT_SERIES_LENGTH,
    ): ReportSeriesSnapshot = ReportWindowQueries(transactionRepository).series(periodType, periodKey, seriesLength)
}

/** 仅在一次生成或详情加载中复用完全相同的半开窗口，避免跨次读取过期数据。 */
internal class ReportWindowQueries(private val transactions: TransactionRepository) {
    private val sums = mutableMapOf<Pair<Long, Long>, WindowTotals>()
    private val categories = mutableMapOf<Pair<Long, Long>, List<CategoryExpense>>()

    suspend fun totals(start: Long, end: Long): WindowTotals =
        sums.getOrPut(start to end) { transactions.getWindowTotals(start, end) }

    suspend fun expenses(start: Long, end: Long): List<CategoryExpense> =
        categories.getOrPut(start to end) { transactions.getExpenseByCategory(start, end) }

    suspend fun series(
        periodType: ReportPeriodType,
        periodKey: String,
        seriesLength: Int = ReportSeriesCalculator.DEFAULT_SERIES_LENGTH,
    ): ReportSeriesSnapshot {
        if (periodType == ReportPeriodType.ANNUAL) {
            return ReportSeriesCalculator.snapshot(
                points = emptyList(),
                currentCategories = emptyList(),
                previousCategories = emptyList(),
            )
        }
        val windows = ReportSeriesCalculator.recentWindows(periodType, periodKey, seriesLength)
        val points = ReportSeriesCalculator.toPoints(windows, windows.map { totals(it.startInclusiveMs, it.endExclusiveMs) })
        val currentWindow = windows.last()
        val previousWindow = windows.getOrNull(windows.lastIndex - 1)
        val currentCategories = expenses(
            currentWindow.startInclusiveMs,
            currentWindow.endExclusiveMs,
        )
        val previousCategories = if (previousWindow != null) {
            expenses(
                previousWindow.startInclusiveMs,
                previousWindow.endExclusiveMs,
            )
        } else {
            emptyList()
        }
        return ReportSeriesCalculator.snapshot(points, currentCategories, previousCategories)
    }
}
