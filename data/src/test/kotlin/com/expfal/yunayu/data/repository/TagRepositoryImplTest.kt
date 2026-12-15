package com.expfal.yunayu.data.repository

import com.expfal.yunayu.data.local.dao.ReportDao
import com.expfal.yunayu.data.local.dao.TransactionDao
import com.expfal.yunayu.data.local.entity.ReportEntity
import com.expfal.yunayu.data.local.entity.TagEntity
import com.expfal.yunayu.domain.model.DuplicateTagNameException
import com.expfal.yunayu.domain.model.IncomeTags
import com.expfal.yunayu.domain.model.Tag
import com.expfal.yunayu.domain.model.TagDeleteImpact
import com.expfal.yunayu.domain.model.TransactionType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** [TagRepositoryImpl] 的 JVM 单元测试（手写 fake DAO + coroutines-test）。 */
class TagRepositoryImplTest {

    @Test
    fun `getChildren maps entities to domain models`() = runTest {
        val dao = FakeTagDao().apply {
            childrenByParent = mapOf(
                1L to listOf(
                    TagEntity(11L, "教材", 1L, 0, "📖", 100L, 200L),
                    TagEntity(12L, "考证", 1L, 1, null, 101L, 201L),
                ),
            )
        }
        val repository = repository(dao)

        val children = repository.getChildren(1L)

        assertEquals(2, children.size)
        assertEquals(
            Tag(id = 11L, name = "教材", parentId = 1L, sortOrder = 0, icon = "📖", createdAt = 100L, updatedAt = 200L),
            children[0],
        )
        assertEquals(
            Tag(id = 12L, name = "考证", parentId = 1L, sortOrder = 1, icon = null, createdAt = 101L, updatedAt = 201L),
            children[1],
        )
    }

    @Test
    fun `getChildren returns empty list for missing parent`() = runTest {
        val repository = repository()

        val children = repository.getChildren(999L)

        assertEquals(emptyList<Tag>(), children)
    }

    @Test
    fun `getRecentUsedTags maps rows to domain tags and passes through args`() = runTest {
        val transactionDao = FakeTransactionDao().apply {
            recentTagRows = listOf(
                TransactionDao.RecentTagRow(
                    tag = TagEntity(11L, "教材", 1L, 0, "📖", 100L, 200L),
                    usageCount = 5L,
                ),
                TransactionDao.RecentTagRow(
                    tag = TagEntity(12L, "考证", 1L, 1, null, 101L, 201L),
                    usageCount = 3L,
                ),
            )
        }
        val repository = repository(transactions = transactionDao)

        val tags = repository.getRecentUsedTags(sinceEpochMillis = 1000L, type = TransactionType.INCOME, limit = 4)

        assertEquals(
            listOf(
                Tag(id = 11L, name = "教材", parentId = 1L, sortOrder = 0, icon = "📖", createdAt = 100L, updatedAt = 200L),
                Tag(id = 12L, name = "考证", parentId = 1L, sortOrder = 1, icon = null, createdAt = 101L, updatedAt = 201L),
            ),
            tags,
        )
        assertEquals(listOf(Triple(1000L, "INCOME", 4)), transactionDao.recentFrequentTagsCalls)
    }

    @Test
    fun `getRecentUsedTags returns empty list when no rows`() = runTest {
        val repository = repository()

        val tags = repository.getRecentUsedTags(sinceEpochMillis = 0L, type = TransactionType.EXPENSE, limit = 4)

        assertEquals(emptyList<Tag>(), tags)
    }

    @Test
    fun `addSubTag inserts with next sort order and trimmed name`() = runTest {
        val dao = FakeTagDao().apply {
            countByNameResult = 0
            nextSortOrderByParent = mapOf(1L to 5)
            nextInsertId = 42L
        }
        val repository = repository(dao)

        val id = repository.addSubTag(parentId = 1L, name = "  教材  ", icon = "📖")

        assertEquals(42L, id)
        assertEquals(listOf(1L to "教材"), dao.countByNameCalls)
        assertEquals(1, dao.insertedTags.size)
        val inserted = dao.insertedTags.single()
        assertEquals("教材", inserted.name)
        assertEquals(1L, inserted.parentId)
        assertEquals(5, inserted.sortOrder)
        assertEquals("📖", inserted.icon)
        assertEquals(inserted.createdAt, inserted.updatedAt)
        assertTrue(inserted.createdAt > 0L)
    }

    @Test
    fun `addSubTag throws DuplicateTagNameException on duplicate name`() = runTest {
        val dao = FakeTagDao().apply { countByNameResult = 1 }
        val repository = repository(dao)

        val error = captureError { repository.addSubTag(1L, "教材") }

        assertEquals(DuplicateTagNameException::class.java, error?.javaClass)
    }

