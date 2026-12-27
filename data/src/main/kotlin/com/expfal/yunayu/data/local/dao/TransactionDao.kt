package com.expfal.yunayu.data.local.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.expfal.yunayu.data.local.entity.TagEntity
import com.expfal.yunayu.data.local.entity.TransactionEntity
import com.expfal.yunayu.domain.model.BudgetTotals
import kotlinx.coroutines.flow.Flow

/** 交易基础 DAO。 */
@Dao
interface TransactionDao {

    /** 账户筛选模式常量（见 [observeFiltered] / [observeFilteredByTags] 的 `accountMode` 参数）。 */
    companion object {
        /** 全部账户：不设账户过滤条件。 */
        const val ACCOUNT_MODE_ALL = 0

        /** 仅未指定账户：`account_id IS NULL`。 */
        const val ACCOUNT_MODE_UNSPECIFIED = 1

        /** 指定账户：`account_id = accountId`。 */
        const val ACCOUNT_MODE_SPECIFIC = 2
    }

    /** 最近常用标签聚合行：标签实体 + 使用次数。 */
    data class RecentTagRow(
        @Embedded val tag: TagEntity,
        @ColumnInfo(name = "usage_count") val usageCount: Long,
    )

    /** 最近交易行：交易实体 + 左连接标签名/图标与账户名。 */
    data class RecentTransactionRow(
        @Embedded val transaction: TransactionEntity,
        @ColumnInfo(name = "tag_name") val tagName: String?,
        @ColumnInfo(name = "tag_icon") val tagIcon: String?,
        @ColumnInfo(name = "account_name") val accountName: String?,
    )

    /** 时间窗收支聚合行：单次查询的窗口收入 / 支出总额（分）。 */
    data class WindowTotalsRow(
        @ColumnInfo(name = "income_cents") val incomeCents: Long,
        @ColumnInfo(name = "expense_cents") val expenseCents: Long,
    )

    /** 时间窗分类支出聚合行：标签 id（未分类为 null）、标签名与支出总额（分）。 */
    data class CategoryExpenseRow(
        @ColumnInfo(name = "tag_id") val tagId: Long?,
        @ColumnInfo(name = "tag_name") val tagName: String?,
        @ColumnInfo(name = "cents") val cents: Long,
    )

    /** 按账户聚合的持有资金行：账户 id（null=未指定）、账户名（null=未指定）与净结余（分）。 */
    data class HeldByAccountRow(
        @ColumnInfo(name = "account_id") val accountId: Long?,
        @ColumnInfo(name = "account_name") val accountName: String?,
        @ColumnInfo(name = "balance_cents") val balanceCents: Long,
    )

    /** 按标签聚合的交易计数行。 */
    data class TagTransactionCountRow(
        @ColumnInfo(name = "tag_id") val tagId: Long,
        @ColumnInfo(name = "cnt") val cnt: Int,
    )

    @Insert
    suspend fun insert(transaction: TransactionEntity): Long

    @Insert
    suspend fun insertAll(transactions: List<TransactionEntity>): List<Long>

    /** 一次性获取全部交易（备份导出）。 */
    @Query("SELECT * FROM transactions ORDER BY id ASC")
    suspend fun getAll(): List<TransactionEntity>

    /** 清空交易表（备份导入前使用）。 */
    @Query("DELETE FROM transactions")
    suspend fun deleteAll()

    @Update
    suspend fun update(entity: TransactionEntity)

    @Delete
    suspend fun delete(transaction: TransactionEntity)

    /** 按主键删除一笔交易。 */
    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteById(id: Long)

    /** 按主键一次性查询交易；不存在返回 `null`。 */
    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun getById(id: Long): TransactionEntity?

    /** 观察全部交易，按发生时间倒序。 */
    @Query("SELECT * FROM transactions ORDER BY occurred_at DESC")
    fun observeAll(): Flow<List<TransactionEntity>>

