package com.expfal.yunayu.domain.report

import com.expfal.yunayu.domain.model.AccountFilter
import com.expfal.yunayu.domain.model.CategoryExpense
import com.expfal.yunayu.domain.model.RecentTransaction
import com.expfal.yunayu.domain.model.Transaction
import com.expfal.yunayu.domain.model.WindowTotals
import com.expfal.yunayu.domain.report.model.LocalInsightKind
import com.expfal.yunayu.domain.report.model.Report
import com.expfal.yunayu.domain.report.model.ReportPeriodType
import com.expfal.yunayu.domain.report.model.ReportStatus
import com.expfal.yunayu.domain.repository.MonthlyBudgetRepository
import com.expfal.yunayu.domain.repository.ReportRepository
import com.expfal.yunayu.domain.repository.TransactionRepository
import com.expfal.yunayu.domain.util.TimeWindows
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** [GenerateReportUseCase] 的 JVM 单元测试（手写 fake 仓储）。 */
class GenerateReportUseCaseTest {

    private val currentTotals = WindowTotals(incomeCents = 5_000L, expenseCents = 3_000L)
    private val prevTotals = WindowTotals(incomeCents = 4_000L, expenseCents = 2_500L)

    @Test
    fun `persists success report with story and null analysis`() = runTest {
        val transactionRepository = FakeTransactionRepository(
            currentTotals = currentTotals,
            prevTotals = prevTotals,
            categoryExpenses = listOf(
                CategoryExpense("餐饮", 1_500L, tagId = 1L),
                CategoryExpense(null, 500L),
            ),
        )
        val reportRepository = FakeReportRepository()
        val useCase = newUseCase(transactionRepository, reportRepository)

        useCase(MONTHLY, "2026-07", 100L, 200L, 0L, 100L)

        val report = reportRepository.upserted.single()
        assertEquals(ReportStatus.SUCCESS, report.status)
        assertNull(report.analysisText)
        assertEquals(5_000L, report.incomeCents)
        assertEquals(3_000L, report.expenseCents)
        assertEquals(4_000L, report.prevIncomeCents)
        assertEquals(2_500L, report.prevExpenseCents)
        assertEquals(listOf("餐饮", null), report.topCategories.map { it.tagName })
        assertEquals(listOf(50, 16), report.topCategories.map { it.percent })
        assertEquals(LocalInsightKind.STORY, report.localInsights.first().kind)
        assertTrue(report.localInsights.any { it.kind != LocalInsightKind.STORY })
        assertTrue(transactionRepository.windowTotalsCalls.size >= 2)
    }

    @Test
    fun `current month queries each totals and category window once per generation`() = runTest {
        val tx = FakeTransactionRepository()
        val generate = newUseCase(tx, FakeReportRepository())
        val month = TimeWindows.monthWindowByKey("2026-07")
        val previous = TimeWindows.previousMonthWindowByKey(month.periodKey)
        repeat(2) {
            generate(
                MONTHLY,
                month.periodKey,
                month.startInclusiveMs,
                month.endExclusiveMs,
                previous.startInclusiveMs,
                previous.endExclusiveMs,
                generatedAtMs = month.startInclusiveMs,
            )
            assertEquals(6, tx.windowTotalsCalls.size)
            assertEquals(6, tx.windowTotalsCalls.distinct().size)
            assertEquals(2, tx.categoryCalls.size)
            assertEquals(2, tx.categoryCalls.distinct().size)
            tx.windowTotalsCalls.clear()
            tx.categoryCalls.clear()
        }
    }

    @Test
    fun `regenerated February uses February spending and completed calendar progress`() = runTest {
        val month = TimeWindows.monthWindowByKey("2026-02")
        val previous = TimeWindows.previousMonthWindowByKey(month.periodKey)
        val details = listOf(month.endExclusiveMs, TimeWindows.weekWindowByKey("2026-W16").startInclusiveMs).map { now ->
            val tx = FakeTransactionRepository(currentTotals = WindowTotals(0L, 90_000L))
            val reports = FakeReportRepository()
            val generate = GenerateReportUseCase(tx, reports, FakeMonthlyBudgetRepository(MutableStateFlow(100_000L)))
            generate(
                MONTHLY,
                month.periodKey,
                month.startInclusiveMs,
                month.endExclusiveMs,
                previous.startInclusiveMs,
                previous.endExclusiveMs,
                generatedAtMs = now,
            )
            assertEquals(6, tx.windowTotalsCalls.size)
            assertTrue(tx.windowTotalsCalls.all { it.second <= month.endExclusiveMs })
            reports.upserted.single().localInsights.single { it.kind == LocalInsightKind.BUDGET }.detail
        }
        assertEquals(details.first(), details.last())
        assertTrue(details.first().contains("按生成时设置的月预算估算"))
        assertTrue(details.first().contains("该月已用 90%"))
        assertTrue(details.first().contains("100%"))
    }