    @Test
    fun `addSubTag rejects blank name`() = runTest {
        val repository = repository()

        val error = captureError { repository.addSubTag(1L, "   ") }

        assertEquals(IllegalArgumentException::class.java, error?.javaClass)
        assertEquals("标签名不可为空", error?.message)
    }

    @Test
    fun `addRootTag inserts income root with null parent and root count sort order`() = runTest {
        val dao = FakeTagDao().apply {
            allTags = listOf(tagEntity(1L, "学习"), tagEntity(2L, "社交"))
            nextInsertId = 42L
        }
        val repository = repository(dao)

        val id = repository.addRootTag("  " + IncomeTags.INCOME_ROOT_NAME + "  ", "💰")

        assertEquals(42L, id)
        assertEquals(1, dao.insertedTags.size)
        val inserted = dao.insertedTags.single()
        assertEquals(IncomeTags.INCOME_ROOT_NAME, inserted.name)
        assertEquals(null, inserted.parentId)
        assertEquals(2, inserted.sortOrder)
        assertEquals("💰", inserted.icon)
        assertEquals(inserted.createdAt, inserted.updatedAt)
        assertTrue(inserted.createdAt > 0L)
    }

    @Test
    fun `addRootTag throws DuplicateTagNameException when root name exists`() = runTest {
        val dao = FakeTagDao().apply { allTags = listOf(tagEntity(1L, IncomeTags.INCOME_ROOT_NAME)) }
        val repository = repository(dao)

        val error = captureError { repository.addRootTag(IncomeTags.INCOME_ROOT_NAME, null) }

        assertEquals(DuplicateTagNameException::class.java, error?.javaClass)
    }

    @Test
    fun `addRootTag rejects blank name`() = runTest {
        val repository = repository()

        val error = captureError { repository.addRootTag("   ", null) }

        assertEquals(IllegalArgumentException::class.java, error?.javaClass)
        assertEquals("标签名不可为空", error?.message)
    }

    @Test
    fun `addRootTag rejects non-whitelisted name`() = runTest {
        val repository = repository()

        val error = captureError { repository.addRootTag("学习", null) }

        assertEquals(IllegalArgumentException::class.java, error?.javaClass)
        assertEquals("仅支持预置根类", error?.message)
    }

    @Test
    fun `renameTag rejects root tag`() = runTest {
        val dao = FakeTagDao().apply { allTags = listOf(tagEntity(1L, "学习")) }
        val repository = repository(dao)

        val error = captureError { repository.renameTag(1L, "新名") }

        assertEquals(IllegalArgumentException::class.java, error?.javaClass)
        assertEquals("根标签不可重命名", error?.message)
    }

    @Test
    fun `renameTag throws DuplicateTagNameException on sibling duplicate`() = runTest {
        val dao = FakeTagDao().apply {
            allTags = listOf(
                tagEntity(2L, "教材", 1L),
                tagEntity(3L, "考证", 1L),
            )
        }
        val repository = repository(dao)

        val error = captureError { repository.renameTag(3L, "教材") }

        assertEquals(DuplicateTagNameException::class.java, error?.javaClass)
    }

    @Test
    fun `renameTag renames non-root tag with trimmed name`() = runTest {
        val dao = FakeTagDao().apply { allTags = listOf(tagEntity(2L, "教材", 1L)) }
        val transactions = FakeTransactionDao().apply { occurredAtsByTagIdsResult = listOf(10L, 10L, 20L) }
        val reports = RecordingReportDao()
        val repository = repository(dao, transactions, reports)

        repository.renameTag(2L, "  高数  ")

        assertEquals(1, dao.renameCalls.size)
        val (id, name, updatedAt) = dao.renameCalls.single()
        assertEquals(2L, id)
        assertEquals("高数", name)
        assertTrue(updatedAt > 0L)
        assertEquals(listOf(listOf(2L)), transactions.occurredAtsByTagIdsCalls)
        assertEquals(listOf(10L, 20L), reports.invalidated)

        repository.renameTag(2L, " 高数 ")
        assertEquals(1, dao.renameCalls.size)
        assertEquals(listOf(10L, 20L), reports.invalidated)
    }

    @Test
    fun `renameTag throws when rename affects zero rows`() = runTest {
        val dao = FakeTagDao().apply {
            allTags = listOf(tagEntity(2L, "教材", 1L))
            renameResult = 0
        }
        val repository = repository(dao)

        val error = captureError { repository.renameTag(2L, "高数") }

        assertEquals(IllegalArgumentException::class.java, error?.javaClass)
        assertEquals("标签不存在：2", error?.message)
    }