    /** 观察挂在指定学业标签下的交易，按发生时间倒序。 */
    @Query("SELECT * FROM transactions WHERE tag_id = :tagId ORDER BY occurred_at DESC")
    fun observeByTag(tagId: Long): Flow<List<TransactionEntity>>

    /**
     * 统计起始时间之后、指定收支类型下各标签的使用频次，按频次降序、最近使用时间降序返回前 [limit] 个。
     * [type] 为收支方向过滤（参数绑定），复用 `(occurred_at, type)` 复合索引。
     */
    @Query(
        "SELECT tags.*, COUNT(transactions.id) AS usage_count " +
            "FROM transactions INNER JOIN tags ON tags.id = transactions.tag_id " +
            "WHERE transactions.occurred_at >= :sinceEpochMillis " +
            "AND transactions.type = :type " +
            "GROUP BY tags.id " +
            "ORDER BY usage_count DESC, MAX(transactions.occurred_at) DESC " +
            "LIMIT :limit",
    )
    suspend fun getRecentFrequentTags(sinceEpochMillis: Long, type: String, limit: Int): List<RecentTagRow>

    /** 观察时间窗内的支出总额（分），无匹配行时返回 0。 */
    @Query(
        "SELECT COALESCE(SUM(amount_cents), 0) FROM transactions " +
            "WHERE occurred_at >= :startInclusiveMs AND occurred_at < :endExclusiveMs " +
            "AND type = 'EXPENSE'",
    )
    fun observeExpenseSumBetween(startInclusiveMs: Long, endExclusiveMs: Long): Flow<Long>

    /**
     * 观察时间窗内收入总额（分），排除标签名为 [excludedTagName] 的收入；
     * 未挂标签的收入计入。无匹配行时返回 0。
     */
    @Query(
        "SELECT COALESCE(SUM(t.amount_cents), 0) FROM transactions t " +
            "LEFT JOIN tags tag ON tag.id = t.tag_id " +
            "WHERE t.occurred_at >= :startInclusiveMs AND t.occurred_at < :endExclusiveMs " +
            "AND t.type = 'INCOME' " +
            "AND (tag.name IS NULL OR tag.name != :excludedTagName)",
    )
    fun observeIncomeSumExcludingTagBetween(
        startInclusiveMs: Long,
        endExclusiveMs: Long,
        excludedTagName: String,
    ): Flow<Long>

    /** 单次按月扫描，同时计算月、周和周前净额，避免多路 Flow 在同一次记账后拼出新旧混合值。 */
    @Query(
        """
        SELECT COALESCE(SUM(expense), 0) AS spentCents,
               COALESCE(SUM(income), 0) AS offsetIncomeCents,
               COALESCE(SUM(CASE WHEN inWeek THEN expense ELSE 0 END), 0) AS spentThisWeekCents,
               COALESCE(SUM(CASE WHEN inWeek THEN income ELSE 0 END), 0) AS offsetIncomeThisWeekCents,
               COALESCE(SUM(CASE WHEN beforeWeek THEN income - expense ELSE 0 END), 0) AS netBeforeWeekCents
        FROM (
            SELECT t.occurred_at < :weekStart AS beforeWeek,
                   t.occurred_at >= :weekStart AND t.occurred_at < :weekEnd AS inWeek,
                   CASE WHEN t.type = 'EXPENSE' THEN t.amount_cents ELSE 0 END AS expense,
                   CASE WHEN t.type = 'INCOME' AND (tag.name IS NULL OR tag.name != :excludedTagName)
                        THEN t.amount_cents ELSE 0 END AS income
            FROM transactions t LEFT JOIN tags tag ON tag.id = t.tag_id
            WHERE t.occurred_at >= :monthStart AND t.occurred_at < :monthEnd
        )
        """,
    )
    fun observeBudgetTotals(
        monthStart: Long,
        monthEnd: Long,
        weekStart: Long,
        weekEnd: Long,
        excludedTagName: String,
    ): Flow<BudgetTotals>

