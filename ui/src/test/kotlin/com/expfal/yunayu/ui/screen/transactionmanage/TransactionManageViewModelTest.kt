package com.expfal.yunayu.ui.screen.transactionmanage

import com.expfal.yunayu.domain.model.Account
import com.expfal.yunayu.domain.model.AccountBalance
import com.expfal.yunayu.domain.model.AccountDeleteImpact
import com.expfal.yunayu.domain.model.AccountFilter
import com.expfal.yunayu.domain.model.CategoryExpense
import com.expfal.yunayu.domain.model.RecentTransaction
import com.expfal.yunayu.domain.model.Tag
import com.expfal.yunayu.domain.model.TagDeleteImpact
import com.expfal.yunayu.domain.model.Transaction
import com.expfal.yunayu.domain.model.TransactionType
import com.expfal.yunayu.domain.model.Transfer
import com.expfal.yunayu.domain.model.WindowTotals
import com.expfal.yunayu.domain.repository.AccountRepository
import com.expfal.yunayu.domain.repository.TagRepository
import com.expfal.yunayu.domain.repository.TransactionRepository
import com.expfal.yunayu.domain.repository.TransferRepository
import com.expfal.yunayu.domain.usecase.DeleteTransactionUseCase
import com.expfal.yunayu.domain.usecase.DeleteTransferUseCase
import com.expfal.yunayu.domain.util.LedgerListLimits
import com.expfal.yunayu.domain.util.TimeWindows
import com.expfal.yunayu.ui.screen.quickadd.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.RegisterExtension
import java.time.LocalDate
import java.time.ZoneId

/** [TransactionManageViewModel] 的 JVM 单元测试（手写 fake 仓储 + coroutines-test）。 */
@OptIn(ExperimentalCoroutinesApi::class)
class TransactionManageViewModelTest {

    @JvmField
    @RegisterExtension
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `initial state uses THIS_MONTH with month window and blank keyword normalized to null`() = runTest {
        val txRepo = FakeTransactionRepository()
        val vm = viewModel(txRepo)

        settle()

        assertEquals(TimeFilter.THIS_MONTH, vm.uiState.value.timeRange)
        assertFalse(vm.uiState.value.loading)
        val expectedStart = TimeWindows.monthStartMillis(LocalDate.now())
        assertEquals(
            listOf(FilterArgs(expectedStart, TimeWindows.nextMonthStartMillis(LocalDate.now()), emptyList(), null, AccountFilter.All)),
            txRepo.observeFilteredCalls,
        )
    }

    @Test
    fun `last 7 days maps start to today minus six days`() = runTest {
        val txRepo = FakeTransactionRepository()
        val vm = viewModel(txRepo)
        settle()

        vm.selectTimeRange(TimeFilter.LAST_7_DAYS)
        runCurrent()

        val call = txRepo.observeFilteredCalls.last()
        assertEquals(TimeWindows.lastNDaysStartMillis(LocalDate.now(), 7), call.startInclusiveMs)
        val tomorrow = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        assertEquals(tomorrow, call.endExclusiveMs)
    }

    @Test
    fun `this month maps start to month start`() = runTest {
        val txRepo = FakeTransactionRepository()
        val vm = viewModel(txRepo)
        settle()

        vm.selectTimeRange(TimeFilter.THIS_MONTH)
        runCurrent()

        val call = txRepo.observeFilteredCalls.last()
        assertEquals(TimeWindows.monthStartMillis(LocalDate.now()), call.startInclusiveMs)
        assertEquals(TimeWindows.nextMonthStartMillis(LocalDate.now()), call.endExclusiveMs)
    }

    @Test
    fun `load more exposes older rows and changing filters resets the limit`() = runTest {
        val repo = FakeTransactionRepository()
        val page = LedgerListLimits.MANAGE
        repo.filteredFlow.value = List(page + 1) { recent(it.toLong()) }
        val vm = viewModel(repo)
        settle()
        assertEquals(page, vm.uiState.value.transactions.size)
        assertTrue(vm.uiState.value.hasMore)
        vm.loadMore()
        runCurrent()
        assertEquals(page + 1, vm.uiState.value.transactions.size)
        assertFalse(vm.uiState.value.hasMore)
        vm.selectTimeRange(TimeFilter.ALL)
        runCurrent()
        assertEquals(listOf(page + 1, 2 * page + 1, page + 1), repo.limits)
        assertTrue(vm.uiState.value.hasMore)
    }

