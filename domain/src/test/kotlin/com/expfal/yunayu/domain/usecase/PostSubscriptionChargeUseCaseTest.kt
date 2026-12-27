package com.expfal.yunayu.domain.usecase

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
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.ZoneId

class PostSubscriptionChargeUseCaseTest {

    private val zoneId = ZoneId.of("Asia/Shanghai")

    @Test
    fun `posts expense and records posted due date without changing start date`() = runTest {
        val startAt = LocalDate.of(2026, 1, 1).atStartOfDay(zoneId).toInstant().toEpochMilli()
        val subscription = Subscription(
            id = 1L,
            name = "Netflix",
            amountCents = 3_000L,
            billingCycle = SubscriptionBillingCycle.MONTHLY,
            billingStartAt = startAt,
        )
        val subscriptionRepo = FakeSubscriptionRepository(subscription)
        val tagRepo = FakeTagRepository(studyRootId = 10L, subscriptionTagId = 11L)
        val useCase = useCase(subscriptionRepo, tagRepo)

        val result = useCase(1L, accountId = 9L)

        assertTrue(result is PostSubscriptionChargeResult.Success)
        val tx = subscriptionRepo.added.single()
        assertEquals(9L, tx.accountId)
        assertEquals(3_000L, tx.amountCents)
        assertEquals(11L, tx.tagId)
        assertEquals(TransactionType.EXPENSE, tx.type)
        assertEquals(startAt, tx.occurredAt)
        assertTrue(tx.note!!.contains("Netflix"))
        assertEquals(subscription, subscriptionRepo.expected)
        assertEquals(startAt, subscriptionRepo.dueAt)
    }

    @Test
    fun `uses subscription tag and default account when set`() = runTest {
        val subscription = Subscription(
            id = 1L,
            name = "Netflix",
            amountCents = 3_000L,
            billingCycle = SubscriptionBillingCycle.MONTHLY,
            tagId = 22L,
            defaultAccountId = 7L,
        )
        val subscriptionRepo = FakeSubscriptionRepository(subscription)
        val useCase = useCase(
            subscriptionRepo,
            FakeTagRepository(10L, 11L, extraTags = listOf(Tag(22L, "会员", 10L, 1))),
            FakeAccountRepository(setOf(7L, 9L)),
        )

        val result = useCase(1L, accountId = 9L)

        assertTrue(result is PostSubscriptionChargeResult.Success)
        val tx = subscriptionRepo.added.single()
        assertEquals(22L, tx.tagId)
        assertEquals(7L, tx.accountId)
    }

    @Test
    fun `falls back when subscription tag or account was deleted`() = runTest {
        val subscription = Subscription(
            id = 1L,
            name = "Netflix",
            amountCents = 3_000L,
            billingCycle = SubscriptionBillingCycle.MONTHLY,
            tagId = 22L,
            defaultAccountId = 7L,
        )
        val subscriptionRepo = FakeSubscriptionRepository(subscription)
        val useCase = useCase(
            subscriptionRepo,
            FakeTagRepository(10L, 11L),
            FakeAccountRepository(setOf(9L)),
        )

        val result = useCase(1L, accountId = 9L)

        assertTrue(result is PostSubscriptionChargeResult.Success)
        val tx = subscriptionRepo.added.single()
        assertEquals(11L, tx.tagId)
        assertEquals(9L, tx.accountId)
    }

    @Test
    fun `stale charge rejected by repository is not reported as a success`() = runTest {
        val repo = FakeSubscriptionRepository(Subscription(1L, "会员", 300L, SubscriptionBillingCycle.MONTHLY))
        repo.conflict = true
        val useCase = useCase(repo, FakeTagRepository(10L, 11L))
        assertEquals(PostSubscriptionChargeResult.NothingToPost, useCase(1L))
        assertTrue(repo.added.isEmpty())
    }

    @Test
    fun `returns not found when subscription missing`() = runTest {
        val useCase = useCase(
            FakeSubscriptionRepository(null),
            FakeTagRepository(10L, 11L),
        )

        assertEquals(PostSubscriptionChargeResult.NotFound, useCase(99L))
    }

    private fun useCase(
        subscriptionRepository: SubscriptionRepository,
        tagRepository: TagRepository,
        accountRepository: AccountRepository = FakeAccountRepository(setOf(7L, 9L)),
    ) = PostSubscriptionChargeUseCase(subscriptionRepository, tagRepository, accountRepository)

    private class FakeSubscriptionRepository(initial: Subscription?) : SubscriptionRepository {
        var stored: Subscription? = initial
        val added = mutableListOf<Transaction>()
        var expected: Subscription? = null
        var dueAt: Long? = null
        var conflict = false

        override fun observeAll(): Flow<List<Subscription>> = flowOf(listOfNotNull(stored))

        override suspend fun getById(id: Long): Subscription? = stored?.takeIf { it.id == id }

        override suspend fun add(subscription: Subscription): Long = 0L

        override suspend fun update(subscription: Subscription) = error("must commit atomically")

        override suspend fun postCharge(expected: Subscription, dueAt: Long, expense: Transaction): Long? {
            if (conflict) return null
            this.expected = expected
            this.dueAt = dueAt
            added += expense
            return added.size.toLong()
        }

        override suspend fun delete(id: Long) = Unit
    }

    private class FakeTagRepository(
        private val studyRootId: Long,
        private val subscriptionTagId: Long,
        private val extraTags: List<Tag> = emptyList(),
    ) : TagRepository {
        override fun observeAll(): Flow<List<Tag>> = flowOf(emptyList())

        override fun observeChildren(parentId: Long?) = flowOf(emptyList<Tag>())

        override suspend fun getChildren(parentId: Long?): List<Tag> = when (parentId) {
            null -> listOf(Tag(id = studyRootId, name = "学习", parentId = null, sortOrder = 0))
            studyRootId -> listOf(
                Tag(id = subscriptionTagId, name = "订阅", parentId = studyRootId, sortOrder = 0),
            ) + extraTags.filter { it.parentId == studyRootId }
            else -> emptyList()
        }

        override suspend fun getAll(): List<Tag> =
            getChildren(null) + getChildren(studyRootId) + extraTags.filter { it.parentId != studyRootId }

        override suspend fun getRecentUsedTags(sinceEpochMillis: Long, type: TransactionType, limit: Int) = emptyList<Tag>()

        override suspend fun updateSortOrder(tags: List<Tag>) = Unit

        override suspend fun addSubTag(parentId: Long, name: String, icon: String?) = 0L

        override suspend fun addRootTag(name: String, icon: String?) = 0L

        override suspend fun renameTag(tagId: Long, newName: String) = Unit

        override suspend fun getDeleteImpact(tagId: Long): TagDeleteImpact = error("unused")

        override suspend fun deleteTag(tagId: Long) = Unit

        override suspend fun mergeTags(keepTagId: Long, dropTagId: Long) = Unit
    }

    private class FakeAccountRepository(
        private val ids: Set<Long>,
    ) : AccountRepository {
        override fun observeAccounts(): Flow<List<Account>> = flowOf(emptyList())
        override suspend fun getAccounts(): List<Account> = ids.map { Account(it, "账户$it") }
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
}