    @Test
    fun `closed weekly report stops monthly spending at Sunday and skips live budget advice`() = runTest {
        val week = TimeWindows.weekWindowByKey("2026-W11")
        val previous = TimeWindows.previousWeekWindowByKey(week.periodKey)
        val start = TimeWindows.monthWindowByKey("2026-03").startInclusiveMs
        val tx = FakeTransactionRepository(
            currentTotals = WindowTotals(0L, 90_000L),
            totalsByWindow = mapOf((start to week.endExclusiveMs) to WindowTotals(0L, 95_000L)),
        )
        val reports = FakeReportRepository()
        val generate = GenerateReportUseCase(tx, reports, FakeMonthlyBudgetRepository(MutableStateFlow(100_000L)))
        generate(
            ReportPeriodType.WEEKLY,
            week.periodKey,
            week.startInclusiveMs,
            week.endExclusiveMs,
            previous.startInclusiveMs,
            previous.endExclusiveMs,
            generatedAtMs = TimeWindows.monthWindowByKey("2026-04").startInclusiveMs,
        )
        assertTrue((start to week.endExclusiveMs) in tx.windowTotalsCalls)
        assertTrue(tx.windowTotalsCalls.all { it.second <= week.endExclusiveMs })
        val insights = reports.upserted.single().localInsights
        assertTrue(insights.single { it.kind == LocalInsightKind.BUDGET }.detail.contains("95%"))
        assertTrue(insights.none { it.title == "放缓非必要支出节奏" })
    }

    @Test
    fun `regenerate reuses existing report id and clears deep-read analysis text`() = runTest {
        val existing = Report(
            id = 42L,
            periodType = MONTHLY,
            periodKey = "2026-07",
            windowStartMs = 100L,
            windowEndMs = 200L,
            incomeCents = 1L,
            expenseCents = 1L,
            topCategories = emptyList(),
            prevIncomeCents = 0L,
            prevExpenseCents = 0L,
            analysisText = "旧分析",
            localInsights = emptyList(),
            status = ReportStatus.STALE,
            generatedAtMs = 1L,
        )
        val reportRepository = FakeReportRepository().apply { seed(existing) }
        val useCase = newUseCase(FakeTransactionRepository(), reportRepository)

        useCase(MONTHLY, "2026-07", 100L, 200L, 0L, 100L)

        val report = reportRepository.upserted.single()
        assertEquals(42L, report.id)
        assertEquals(ReportStatus.SUCCESS, report.status)
        assertNull(report.analysisText)
    }

    @Test
    fun `passes window transactions into local insights for stockpile pattern`() = runTest {
        val txs = listOf(
            RecentTransaction(
                id = 1L,
                amountCents = 20_000L,
                type = com.expfal.yunayu.domain.model.TransactionType.EXPENSE,
                tagName = "餐饮",
                occurredAt = 150L,
                note = "买罐头泡面",
            ),
            RecentTransaction(
                id = 2L,
                amountCents = 5_000L,
                type = com.expfal.yunayu.domain.model.TransactionType.EXPENSE,
                tagName = "餐饮",
                occurredAt = 160L,
                note = "方便面囤货",
            ),
        )
        val transactionRepository = FakeTransactionRepository(
            currentTotals = WindowTotals(0L, 25_000L),
            prevTotals = WindowTotals(0L, 0L),
            categoryExpenses = listOf(CategoryExpense("餐饮", 25_000L, tagId = 1L)),
            windowTransactions = txs,
        )
        val reportRepository = FakeReportRepository()
        val useCase = newUseCase(transactionRepository, reportRepository)

        useCase(MONTHLY, "2026-07", 100L, 200L, 0L, 100L)

        val report = reportRepository.upserted.single()
        assertEquals(listOf(100L to 200L), transactionRepository.getBetweenCalls)
        assertTrue(report.localInsights.any { it.title.contains("囤货") })
    }

    private fun newUseCase(
        tx: TransactionRepository,
        reports: ReportRepository,
    ) = GenerateReportUseCase(tx, reports, FakeMonthlyBudgetRepository())

    private companion object {
        val MONTHLY = ReportPeriodType.MONTHLY
    }

    private class FakeMonthlyBudgetRepository(
        private val budgetFlow: MutableStateFlow<Long> = MutableStateFlow(0L),
    ) : MonthlyBudgetRepository {
        override fun observeMonthlyBudgetCents(): Flow<Long> = budgetFlow
        override suspend fun saveMonthlyBudgetCents(cents: Long) {
            budgetFlow.value = cents
        }
    }

