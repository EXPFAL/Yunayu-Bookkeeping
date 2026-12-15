package com.expfal.yunayu.domain.model

/** 同一账本快照中的本月、本周、周前收支。收入不含生活费；周前净额为抵消收入减支出。 */
data class BudgetTotals(
    val spentCents: Long,
    val offsetIncomeCents: Long,
    val spentThisWeekCents: Long,
    val offsetIncomeThisWeekCents: Long,
    val netBeforeWeekCents: Long,
)