    /** 观察持有资金（分）= 累计收入 − 累计支出（全历史），无交易时返回 0。 */
    @Query(
        "SELECT COALESCE(SUM(CASE WHEN type = 'INCOME' THEN amount_cents ELSE -amount_cents END), 0) " +
            "FROM transactions",
    )
    fun observeHeldCents(): Flow<Long>

    /** 单次查询时间窗内收入 / 支出总额（分），无匹配行时两项均为 0。 */
    @Query(
        "SELECT " +
            "COALESCE(SUM(CASE WHEN type = 'INCOME' THEN amount_cents ELSE 0 END), 0) AS income_cents, " +
            "COALESCE(SUM(CASE WHEN type = 'EXPENSE' THEN amount_cents ELSE 0 END), 0) AS expense_cents " +
            "FROM transactions " +
            "WHERE occurred_at >= :startInclusiveMs AND occurred_at < :endExclusiveMs",
    )
    suspend fun getWindowTotals(startInclusiveMs: Long, endExclusiveMs: Long): WindowTotalsRow

    /** 单次查询时间窗内支出按标签分组（未分类归入 null），按金额降序。 */
    @Query(
        "SELECT t.tag_id AS tag_id, tag.name AS tag_name, SUM(t.amount_cents) AS cents " +
            "FROM transactions t LEFT JOIN tags tag ON tag.id = t.tag_id " +
            "WHERE t.type = 'EXPENSE' " +
            "AND t.occurred_at >= :startInclusiveMs AND t.occurred_at < :endExclusiveMs " +
            "GROUP BY t.tag_id ORDER BY cents DESC",
    )
    suspend fun getExpenseByCategory(
        startInclusiveMs: Long,
        endExclusiveMs: Long,
    ): List<CategoryExpenseRow>

    /** 单次查询时间窗内收入按标签分组（未分类归入 null），按金额降序。 */
    @Query(
        "SELECT t.tag_id AS tag_id, tag.name AS tag_name, SUM(t.amount_cents) AS cents " +
            "FROM transactions t LEFT JOIN tags tag ON tag.id = t.tag_id " +
            "WHERE t.type = 'INCOME' " +
            "AND t.occurred_at >= :startInclusiveMs AND t.occurred_at < :endExclusiveMs " +
            "GROUP BY t.tag_id ORDER BY cents DESC",
    )
    suspend fun getIncomeByCategory(
        startInclusiveMs: Long,
        endExclusiveMs: Long,
    ): List<CategoryExpenseRow>

    /** 统计时间窗内未分类交易笔数（`tag_id IS NULL`）。 */
    @Query(
        "SELECT COUNT(*) FROM transactions " +
            "WHERE tag_id IS NULL " +
            "AND occurred_at >= :startInclusiveMs AND occurred_at < :endExclusiveMs",
    )
    suspend fun countUncategorizedBetween(startInclusiveMs: Long, endExclusiveMs: Long): Int

    /** 时间窗内最大单笔支出（分）；无支出行时返回 null。 */
    @Query(
        "SELECT MAX(amount_cents) FROM transactions " +
            "WHERE type = 'EXPENSE' " +
            "AND occurred_at >= :startInclusiveMs AND occurred_at < :endExclusiveMs",
    )
    suspend fun getMaxExpenseCentsBetween(startInclusiveMs: Long, endExclusiveMs: Long): Long?

    /**
     * 时间窗内交易摘要（含标签名、图标与账户名），按发生时间倒序；
     * 供报告本地洞察做生活方式启发式。
     */
    @Query(
        "SELECT t.*, tag.name AS tag_name, tag.icon AS tag_icon, acc.name AS account_name " +
            "FROM transactions t LEFT JOIN tags tag ON tag.id = t.tag_id " +
            "LEFT JOIN accounts acc ON acc.id = t.account_id " +
            "WHERE t.occurred_at >= :startInclusiveMs AND t.occurred_at < :endExclusiveMs " +
            "ORDER BY t.occurred_at DESC, t.id DESC",
    )
    suspend fun getBetween(
        startInclusiveMs: Long,
        endExclusiveMs: Long,
    ): List<RecentTransactionRow>

