package com.expfal.yunayu.domain.backup

import com.expfal.yunayu.domain.model.BackupAccount
import com.expfal.yunayu.domain.model.BackupQuickAddTemplate
import com.expfal.yunayu.domain.model.BackupReport
import com.expfal.yunayu.domain.model.BackupSubscription
import com.expfal.yunayu.domain.model.BackupTag
import com.expfal.yunayu.domain.model.BackupTransaction
import com.expfal.yunayu.domain.model.BackupTransfer
import com.expfal.yunayu.domain.model.LedgerBackup
import com.expfal.yunayu.domain.repository.BackupRepository
import com.expfal.yunayu.domain.usecase.ExportBackupUseCase
import com.expfal.yunayu.domain.usecase.ImportBackupUseCase
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.ByteArrayOutputStream

class LedgerBackupCodecTest {

    @Test
    fun `encode decode roundtrip preserves ledger fields`() {
        val original = sampleBackup()
        val json = LedgerBackupCodec.encode(original)
        assertTrue(!json.contains("apiKey", ignoreCase = true))
        val decoded = LedgerBackupCodec.decode(json)
        assertEquals(original, decoded)
    }

    @Test
    fun `roundtrips quick add templates and theme mode and tolerates older backups without them`() = runTest {
        val original = sampleBackup().copy(
            quickAddTemplates = listOf(
                BackupQuickAddTemplate(1L, "早餐", 800L, "EXPENSE", 11L, 1L, "豆浆"),
            ),
            themeMode = "DARK",
        )
        val json = LedgerBackupCodec.encode(original)
        assertEquals(original, LedgerBackupCodec.decode(json))

        val legacyJson = json
            .replace(""","quickAddTemplates":[{"id":1,"name":"早餐","amountCents":800,"type":"EXPENSE","tagId":11,"accountId":1,"note":"豆浆"}]""", "")
            .replace(""","themeMode":"DARK"""", "")
        val repo = FakeBackupRepository()
        ImportBackupUseCase(repo)(legacyJson)
        assertEquals(emptyList<BackupQuickAddTemplate>(), repo.restored?.quickAddTemplates)
        assertEquals(null, repo.restored?.themeMode)

        val badTheme = json.replace("DARK", "INVALID_THEME")
        assertTrue(runCatching { ImportBackupUseCase(repo)(badTheme) }.exceptionOrNull() is IllegalArgumentException)
    }

    @Test
    fun `integers outside double precision and escaped notes survive a round trip`() {
        val backup = sampleBackup()
        val original = backup.copy(
            accounts = listOf(backup.accounts.single().copy(initialBalanceCents = Long.MIN_VALUE)),
            transactions = listOf(
                backup.transactions.single().copy(
                    id = 9_007_199_254_740_993L,
                    amountCents = Long.MAX_VALUE - 1,
                    note = "书📚\n\"\t\\\u0000",
                ),
            ),
        )
        assertEquals(original, LedgerBackupCodec.decode(LedgerBackupCodec.encode(original)))
    }

    @Test
    fun `stream roundtrip restores all six tables with parents before children`() = runTest {
        val sample = sampleBackup()
        val original = sample.copy(
            accounts = sample.accounts + BackupAccount(2L, "现金", 2L, -50L),
            tags = sample.tags.reversed(),
            transactions = List(2_000) { sample.transactions.single().copy(id = it + 1L, note = "书📚\n$it") },
            transfers = listOf(BackupTransfer(1L, 1L, 2L, 500L, null, 2L, 3L)),
            subscriptions = listOf(
                BackupSubscription(
                    1L, "会员", 250L, "YEARLY", null, false, 1L, 2L, null, 1L, 2L,
                    tagId = 11L, defaultAccountId = 1L,
                ),
            ),
            reports = listOf(
                BackupReport(
                    1L, "MONTHLY", "2026-01", 1L, 2L, 100L, 20L, "j1:[]", 0L, 0L,
                    "复盘", "SUCCESS", "local", "2", 10L, "j1:[]",
                ),
            ),
        )
        val bytes = ByteArrayOutputStream()
        val export = ExportBackupUseCase(FakeBackupRepository(original))
        export { bytes }
        val target = FakeBackupRepository()
        ImportBackupUseCase(target)(bytes.toByteArray().inputStream())
        assertEquals(original.copy(tags = sample.tags), target.restored)
    }

    @Test
    fun `malformed backups cannot replace the ledger`() = runTest {
        val repo = FakeBackupRepository()
        val restore = ImportBackupUseCase(repo)
        val json = LedgerBackupCodec.encode(sampleBackup())
        val corrupt = listOf(
            json.replace("\"transactions\"", "\"lostTransactions\""),
            json.replace("\"accounts\":", "\"accounts\":null,\"other\":"),
            json.replace("\"reports\":[]", "\"reports\":{}"),
            json.replace("\"subscriptions\":[],", ""),
            json.replace("\"transfers\":[]", "\"transfers\":[],\"transfers\":[]"),
            json.replace("\"dbVersion\":${LedgerBackup.CURRENT_DB_VERSION}", "\"dbVersion\":4294967306"),
            json.replace("\"amountCents\":500", "\"amountCents\":500.5"),
            json.replace("\"amountCents\":500", "\"amountCents\":9223372036854775808"),
            json.replace("\"initialBalanceCents\":100", "\"initialBalanceCents\":\"100\""),
            json.replace("EXPENSE", "UNSUPPORTED"),
            json.replace("\"amountCents\":500", "\"amountCents\":0"),
            json.replace("\"occurredAt\":2,", ""),
            json.replace("\"parentId\":null", "\"parentId\":11"),
            json.replace("\"parentId\":10", "\"parentId\":999"),
            json.replace("\"id\":11", "\"id\":10"),
            json.replace("\"tagId\":11", "\"tagId\":999"),
            json.replace("\"accountId\":1", "\"accountId\":999"),
            json.replace("[\"k1\"]", "[null]"),
            json + "!",
        )
        for ((index, input) in corrupt.withIndex()) {
            val failure = runCatching { restore(input) }.exceptionOrNull()
            assertTrue(failure is IllegalArgumentException, "case $index: $failure")
        }
        assertEquals(0, repo.replaceCount)
    }

    @Test
    fun `v7 can omit the subscriptions table`() = runTest {
        val repo = FakeBackupRepository()
        val json = LedgerBackupCodec.encode(sampleBackup().copy(dbVersion = 7))
        ImportBackupUseCase(repo)(json.replace("\"subscriptions\":[],", ""))
        assertEquals(1, repo.replaceCount)
    }

    @Test
    fun `decode rejects missing format`() {
        val error = runCatching {
            LedgerBackupCodec.decode("""{"formatVersion":1,"dbVersion":10,"exportedAt":1}""")
        }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
    }

    @Test
    fun `old subscription backup without optional fields decodes as null`() {
        val json = LedgerBackupCodec.encode(
            sampleBackup().copy(
                dbVersion = 10,
                subscriptions = listOf(
                    BackupSubscription(1L, "会员", 250L, "YEARLY", null, true, 1L, null, null, 1L, 2L),
                ),
            ),
        ).replace(",\"tagId\":null,\"defaultAccountId\":null", "")
        val decoded = LedgerBackupCodec.decode(json)
        assertEquals(null, decoded.subscriptions.single().tagId)
        assertEquals(null, decoded.subscriptions.single().defaultAccountId)
    }

    @Test
    fun `decode missing prefs fields defaults budget zero and empty reminders`() {
        val json = """
            {
              "format":"yunayu-backup",
              "formatVersion":1,
              "dbVersion":7,
              "exportedAt":1,
              "accounts":[],
              "tags":[],
              "transactions":[],
              "transfers":[],
              "subscriptions":[],
              "reports":[]
            }
        """.trimIndent()
        val decoded = LedgerBackupCodec.decode(json)
        assertEquals(0L, decoded.monthlyBudgetCents)
        assertEquals(null, decoded.lastUsedAccountId)
        assertTrue(decoded.subscriptionReminderKeys.isEmpty())
    }

    @Test
    fun `import rejects wrong format`() = runTest {
        val repo = FakeBackupRepository()
        val useCase = ImportBackupUseCase(repo)
        val bad = sampleBackup().copy(format = "other")
        val error = runCatching { useCase(LedgerBackupCodec.encode(bad)) }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
        assertEquals(0, repo.replaceCount)
    }

    @Test
    fun `import accepts older supported dbVersion`() = runTest {
        val repo = FakeBackupRepository()
        val useCase = ImportBackupUseCase(repo)
        val older = sampleBackup().copy(dbVersion = LedgerBackup.MIN_SUPPORTED_DB_VERSION)
        useCase(LedgerBackupCodec.encode(older))
        assertEquals(1, repo.replaceCount)
    }

    @Test
    fun `import rejects future dbVersion`() = runTest {
        val repo = FakeBackupRepository()
        val useCase = ImportBackupUseCase(repo)
        val bad = sampleBackup().copy(dbVersion = LedgerBackup.CURRENT_DB_VERSION + 1)
        val error = runCatching { useCase(LedgerBackupCodec.encode(bad)) }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
        assertEquals(0, repo.replaceCount)
    }

    @Test
    fun `import rejects too old dbVersion`() = runTest {
        val repo = FakeBackupRepository()
        val useCase = ImportBackupUseCase(repo)
        val bad = sampleBackup().copy(dbVersion = LedgerBackup.MIN_SUPPORTED_DB_VERSION - 1)
        val error = runCatching { useCase(LedgerBackupCodec.encode(bad)) }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
        assertEquals(0, repo.replaceCount)
    }

    @Test
    fun `export use case returns codec json`() = runTest {
        val snap = sampleBackup()
        val repo = FakeBackupRepository(snap)
        val file = kotlin.io.path.createTempFile("yunayu-export", ".json").toFile()
        try {
            ExportBackupUseCase(repo)(file)
            assertEquals(snap.accounts, LedgerBackupCodec.decode(file.readText()).accounts)
        } finally {
            file.delete()
        }
    }

    @Test
    fun `import use case replaces on valid json`() = runTest {
        val repo = FakeBackupRepository()
        ImportBackupUseCase(repo)(LedgerBackupCodec.encode(sampleBackup()))
        assertEquals(1, repo.replaceCount)
    }

    private fun sampleBackup() = LedgerBackup(
        dbVersion = LedgerBackup.CURRENT_DB_VERSION,
        exportedAt = 1_700_000_000_000L,
        accounts = listOf(
            BackupAccount(1L, "微信", 1L, 100L),
        ),
        tags = listOf(
            BackupTag(10L, "学习", null, 0, null, 1L, 1L),
            BackupTag(11L, "教材", 10L, 0, null, 1L, 1L),
        ),
        transactions = listOf(
            BackupTransaction(100L, 500L, "EXPENSE", "书", 11L, 1L, 2L, 3L),
        ),
        transfers = emptyList(),
        subscriptions = emptyList(),
        reports = emptyList(),
        monthlyBudgetCents = 200_00L,
        lastUsedAccountId = 1L,
        subscriptionReminderKeys = setOf("k1"),
    )

    private class FakeBackupRepository(
        private val snapshot: LedgerBackup = LedgerBackup(
            dbVersion = LedgerBackup.CURRENT_DB_VERSION,
            exportedAt = 0L,
            accounts = emptyList(),
            tags = emptyList(),
            transactions = emptyList(),
            transfers = emptyList(),
            subscriptions = emptyList(),
            reports = emptyList(),
            monthlyBudgetCents = 0L,
            lastUsedAccountId = null,
            subscriptionReminderKeys = emptySet(),
        ),
    ) : BackupRepository {
        var replaceCount = 0
            private set
        var restored: LedgerBackup? = null
            private set

        override suspend fun loadSnapshot(): LedgerBackup = snapshot

        override suspend fun replaceWithSnapshot(backup: LedgerBackup) {
            restored = backup
            replaceCount++
        }
    }
}
