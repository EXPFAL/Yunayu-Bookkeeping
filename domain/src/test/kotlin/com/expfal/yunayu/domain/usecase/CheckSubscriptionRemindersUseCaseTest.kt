package com.expfal.yunayu.domain.usecase

import com.expfal.yunayu.domain.model.Subscription
import com.expfal.yunayu.domain.model.SubscriptionBillingCycle
import com.expfal.yunayu.domain.model.Transaction
import com.expfal.yunayu.domain.repository.NotificationPreferencesRepository
import com.expfal.yunayu.domain.repository.SubscriptionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate
import java.time.ZoneId

class CheckSubscriptionRemindersUseCaseTest {

    private val zoneId = ZoneId.systemDefault()

    @Test
    fun `returns active subscriptions due within reminder window`() = runTest {
        val dueSoon = subscription(id = 1L, name = "Netflix", daysUntilDue = 3L)
        val dueToday = subscription(id = 2L, name = "iCloud", daysUntilDue = 0L)
        val later = subscription(id = 3L, name = "Gym", daysUntilDue = 4L)
        val paused = subscription(id = 4L, name = "Paused", daysUntilDue = 1L, active = false)
        val useCase = CheckSubscriptionRemindersUseCase(
            FakeSubscriptionRepository(listOf(dueSoon, dueToday, later, paused)),
            FakeNotificationPreferences(),
        )

        val reminders = useCase()

        assertEquals(listOf(1L, 2L), reminders.map { it.subscriptionId })
        assertEquals(
            CheckSubscriptionRemindersUseCase.reminderKey(1L, dueSoon.nextChargeDueAt()),
            reminders.first().reminderKey,
        )
    }

    @Test
    fun `skips reminders already marked sent`() = runTest {
        val dueSoon = subscription(id = 1L, name = "Netflix", daysUntilDue = 2L)
        val prefs = FakeNotificationPreferences().apply {
            sent += CheckSubscriptionRemindersUseCase.reminderKey(1L, dueSoon.nextChargeDueAt())
        }
        val useCase = CheckSubscriptionRemindersUseCase(
            FakeSubscriptionRepository(listOf(dueSoon)),
            prefs,
        )

        assertTrue(useCase().isEmpty())
    }

    private fun subscription(
        id: Long,
        name: String,
        daysUntilDue: Long,
        active: Boolean = true,
    ): Subscription {
        val startAt = LocalDate.now(zoneId)
            .plusDays(daysUntilDue)
            .atStartOfDay(zoneId)
            .toInstant()
            .toEpochMilli()
        return Subscription(
            id = id,
            name = name,
            amountCents = 1_500L,
            billingCycle = SubscriptionBillingCycle.MONTHLY,
            isActive = active,
            billingStartAt = startAt,
        )
    }

    private class FakeSubscriptionRepository(
        private val items: List<Subscription>,
    ) : SubscriptionRepository {
        override fun observeAll(): Flow<List<Subscription>> = flowOf(items)
        override suspend fun getById(id: Long): Subscription? = items.firstOrNull { it.id == id }
        override suspend fun add(subscription: Subscription): Long = 0L
        override suspend fun update(subscription: Subscription) = Unit
        override suspend fun postCharge(expected: Subscription, dueAt: Long, expense: Transaction): Long? = null
        override suspend fun delete(id: Long) = Unit
    }

    private class FakeNotificationPreferences : NotificationPreferencesRepository {
        val sent = mutableSetOf<String>()
        override suspend fun wasSubscriptionReminderSent(reminderKey: String): Boolean = reminderKey in sent
        override suspend fun markSubscriptionReminderSent(reminderKey: String) {
            sent += reminderKey
        }
        override suspend fun getSubscriptionReminderKeys(): Set<String> = sent
        override suspend fun replaceSubscriptionReminderKeys(keys: Set<String>) {
            sent.clear()
            sent += keys
        }
    }
}
