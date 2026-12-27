package com.expfal.yunayu.domain.usecase

import com.expfal.yunayu.domain.model.BudgetTotals
import com.expfal.yunayu.domain.model.IncomeTags
import com.expfal.yunayu.domain.model.MonthlyBudgetSnapshot
import com.expfal.yunayu.domain.repository.MonthlyBudgetRepository
import com.expfal.yunayu.domain.repository.TransactionRepository
import com.expfal.yunayu.domain.util.TimeWindows
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * [MonthlyBudgetEngine] 的纯函数实现，仅依赖领域仓储接口，无框架注解。
 *
 * 算法与假设（详见各方法 KDoc）：
 * 1. 「当月」= `today` 所在的自然月，支出/抵消收入窗口为 `[当月 1 日 00:00, 下月 1 日 00:00)`。
 * 2. `spentCents` 取 [TransactionRepository.observeBudgetTotals] 中的月支出（已排除收入）。
 * 3. `budgetOffsetIncomeCents` 为当月收入中标签名不是 [IncomeTags.LIVING_ALLOWANCE_TAG] 的合计。
 * 4. `remainingCents = (月度预算 - 已花费 + 抵消收入).coerceAtLeast(0)`。
 * 5. `remainingDays = 距月末天数 + 1`（含今天），并钳制到至少 `1` 以防除零。
 * 6. 预算周 = 本周 ∩ 本月：`[max(周一, 月1日), min(下周一, 下月1日))`。
 * 7. `weeklyQuotaCents` 按周起点剩余冻结：
 *    `(月预算 - 周前本月支出 + 周前抵消收入) * 本周落在本月天数 / 周起点到月末天数`，整数除法。
 * 8. `weeklyRemainingCents = (weeklyQuotaCents - 本周本月支出 + 本周抵消收入).coerceAtLeast(0)`。
 * 9. 预算未设置时仓储发射 `0`，引擎照常产出快照，由 UI 转译为引导态。
 */
class MonthlyBudgetEngineImpl(
    private val monthlyBudgetRepository: MonthlyBudgetRepository,
    private val transactionRepository: TransactionRepository,
) : MonthlyBudgetEngine {

    /**
     * 观察 `today` 视角下的月度预算快照。
     *
     * 由 [combine]（月度预算流 + 交易聚合流）实时推导。
     */
    override fun observeSnapshot(today: LocalDate): Flow<MonthlyBudgetSnapshot> {
        val monthStart = TimeWindows.monthStartMillis(today)
        val monthEnd = TimeWindows.nextMonthStartMillis(today)
        val weekStart = TimeWindows.budgetWeekStartMillis(today)
        val weekEnd = TimeWindows.budgetWeekEndExclusiveMillis(today)
        val excluded = IncomeTags.LIVING_ALLOWANCE_TAG
        return combine(
            monthlyBudgetRepository.observeMonthlyBudgetCents(),
            transactionRepository.observeBudgetTotals(monthStart, monthEnd, weekStart, weekEnd, excluded),
        ) { budgetCents, totals ->
            buildSnapshot(budgetCents, totals, today)
        }
    }

    override suspend fun getRecentMonthsExpenses(today: LocalDate): List<RecentMonthExpense> {
        val firstOfThisMonth = today.withDayOfMonth(1)
        val prevMonths = listOf(firstOfThisMonth.minusMonths(1), firstOfThisMonth.minusMonths(2))
        val results = prevMonths.mapNotNull { monthDate ->
            val expense = transactionRepository.getWindowTotals(
                TimeWindows.monthStartMillis(monthDate),
                TimeWindows.nextMonthStartMillis(monthDate),
            ).expenseCents
            if (expense > 0L) RecentMonthExpense(monthDate.monthValue, expense) else null
        }
        if (results.isNotEmpty()) return results
        val currentExpense = transactionRepository.getWindowTotals(
            TimeWindows.monthStartMillis(today),
            TimeWindows.nextMonthStartMillis(today),
        ).expenseCents
        return if (currentExpense > 0L) {
            listOf(RecentMonthExpense(today.monthValue, currentExpense))
        } else {
            emptyList()
        }
    }

    /** 由月度预算、当月/本周已花费、当月/本周抵消收入与 `today` 组装快照。 */
    private fun buildSnapshot(
        budgetCents: Long,
        totals: BudgetTotals,
        today: LocalDate,
    ): MonthlyBudgetSnapshot {
        val remainingCents = (budgetCents - totals.spentCents + totals.offsetIncomeCents).coerceAtLeast(0L)
        val remainingDays =
            (ChronoUnit.DAYS.between(today, TimeWindows.monthEnd(today)).toInt() + 1)
                .coerceAtLeast(MIN_REMAINING_DAYS)
        val remainingAtWeekStart = (budgetCents + totals.netBeforeWeekCents).coerceAtLeast(0L)
        val daysFromWeekStart = TimeWindows.daysInMonthFromBudgetWeekStart(today)
        val daysOfWeekInMonth = TimeWindows.daysOfWeekInMonth(today)
        val weeklyQuotaCents = remainingAtWeekStart * daysOfWeekInMonth / daysFromWeekStart
        val weeklyRemainingCents =
            (weeklyQuotaCents - totals.spentThisWeekCents + totals.offsetIncomeThisWeekCents).coerceAtLeast(0L)
        return MonthlyBudgetSnapshot(
            monthlyBudgetCents = budgetCents,
            spentCents = totals.spentCents,
            remainingCents = remainingCents,
            remainingDays = remainingDays,
            weeklyQuotaCents = weeklyQuotaCents,
            spentThisWeekCents = totals.spentThisWeekCents,
            weeklyRemainingCents = weeklyRemainingCents,
            budgetOffsetIncomeCents = totals.offsetIncomeCents,
        )
    }

    private companion object {
        const val MIN_REMAINING_DAYS = 1
    }
}
