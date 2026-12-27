package com.expfal.yunayu.data.repository

import androidx.room.withTransaction
import com.expfal.yunayu.data.local.YunayuDatabase
import com.expfal.yunayu.data.local.dao.SubscriptionDao
import com.expfal.yunayu.data.local.entity.SubscriptionEntity
import com.expfal.yunayu.domain.model.Subscription
import com.expfal.yunayu.domain.model.SubscriptionBillingCycle
import com.expfal.yunayu.domain.model.Transaction
import com.expfal.yunayu.domain.model.TransactionType
import com.expfal.yunayu.domain.model.initialBillingStartAt
import com.expfal.yunayu.domain.repository.ReportRepository
import com.expfal.yunayu.domain.repository.SubscriptionRepository
import com.expfal.yunayu.domain.repository.TransactionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** [SubscriptionRepository] 的 Room 实现。 */
@Singleton
class SubscriptionRepositoryImpl @Inject constructor(
    private val database: YunayuDatabase,
    private val subscriptionDao: SubscriptionDao,
    private val transactions: TransactionRepository,
    private val reports: ReportRepository,
) : SubscriptionRepository {

    override fun observeAll(): Flow<List<Subscription>> =
        subscriptionDao.observeAll().map { entities -> entities.map { it.toDomain() } }

    override suspend fun getById(id: Long): Subscription? =
        subscriptionDao.getById(id)?.toDomain()

    override suspend fun add(subscription: Subscription): Long {
        val now = System.currentTimeMillis()
        val entity = subscription.toEntity(createdAt = now, updatedAt = now)
        return subscriptionDao.insert(entity.copy(id = 0L))
    }

    override suspend fun update(subscription: Subscription) {
        subscriptionDao.update(subscription.toEntity(subscription.createdAt, System.currentTimeMillis()))
    }

    override suspend fun postCharge(expected: Subscription, dueAt: Long, expense: Transaction): Long? =
        database.withTransaction {
            // 前一次点击或其他入口可能已经推进账期。只接受仍与用户操作时一致的那一期。
            val current = getById(expected.id) ?: return@withTransaction null
            if (current != expected || current.pendingChargeDueAt() != dueAt) return@withTransaction null
            require(expense.type == TransactionType.EXPENSE && expense.amountCents == current.amountCents)
            val id = transactions.add(expense)
            update(current.copy(lastPostedDueAt = dueAt, lastPostedAt = System.currentTimeMillis()))
            reports.invalidateWhereWindowContains(expense.occurredAt)
            id
        }

    override suspend fun delete(id: Long) {
        subscriptionDao.deleteById(id)
    }

    private fun Subscription.toEntity(createdAt: Long, updatedAt: Long): SubscriptionEntity =
        SubscriptionEntity(
            id = id,
            name = name.trim(),
            amountCents = amountCents,
            billingCycle = billingCycle.name,
            note = note?.trim()?.takeIf { it.isNotEmpty() },
            isActive = isActive,
            billingStartAt = billingStartAt,
            lastPostedDueAt = lastPostedDueAt,
            lastPostedAt = lastPostedAt,
            createdAt = createdAt,
            updatedAt = updatedAt,
            tagId = tagId,
            defaultAccountId = defaultAccountId,
        )

    private fun SubscriptionEntity.toDomain(): Subscription = Subscription(
        id = id,
        name = name,
        amountCents = amountCents,
        billingCycle = runCatching { SubscriptionBillingCycle.valueOf(billingCycle) }
            .getOrDefault(SubscriptionBillingCycle.MONTHLY),
        note = note,
        isActive = isActive,
        billingStartAt = billingStartAt.takeIf { it > 0L } ?: initialBillingStartAt(),
        lastPostedDueAt = lastPostedDueAt,
        lastPostedAt = lastPostedAt,
        createdAt = createdAt,
        updatedAt = updatedAt,
        tagId = tagId,
        defaultAccountId = defaultAccountId,
    )
}
