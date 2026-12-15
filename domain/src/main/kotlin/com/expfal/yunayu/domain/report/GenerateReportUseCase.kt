package com.expfal.yunayu.domain.report

import com.expfal.yunayu.domain.model.CategoryExpense
import com.expfal.yunayu.domain.report.model.CategoryShare
import com.expfal.yunayu.domain.report.model.LocalInsight
import com.expfal.yunayu.domain.report.model.LocalInsightKind
import com.expfal.yunayu.domain.report.model.Report
import com.expfal.yunayu.domain.report.model.ReportPeriodType
import com.expfal.yunayu.domain.report.model.ReportSeriesSnapshot
import com.expfal.yunayu.domain.report.model.ReportStatus
import com.expfal.yunayu.domain.repository.MonthlyBudgetRepository
import com.expfal.yunayu.domain.repository.ReportRepository
import com.expfal.yunayu.domain.repository.TransactionRepository
import com.expfal.yunayu.domain.util.TimeWindows
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.ZoneId

/**
 * 生成一份周期报告的编排用例。
 *
 * 链路：聚合当期/上期 + Top 分类 → 近 N 期序列（供评分）→ 细节洞察 →
 * 建议 / 叙事 → 落库。结构化数据与本地洞察齐全即 [ReportStatus.SUCCESS]。
 * 重生成成功后清空 [Report.analysisText]（旧 AI 深读作废）。
 */
class GenerateReportUseCase(
    private val transactionRepository: TransactionRepository,
    private val reportRepository: ReportRepository,
    private val monthlyBudgetRepository: MonthlyBudgetRepository,
) {

    /**
     * 生成并持久化报告；[prevWindowStartMs]/[prevWindowEndMs] 为环比基期窗口（半开区间）。
     * 返回本次评分使用的趋势，供已打开的详情直接刷新。
     */
    suspend operator fun invoke(
        periodType: ReportPeriodType,
        periodKey: String,
        windowStartMs: Long,
        windowEndMs: Long,
        prevWindowStartMs: Long,
        prevWindowEndMs: Long,
        generatedAtMs: Long = System.currentTimeMillis(),
    ): ReportSeriesSnapshot {
        val queries = ReportWindowQueries(transactionRepository)
        val totals = queries.totals(windowStartMs, windowEndMs)
        val prevTotals = queries.totals(prevWindowStartMs, prevWindowEndMs)
        val topCategories = buildTopCategories(queries.expenses(windowStartMs, windowEndMs), totals.expenseCents)
        val uncategorizedCount =
            transactionRepository.countUncategorizedBetween(windowStartMs, windowEndMs)
        val largeTxn = transactionRepository.getMaxExpenseCentsBetween(windowStartMs, windowEndMs)
        val windowTransactions = transactionRepository.getBetween(windowStartMs, windowEndMs)

        // 进度不能越过报告结束日。已结束的周报按该周最后一天所在月累计，年报不套用月预算。
        val closed = generatedAtMs >= windowEndMs
        val asOf = generatedAtMs.coerceIn(windowStartMs, windowEndMs - 1)
        val budgetDate = Instant.ofEpochMilli(asOf).atZone(ZoneId.systemDefault()).toLocalDate()
        val budgetCents = if (periodType == ReportPeriodType.ANNUAL) {
            0L
        } else {
            monthlyBudgetRepository.observeMonthlyBudgetCents().first()
        }
        val spentInMonth = when {
            budgetCents <= 0L -> 0L
            periodType == ReportPeriodType.MONTHLY -> totals.expenseCents
            else -> queries.totals(
                TimeWindows.monthStartMillis(budgetDate),
                minOf(windowEndMs, TimeWindows.nextMonthStartMillis(budgetDate)),
            ).expenseCents
        }
        val daysInMonth = budgetDate.lengthOfMonth()
        val elapsedDays = budgetDate.dayOfMonth

        val detailInsights = LocalInsightBuilder.build(
            periodType = periodType,
            totals = totals,
            topCategories = topCategories,
            uncategorizedCount = uncategorizedCount,
            budgetCents = budgetCents,
            spentInBudgetMonthCents = spentInMonth,
            elapsedDaysInMonth = elapsedDays,
            daysInMonth = daysInMonth,
            largeTxnCents = largeTxn,
            windowTransactions = windowTransactions,
            periodClosed = closed,
        )

        val series = queries.series(periodType, periodKey)
        val advice = ReportAdviceBuilder.build(
            totals = totals,
            topCategories = topCategories,
            topIncreases = series.topIncreases,
            uncategorizedCount = uncategorizedCount,
            budgetCents = budgetCents,
            spentInBudgetMonthCents = spentInMonth,
            elapsedDaysInMonth = elapsedDays,
            daysInMonth = daysInMonth,
            periodClosed = closed,
        )
        val scored = ReportFactScorer.score(
            totals = totals,
            mom = series.mom,
            points = series.points,
            topCategories = topCategories,
            detailInsights = detailInsights,
            series = series,
        )
        val story = ReportNarrativeBuilder.build(
            totals = totals,
            scoredFacts = scored,
            adviceTitles = advice.map { it.title },
        )
        val localInsights = composeInsights(story, advice, detailInsights)

        val existingId = reportRepository.getByKey(periodType, periodKey)?.id ?: 0L
        reportRepository.upsert(
            Report(
                id = existingId,
                periodType = periodType,
                periodKey = periodKey,
                windowStartMs = windowStartMs,
                windowEndMs = windowEndMs,
                incomeCents = totals.incomeCents,
                expenseCents = totals.expenseCents,
                topCategories = topCategories,
                prevIncomeCents = prevTotals.incomeCents,
                prevExpenseCents = prevTotals.expenseCents,
                localInsights = localInsights,
                analysisText = null,
                status = ReportStatus.SUCCESS,
                generatedAtMs = generatedAtMs,
            ),
        )
        return series
    }

    private fun composeInsights(
        story: LocalInsight,
        advice: List<LocalInsight>,
        detailInsights: List<LocalInsight>,
    ): List<LocalInsight> {
        val details = detailInsights.filter {
            it.kind != LocalInsightKind.STORY && it.kind != LocalInsightKind.ADVICE
        }
        return buildList {
            add(story)
            addAll(advice)
            addAll(details)
        }
    }

    private fun buildTopCategories(
        categories: List<CategoryExpense>,
        expenseCents: Long,
    ): List<CategoryShare> =
        categories
            .take(ReportCategoryLimits.TOP_CATEGORIES)
            .map {
                CategoryShare(
                    tagName = it.tagName,
                    cents = it.cents,
                    percent = if (expenseCents > 0L) {
                        (it.cents * 100 / expenseCents).toInt()
                    } else {
                        0
                    },
                    tagId = it.tagId,
                )
            }
}
