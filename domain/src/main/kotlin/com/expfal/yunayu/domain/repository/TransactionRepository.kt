package com.expfal.yunayu.domain.repository

import com.expfal.yunayu.domain.model.AccountFilter
import com.expfal.yunayu.domain.model.BudgetTotals
import com.expfal.yunayu.domain.model.CategoryExpense
import com.expfal.yunayu.domain.model.RecentTransaction
import com.expfal.yunayu.domain.model.Transaction
import com.expfal.yunayu.domain.model.TransactionType
import com.expfal.yunayu.domain.model.WindowTotals
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf

/** 交易仓储接口，由 :data 模块实现。 */
interface TransactionRepository {

    /** 新增一笔交易，返回其主键。 */
    suspend fun add(transaction: Transaction): Long

    /** 删除一笔交易（按主键）。 */
    suspend fun delete(transactionId: Long)

    /** 按主键一次性查询交易；不存在返回 `null`。 */
    suspend fun getById(id: Long): Transaction?

    /**
     * 更新一笔交易（按主键整行覆盖金额 / 类型 / 备注 / 标签 / 账户 / 发生时间），
     * 保留原 `createdAt`（编辑不改变创建时间）。
     */
    suspend fun updateTransaction(transaction: Transaction)

    /**
     * 观察时间窗内的支出总额（分）：`[startInclusiveMs, endExclusiveMs)`，仅统计支出，
     * 无匹配交易时发射 `0`。
     */
    fun observeExpenseSumBetween(startInclusiveMs: Long, endExclusiveMs: Long): Flow<Long>

    /**
     * 观察时间窗内收入总额（分）：`[startInclusiveMs, endExclusiveMs)`，排除标签名为
     * [excludedTagName] 的收入；未挂标签的收入计入。无匹配时发射 `0`。
     */
    fun observeIncomeSumExcludingTagBetween(
        startInclusiveMs: Long,
        endExclusiveMs: Long,
        excludedTagName: String,
    ): Flow<Long>

    /** 预算周已裁剪至当月。周前只计入 [monthStart, weekStart)，不能用整月减去本周。Room 使用单次聚合。 */
    fun observeBudgetTotals(
        monthStart: Long,
        monthEnd: Long,
        weekStart: Long,
        weekEnd: Long,
        excludedTagName: String,
    ): Flow<BudgetTotals> {
        val before = if (monthStart == weekStart) {
            flowOf(0L)
        } else {
            combine(
                observeIncomeSumExcludingTagBetween(monthStart, weekStart, excludedTagName),
                observeExpenseSumBetween(monthStart, weekStart),
            ) { income, expense -> income - expense }
        }
        return combine(
            observeExpenseSumBetween(monthStart, monthEnd),
            observeIncomeSumExcludingTagBetween(monthStart, monthEnd, excludedTagName),
            observeExpenseSumBetween(weekStart, weekEnd),
            observeIncomeSumExcludingTagBetween(weekStart, weekEnd, excludedTagName),
            before,
        ) { spent, income, weekSpent, weekIncome, netBefore ->
            BudgetTotals(spent, income, weekSpent, weekIncome, netBefore)
        }
    }

    /** 观察最近 [limit] 笔交易摘要（含标签名），按发生时间倒序。 */
    fun observeRecent(limit: Int): Flow<List<RecentTransaction>>

    /**
     * 观察持有资金（分）：口径为「期初余额总和 + 累计收入 − 累计支出」（全历史净结余），
     * 转账在账户间守恒、不改变总额；无账户与交易时发射 `0`。
     */
    fun observeHeldCents(): Flow<Long>

    /**
     * 单次查询时间窗内的收支总额（分）：`[startInclusiveMs, endExclusiveMs)`，
     * 无匹配交易时收入与支出均为 `0`。
     */
    suspend fun getWindowTotals(startInclusiveMs: Long, endExclusiveMs: Long): WindowTotals

    /**
     * 单次查询时间窗内的支出按分类聚合（含未分类，`tagName = null`），
     * 按支出金额降序返回；[CategoryExpense.tagId] 在可能时带上标签主键。
     */
    suspend fun getExpenseByCategory(
        startInclusiveMs: Long,
        endExclusiveMs: Long,
    ): List<CategoryExpense>

