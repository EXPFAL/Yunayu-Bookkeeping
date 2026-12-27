package com.expfal.yunayu.domain.usecase

import com.expfal.yunayu.domain.model.ExpenseSeedTags
import com.expfal.yunayu.domain.model.Subscription
import com.expfal.yunayu.domain.model.Transaction
import com.expfal.yunayu.domain.repository.AccountRepository
import com.expfal.yunayu.domain.repository.SubscriptionRepository
import com.expfal.yunayu.domain.repository.TagRepository
import kotlin.math.min

/** [PostSubscriptionChargeUseCase] 执行结果。 */
sealed interface PostSubscriptionChargeResult {

    data class Success(val transactionId: Long, val subscriptionName: String) : PostSubscriptionChargeResult

    data object NotFound : PostSubscriptionChargeResult

    data object NothingToPost : PostSubscriptionChargeResult
}

/**
 * 将一笔订阅扣费记入交易流水，并记录该期对应的扣费日 [Subscription.lastPostedDueAt]。
 *
 * 扣费日由起始日与计费周期推算。标签优先用订阅自选 [Subscription.tagId]，
 * 未选或标签已删除时回退到「学习」根下「软件订阅」子标签（兼容旧名「订阅」）；账户优先用
 * [Subscription.defaultAccountId]，未选或账户已删除时使用调用方当场传入的账户。
 */
class PostSubscriptionChargeUseCase(
    private val subscriptionRepository: SubscriptionRepository,
    private val tagRepository: TagRepository,
    private val accountRepository: AccountRepository,
) {

    suspend operator fun invoke(
        subscriptionId: Long,
        accountId: Long? = null,
    ): PostSubscriptionChargeResult {
        val subscription = subscriptionRepository.getById(subscriptionId) ?: return PostSubscriptionChargeResult.NotFound
        val chargeDueAt = subscription.pendingChargeDueAt() ?: return PostSubscriptionChargeResult.NothingToPost
        val expense = Transaction(
            amountCents = subscription.amountCents,
            tagId = resolveChargeTagId(subscription.tagId),
            occurredAt = min(chargeDueAt, System.currentTimeMillis()),
            accountId = resolveChargeAccountId(subscription.defaultAccountId, accountId),
            note = buildNote(subscription),
        )
        val transactionId = subscriptionRepository.postCharge(subscription, chargeDueAt, expense)
            ?: return PostSubscriptionChargeResult.NothingToPost
        return PostSubscriptionChargeResult.Success(
            transactionId = transactionId,
            subscriptionName = subscription.name,
        )
    }

    private suspend fun resolveChargeTagId(preferredTagId: Long?): Long? {
        if (preferredTagId != null && tagRepository.getAll().any { it.id == preferredTagId }) {
            return preferredTagId
        }
        return resolveSubscriptionTagId()
    }

    private suspend fun resolveChargeAccountId(preferredAccountId: Long?, fallbackAccountId: Long?): Long? {
        if (preferredAccountId != null &&
            accountRepository.getAccounts().any { it.id == preferredAccountId }
        ) {
            return preferredAccountId
        }
        return fallbackAccountId
    }

    private suspend fun resolveSubscriptionTagId(): Long? {
        val studyRoot = tagRepository.getChildren(null)
            .find { it.name == ExpenseSeedTags.STUDY_ROOT_NAME } ?: return null
        val children = tagRepository.getChildren(studyRoot.id)
        return (
            children.find { it.name == ExpenseSeedTags.TAG_SUBSCRIPTION }
                ?: children.find { it.name == ExpenseSeedTags.TAG_SUBSCRIPTION_LEGACY }
            )?.id
    }

    private fun buildNote(subscription: Subscription): String {
        val base = "订阅：${subscription.name}"
        val extra = subscription.note?.trim().orEmpty()
        return if (extra.isEmpty()) base else "$base（$extra）"
    }
}
