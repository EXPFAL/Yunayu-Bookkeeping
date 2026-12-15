package com.expfal.yunayu.domain.usecase

import com.expfal.yunayu.domain.model.Subscription
import com.expfal.yunayu.domain.model.SubscriptionBillingCycle
import com.expfal.yunayu.domain.model.Tag
import com.expfal.yunayu.domain.model.TagDeleteImpact
import com.expfal.yunayu.domain.model.Transaction
import com.expfal.yunayu.domain.model.TransactionType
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
        val useCase = PostSubscriptionChargeUseCase(subscriptionRepo, tagRepo)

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
    fun `stale charge rejected by repository is not reported as a success`() = runTest {
        val repo = FakeSubscriptionRepository(Subscription(1L, "会员", 300L, SubscriptionBillingCycle.MONTHLY))
        repo.conflict = true
        val useCase = PostSubscriptionChargeUseCase(repo, FakeTagRepository(10L, 11L))
        assertEquals(PostSubscriptionChargeResult.NothingToPost, useCase(1L))
        assertTrue(repo.added.isEmpty())
    }

    @Test
    fun `returns not found when subscription missing`() = runTest {
        val useCase = PostSubscriptionChargeUseCase(
            FakeSubscriptionRepository(null),
            FakeTagRepository(10L, 11L),
        )

        assertEquals(PostSubscriptionChargeResult.NotFound, useCase(99L))
    }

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
    ) : TagRepository {
        override fun observeAll(): Flow<List<Tag>> = flowOf(emptyList())

        override fun observeChildren(parentId: Long?) = flowOf(emptyList<Tag>())

        override suspend fun getChildren(parentId: Long?): List<Tag> = when (parentId) {
            null -> listOf(Tag(id = studyRootId, name = "学习", parentId = null, sortOrder = 0))
            studyRootId -> listOf(
                Tag(id = subscriptionTagId, name = "订阅", parentId = studyRootId, sortOrder = 0),
            )
            else -> emptyList()
        }

        override suspend fun getRecentUsedTags(sinceEpochMillis: Long, type: TransactionType, limit: Int) = emptyList<Tag>()

        override suspend fun updateSortOrder(tags: List<Tag>) = Unit

        override suspend fun addSubTag(parentId: Long, name: String, icon: String?) = 0L

        override suspend fun addRootTag(name: String, icon: String?) = 0L

        override suspend fun renameTag(tagId: Long, newName: String) = Unit

        override suspend fun getDeleteImpact(tagId: Long): TagDeleteImpact = error("unused")

        override suspend fun deleteTag(tagId: Long) = Unit

        override suspend fun mergeTags(keepTagId: Long, dropTagId: Long) = Unit
    }
}