    /** 观察最近 [limit] 笔交易（含标签名、图标与账户名），按发生时间倒序。 */
    @Query(
        "SELECT t.*, tag.name AS tag_name, tag.icon AS tag_icon, acc.name AS account_name " +
            "FROM transactions t LEFT JOIN tags tag ON tag.id = t.tag_id " +
            "LEFT JOIN accounts acc ON acc.id = t.account_id " +
            "ORDER BY t.occurred_at DESC, t.id DESC LIMIT :limit",
    )
    fun observeRecent(limit: Int): Flow<List<RecentTransactionRow>>

    /**
     * 观察满足时间窗、账户、备注关键字过滤的交易（含标签名、图标与账户名，不做标签过滤），按发生时间倒序。
     * 时间参数为 null 表示不设对应边界；关键字为 null 表示不按备注过滤；`accountMode` 语义见 companion。
     */
    @Query(
        "SELECT t.*, tag.name AS tag_name, tag.icon AS tag_icon, acc.name AS account_name " +
            "FROM transactions t LEFT JOIN tags tag ON tag.id = t.tag_id " +
            "LEFT JOIN accounts acc ON acc.id = t.account_id " +
            "WHERE (:startInclusiveMs IS NULL OR t.occurred_at >= :startInclusiveMs) " +
            "AND (:endExclusiveMs IS NULL OR t.occurred_at < :endExclusiveMs) " +
            "AND (:noteKeyword IS NULL OR t.note LIKE '%' || :noteKeyword || '%' ESCAPE '\\') " +
            "AND (:accountMode = 0 OR (:accountMode = 1 AND t.account_id IS NULL) " +
            "OR (:accountMode = 2 AND t.account_id = :accountId)) " +
            "AND (:type IS NULL OR t.type = :type) " +
            "AND (:uncategorizedOnly = 0 OR t.tag_id IS NULL) " +
            "ORDER BY t.occurred_at DESC, t.id DESC LIMIT :limit",
    )
    fun observeFiltered(
        startInclusiveMs: Long?,
        endExclusiveMs: Long?,
        noteKeyword: String?,
        accountMode: Int,
        accountId: Long?,
        type: String?,
        uncategorizedOnly: Int,
        limit: Int,
    ): Flow<List<RecentTransactionRow>>

    /**
     * 观察满足时间窗、账户、备注关键字与标签集合过滤的交易（含标签名、图标与账户名），按发生时间倒序。
     * 时间参数为 null 表示不设对应边界；关键字为 null 表示不按备注过滤；`accountMode` 语义见 companion。
     */
    @Query(
        "SELECT t.*, tag.name AS tag_name, tag.icon AS tag_icon, acc.name AS account_name " +
            "FROM transactions t LEFT JOIN tags tag ON tag.id = t.tag_id " +
            "LEFT JOIN accounts acc ON acc.id = t.account_id " +
            "WHERE (:startInclusiveMs IS NULL OR t.occurred_at >= :startInclusiveMs) " +
            "AND (:endExclusiveMs IS NULL OR t.occurred_at < :endExclusiveMs) " +
            "AND (:noteKeyword IS NULL OR t.note LIKE '%' || :noteKeyword || '%' ESCAPE '\\') " +
            "AND (:accountMode = 0 OR (:accountMode = 1 AND t.account_id IS NULL) " +
            "OR (:accountMode = 2 AND t.account_id = :accountId)) " +
            "AND t.tag_id IN (:tagIds) " +
            "AND (:type IS NULL OR t.type = :type) " +
            "ORDER BY t.occurred_at DESC, t.id DESC LIMIT :limit",
    )
    fun observeFilteredByTags(
        startInclusiveMs: Long?,
        endExclusiveMs: Long?,
        noteKeyword: String?,
        tagIds: List<Long>,
        accountMode: Int,
        accountId: Long?,
        type: String?,
        limit: Int,
    ): Flow<List<RecentTransactionRow>>