    @Test
    fun `deleteTag rejects root tag`() = runTest {
        val dao = FakeTagDao().apply { allTags = listOf(tagEntity(1L, "学习")) }
        val repository = repository(dao)

        val error = captureError { repository.deleteTag(1L) }

        assertEquals(IllegalArgumentException::class.java, error?.javaClass)
        assertEquals("根标签不可删除", error?.message)
    }

    @Test
    fun `deleteTag deletes non-root tag by id`() = runTest {
        val dao = FakeTagDao().apply { allTags = listOf(tagEntity(2L, "教材", 1L)) }
        val repository = repository(dao)

        repository.deleteTag(2L)

        assertEquals(listOf(2L), dao.deleteCalls)
    }

    @Test
    fun `getDeleteImpact counts deep subtree beyond three levels`() = runTest {
        val dao = FakeTagDao().apply {
            allTags = listOf(
                tagEntity(1L, "学习"),
                tagEntity(2L, "教材", 1L),
                tagEntity(3L, "高数", 2L),
                tagEntity(4L, "习题", 3L),
                tagEntity(5L, "考证", 1L),
            )
        }
        val transactionDao = FakeTransactionDao().apply { countByTagIdsResult = 7 }
        val repository = repository(dao, transactionDao)

        val impact = repository.getDeleteImpact(2L)

        assertEquals(TagDeleteImpact(3, 7, listOf("教材", "高数", "习题")), impact)
        assertEquals(listOf(listOf(2L, 3L, 4L)), transactionDao.countByTagIdsCalls)
    }

    @Test
    fun `getDeleteImpact handles cyclic data without infinite loop`() = runTest {
        val dao = FakeTagDao().apply {
            allTags = listOf(
                tagEntity(2L, "A", 3L),
                tagEntity(3L, "B", 2L),
            )
        }
        val repository = repository(dao)

        val impact = repository.getDeleteImpact(2L)

        assertEquals(2, impact.subtreeNodeCount)
        assertEquals(listOf("A", "B"), impact.subtreeNames)
    }

    @Test
    fun `getDeleteImpact throws on missing tag`() = runTest {
        val repository = repository()

        val error = captureError { repository.getDeleteImpact(999L) }

        assertEquals(IllegalArgumentException::class.java, error?.javaClass)
        assertEquals("标签不存在：999", error?.message)
    }

    @Test
    fun `mergeTags delegates to executor after validation`() = runTest {
        val dao = FakeTagDao().apply {
            allTags = listOf(
                tagEntity(1L, "学习"),
                tagEntity(2L, "教材", 1L),
                tagEntity(3L, "考证", 1L),
            )
        }
        val executor = FakeTagMergeExecutor()
        val repository = repository(dao, executor = executor)

        repository.mergeTags(keepTagId = 2L, dropTagId = 3L)

        assertEquals(listOf(2L to 3L), executor.mergeCalls)
    }

    @Test
    fun `mergeTags rejects root tag`() = runTest {
        val dao = FakeTagDao().apply {
            allTags = listOf(tagEntity(1L, "学习"), tagEntity(2L, "教材", 1L))
        }
        val repository = repository(dao)

        val error = captureError { repository.mergeTags(keepTagId = 1L, dropTagId = 2L) }

        assertEquals(IllegalArgumentException::class.java, error?.javaClass)
        assertEquals("根标签不可合并", error?.message)
    }

    @Test
    fun `mergeTags rejects drop tag with children`() = runTest {
        val dao = FakeTagDao().apply {
            allTags = listOf(
                tagEntity(1L, "学习"),
                tagEntity(2L, "教材", 1L),
                tagEntity(3L, "高数", 2L),
                tagEntity(4L, "考证", 1L),
            )
        }
        val repository = repository(dao)

        val error = captureError { repository.mergeTags(keepTagId = 4L, dropTagId = 2L) }

        assertEquals(IllegalArgumentException::class.java, error?.javaClass)
        assertEquals("仅叶子标签可合并", error?.message)
    }

    @Test
    fun `mergeTags rejects missing tag`() = runTest {
        val dao = FakeTagDao().apply {
            allTags = listOf(tagEntity(1L, "学习"), tagEntity(2L, "教材", 1L))
        }
        val repository = repository(dao)

        val error = captureError { repository.mergeTags(keepTagId = 2L, dropTagId = 999L) }

        assertEquals(IllegalArgumentException::class.java, error?.javaClass)
        assertEquals("标签不存在：999", error?.message)
    }