    /** [TransactionRepository] 手写 fake：按调用顺序返回当期 / 上期收支。 */
    private class FakeTransactionRepository(
        private val currentTotals: WindowTotals = WindowTotals(0L, 0L),
        private val prevTotals: WindowTotals = WindowTotals(0L, 0L),
        private val categoryExpenses: List<CategoryExpense> = emptyList(),
        private val windowTransactions: List<RecentTransaction> = emptyList(),
        private val totalsByWindow: Map<Pair<Long, Long>, WindowTotals> = emptyMap(),
    ) : TransactionRepository {

        val windowTotalsCalls = mutableListOf<Pair<Long, Long>>()
        val categoryCalls = mutableListOf<Pair<Long, Long>>()
        val getBetweenCalls = mutableListOf<Pair<Long, Long>>()

        override suspend fun add(transaction: Transaction): Long = 0L

        override suspend fun delete(transactionId: Long) = Unit

        override fun observeAll(): Flow<List<Transaction>> = flowOf(emptyList())

        override fun observeByTag(tagId: Long): Flow<List<Transaction>> = flowOf(emptyList())

        override fun observeExpenseSumBetween(startInclusiveMs: Long, endExclusiveMs: Long): Flow<Long> =
            flowOf(0L)
        override fun observeIncomeSumExcludingTagBetween(
            startInclusiveMs: Long,
            endExclusiveMs: Long,
            excludedTagName: String,
        ): Flow<Long> = flowOf(0L)

        override fun observeHeldCents(): Flow<Long> = flowOf(0L)

        override fun observeRecent(limit: Int): Flow<List<RecentTransaction>> = flowOf(emptyList())

        override fun observeFiltered(
            startInclusiveMs: Long?,
            endExclusiveMs: Long?,
            tagIds: List<Long>,
            noteKeyword: String?,
            accountFilter: AccountFilter,
            limit: Int,
        ): Flow<List<RecentTransaction>> = flowOf(emptyList())

        override fun observeUncategorizedCount(): Flow<Int> = flowOf(0)

        override suspend fun getUncategorized(): List<RecentTransaction> = emptyList()

        override suspend fun assignTags(assignments: Map<Long, List<Long>>) = Unit

        override suspend fun getOccurredAtsByTagIds(tagIds: List<Long>): List<Long> = emptyList()

        override suspend fun getById(id: Long): Transaction? = null

        override suspend fun updateTransaction(transaction: Transaction) = Unit

        override suspend fun getWindowTotals(
            startInclusiveMs: Long,
            endExclusiveMs: Long,
        ): WindowTotals {
            windowTotalsCalls += startInclusiveMs to endExclusiveMs
            return totalsByWindow[startInclusiveMs to endExclusiveMs] ?: when (windowTotalsCalls.size) {
                1 -> currentTotals
                2 -> prevTotals
                else -> WindowTotals(0L, 0L)
            }
        }

        override suspend fun getExpenseByCategory(
            startInclusiveMs: Long,
            endExclusiveMs: Long,
        ): List<CategoryExpense> {
            categoryCalls += startInclusiveMs to endExclusiveMs
            return categoryExpenses
        }

        override suspend fun countUncategorizedBetween(startInclusiveMs: Long, endExclusiveMs: Long): Int = 0

        override suspend fun getMaxExpenseCentsBetween(startInclusiveMs: Long, endExclusiveMs: Long): Long? = null

        override suspend fun getBetween(startInclusiveMs: Long, endExclusiveMs: Long): List<RecentTransaction> {
            getBetweenCalls += startInclusiveMs to endExclusiveMs
            return windowTransactions
        }
    }

    /** [ReportRepository] 手写 fake：按 period 键存取，记录 upsert 入参。 */
    private class FakeReportRepository : ReportRepository {
        val upserted = mutableListOf<Report>()
        private val byKey = mutableMapOf<Pair<ReportPeriodType, String>, Report>()

        fun seed(report: Report) {
            byKey[report.periodType to report.periodKey] = report
        }

        override fun observeByType(type: ReportPeriodType): Flow<List<Report>> = flowOf(emptyList())

        override suspend fun getByKey(periodType: ReportPeriodType, periodKey: String): Report? =
            byKey[periodType to periodKey]

        override suspend fun upsert(report: Report) {
            upserted += report
            byKey[report.periodType to report.periodKey] = report
        }

        override suspend fun invalidateWhereWindowContains(epochMillis: Long) = Unit
    }
}