    /** 当前筛选条件下的收支汇总（不受列表分页限制）。 */
    @Query(
        "SELECT " +
            "COALESCE(SUM(CASE WHEN t.type = 'INCOME' THEN t.amount_cents ELSE 0 END), 0) AS income_cents, " +
            "COALESCE(SUM(CASE WHEN t.type = 'EXPENSE' THEN t.amount_cents ELSE 0 END), 0) AS expense_cents " +
            "FROM transactions t " +
            "WHERE (:startInclusiveMs IS NULL OR t.occurred_at >= :startInclusiveMs) " +
            "AND (:endExclusiveMs IS NULL OR t.occurred_at < :endExclusiveMs) " +
            "AND (:noteKeyword IS NULL OR t.note LIKE '%' || :noteKeyword || '%' ESCAPE '\\') " +
            "AND (:accountMode = 0 OR (:accountMode = 1 AND t.account_id IS NULL) " +
            "OR (:accountMode = 2 AND t.account_id = :accountId)) " +
            "AND (:type IS NULL OR t.type = :type) " +
            "AND (:uncategorizedOnly = 0 OR t.tag_id IS NULL)",
    )
    fun observeFilteredTotals(
        startInclusiveMs: Long?,
        endExclusiveMs: Long?,
        noteKeyword: String?,
        accountMode: Int,
        accountId: Long?,
        type: String?,
        uncategorizedOnly: Int,
    ): Flow<WindowTotalsRow>

    /** 标签多选筛选下的收支汇总（不受列表分页限制）。 */
    @Query(
        "SELECT " +
            "COALESCE(SUM(CASE WHEN t.type = 'INCOME' THEN t.amount_cents ELSE 0 END), 0) AS income_cents, " +
            "COALESCE(SUM(CASE WHEN t.type = 'EXPENSE' THEN t.amount_cents ELSE 0 END), 0) AS expense_cents " +
            "FROM transactions t " +
            "WHERE (:startInclusiveMs IS NULL OR t.occurred_at >= :startInclusiveMs) " +
            "AND (:endExclusiveMs IS NULL OR t.occurred_at < :endExclusiveMs) " +
            "AND (:noteKeyword IS NULL OR t.note LIKE '%' || :noteKeyword || '%' ESCAPE '\\') " +
            "AND (:accountMode = 0 OR (:accountMode = 1 AND t.account_id IS NULL) " +
            "OR (:accountMode = 2 AND t.account_id = :accountId)) " +
            "AND t.tag_id IN (:tagIds) " +
            "AND (:type IS NULL OR t.type = :type)",
    )
    fun observeFilteredTotalsByTags(
        startInclusiveMs: Long?,
        endExclusiveMs: Long?,
        noteKeyword: String?,
        tagIds: List<Long>,
        accountMode: Int,
        accountId: Long?,
        type: String?,
    ): Flow<WindowTotalsRow>

    /** 统计挂在一组标签下的交易数（删除影响面提示）。 */
    @Query("SELECT COUNT(*) FROM transactions WHERE tag_id IN (:tagIds)")
    suspend fun countByTagIds(tagIds: List<Long>): Int

    /** 按标签分组统计交易数（合并候选等批量场景）；无交易的 tagId 不出现。 */
    @Query(
        "SELECT tag_id AS tag_id, COUNT(*) AS cnt FROM transactions " +
            "WHERE tag_id IN (:tagIds) GROUP BY tag_id",
    )
    suspend fun countGroupedByTagIds(tagIds: List<Long>): List<TagTransactionCountRow>

    /** 观察未分类交易数（未挂任何标签），供整理功能入口角标展示。 */
    @Query("SELECT COUNT(*) FROM transactions WHERE tag_id IS NULL")
    fun observeUncategorizedCount(): Flow<Int>

