package com.expfal.yunayu.data.repository

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.expfal.yunayu.data.local.YunayuDatabase
import com.expfal.yunayu.data.local.entity.TagEntity
import com.expfal.yunayu.data.local.entity.TransactionEntity
import com.expfal.yunayu.domain.util.TimeWindows
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TagMutationTest {
    private val db = Room.inMemoryDatabaseBuilder(
        InstrumentationRegistry.getInstrumentation().targetContext,
        YunayuDatabase::class.java,
    ).build()
    private val tags = db.tagDao()
    private val transactions = db.transactionDao()
    private val repo = TagRepositoryImpl(tags, transactions, db)

    @After
    fun close() = db.close()

    @Test
    fun reorderEmitsWholeLevelWithoutOverwritingConcurrentRename() = runBlocking {
        val root = addTag("学习")
        val first = addTag("教材", root)
        val second = addTag("考证", root, 1)
        val snapshot = repo.getChildren(root)
        repo.renameTag(first, "新名")

        val emissions = withTimeout(5_000L) {
            repo.observeAll().distinctUntilChanged().onEach { all ->
                if (all.single { it.id == first }.sortOrder == 0) repo.updateSortOrder(snapshot.reversed())
            }.take(2).toList()
        }
        val children = emissions.last().filter { it.parentId == root }
        assertEquals(listOf(second, first), children.map { it.id })
        assertEquals(listOf(0, 1), children.map { it.sortOrder })
        assertEquals("新名", children.last().name)
    }

    @Test
    fun secondSortWriteFailureRollsBackEntireLevel() = runBlocking {
        val root = addTag("学习")
        val first = addTag("教材", root)
        addTag("考证", root, 1)
        val before = repo.getChildren(root)
        abortOn("UPDATE OF sort_order ON tags WHEN OLD.id = $first")

        assertForcedFailure { repo.updateSortOrder(before.reversed()) }
        assertEquals(before, repo.getChildren(root))
    }

    @Test
    fun subtreeDeletionNullsTransactionTags() = runBlocking {
        val parent = addTag("教材", addTag("学习"))
        val child = addTag("高数", parent)
        addTransaction(parent, "2025-01")
        addTransaction(child, "2026-01")

        repo.renameTag(parent, "书本")
        assertEquals("书本", tags.getAll().single { it.id == parent }.name)

        repo.deleteTag(parent)
        val remaining = transactions.getAll()
        assertEquals(2, remaining.size)
        remaining.forEach { assertNull(it.tagId) }
    }

    private fun abortOn(event: String) {
        db.openHelper.writableDatabase.execSQL(
            "CREATE TRIGGER fail_write BEFORE $event BEGIN SELECT RAISE(ABORT, 'forced failure'); END",
        )
    }

    private suspend fun assertForcedFailure(block: suspend () -> Unit) {
        val failure = runCatching { block() }.exceptionOrNull()
        assertTrue(failure.toString(), failure?.message?.contains("forced failure") == true)
    }

    private suspend fun addTag(name: String, parent: Long? = null, order: Int = 0) =
        tags.insert(TagEntity(0, name, parent, order, null, 100L, 100L))

    private suspend fun addTransaction(tagId: Long, month: String) {
        val epoch = TimeWindows.monthWindowByKey(month).startInclusiveMs
        transactions.insert(
            TransactionEntity(
                amountCents = 100,
                type = "EXPENSE",
                note = null,
                tagId = tagId,
                occurredAt = epoch,
                createdAt = epoch,
            ),
        )
    }
}
