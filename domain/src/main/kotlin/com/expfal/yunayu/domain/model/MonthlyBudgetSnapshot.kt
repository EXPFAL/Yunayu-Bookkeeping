package com.expfal.yunayu.domain.model

/**
 * 月度预算快照。金额一律以「分」为单位（Long），`remainingDays` 为含今天的剩余天数。
 *
 * 快照由 [com.expfal.yunayu.domain.usecase.MonthlyBudgetEngine] 实时推导，不落库。
 * `weeklyQuotaCents` 是本周（与本月相交段）在周起点冻结的额度；
 * `weeklyRemainingCents` 为本周还可花（额度减去本周本月支出再加本周抵消收入，下限 0）。
 * `budgetOffsetIncomeCents` 为本月「非生活费」收入合计（抬高可花额度的抵消收入）。
 */
data class MonthlyBudgetSnapshot(
    val monthlyBudgetCents: Long,
    val spentCents: Long,
    val remainingCents: Long,
    val remainingDays: Int,
    val weeklyQuotaCents: Long,
    val spentThisWeekCents: Long,
    val weeklyRemainingCents: Long,
    val budgetOffsetIncomeCents: Long = 0L,
)
