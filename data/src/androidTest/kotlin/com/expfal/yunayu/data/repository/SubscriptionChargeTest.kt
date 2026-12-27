package com.expfal.yunayu.data.repository

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.expfal.yunayu.data.local.YunayuDatabase
import com.expfal.yunayu.domain.model.Subscription
import com.expfal.yunayu.domain.model.SubscriptionBillingCycle
import com.expfal.yunayu.domain.model.Transaction
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SubscriptionChargeTest {
    private val db = Room.inMemoryDatabaseBuilder(
        InstrumentationRegistry.getInstrumentation().targetContext,
        YunayuDatabase::class.java,
    ).build()

    private fun repository() = SubscriptionRepositoryImpl(
        db,
        db.subscriptionDao(),
        TransactionRepositoryImpl(db.transactionDao(), db.accountDao()),
    )

    private suspend fun seed(): Subscription {
        val repo = repository()
        val id = repo.add(Subscription(name = "会员", amountCents = 300L, billingCycle = SubscriptionBillingCycle.MONTHLY))
        return requireNotNull(repo.getById(id))
    }

    @After
    fun close() = db.close()

    @Test
    fun concurrentChargesForSamePeriodCommitOnce() = runBlocking {
        val sub = seed()
        val due = sub.billingStartAt
        val ids = List(2) {
            async { repository().postCharge(sub, due, Transaction(amountCents = 300L, occurredAt = due)) }
        }.awaitAll()
        assertEquals(1, ids.filterNotNull().size)
        assertEquals(1, db.transactionDao().getAll().size)
        val updated = requireNotNull(repository().getById(sub.id))
        assertEquals(due, updated.billingStartAt)
        assertEquals(due, updated.lastPostedDueAt)
        assertTrue(updated.lastPostedAt != null)
    }

    @Test
    fun lateFailureRollsBackBothWrites() = runBlocking {
        val sub = seed()
        db.openHelper.writableDatabase.execSQL(
            "CREATE TRIGGER fail_sub_update BEFORE UPDATE OF last_posted_due_at ON subscriptions " +
                "BEGIN SELECT RAISE(ABORT, 'forced failure'); END",
        )
        val repo = repository()
        val error = runCatching {
            repo.postCharge(sub, sub.billingStartAt, Transaction(amountCents = 300L, occurredAt = sub.billingStartAt))
        }.exceptionOrNull()
        assertTrue(error.toString(), error?.message?.contains("forced failure") == true)
        assertTrue(db.transactionDao().getAll().isEmpty())
        assertNull(repo.getById(sub.id)?.lastPostedDueAt)
    }
}