    /**
     * 单次查询时间窗内的收入按分类聚合（含未分类，`tagName = null`），
     * 按收入金额降序返回；默认返回空列表以兼容精简测试 fake。
     */
    suspend fun getIncomeByCategory(
        startInclusiveMs: Long,
        endExclusiveMs: Long,
    ): List<CategoryExpense> = emptyList()

    /** 时间窗内未分类交易笔数（tag_id IS NULL）。 */
    suspend fun countUncategorizedBetween(startInclusiveMs: Long, endExclusiveMs: Long): Int

    /** 时间窗内最大单笔支出金额（分）；无支出返回 null。 */
    suspend fun getMaxExpenseCentsBetween(startInclusiveMs: Long, endExclusiveMs: Long): Long?

    /**
     * 单次查询时间窗内交易摘要（含标签名与备注），按发生时间倒序；
     * 供报告本地洞察做生活方式启发式。无匹配时返回空列表。
     */
    suspend fun getBetween(
        startInclusiveMs: Long,
        endExclusiveMs: Long,
    ): List<RecentTransaction>

    /**
     * 观察按时间窗、账户、标签集合与备注关键字过滤的交易摘要（含标签名），按发生时间倒序。
     *
     * `accountFilter` 控制账户维度过滤（全部 / 仅未指定 / 指定账户）；`tagIds` 为空表示不按标签过滤；
     * `startInclusiveMs` / `endExclusiveMs` 为 null 表示不设对应边界；`noteKeyword` 为 null 或空白表示不按
     * 备注过滤。备注关键字的通配符（`%`/`_`/`\`）转义由实现层负责。
     * [type] 为 null 表示不按收支类型过滤；[uncategorizedOnly] 为 true 时只返回未挂标签的交易。
     * [limit] 限制返回行数（默认见 [com.expfal.yunayu.domain.util.LedgerListLimits.MANAGE]）。
     */
    fun observeFiltered(
        startInclusiveMs: Long?,
        endExclusiveMs: Long?,
        tagIds: List<Long>,
        noteKeyword: String?,
        accountFilter: AccountFilter,
        limit: Int = com.expfal.yunayu.domain.util.LedgerListLimits.MANAGE,
        type: TransactionType? = null,
        uncategorizedOnly: Boolean = false,
    ): Flow<List<RecentTransaction>>

    /**
     * 观察当前筛选条件下的收支汇总（不受列表分页限制）。
     * 过滤语义与 [observeFiltered] 相同。
     */
    fun observeFilteredTotals(
        startInclusiveMs: Long?,
        endExclusiveMs: Long?,
        tagIds: List<Long>,
        noteKeyword: String?,
        accountFilter: AccountFilter,
        type: TransactionType? = null,
        uncategorizedOnly: Boolean = false,
    ): Flow<WindowTotals> = flowOf(WindowTotals(0L, 0L))

    /** 观察未分类交易数（未挂任何标签），供整理功能入口展示。 */
    fun observeUncategorizedCount(): Flow<Int>

    /** 一次性获取未分类交易摘要（含标签名），按发生时间倒序。 */
    suspend fun getUncategorized(): List<RecentTransaction>

    /**
     * 批量把交易挂到标签：key = tagId、value = 该标签下的交易 id 列表，单事务应用。
     * 空映射为无操作，不做 DAO 调用。
     */
    suspend fun assignTags(assignments: Map<Long, List<Long>>)

    /**
     * 批量修改一组交易的分类标签（传 `null` 表示设为未分类）。
     */
    suspend fun updateTagForIds(transactionIds: List<Long>, tagId: Long?) = Unit

    /**
     * 批量修改一组交易的账户（传 `null` 表示未指定账户）。
     */
    suspend fun updateAccountForIds(transactionIds: List<Long>, accountId: Long?) = Unit

    /**
     * 批量删除一组交易（按主键）。
     */
    suspend fun deleteByIds(transactionIds: List<Long>) = Unit

    /**
     * 一次性获取挂在一组标签下的交易的 `occurredAt` 列表（供标签合并前的报告标脏）。
     *
     * 仅返回发生时刻，不携带交易其它字段；[tagIds] 为空返回空列表。
     */
    suspend fun getOccurredAtsByTagIds(tagIds: List<Long>): List<Long>
}
