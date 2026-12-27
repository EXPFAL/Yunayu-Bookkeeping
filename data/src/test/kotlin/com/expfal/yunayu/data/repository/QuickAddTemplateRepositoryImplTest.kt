package com.expfal.yunayu.data.repository

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import com.expfal.yunayu.domain.model.QuickAddTemplate
import com.expfal.yunayu.domain.model.TransactionType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.io.File

/**
 * 常用记账模板 DataStore 读写语义的 JVM 单测（沿用 [NlApiConfigRepositoryImplTest] 的临时文件直测方式）。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class QuickAddTemplateRepositoryImplTest {

    @TempDir
    lateinit var tempDir: File

    @Test
    fun `returns empty list when never saved`() = runTest {
        val dataStore = newDataStore(backgroundScope, "empty.preferences_pb")

        assertTrue(dataStore.data.map { it.readQuickAddTemplates() }.first().isEmpty())
    }

    @Test
    fun `upsert assigns monotonic ids updates in place and preserves nulls`() = runTest {
        val dataStore = newDataStore(backgroundScope, "upsert.preferences_pb")
        var id1 = 0L
        var id2 = 0L
        dataStore.edit { prefs ->
            id1 = prefs.upsertQuickAddTemplate(
                QuickAddTemplate(
                    id = 0L,
                    name = "早餐",
                    amountCents = 700L,
                    type = TransactionType.EXPENSE,
                    tagId = null,
                    accountId = 5L,
                    note = "豆浆油条",
                ),
            )
            id2 = prefs.upsertQuickAddTemplate(
                QuickAddTemplate(
                    id = 0L,
                    name = "兼职",
                    amountCents = 20_000L,
                    type = TransactionType.INCOME,
                    tagId = 9L,
                    accountId = null,
                    note = "",
                ),
            )
        }
        assertEquals(1L, id1)
        assertEquals(2L, id2)

        dataStore.edit { prefs ->
            val updated = prefs.upsertQuickAddTemplate(
                QuickAddTemplate(
                    id = id1,
                    name = "食堂早餐",
                    amountCents = 850L,
                    type = TransactionType.EXPENSE,
                    tagId = 2L,
                    accountId = 5L,
                    note = "加鸡蛋",
                ),
            )
            assertEquals(id1, updated)
        }

        val loaded = dataStore.data.map { it.readQuickAddTemplates() }.first()
        assertEquals(2, loaded.size)
        assertEquals("食堂早餐", loaded[0].name)
        assertEquals(850L, loaded[0].amountCents)
        assertEquals(2L, loaded[0].tagId)
        assertEquals(TransactionType.INCOME, loaded[1].type)
        assertEquals(null, loaded[1].accountId)
    }

    @Test
    fun `delete removes only matching template and keeps next id monotonic`() = runTest {
        val dataStore = newDataStore(backgroundScope, "delete.preferences_pb")
        var id3 = 0L
        dataStore.edit { prefs ->
            val id1 = prefs.upsertQuickAddTemplate(
                QuickAddTemplate(0L, "A", 100L, TransactionType.EXPENSE, null, null, ""),
            )
            prefs.upsertQuickAddTemplate(
                QuickAddTemplate(0L, "B", 200L, TransactionType.EXPENSE, null, null, ""),
            )
            prefs.deleteQuickAddTemplate(id1)
            id3 = prefs.upsertQuickAddTemplate(
                QuickAddTemplate(0L, "C", 300L, TransactionType.EXPENSE, null, null, ""),
            )
        }

        val loaded = dataStore.data.map { it.readQuickAddTemplates() }.first()
        assertEquals(listOf(2L, 3L), loaded.map { it.id })
        assertEquals(3L, id3)
        assertEquals(listOf("B", "C"), loaded.map { it.name })
    }

    @Test
    fun `decode skips invalid transaction type and falls back on malformed json`() {
        val validWithInvalidRow = """
            [
              {"id":1,"name":"坏类型","amountCents":100,"type":"TRANSFER","tagId":null,"accountId":null,"note":""},
              {"id":2,"name":"咖啡","amountCents":1800,"type":"EXPENSE","tagId":3,"accountId":null,"note":"冰美式"}
            ]
        """.trimIndent()
        val decoded = decodeQuickAddTemplates(validWithInvalidRow)
        assertEquals(1, decoded.size)
        assertEquals(2L, decoded.single().id)
        assertEquals("咖啡", decoded.single().name)
        assertEquals(3L, decoded.single().tagId)
        assertEquals(null, decoded.single().accountId)

        assertTrue(decodeQuickAddTemplates("{not valid json").isEmpty())
    }

    @Test
    fun `replaceAll overwrites templates and advances next id`() = runTest {
        val dataStore = newDataStore(backgroundScope, "replace.preferences_pb")
        var nextId = 0L
        dataStore.edit { prefs ->
            prefs.replaceAllQuickAddTemplates(
                listOf(
                    QuickAddTemplate(5L, "午餐", 1500L, TransactionType.EXPENSE, 2L, 1L, "食堂"),
                ),
            )
            nextId = prefs.upsertQuickAddTemplate(
                QuickAddTemplate(0L, "奶茶", 1200L, TransactionType.EXPENSE, null, null, ""),
            )
        }
        val loaded = dataStore.data.map { it.readQuickAddTemplates() }.first()
        assertEquals(6L, nextId)
        assertEquals(listOf(5L, 6L), loaded.map { it.id })
    }

    private fun newDataStore(scope: CoroutineScope, fileName: String) = PreferenceDataStoreFactory.create(
        scope = scope,
        produceFile = { File(tempDir, fileName) },
    )
}
