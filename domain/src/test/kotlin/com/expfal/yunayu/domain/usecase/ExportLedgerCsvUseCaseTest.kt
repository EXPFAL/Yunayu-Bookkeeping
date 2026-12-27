package com.expfal.yunayu.domain.usecase

import com.expfal.yunayu.domain.model.BackupAccount
import com.expfal.yunayu.domain.model.BackupTag
import com.expfal.yunayu.domain.model.BackupTransaction
import com.expfal.yunayu.domain.model.BackupTransfer
import com.expfal.yunayu.domain.model.LedgerBackup
import com.expfal.yunayu.domain.repository.BackupRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDateTime
import java.time.ZoneId

class ExportLedgerCsvUseCaseTest {

    @Test
    fun `csv includes transactions and transfers with escaped notes`() {
        val zone = ZoneId.systemDefault()
        val morning = LocalDateTime.of(2026, 3, 1, 8, 30).atZone(zone).toInstant().toEpochMilli()
        val noon = LocalDateTime.of(2026, 3, 1, 12, 0).atZone(zone).toInstant().toEpochMilli()
        val snapshot = LedgerBackup(
            dbVersion = LedgerBackup.CURRENT_DB_VERSION,
            exportedAt = 1L,
            accounts = listOf(
                BackupAccount(1L, "微信", 1L, 0L),
                BackupAccount(2L, "现金", 1L, 0L),
            ),
            tags = listOf(BackupTag(10L, "餐饮", null, 0, null, 1L, 1L)),
            transactions = listOf(
                BackupTransaction(1L, 1250L, "EXPENSE", "午饭,加面", 10L, 1L, morning, morning),
            ),
            transfers = listOf(
                BackupTransfer(1L, 1L, 2L, 5000L, "取现", noon, noon),
            ),
            subscriptions = emptyList(),
            reports = emptyList(),
            monthlyBudgetCents = 0L,
            lastUsedAccountId = null,
            subscriptionReminderKeys = emptySet(),
        )
        val rows = ExportLedgerCsvUseCase(FakeBackupRepository(snapshot)).rows(snapshot)

        assertEquals(2, rows.size)
        assertTrue(rows[0].contains("支出"))
        assertTrue(rows[0].contains("12.50"))
        assertTrue(rows[0].contains("餐饮"))
        assertTrue(rows[0].contains("\"午饭,加面\""))
        assertTrue(rows[1].contains("转账"))
        assertTrue(rows[1].contains("微信 → 现金"))
    }

    @Test
    fun `csv prefixes formula-like notes and keeps integer cents`() {
        val snapshot = LedgerBackup(
            dbVersion = LedgerBackup.CURRENT_DB_VERSION,
            exportedAt = 1L,
            accounts = emptyList(),
            tags = emptyList(),
            transactions = listOf(
                BackupTransaction(1L, 199L, "EXPENSE", "=1+1", null, null, 1L, 1L),
            ),
            transfers = emptyList(),
            subscriptions = emptyList(),
            reports = emptyList(),
            monthlyBudgetCents = 0L,
            lastUsedAccountId = null,
            subscriptionReminderKeys = emptySet(),
        )
        val row = ExportLedgerCsvUseCase(FakeBackupRepository(snapshot)).rows(snapshot).single()
        assertTrue(row.contains("1.99"))
        assertTrue(row.contains("'=1+1"))
    }

    private class FakeBackupRepository(
        private val snapshot: LedgerBackup,
    ) : BackupRepository {
        override suspend fun loadSnapshot(): LedgerBackup = snapshot
        override suspend fun replaceWithSnapshot(backup: LedgerBackup) = Unit
    }
}
