package com.expfal.yunayu.ui.screen.subscription

import com.expfal.yunayu.domain.model.Account
import com.expfal.yunayu.domain.model.AccountBalance
import com.expfal.yunayu.domain.model.AccountDeleteImpact
import com.expfal.yunayu.domain.model.Subscription
import com.expfal.yunayu.domain.model.SubscriptionBillingCycle
import com.expfal.yunayu.domain.model.Tag
import com.expfal.yunayu.domain.model.TagDeleteImpact
import com.expfal.yunayu.domain.model.Transaction
import com.expfal.yunayu.domain.model.TransactionType
import com.expfal.yunayu.domain.repository.AccountRepository
import com.expfal.yunayu.domain.repository.SubscriptionRepository
import com.expfal.yunayu.domain.repository.TagRepository
import com.expfal.yunayu.domain.usecase.PostSubscriptionChargeUseCase
import com.expfal.yunayu.ui.screen.quickadd.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.RegisterExtension
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class SubscriptionManageViewModelTest {

    @JvmField
    @RegisterExtension
    val mainDispatcherRule = MainDispatcherRule()

    private val zoneId = ZoneId.systemDefault()

    @Test
    fun `computes monthly total from active subscriptions only`() = runTest {
        val repo = FakeSubscriptionRepository().apply {
            flow.value = listOf(
                sub(1L, "A", 12_000L, SubscriptionBillingCycle.YEARLY, active = true),
                sub(2L, "B", 3_000L, SubscriptionBillingCycle.MONTHLY, active = true),
                sub(3L, "C", 12_000L, SubscriptionBillingCycle.YEARLY, active = false),
            )
        }
        val viewModel = SubscriptionManageViewModel(
            repo,
            FakeAccountRepository(),
            FakeTagRepository(),
            postChargeUseCase(repo),
        )
        runCurrent()

        val state = viewModel.uiState.value
        assertFalse(state.loading)
        assertEquals(2, state.activeCount)
        assertEquals(1_000L + 3_000L, state.totalMonthlyCents)
    }

    @Test
    fun `counts due subscriptions within window`() = runTest {
        val today = LocalDate.now(zoneId).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val repo = FakeSubscriptionRepository().apply {
            flow.value = listOf(
                sub(1L, "Due", 1_000L, SubscriptionBillingCycle.MONTHLY, active = true, billingStartAt = today),
                sub(
                    2L,
                    "Later",
                    1_000L,
                    SubscriptionBillingCycle.MONTHLY,
                    active = true,
                    billingStartAt = today + 30L * 86_400_000L,
                ),
            )
        }
        val viewModel = SubscriptionManageViewModel(
            repo,
            FakeAccountRepository(),
            FakeTagRepository(),
            postChargeUseCase(repo),
        )
        runCurrent()

        assertEquals(1, viewModel.uiState.value.dueCount)
    }

    @Test
    fun `batch uses account selected at click time and ignores duplicate taps`() = runTest {
        val repo = FakeSubscriptionRepository()
        repo.flow.value = listOf(
            sub(1L, "A", 300L, SubscriptionBillingCycle.MONTHLY, active = true),
            sub(2L, "B", 600L, SubscriptionBillingCycle.YEARLY, active = true),
        )
        val accounts = FakeAccountRepository()
        val viewModel = SubscriptionManageViewModel(repo, accounts, FakeTagRepository(), postChargeUseCase(repo))
        runCurrent()
        viewModel.onSelectAccount(42L)
        viewModel.postAllDue()
        viewModel.postAllDue()
        viewModel.onSelectAccount(1L)
        repo.commit.complete(Unit)
        runCurrent()
        assertEquals(listOf(42L, 42L), repo.expenses.map { it.accountId })
        assertEquals(42L, accounts.saved)
        assertFalse(viewModel.uiState.value.busy)
    }

    @Test
    fun `posts with subscription default account instead of page selection`() = runTest {
        val repo = FakeSubscriptionRepository()
        repo.flow.value = listOf(
            sub(1L, "A", 300L, SubscriptionBillingCycle.MONTHLY, active = true).copy(defaultAccountId = 7L),
        )
        val viewModel = SubscriptionManageViewModel(
            repo,
            FakeAccountRepository(),
            FakeTagRepository(),
            postChargeUseCase(repo),
        )
        runCurrent()
        viewModel.onSelectAccount(42L)
        viewModel.postCharge(1L)
        repo.commit.complete(Unit)
        runCurrent()
        assertEquals(listOf(7L), repo.expenses.map { it.accountId })
    }

    private fun sub(
        id: Long,
        name: String,
        amount: Long,
        cycle: SubscriptionBillingCycle,
        active: Boolean,
        billingStartAt: Long = LocalDate.now(zoneId).atStartOfDay(zoneId).toInstant().toEpochMilli(),
    ) = Subscription(
        id = id,
        name = name,
        amountCents = amount,
        billingCycle = cycle,
        isActive = active,
        billingStartAt = billingStartAt,
    )

    private fun postChargeUseCase(repo: SubscriptionRepository) = PostSubscriptionChargeUseCase(
        repo,
        FakeTagRepository(),
        FakeAccountRepository(),
    )

    private class FakeTagRepository : TagRepository {
        override fun observeChildren(parentId: Long?) = flowOf(emptyList<Tag>())
        override fun observeAll() = flowOf(emptyList<Tag>())
        override suspend fun getChildren(parentId: Long?) = emptyList<Tag>()
        override suspend fun getRecentUsedTags(sinceEpochMillis: Long, type: TransactionType, limit: Int) = emptyList<Tag>()
        override suspend fun updateSortOrder(tags: List<Tag>) = Unit
        override suspend fun addSubTag(parentId: Long, name: String, icon: String?) = 0L
        override suspend fun addRootTag(name: String, icon: String?) = 0L
        override suspend fun renameTag(tagId: Long, newName: String) = Unit
        override suspend fun getDeleteImpact(tagId: Long): TagDeleteImpact = error("unused")
        override suspend fun deleteTag(tagId: Long) = Unit
    }

    private class FakeAccountRepository : AccountRepository {
        var saved: Long? = null
        override fun observeAccounts(): Flow<List<Account>> = flowOf(emptyList())
        override suspend fun getAccounts(): List<Account> = listOf(
            Account(7L, "微信"),
            Account(42L, "支付宝"),
        )
        override fun observeBalances(): Flow<List<AccountBalance>> = flowOf(emptyList())
        override suspend fun addAccount(name: String): Long = 0L
        override suspend fun addAccount(name: String, initialBalanceCents: Long): Long = 0L
        override suspend fun renameAccount(id: Long, newName: String) = Unit
        override suspend fun updateAccount(id: Long, newName: String, initialBalanceCents: Long) = Unit
        override suspend fun getDeleteImpact(id: Long): AccountDeleteImpact = AccountDeleteImpact(0)
        override suspend fun deleteAccount(id: Long) = Unit
        override fun observeLastUsedAccountId(): Flow<Long?> = flowOf(null)
        override suspend fun saveLastUsedAccountId(id: Long?) {
            saved = id
        }
        override suspend fun updateInitialBalance(accountId: Long, cents: Long) = Unit
    }

    private class FakeSubscriptionRepository : SubscriptionRepository {
        val flow = MutableStateFlow<List<Subscription>>(emptyList())
        val expenses = mutableListOf<Transaction>()
        val commit = CompletableDeferred<Unit>()

        override suspend fun postCharge(expected: Subscription, dueAt: Long, expense: Transaction): Long {
            commit.await()
            expenses += expense
            return expenses.size.toLong()
        }

        override fun observeAll(): Flow<List<Subscription>> = flow

        override suspend fun getById(id: Long): Subscription? = flow.value.find { it.id == id }

        override suspend fun add(subscription: Subscription): Long = 0L

        override suspend fun update(subscription: Subscription) = Unit

        override suspend fun delete(id: Long) = Unit
    }
}
