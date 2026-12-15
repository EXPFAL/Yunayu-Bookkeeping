package com.expfal.yunayu.data.local

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.expfal.yunayu.data.local.dao.AccountDao.AccountWithCountRow
import com.expfal.yunayu.data.local.entity.AccountEntity
import com.expfal.yunayu.data.local.entity.TransactionEntity
import com.expfal.yunayu.data.local.entity.TransferEntity
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.produceIn
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AccountDaoTest {

    private lateinit var database: YunayuDatabase

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext,
            YunayuDatabase::class.java,
        ).build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun joinedRows_keepZeroCountsAndStableOrder_ignoreTransfersAndUnassignedTransactions() = runBlocking {
        val later = AccountEntity(id = 1, name = "现金", createdAt = 20)
        val first = AccountEntity(id = 2, name = "微信", createdAt = 10, initialBalanceCents = 500)
        val second = AccountEntity(id = 3, name = "支付宝", createdAt = 10)
        database.accountDao().insertAll(listOf(later, second, first))
        database.transactionDao().insertAll(
            listOf(transaction(first.id), transaction(first.id).copy(type = "INCOME"), transaction(null)),
        )
        database.transferDao().insert(
            TransferEntity(
                fromAccountId = first.id,
                toAccountId = second.id,
                amountCents = 100,
                note = null,
                occurredAt = 1,
                createdAt = 1,
            ),
        )

        assertEquals(
            listOf(AccountWithCountRow(first, 2), AccountWithCountRow(second, 0), AccountWithCountRow(later, 0)),
            database.accountDao().observeWithTransactionCounts().first(),
        )
    }

    @Test
    fun oneSubscription_updatesAfterInsertReassignmentDeleteAndRename() = runBlocking {
        val first = AccountEntity(id = 1, name = "微信", createdAt = 10)
        val second = AccountEntity(id = 2, name = "现金", createdAt = 20)
        val accounts = database.accountDao()
        val transactions = database.transactionDao()
        accounts.insertAll(listOf(first, second))

        withTimeout(10_000L) {
            // 始终收集同一条 Room Flow，逐次等待失效通知，不通过重新查询获取下一帧。
            val snapshots = accounts.observeWithTransactionCounts().distinctUntilChanged().produceIn(this)
            try {
                val zero = listOf(AccountWithCountRow(first, 0), AccountWithCountRow(second, 0))
                assertEquals(zero, snapshots.receive())

                val item = transaction(first.id)
                val id = transactions.insert(item)
                assertEquals(listOf(AccountWithCountRow(first, 1), zero[1]), snapshots.receive())

                transactions.update(item.copy(id = id, accountId = second.id))
                assertEquals(listOf(zero[0], AccountWithCountRow(second, 1)), snapshots.receive())

                transactions.deleteById(id)
                assertEquals(zero, snapshots.receive())

                accounts.renameById(first.id, "银行卡")
                assertEquals(listOf(AccountWithCountRow(first.copy(name = "银行卡"), 0), zero[1]), snapshots.receive())
            } finally {
                snapshots.cancel()
            }
        }
    }

    private fun transaction(accountId: Long?) = TransactionEntity(
        amountCents = 100,
        type = "EXPENSE",
        note = null,
        tagId = null,
        accountId = accountId,
        occurredAt = 1,
        createdAt = 1,
    )
}
