package com.expfal.yunayu.domain.usecase

import com.expfal.yunayu.domain.model.MonthlyBudgetSnapshot
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/** 单月实际支出快照（用于预算智能推荐）。 */
data class RecentMonthExpense(
    val month: Int,
    val expenseCents: Long,
)

/**
 * 月度预算引擎接口。
 *
 * 月剩余 = max(月预算 − 当月支出 + 本月抵消收入, 0)；
 * 抵消收入 = 当月收入中标签名不是「生活费」的部分（未挂标签计入）。
 * 周额度在预算周起点冻结：周一剩余（已含周前抵消收入）× 本周落在本月的天数 ÷ 周一到月末天数；
 * 本周还可花 = max(周额度 − 本周∩本月支出 + 本周抵消收入, 0)。额度不落库，由
 * [kotlinx.coroutines.flow.combine]（月度预算 + 当月/本周支出 + 当月/本周抵消收入）实时推导。
 * 引擎只产出数据不产出文案。
 */
interface MonthlyBudgetEngine {

    /** 观察 `today` 视角下的月度预算快照。 */
    fun observeSnapshot(today: LocalDate): Flow<MonthlyBudgetSnapshot>

    /** 查询近两个完整自然月的实际支出（若均无支出则回退当月），供月度预算智能推荐。 */
    suspend fun getRecentMonthsExpenses(today: LocalDate): List<RecentMonthExpense> = emptyList()
}