    @Test
    fun `type filter and totals propagate to state and repository`() = runTest {
        val txRepo = FakeTransactionRepository().apply {
            totalsFlow = flowOf(WindowTotals(incomeCents = 50_000L, expenseCents = 12_300L))
        }
        val vm = viewModel(txRepo)
        settle()

        assertEquals(WindowTotals(50_000L, 12_300L), vm.uiState.value.filterTotals)

        vm.selectTypeFilter(TransactionType.EXPENSE)
        runCurrent()
        assertEquals(TransactionType.EXPENSE, txRepo.observeFilteredCalls.last().type)

        vm.selectTypeFilter(TransactionType.INCOME)
        runCurrent()
        assertEquals(TransactionType.INCOME, txRepo.observeFilteredCalls.last().type)

        vm.selectTypeFilter(null)
        runCurrent()
        assertNull(txRepo.observeFilteredCalls.last().type)
    }

    @Test
    fun `uncategorized filter is mutually exclusive with selected tags`() = runTest {
        val txRepo = FakeTransactionRepository()
        val vm = viewModel(txRepo)
        settle()

        vm.toggleTagSelection(7L)
        runCurrent()
        assertEquals(setOf(7L), vm.uiState.value.selectedTagIds)
        assertFalse(vm.uiState.value.uncategorizedOnly)

        vm.toggleUncategorizedOnly()
        runCurrent()
        assertTrue(vm.uiState.value.uncategorizedOnly)
        assertTrue(vm.uiState.value.selectedTagIds.isEmpty())
        assertTrue(txRepo.observeFilteredCalls.last().uncategorizedOnly)
        assertEquals(emptyList<Long>(), txRepo.observeFilteredCalls.last().tagIds)

        vm.toggleTagSelection(9L)
        runCurrent()
        assertFalse(vm.uiState.value.uncategorizedOnly)
        assertEquals(setOf(9L), vm.uiState.value.selectedTagIds)
        assertFalse(txRepo.observeFilteredCalls.last().uncategorizedOnly)
    }

    @Test
    fun `applyCustomDateRange normalizes swapped dates and preserves current tab`() = runTest {
        val txRepo = FakeTransactionRepository()
        val vm = viewModel(txRepo)
        settle()

        vm.selectTab(ManageTab.TRANSFERS)
        runCurrent()

        val start = LocalDate.of(2026, 12, 10)
        val end = LocalDate.of(2026, 12, 20)
        vm.applyCustomDateRange(end, start)
        runCurrent()

        val zone = ZoneId.systemDefault()
        assertEquals(ManageTab.TRANSFERS, vm.uiState.value.tab)
        assertEquals(TimeFilter.CUSTOM, vm.uiState.value.timeRange)
        assertEquals(
            start.atStartOfDay(zone).toInstant().toEpochMilli() to
                end.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(),
            vm.uiState.value.customWindow,
        )
    }

    @Test
    fun `transfer tab stops transaction query and account rename does not restart transfer query`() = runTest {
        val repo = FakeTransactionRepository()
        val accounts = FakeAccountRepository()
        val transfers = FakeTransferRepository()
        transfers.transfersFlow.value = List(LedgerListLimits.MANAGE + 1) { transfer(it.toLong(), 7L, 8L) }
        val vm = viewModel(repo, accountRepo = accounts, transferRepo = transfers)
        settle()
        vm.selectTab(ManageTab.TRANSFERS)
        runCurrent()
        assertEquals(0, repo.filteredFlow.subscriptionCount.value)
        assertEquals(1, accounts.accountsFlow.subscriptionCount.value)
        assertTrue(vm.uiState.value.hasMore)
        accounts.accountsFlow.value = listOf(Account(7L, "新名称"))
        runCurrent()
        assertEquals("新名称", vm.uiState.value.transfers.first().fromAccountName)
        assertEquals(1, transfers.limits.size)
        vm.loadMore()
        runCurrent()
        assertFalse(vm.uiState.value.hasMore)
        assertEquals(LedgerListLimits.MANAGE + 1, vm.uiState.value.transfers.size)
        vm.selectTab(ManageTab.TRANSACTIONS)
        runCurrent()
        assertEquals(0, transfers.transfersFlow.subscriptionCount.value)
    }

    @Test
    fun `report drill down replaces transfer tab and stale transaction filters`() = runTest {
        val repo = FakeTransactionRepository()
        val vm = viewModel(repo)
        vm.selectAccountFilter(AccountFilter.Specific(7L))
        vm.onKeywordChange("旧关键词")
        vm.toggleTagSelection(99L)
        settle()
        vm.selectTab(ManageTab.TRANSFERS)
        runCurrent()
        vm.applyWindowFilter(100L, 200L, setOf(5L))
        settle()
        val state = vm.uiState.value
        assertEquals(ManageTab.TRANSACTIONS, state.tab)
        assertEquals(TimeFilter.CUSTOM, state.timeRange)
        assertEquals("", state.keyword)
        assertEquals(AccountFilter.All, state.accountFilter)
        assertEquals(FilterArgs(100L, 200L, listOf(5L), null, AccountFilter.All), repo.observeFilteredCalls.last())
    }

