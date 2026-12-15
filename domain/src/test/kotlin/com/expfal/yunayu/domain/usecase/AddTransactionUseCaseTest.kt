package com.expfal.yunayu.domain.usecase

import com.expfal.yunayu.domain.model.AccountFilter
import com.expfal.yunayu.domain.model.CategoryExpense
import com.expfal.yunayu.domain.model.RecentTransaction
import com.expfal.yunayu.domain.model.Transaction
import com.expfal.yunayu.domain.model.TransactionType
import com.expfal.yunayu.domain.model.WindowTotals
import com.expfal.yunayu.domain.nl.model.NlTransactionDraft
import com.expfal.yunayu.domain.report.model.Report
import com.expfal.yunayu.domain.report.model.ReportPeriodType
import com.expfal.yunayu.domain.repository.ReportRepository
import com.expfal.yunayu.domain.repository.TransactionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** [AddTransactionUseCase] 的 JVM 单元测试（手写 fake 仓储 + coroutines-test）。 */
class AddTransactionUseCaseTest {

    @Test
    fun `manual and parsed entries reject nonpositive amounts before any write`() = runTest {
        val repository = FakeTransactionRepository()
        val reports = FakeReportRepository()
        val manual = AddTransactionUseCase(repository, reports)
        val parsed = AddParsedTransactionUseCase(manual)
        for (amount in listOf(0L, -1L)) {
            assertTrue(runCatching { manual(amount, null) }.exceptionOrNull() is IllegalArgumentException)
            val draft = NlTransactionDraft(amountCents = amount, occurredAtEpochMillis = 1L)
            assertTrue(runCatching { parsed(draft) }.exceptionOrNull() is IllegalArgumentException)
        }
        assertTrue(repository.added.isEmpty())
        assertTrue(reports.invalidateCalls.isEmpty())
    }

    @Test
    fun `creates expense transaction`() = runTest {
        val repository = FakeTransactionRepository()
        val useCase = AddTransactionUseCase(repository, FakeReportRepository())

        useCase(amountCents = 1234L, tagId = 7L, occurredAt = 500L)

        assertEquals(TransactionType.EXPENSE, repository.added.single().type)
    }

    @Test
    fun `creates income transaction when type specified`() = runTest {
        val repository = FakeTransactionRepository()
        val useCase = AddTransactionUseCase(repository, FakeReportRepository())

        useCase(amountCents = 500L, tagId = null, occurredAt = 1L, type = TransactionType.INCOME)

        assertEquals(TransactionType.INCOME, repository.added.single().type)
    }

    @Test
    fun `passes amountCents tagId accountId and occurredAt through`() = runTest {
        val repository = FakeTransactionRepository()
        val useCase = AddTransactionUseCase(repository, FakeReportRepository())

        useCase(amountCents = 2500L, tagId = 3L, accountId = 9L, occurredAt = 900L)

        val transaction = repository.added.single()
        assertEquals(2500L, transaction.amountCents)
        assertEquals(3L, transaction.tagId)
        assertEquals(9L, transaction.accountId)
        assertEquals(900L, transaction.occurredAt)
        assertEquals(null, transaction.note)
    }

    @Test
    fun `accountId defaults to null when omitted`() = runTest {
        val repository = FakeTransactionRepository()
        val useCase = AddTransactionUseCase(repository, FakeReportRepository())

        useCase(amountCents = 2500L, tagId = 3L, occurredAt = 900L)

        assertEquals(null, repository.added.single().accountId)
    }

    @Test
    fun `delegates to repository exactly once and returns its result`() = runTest {
        val repository = FakeTransactionRepository().apply { nextId = 42L }
        val useCase = AddTransactionUseCase(repository, FakeReportRepository())

        val id = useCase(amountCents = 100L, tagId = null, occurredAt = 1L)

        assertEquals(42L, id)
        assertEquals(1, repository.added.size)
    }

    @Test
    fun `invalidates reports covering occurredAt after successful add`() = runTest {
        val repository = FakeTransactionRepository().apply { nextId = 1L }
        val reports = FakeReportRepository()
        val useCase = AddTransactionUseCase(repository, reports)

        useCase(amountCents = 100L, tagId = null, occurredAt = 1_700L)

        assertEquals(listOf(1_700L), reports.invalidateCalls)
    }

    /** [TransactionRepository] 手写 fake：记录 add 入参，返回预置主键。 */
    private class FakeTransactionRepository : TransactionRepository {

        val added = mutableListOf<Transaction>()
        var nextId: Long = 0L

        override suspend fun add(transaction: Transaction): Long {
            added += transaction
            return nextId
        }

        override suspend fun delete(transactionId: Long) = Unit

        override fun observeAll(): Flow<List<Transaction>> = flowOf(emptyList())

        override fun observeByTag(tagId: Long): Flow<List<Transaction>> = flowOf(emptyList())

        override fun observeExpenseSumBetween(
            startInclusiveMs: Long,
            endExclusiveMs: Long,
        ): Flow<Long> = flowOf(0L)
        override fun observeIncomeSumExcludingTagBetween(
            startInclusiveMs: Long,
            endExclusiveMs: Long,
            excludedTagName: String,
        ): Flow<Long> = flowOf(0L)

        override fun observeHeldCents(): Flow<Long> = flowOf(0L)

        override suspend fun getWindowTotals(
            startInclusiveMs: Long,
            endExclusiveMs: Long,
        ): WindowTotals = WindowTotals(0L, 0L)

        override suspend fun getExpenseByCategory(
            startInclusiveMs: Long,
            endExclusiveMs: Long,
        ): List<CategoryExpense> = emptyList()

        override fun observeRecent(limit: Int): Flow<List<RecentTransaction>> =
            flowOf(emptyList())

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

        override suspend fun countUncategorizedBetween(startInclusiveMs: Long, endExclusiveMs: Long): Int = 0

        override suspend fun getMaxExpenseCentsBetween(startInclusiveMs: Long, endExclusiveMs: Long): Long? = null

        override suspend fun getBetween(startInclusiveMs: Long, endExclusiveMs: Long): List<RecentTransaction> = emptyList()
    }

    private class FakeReportRepository : ReportRepository {
        val invalidateCalls = mutableListOf<Long>()

        override fun observeByType(type: ReportPeriodType): Flow<List<Report>> = flowOf(emptyList())

        override suspend fun getByKey(periodType: ReportPeriodType, periodKey: String): Report? = null

        override suspend fun upsert(report: Report) = Unit

        override suspend fun invalidateWhereWindowContains(epochMillis: Long) {
            invalidateCalls += epochMillis
        }
    }
}
