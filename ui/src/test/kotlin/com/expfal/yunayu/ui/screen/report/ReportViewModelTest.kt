package com.expfal.yunayu.ui.screen.report

import com.expfal.yunayu.domain.model.AccountFilter
import com.expfal.yunayu.domain.model.CategoryExpense
import com.expfal.yunayu.domain.model.MonthlyBudgetSnapshot
import com.expfal.yunayu.domain.model.RecentTransaction
import com.expfal.yunayu.domain.model.Transaction
import com.expfal.yunayu.domain.model.TransactionType
import com.expfal.yunayu.domain.model.WindowTotals
import com.expfal.yunayu.domain.report.model.ReportPeriodType
import com.expfal.yunayu.domain.repository.TransactionRepository
import com.expfal.yunayu.domain.stats.LoadPeriodStatsUseCase
import com.expfal.yunayu.domain.usecase.MonthlyBudgetEngine
import com.expfal.yunayu.ui.screen.quickadd.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.RegisterExtension
import java.time.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class ReportViewModelTest {

    @JvmField
    @RegisterExtension
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `ensureStarted loads weekly stats and switches to monthly`() = runTest {
        val vm = ReportViewModel(
            loadPeriodStatsUseCase = LoadPeriodStatsUseCase(FakeTxRepo()),
            monthlyBudgetEngine = FakeBudgetEngine(),
        )
        vm.ensureStarted()
        runCurrent()

        assertFalse(vm.uiState.value.loading)
        assertEquals(ReportPeriodType.WEEKLY, vm.uiState.value.periodType)
        assertNotNull(vm.uiState.value.stats)

        vm.selectPeriodType(ReportPeriodType.MONTHLY)
        runCurrent()
        assertEquals(ReportPeriodType.MONTHLY, vm.uiState.value.periodType)
        assertEquals("本月", vm.uiState.value.stats?.label)
    }

    @Test
    fun `stepPeriod steps back and clamps forward at current period`() = runTest {
        val vm = ReportViewModel(
            loadPeriodStatsUseCase = LoadPeriodStatsUseCase(FakeTxRepo()),
            monthlyBudgetEngine = FakeBudgetEngine(),
        )
        vm.ensureStarted()
        runCurrent()

        vm.stepPeriod(-1)
        runCurrent()
        assertEquals("上周", vm.uiState.value.stats?.label)

        vm.stepPeriod(5)
        runCurrent()
        assertEquals("本周", vm.uiState.value.stats?.label)
    }

    @Test
    fun `switches to annual, drills into month, toggles direction and root grouping`() = runTest {
        val vm = ReportViewModel(
            loadPeriodStatsUseCase = LoadPeriodStatsUseCase(FakeTxRepo()),
            monthlyBudgetEngine = FakeBudgetEngine(),
        )
        vm.ensureStarted()
        runCurrent()

        vm.selectPeriodType(ReportPeriodType.ANNUAL)
        runCurrent()
        assertEquals(ReportPeriodType.ANNUAL, vm.uiState.value.periodType)
        assertEquals(12, vm.uiState.value.stats?.trend?.size)

        vm.selectCategoryDirection(TransactionType.INCOME)
        vm.setGroupByRoot(true)
        assertEquals(TransactionType.INCOME, vm.uiState.value.categoryDirection)
        assertEquals(true, vm.uiState.value.groupByRoot)

        vm.openMonth(LocalDate.of(2026, 3, 15))
        runCurrent()
        assertEquals(ReportPeriodType.MONTHLY, vm.uiState.value.periodType)
        assertEquals(LocalDate.of(2026, 3, 1), vm.uiState.value.stats?.anchorDate)
    }

    private class FakeBudgetEngine : MonthlyBudgetEngine {
        override fun observeSnapshot(today: LocalDate): Flow<MonthlyBudgetSnapshot> =
            flowOf(MonthlyBudgetSnapshot(100_000L, 20_000L, 80_000L, 10, 25_000L, 5_000L, 20_000L, 0L))
    }

    private class FakeTxRepo : TransactionRepository {
        override suspend fun add(transaction: Transaction): Long = 0L
        override suspend fun delete(transactionId: Long) = Unit
        override fun observeExpenseSumBetween(startInclusiveMs: Long, endExclusiveMs: Long): Flow<Long> = flowOf(0L)
        override fun observeIncomeSumExcludingTagBetween(
            startInclusiveMs: Long,
            endExclusiveMs: Long,
            excludedTagName: String,
        ): Flow<Long> = flowOf(0L)
        override fun observeRecent(limit: Int): Flow<List<RecentTransaction>> = flowOf(emptyList())
        override fun observeHeldCents(): Flow<Long> = flowOf(0L)
        override suspend fun getWindowTotals(startInclusiveMs: Long, endExclusiveMs: Long): WindowTotals =
            WindowTotals(10_000L, 4_000L)
        override suspend fun getExpenseByCategory(startInclusiveMs: Long, endExclusiveMs: Long): List<CategoryExpense> =
            emptyList()
        override fun observeFiltered(
            startInclusiveMs: Long?,
            endExclusiveMs: Long?,
            tagIds: List<Long>,
            noteKeyword: String?,
            accountFilter: AccountFilter,
            limit: Int,
            type: TransactionType?,
            uncategorizedOnly: Boolean,
        ): Flow<List<RecentTransaction>> = flowOf(emptyList())
        override fun observeUncategorizedCount(): Flow<Int> = flowOf(0)
        override suspend fun getUncategorized(): List<RecentTransaction> = emptyList()
        override suspend fun assignTags(assignments: Map<Long, List<Long>>) = Unit
        override suspend fun getOccurredAtsByTagIds(tagIds: List<Long>): List<Long> = emptyList()
        override suspend fun getById(id: Long): Transaction? = null
        override suspend fun updateTransaction(transaction: Transaction) = Unit
        override suspend fun countUncategorizedBetween(startInclusiveMs: Long, endExclusiveMs: Long): Int = 0
        override suspend fun getMaxExpenseCentsBetween(startInclusiveMs: Long, endExclusiveMs: Long): Long? = null
        override suspend fun getBetween(startInclusiveMs: Long, endExclusiveMs: Long): List<RecentTransaction> =
            emptyList()
    }
}