    @Test
    fun `one failed query does not disable subsequent filters`() = runTest {
        val repo = FakeTransactionRepository().apply { filteredError = IllegalStateException("read failed") }
        val vm = viewModel(repo)
        settle()
        assertFalse(vm.uiState.value.loading)
        repo.filteredError = null
        repo.filteredFlow.value = listOf(recent(123L))
        vm.selectTimeRange(TimeFilter.ALL)
        runCurrent()
        assertEquals(123L, vm.uiState.value.transactions.single().id)
    }

    @Test
    fun `toggle tag selection passes selected ids and clearing resets`() = runTest {
        val txRepo = FakeTransactionRepository()
        val vm = viewModel(txRepo)
        settle()

        vm.toggleTagSelection(1L)
        vm.toggleTagSelection(2L)
        vm.toggleTagSelection(1L)
        runCurrent()

        assertEquals(listOf(2L), txRepo.observeFilteredCalls.last().tagIds)
        assertEquals(setOf(2L), vm.uiState.value.selectedTagIds)

        vm.clearTagSelection()
        runCurrent()

        assertEquals(emptyList<Long>(), txRepo.observeFilteredCalls.last().tagIds)
        assertTrue(vm.uiState.value.selectedTagIds.isEmpty())
    }

    @Test
    fun `type and uncategorized filters pass through and stay exclusive with tags`() = runTest {
        val txRepo = FakeTransactionRepository()
        val vm = viewModel(txRepo)
        settle()

        vm.selectTypeFilter(TransactionType.EXPENSE)
        vm.toggleUncategorizedOnly()
        runCurrent()

        val uncategorized = txRepo.observeFilteredCalls.last()
        assertEquals(TransactionType.EXPENSE, uncategorized.type)
        assertTrue(uncategorized.uncategorizedOnly)
        assertEquals(emptyList<Long>(), uncategorized.tagIds)

        vm.toggleTagSelection(9L)
        runCurrent()
        val tagged = txRepo.observeFilteredCalls.last()
        assertEquals(listOf(9L), tagged.tagIds)
        assertFalse(tagged.uncategorizedOnly)
    }

    @Test
    fun `custom date range maps inclusive local dates to half-open window`() = runTest {
        val txRepo = FakeTransactionRepository()
        val vm = viewModel(txRepo)
        settle()

        val start = LocalDate.of(2026, 3, 1)
        val end = LocalDate.of(2026, 3, 3)
        vm.applyCustomDateRange(start, end)
        runCurrent()

        val zone = ZoneId.systemDefault()
        val call = txRepo.observeFilteredCalls.last()
        assertEquals(TimeFilter.CUSTOM, vm.uiState.value.timeRange)
        assertEquals(start.atStartOfDay(zone).toInstant().toEpochMilli(), call.startInclusiveMs)
        assertEquals(end.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(), call.endExclusiveMs)
    }