    @Test
    fun `mergeTags rejects merging into itself`() = runTest {
        val dao = FakeTagDao().apply {
            allTags = listOf(tagEntity(1L, "学习"), tagEntity(2L, "教材", 1L))
        }
        val repository = repository(dao)

        val error = captureError { repository.mergeTags(keepTagId = 2L, dropTagId = 2L) }

        assertEquals(IllegalArgumentException::class.java, error?.javaClass)
        assertEquals("不可合并到自身", error?.message)
    }

    @Test
    fun `reordering a snapshot preserves newer names and icons`() = runTest {
        val dao = FakeTagDao().apply {
            allTags = listOf(tagEntity(11L, "旧名", 1L), tagEntity(12L, "考证", 1L, 1))
        }
        val repository = repository(dao)
        val snapshot = repository.getChildren(1L)
        dao.allTags = listOf(dao.allTags[0].copy(name = "新名", icon = "书"), dao.allTags[1])

        repository.updateSortOrder(snapshot.reversed())

        val persisted = repository.observeAll().first()
        assertEquals(listOf(12L, 11L), persisted.map { it.id })
        assertEquals(listOf(0, 1), persisted.map { it.sortOrder })
        assertEquals("新名", persisted.last().name)
        assertEquals("书", persisted.last().icon)
        assertTrue(persisted.all { it.updatedAt > 200L && it.createdAt == 100L })
    }

    @Test
    fun `stale or incomplete sibling snapshots are rejected without changing any sort order`() = runTest {
        val dao = FakeTagDao().apply {
            allTags = listOf(tagEntity(11L, "教材", 1L), tagEntity(12L, "考证", 1L, 1))
        }
        val repository = repository(dao)
        val original = repository.getChildren(1L)
        val (a, b) = original
        for (stale in listOf(
            listOf(b),
            listOf(b, b),
            listOf(b, a.copy(parentId = 2L)),
            listOf(b, a.copy(id = 99L)),
            listOf(b, a.copy(sortOrder = 2)),
        )) {
            assertTrue(captureError { repository.updateSortOrder(stale) } is IllegalArgumentException)
            assertEquals(original, repository.getChildren(1L))
        }
    }

    @Test
    fun `deleteTag invalidates reports for the current subtree excluding siblings`() = runTest {
        val dao = FakeTagDao().apply {
            allTags = listOf(tagEntity(2L, "教材", 1L), tagEntity(3L, "高数", 2L), tagEntity(4L, "其他", 1L))
        }
        val transactions = FakeTransactionDao().apply { occurredAtsByTagIdsResult = listOf(10L, 20L) }
        val reports = RecordingReportDao()
        val repository = repository(dao, transactions, reports)
        repository.getDeleteImpact(2L)
        dao.allTags += tagEntity(5L, "习题", 3L)

        repository.deleteTag(2L)

        assertEquals(listOf(listOf(2L, 3L, 5L)), transactions.occurredAtsByTagIdsCalls)
        assertEquals(listOf(10L, 20L), reports.invalidated)
        assertEquals(listOf(4L), repository.getAll().map { it.id })
    }

    private fun repository(
        tags: FakeTagDao = FakeTagDao(),
        transactions: FakeTransactionDao = FakeTransactionDao(),
        reports: RecordingReportDao = RecordingReportDao(),
        executor: FakeTagMergeExecutor = FakeTagMergeExecutor(),
    ) = TagRepositoryImpl(tags, transactions, executor, TagWriteTransaction { change -> change(reports) })

    private class RecordingReportDao : ReportDao {
        val invalidated = mutableListOf<Long>()

        override suspend fun invalidateDependentReports(epochMillis: Long, weekEnd: Long, monthEnd: Long, yearEnd: Long) {
            invalidated += epochMillis
        }

        override fun observeByType(type: String): Flow<List<ReportEntity>> = error("unused")
        override suspend fun getAll(): List<ReportEntity> = error("unused")
        override suspend fun getByKey(type: String, periodKey: String): ReportEntity? = error("unused")
        override suspend fun upsert(report: ReportEntity): Unit = error("unused")
        override suspend fun insertAll(reports: List<ReportEntity>): List<Long> = error("unused")
        override suspend fun deleteAll(): Unit = error("unused")
    }

    private fun tagEntity(id: Long, name: String, parentId: Long? = null, sortOrder: Int = 0) =
        TagEntity(id, name, parentId, sortOrder, null, 100L, 200L)

    private suspend fun captureError(block: suspend () -> Unit): Throwable? =
        try {
            block()
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            e
        }
}