    /** 一次性获取未分类交易快照（含标签名、图标与账户名，未分类恒为 null），按发生时间倒序。 */
    @Query(
        "SELECT t.*, tag.name AS tag_name, tag.icon AS tag_icon, acc.name AS account_name " +
            "FROM transactions t LEFT JOIN tags tag ON tag.id = t.tag_id " +
            "LEFT JOIN accounts acc ON acc.id = t.account_id " +
            "WHERE t.tag_id IS NULL " +
            "ORDER BY t.occurred_at DESC, t.id DESC",
    )
    suspend fun getUncategorizedSnapshot(): List<RecentTransactionRow>

    /** 把一组交易批量挂到指定标签。 */
    @Query("UPDATE transactions SET tag_id = :tagId WHERE id IN (:ids)")
    suspend fun updateTagIds(ids: List<Long>, tagId: Long)

    /**
     * 单事务批量应用标签赋值：key = tagId、value = 该标签下待挂载的交易 id 列表。
     *
     * 逐组调用 [updateTagIds]，空列表跳过；整体在一个数据库事务内生效，任一组失败整体回滚。
     */
    @Transaction
    suspend fun applyTagAssignments(assignments: Map<Long, List<Long>>) {
        assignments.forEach { (tagId, ids) ->
            if (ids.isNotEmpty()) updateTagIds(ids, tagId)
        }
    }

    /** 把一组源标签下的交易批量迁移到目标标签（参数绑定），返回受影响行数。 */
    @Query("UPDATE transactions SET tag_id = :targetTagId WHERE tag_id IN (:sourceTagIds)")
    suspend fun updateTagIdByTagIds(sourceTagIds: List<Long>, targetTagId: Long): Int

    /** 把一组交易批量挂到指定标签（支持设为 null 未分类）。 */
    @Query("UPDATE transactions SET tag_id = :tagId WHERE id IN (:ids)")
    suspend fun updateTagIdNullable(ids: List<Long>, tagId: Long?)

    /** 分批单事务批量修改标签，规避 SQLite 999 绑定参数上限。 */
    @Transaction
    suspend fun updateTagIdChunked(ids: List<Long>, tagId: Long?) {
        ids.chunked(900).forEach { updateTagIdNullable(it, tagId) }
    }

    /** 把一组交易批量修改账户（支持设为 null 未指定账户）。 */
    @Query("UPDATE transactions SET account_id = :accountId WHERE id IN (:ids)")
    suspend fun updateAccountId(ids: List<Long>, accountId: Long?)

    /** 分批单事务批量修改账户。 */
    @Transaction
    suspend fun updateAccountIdChunked(ids: List<Long>, accountId: Long?) {
        ids.chunked(900).forEach { updateAccountId(it, accountId) }
    }

    /** 批量按主键删除一组交易。 */
    @Query("DELETE FROM transactions WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    /** 分批单事务批量删除交易。 */
    @Transaction
    suspend fun deleteByIdsChunked(ids: List<Long>) {
        ids.chunked(900).forEach { deleteByIds(it) }
    }

    /** 一次性获取挂在一组标签下的交易的 `occurred_at` 列表（供合并前报告标脏）。 */
    @Query("SELECT occurred_at FROM transactions WHERE tag_id IN (:tagIds)")
    suspend fun getOccurredAtsByTagIds(tagIds: List<Long>): List<Long>

    /**
     * 观察按账户分组的持有资金（分）：`未指定账户（account_id 为 NULL）` 也作为一组。
     * 各分组净结余求和等于 [observeHeldCents] 的全历史净结余。
     */
    @Query(
        "SELECT t.account_id AS account_id, a.name AS account_name, " +
            "COALESCE(SUM(CASE WHEN t.type = 'INCOME' THEN t.amount_cents ELSE -t.amount_cents END), 0) " +
            "AS balance_cents " +
            "FROM transactions t LEFT JOIN accounts a ON a.id = t.account_id " +
            "GROUP BY t.account_id",
    )
    fun observeBalancesByAccount(): Flow<List<HeldByAccountRow>>

    /** 统计挂在一个账户下的交易数（删除影响面提示）。 */
    @Query("SELECT COUNT(*) FROM transactions WHERE account_id = :accountId")
    suspend fun countByAccountId(accountId: Long): Int
}