    @Test
    fun `custom date range keeps transfer tab`() = runTest {
        val vm = viewModel(FakeTransactionRepository())
        settle()
        vm.selectTab(ManageTab.TRANSFERS)
        runCurrent()
        vm.applyCustomDateRange(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 3))
        runCurrent()
        assertEquals(ManageTab.TRANSFERS, vm.uiState.value.tab)
        assertEquals(TimeFilter.CUSTOM, vm.uiState.value.timeRange)
    }

    @Test
    fun `filter totals come from repository aggregate not the loaded page`() = runTest {
        val txRepo = FakeTransactionRepository().apply {
            totalsFlow = flowOf(WindowTotals(incomeCents = 8_000L, expenseCents = 3_000L))
        }
        val vm = viewModel(txRepo)
        settle()

        assertEquals(8_000L, vm.uiState.value.filterTotals.incomeCents)
        assertEquals(3_000L, vm.uiState.value.filterTotals.expenseCents)
    }

    @Test
    fun `keyword passes through and blank normalizes to null`() = runTest {
        val txRepo = FakeTransactionRepository()
        val vm = viewModel(txRepo)
        settle()

        vm.onKeywordChange("买书")
        settle()

        assertEquals("买书", txRepo.observeFilteredCalls.last().noteKeyword)

        vm.onKeywordChange("   ")
        settle()

        assertNull(txRepo.observeFilteredCalls.last().noteKeyword)
    }

    @Test
    fun `keyword is debounced before requery`() = runTest {
        val txRepo = FakeTransactionRepository()
        val vm = viewModel(txRepo)
        settle()
        val callsBefore = txRepo.observeFilteredCalls.size

        vm.onKeywordChange("买")
        runCurrent()
        assertEquals(callsBefore, txRepo.observeFilteredCalls.size)

        advanceTimeBy(299)
        runCurrent()
        assertEquals(callsBefore, txRepo.observeFilteredCalls.size)

        advanceTimeBy(1)
        runCurrent()
        assertEquals(callsBefore + 1, txRepo.observeFilteredCalls.size)
        assertEquals("买", txRepo.observeFilteredCalls.last().noteKeyword)
    }

    @Test
    fun `account filter defaults to all and loads accounts`() = runTest {
        val txRepo = FakeTransactionRepository()
        val accountRepo = FakeAccountRepository().apply {
            accountsFlow.value = listOf(Account(id = 7L, name = "微信"), Account(id = 8L, name = "支付宝"))
        }
        val vm = viewModel(txRepo, accountRepo = accountRepo)
        settle()

        assertEquals(AccountFilter.All, vm.uiState.value.accountFilter)
        assertEquals(
            listOf(Account(id = 7L, name = "微信"), Account(id = 8L, name = "支付宝")),
            vm.uiState.value.accounts,
        )
    }

    @Test
    fun `account list updates refresh state`() = runTest {
        val txRepo = FakeTransactionRepository()
        val accountRepo = FakeAccountRepository().apply {
            accountsFlow.value = listOf(Account(id = 7L, name = "微信"))
        }
        val vm = viewModel(txRepo, accountRepo = accountRepo)
        settle()

        assertEquals(listOf(Account(id = 7L, name = "微信")), vm.uiState.value.accounts)

        accountRepo.accountsFlow.value = listOf(
            Account(id = 7L, name = "微信"),
            Account(id = 8L, name = "支付宝"),
        )
        runCurrent()

        assertEquals(
            listOf(Account(id = 7L, name = "微信"), Account(id = 8L, name = "支付宝")),
            vm.uiState.value.accounts,
        )
    }

    @Test
    fun `selecting deleted account falls back to all and requeries`() = runTest {
        val txRepo = FakeTransactionRepository()
        val accountRepo = FakeAccountRepository().apply {
            accountsFlow.value = listOf(Account(id = 7L, name = "微信"), Account(id = 8L, name = "支付宝"))
        }
        val vm = viewModel(txRepo, accountRepo = accountRepo)
        settle()

        vm.selectAccountFilter(AccountFilter.Specific(7L))
        runCurrent()
        assertEquals(AccountFilter.Specific(7L), vm.uiState.value.accountFilter)

        val callsBefore = txRepo.observeFilteredCalls.size
        accountRepo.accountsFlow.value = listOf(Account(id = 8L, name = "支付宝"))
        runCurrent()

        assertEquals(AccountFilter.All, vm.uiState.value.accountFilter)
        assertEquals(AccountFilter.All, txRepo.observeFilteredCalls.last().accountFilter)
        assertEquals(callsBefore + 1, txRepo.observeFilteredCalls.size)
    }

    @Test
    fun `selecting specific account passes filter through and updates state`() = runTest {
        val txRepo = FakeTransactionRepository()
        val vm = viewModel(txRepo)
        settle()

        vm.selectAccountFilter(AccountFilter.Specific(7L))
        runCurrent()

        assertEquals(AccountFilter.Specific(7L), txRepo.observeFilteredCalls.last().accountFilter)
        assertEquals(AccountFilter.Specific(7L), vm.uiState.value.accountFilter)
    }

    @Test
    fun `selecting unspecified account passes filter through`() = runTest {
        val txRepo = FakeTransactionRepository()
        val vm = viewModel(txRepo)
        settle()

        vm.selectAccountFilter(AccountFilter.Unspecified)
        runCurrent()

        assertEquals(AccountFilter.Unspecified, txRepo.observeFilteredCalls.last().accountFilter)
        assertEquals(AccountFilter.Unspecified, vm.uiState.value.accountFilter)
    }

    @Test
    fun `account filter combines with time and keyword in single query`() = runTest {
        val txRepo = FakeTransactionRepository()
        val vm = viewModel(txRepo)
        settle()

        vm.selectTimeRange(TimeFilter.LAST_7_DAYS)
        vm.selectAccountFilter(AccountFilter.Specific(3L))
        vm.onKeywordChange("书")
        settle()

        val call = txRepo.observeFilteredCalls.last()
        assertEquals(TimeWindows.lastNDaysStartMillis(LocalDate.now(), 7), call.startInclusiveMs)
        assertEquals(AccountFilter.Specific(3L), call.accountFilter)
        assertEquals("书", call.noteKeyword)
    }

    @Test
    fun `switching account filter triggers requery`() = runTest {
        val txRepo = FakeTransactionRepository()
        val vm = viewModel(txRepo)
        settle()
        val callsBefore = txRepo.observeFilteredCalls.size

        vm.selectAccountFilter(AccountFilter.Unspecified)
        runCurrent()

        assertEquals(callsBefore + 1, txRepo.observeFilteredCalls.size)
        assertEquals(AccountFilter.Unspecified, txRepo.observeFilteredCalls.last().accountFilter)
    }

    @Test
    fun `batch selection supports assign tag, assign account, delete and window filter passes type`() = runTest {
        val txRepo = FakeTransactionRepository()
        txRepo.filteredFlow.value = listOf(recent(1L), recent(2L))
        val vm = viewModel(txRepo)
        settle()

        vm.applyWindowFilter(10L, 20L, emptySet(), typeFilter = TransactionType.INCOME, uncategorizedOnly = true)
        runCurrent()
        assertEquals(TransactionType.INCOME, txRepo.observeFilteredCalls.last().type)
        assertTrue(txRepo.observeFilteredCalls.last().uncategorizedOnly)

        vm.enterSelectionMode(1L)
        assertTrue(vm.uiState.value.selectionMode)
        assertEquals(setOf(1L), vm.uiState.value.selectedTransactionIds)

        vm.toggleSelectAllVisible()
        assertEquals(setOf(1L, 2L), vm.uiState.value.selectedTransactionIds)

        vm.batchAssignTag(99L)
        runCurrent()
        assertEquals(listOf(listOf(1L, 2L) to 99L), txRepo.batchTagUpdates)
        assertFalse(vm.uiState.value.selectionMode)

        vm.enterSelectionMode(1L)
        vm.batchAssignAccount(5L)
        runCurrent()
        assertEquals(listOf(listOf(1L) to 5L), txRepo.batchAccountUpdates)

        vm.enterSelectionMode(2L)
        vm.requestBatchDelete()
        assertTrue(vm.uiState.value.pendingBatchDelete)
        vm.confirmBatchDelete()
        runCurrent()
        assertEquals(listOf(listOf(2L)), txRepo.batchDeletedIds)
        assertFalse(vm.uiState.value.selectionMode)
    }

    @Test
    fun `confirmDelete success emits Deleted and clears pending`() = runTest {
        val txRepo = FakeTransactionRepository()
        val vm = viewModel(txRepo)
        settle()

        val events = mutableListOf<TransactionManageEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.events.collect { events.add(it) }
        }

        val transaction = recent(id = 7L, occurredAt = 123_456L)
        vm.requestDelete(transaction)
        assertEquals(transaction, vm.uiState.value.pendingDelete)

        vm.confirmDelete()
        runCurrent()

        assertEquals(listOf(7L), txRepo.deletedIds)
        assertNull(vm.uiState.value.pendingDelete)
        assertFalse(vm.uiState.value.busy)
        assertEquals(listOf(TransactionManageEvent.Deleted), events)
    }

    @Test
    fun `confirmDelete failure emits Failed`() = runTest {
        val txRepo = FakeTransactionRepository().apply { deleteError = RuntimeException("db down") }
        val vm = viewModel(txRepo)
        settle()

        val events = mutableListOf<TransactionManageEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.events.collect { events.add(it) }
        }

        vm.requestDelete(recent(id = 1L))
        vm.confirmDelete()
        runCurrent()

        assertEquals(listOf(TransactionManageEvent.Failed), events)
        assertNull(vm.uiState.value.pendingDelete)
        assertFalse(vm.uiState.value.busy)
    }

    @Test
    fun `confirmDelete ignores reentry while busy`() = runTest {
        val txRepo = FakeTransactionRepository().apply { deleteGate = CompletableDeferred<Unit>() }
        val vm = viewModel(txRepo)
        settle()

        vm.requestDelete(recent(id = 1L))
        vm.confirmDelete()
        vm.confirmDelete()

        assertEquals(listOf(1L), txRepo.deleteCalls)

        txRepo.deleteGate!!.complete(Unit)
        runCurrent()

        assertEquals(listOf(1L), txRepo.deletedIds)
        assertNull(vm.uiState.value.pendingDelete)
        assertFalse(vm.uiState.value.busy)
    }

    @Test
    fun `selectTab switches to transfers`() = runTest {
        val txRepo = FakeTransactionRepository()
        val vm = viewModel(txRepo)
        settle()

        vm.selectTab(ManageTab.TRANSFERS)

        assertEquals(ManageTab.TRANSFERS, vm.uiState.value.tab)
    }

    @Test
    fun `selectTab clears both pending deletes`() = runTest {
        val txRepo = FakeTransactionRepository()
        val vm = viewModel(txRepo)
        settle()

        vm.requestDelete(recent(id = 1L))
        vm.requestDeleteTransfer(
            TransferRow(
                id = 2L,
                fromAccountName = "微信",
                toAccountName = "支付宝",
                amountCents = 100L,
                note = null,
                occurredAt = 0L,
            ),
        )
        assertEquals(1L, vm.uiState.value.pendingDelete?.id)
        assertEquals(2L, vm.uiState.value.pendingTransferDelete?.id)

        vm.selectTab(ManageTab.TRANSFERS)

        assertNull(vm.uiState.value.pendingDelete)
        assertNull(vm.uiState.value.pendingTransferDelete)
        assertEquals(ManageTab.TRANSFERS, vm.uiState.value.tab)
    }

    @Test
    fun `observeTransfers maps account names into rows`() = runTest {
        val txRepo = FakeTransactionRepository()
        val transferRepo = FakeTransferRepository()
        val accountRepo = FakeAccountRepository().apply {
            accountsFlow.value = listOf(Account(id = 7L, name = "微信"), Account(id = 8L, name = "支付宝"))
        }
        transferRepo.transfersFlow.value = listOf(
            transfer(1L, from = 7L, to = 8L, amount = 5_000L, note = "调账", occurredAt = 123L),
        )
        val vm = viewModel(txRepo, accountRepo = accountRepo, transferRepo = transferRepo)
        settle()
        vm.selectTab(ManageTab.TRANSFERS)
        settle()

        val row = vm.uiState.value.transfers.single()
        assertEquals(1L, row.id)
        assertEquals("微信", row.fromAccountName)
        assertEquals("支付宝", row.toAccountName)
        assertEquals(5_000L, row.amountCents)
        assertEquals("调账", row.note)
        assertEquals(123L, row.occurredAt)
    }

    @Test
    fun `transfer with deleted account falls back to deleted name`() = runTest {
        val txRepo = FakeTransactionRepository()
        val transferRepo = FakeTransferRepository()
        val accountRepo = FakeAccountRepository().apply {
            accountsFlow.value = listOf(Account(id = 7L, name = "微信"))
        }
        transferRepo.transfersFlow.value = listOf(transfer(1L, from = 7L, to = 99L))
        val vm = viewModel(txRepo, accountRepo = accountRepo, transferRepo = transferRepo)
        settle()
        vm.selectTab(ManageTab.TRANSFERS)
        settle()

        val row = vm.uiState.value.transfers.single()
        assertEquals("微信", row.fromAccountName)
        assertEquals("已删除账户", row.toAccountName)
    }

    @Test
    fun `confirmDeleteTransfer success emits Deleted and clears pending`() = runTest {
        val txRepo = FakeTransactionRepository()
        val transferRepo = FakeTransferRepository()
        val vm = viewModel(txRepo, transferRepo = transferRepo)
        settle()

        val events = mutableListOf<TransactionManageEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.events.collect { events.add(it) }
        }

        val row = TransferRow(
            id = 7L,
            fromAccountName = "微信",
            toAccountName = "支付宝",
            amountCents = 100L,
            note = null,
            occurredAt = 0L,
        )
        vm.requestDeleteTransfer(row)
        assertEquals(row, vm.uiState.value.pendingTransferDelete)

        vm.confirmDeleteTransfer()
        runCurrent()

        assertEquals(listOf(7L), transferRepo.deletedIds)
        assertNull(vm.uiState.value.pendingTransferDelete)
        assertFalse(vm.uiState.value.busy)
        assertEquals(listOf(TransactionManageEvent.Deleted), events)
    }

    @Test
    fun `confirmDeleteTransfer failure emits Failed`() = runTest {
        val txRepo = FakeTransactionRepository()
        val transferRepo = FakeTransferRepository().apply { deleteError = RuntimeException("db down") }
        val vm = viewModel(txRepo, transferRepo = transferRepo)
        settle()

        val events = mutableListOf<TransactionManageEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.events.collect { events.add(it) }
        }

        vm.requestDeleteTransfer(
            TransferRow(
                id = 1L,
                fromAccountName = "微信",
                toAccountName = "支付宝",
                amountCents = 100L,
                note = null,
                occurredAt = 0L,
            ),
        )
        vm.confirmDeleteTransfer()
        runCurrent()

        assertEquals(listOf(TransactionManageEvent.Failed), events)
        assertNull(vm.uiState.value.pendingTransferDelete)
        assertFalse(vm.uiState.value.busy)
    }

    /** 推进虚拟时间跨过关键词防抖窗口，让初始查询与后续重查落定。 */
    private fun TestScope.settle() {
        advanceTimeBy(300)
        runCurrent()
    }

    private fun viewModel(
        txRepo: TransactionRepository,
        tagRepo: TagRepository = FakeTagRepository(),
        accountRepo: AccountRepository = FakeAccountRepository(),
        transferRepo: TransferRepository = FakeTransferRepository(),
    ) = TransactionManageViewModel(
        transactionRepository = txRepo,
        accountRepository = accountRepo,
        tagRepository = tagRepo,
        deleteTransactionUseCase = DeleteTransactionUseCase(txRepo),
        deleteTransferUseCase = DeleteTransferUseCase(transferRepo),
        transferRepository = transferRepo,
    )

    private fun recent(id: Long, occurredAt: Long = 0L) = RecentTransaction(
        id = id,
        amountCents = 1_000L,
        type = TransactionType.EXPENSE,
        tagName = "学习",
        occurredAt = occurredAt,
    )

    private fun transfer(
        id: Long,
        from: Long,
        to: Long,
        amount: Long = 1_000L,
        note: String? = null,
        occurredAt: Long = 0L,
    ) = Transfer(
        id = id,
        fromAccountId = from,
        toAccountId = to,
        amountCents = amount,
        note = note,
        occurredAt = occurredAt,
    )

    /** [TransactionRepository] 手写 fake：记录 observeFiltered 入参，驱动过滤流与删除路径。 */
    private class FakeTransactionRepository : TransactionRepository {

        val observeFilteredCalls = mutableListOf<FilterArgs>()
        var totalsFlow: Flow<WindowTotals> = flowOf(WindowTotals(0L, 0L))
        val limits = mutableListOf<Int>()
        val filteredFlow = MutableStateFlow<List<RecentTransaction>>(emptyList())
        var filteredError: Throwable? = null
        val deleteCalls = mutableListOf<Long>()
        val deletedIds = mutableListOf<Long>()
        var deleteError: Throwable? = null
        var deleteGate: CompletableDeferred<Unit>? = null
        val batchTagUpdates = mutableListOf<Pair<List<Long>, Long?>>()
        val batchAccountUpdates = mutableListOf<Pair<List<Long>, Long?>>()
        val batchDeletedIds = mutableListOf<List<Long>>()

        override suspend fun add(transaction: Transaction): Long = 0L

        override suspend fun delete(transactionId: Long) {
            deleteError?.let { throw it }
            deleteCalls += transactionId
            deleteGate?.let { it.await() }
            deletedIds += transactionId
        }

        override fun observeExpenseSumBetween(startInclusiveMs: Long, endExclusiveMs: Long): Flow<Long> = flowOf(0L)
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

        override fun observeRecent(limit: Int): Flow<List<RecentTransaction>> = flowOf(emptyList())

        override fun observeFiltered(
            startInclusiveMs: Long?,
            endExclusiveMs: Long?,
            tagIds: List<Long>,
            noteKeyword: String?,
            accountFilter: AccountFilter,
            limit: Int,
            type: com.expfal.yunayu.domain.model.TransactionType?,
            uncategorizedOnly: Boolean,
        ): Flow<List<RecentTransaction>> {
            observeFilteredCalls += FilterArgs(
                startInclusiveMs,
                endExclusiveMs,
                tagIds,
                noteKeyword,
                accountFilter,
                type,
                uncategorizedOnly,
            )
            limits += limit
            filteredError?.let { error -> return flow { throw error } }
            return filteredFlow
        }

        override fun observeFilteredTotals(
            startInclusiveMs: Long?,
            endExclusiveMs: Long?,
            tagIds: List<Long>,
            noteKeyword: String?,
            accountFilter: AccountFilter,
            type: com.expfal.yunayu.domain.model.TransactionType?,
            uncategorizedOnly: Boolean,
        ): Flow<WindowTotals> = totalsFlow

        override fun observeUncategorizedCount(): Flow<Int> = flowOf(0)

        override suspend fun getUncategorized(): List<RecentTransaction> = emptyList()

        override suspend fun assignTags(assignments: Map<Long, List<Long>>) = Unit

        override suspend fun updateTagForIds(transactionIds: List<Long>, tagId: Long?) {
            batchTagUpdates += transactionIds to tagId
        }

        override suspend fun updateAccountForIds(transactionIds: List<Long>, accountId: Long?) {
            batchAccountUpdates += transactionIds to accountId
        }

        override suspend fun deleteByIds(transactionIds: List<Long>) {
            batchDeletedIds += transactionIds
        }

        override suspend fun getOccurredAtsByTagIds(tagIds: List<Long>): List<Long> = emptyList()

        override suspend fun getById(id: Long): Transaction? = null

        override suspend fun updateTransaction(transaction: Transaction) = Unit

        override suspend fun countUncategorizedBetween(startInclusiveMs: Long, endExclusiveMs: Long): Int = 0

        override suspend fun getMaxExpenseCentsBetween(startInclusiveMs: Long, endExclusiveMs: Long): Long? = null

        override suspend fun getBetween(startInclusiveMs: Long, endExclusiveMs: Long): List<RecentTransaction> = emptyList()
    }

    /** [AccountRepository] 手写 fake：账户观察流由 [accountsFlow] 驱动，可注入加载异常。 */
    private class FakeAccountRepository : AccountRepository {

        val accountsFlow = MutableStateFlow<List<Account>>(emptyList())
        var getAccountsError: Throwable? = null

        override fun observeAccounts(): Flow<List<Account>> = accountsFlow

        override suspend fun getAccounts(): List<Account> {
            getAccountsError?.let { throw it }
            return accountsFlow.value
        }

        override fun observeBalances(): Flow<List<AccountBalance>> = flowOf(emptyList())

        override suspend fun addAccount(name: String): Long = 0L

        override suspend fun addAccount(name: String, initialBalanceCents: Long): Long = 0L

        override suspend fun renameAccount(id: Long, newName: String) = Unit

        override suspend fun updateAccount(id: Long, newName: String, initialBalanceCents: Long) = Unit

        override suspend fun getDeleteImpact(id: Long): AccountDeleteImpact = AccountDeleteImpact(0)

        override suspend fun deleteAccount(id: Long) = Unit

        override fun observeLastUsedAccountId(): Flow<Long?> = flowOf(null)

        override suspend fun saveLastUsedAccountId(id: Long?) = Unit

        override suspend fun updateInitialBalance(accountId: Long, cents: Long) = Unit
    }

    /** [TagRepository] 手写 fake：返回预置根 / 子标签。 */
    private class FakeTagRepository : TagRepository {
        override fun observeAll(): Flow<List<Tag>> = flowOf(emptyList())

        var rootTags: List<Tag> = emptyList()
        var childrenByParent: Map<Long, List<Tag>> = emptyMap()

        override fun observeChildren(parentId: Long?): Flow<List<Tag>> = flowOf(emptyList())

        override suspend fun getChildren(parentId: Long?): List<Tag> =
            if (parentId == null) rootTags else childrenByParent[parentId] ?: emptyList()

        override suspend fun getRecentUsedTags(sinceEpochMillis: Long, type: TransactionType, limit: Int): List<Tag> = emptyList()

        override suspend fun updateSortOrder(tags: List<Tag>) = Unit

        override suspend fun addSubTag(parentId: Long, name: String, icon: String?): Long = 0L

        override suspend fun addRootTag(name: String, icon: String?): Long = 0L

        override suspend fun renameTag(tagId: Long, newName: String) = Unit

        override suspend fun getDeleteImpact(tagId: Long): TagDeleteImpact = TagDeleteImpact(0, 0, emptyList())

        override suspend fun deleteTag(tagId: Long) = Unit
    }

    /** [TransferRepository] 手写 fake：以 MutableStateFlow 驱动观察，记录删除调用并可注入异常。 */
    private class FakeTransferRepository : TransferRepository {

        val transfersFlow = MutableStateFlow<List<Transfer>>(emptyList())
        val limits = mutableListOf<Int>()
        val deleteCalls = mutableListOf<Long>()
        val deletedIds = mutableListOf<Long>()
        var deleteError: Throwable? = null

        override fun observeTransfers(): Flow<List<Transfer>> = transfersFlow

        override fun observeFiltered(
            startInclusiveMs: Long?,
            endExclusiveMs: Long?,
            limit: Int,
        ): Flow<List<Transfer>> {
            limits += limit
            return transfersFlow
        }

        override suspend fun getById(id: Long): Transfer? = null

        override suspend fun updateTransfer(transfer: Transfer) = Unit

        override suspend fun insertTransfer(transfer: Transfer): Long = 0L

        override suspend fun deleteById(id: Long) {
            deleteError?.let { throw it }
            deleteCalls += id
            deletedIds += id
        }
    }
}

/** 一次 observeFiltered 调用的入参快照。 */
private data class FilterArgs(
    val startInclusiveMs: Long?,
    val endExclusiveMs: Long?,
    val tagIds: List<Long>,
    val noteKeyword: String?,
    val accountFilter: AccountFilter,
    val type: com.expfal.yunayu.domain.model.TransactionType? = null,
    val uncategorizedOnly: Boolean = false,
)
