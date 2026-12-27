package com.expfal.yunayu.data.repository

import android.database.sqlite.SQLiteConstraintException
import android.util.Log
import androidx.room.withTransaction
import com.expfal.yunayu.data.local.YunayuDatabase
import com.expfal.yunayu.data.local.dao.TagDao
import com.expfal.yunayu.data.local.dao.TransactionDao
import com.expfal.yunayu.data.local.entity.TagEntity
import com.expfal.yunayu.domain.model.DuplicateTagNameException
import com.expfal.yunayu.domain.model.IncomeTags
import com.expfal.yunayu.domain.model.Tag
import com.expfal.yunayu.domain.model.TagDeleteImpact
import com.expfal.yunayu.domain.model.TransactionType
import com.expfal.yunayu.domain.repository.TagRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** 在同一数据库事务中执行标签变更。 */
internal fun interface TagWriteTransaction {
    suspend fun run(change: suspend () -> Unit)
}

/** [TagRepository] 的 Room 实现。 */
@Singleton
class TagRepositoryImpl internal constructor(
    private val tagDao: TagDao,
    private val transactionDao: TransactionDao,
    private val tagWrite: TagWriteTransaction,
) : TagRepository {

    @Inject
    constructor(
        tagDao: TagDao,
        transactionDao: TransactionDao,
        database: YunayuDatabase,
    ) : this(
        tagDao,
        transactionDao,
        TagWriteTransaction { change ->
            database.withTransaction { change() }
        },
    )

    override fun observeChildren(parentId: Long?): Flow<List<Tag>> =
        tagDao.observeChildren(parentId).map { entities -> entities.map { it.toDomain() } }

    override fun observeAll(): Flow<List<Tag>> =
        tagDao.observeAll().map { entities -> entities.map { it.toDomain() } }

    override suspend fun getChildren(parentId: Long?): List<Tag> =
        tagDao.getChildren(parentId).map { it.toDomain() }

    override suspend fun getAll(): List<Tag> =
        tagDao.getAll().map { it.toDomain() }

    override suspend fun getRecentUsedTags(sinceEpochMillis: Long, type: TransactionType, limit: Int): List<Tag> =
        transactionDao.getRecentFrequentTags(sinceEpochMillis, type.name, limit).map { it.tag.toDomain() }

    override suspend fun updateSortOrder(tags: List<Tag>) {
        tagDao.updateSortOrder(tags, System.currentTimeMillis())
    }

    override suspend fun addSubTag(parentId: Long, name: String, icon: String?): Long {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "标签名不可为空" }
        return try {
            if (tagDao.countByName(parentId, trimmed) > 0) {
                throw DuplicateTagNameException("父标签 $parentId 下已存在同名标签「$trimmed」")
            }
            val sortOrder = tagDao.nextSortOrder(parentId)
            val now = System.currentTimeMillis()
            tagDao.insert(
                TagEntity(
                    id = 0L,
                    name = trimmed,
                    parentId = parentId,
                    sortOrder = sortOrder,
                    icon = icon,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
        } catch (e: SQLiteConstraintException) {
            Log.w(TAG, "Constraint violation while adding sub tag", e)
            throw DuplicateTagNameException("父标签 $parentId 下已存在同名标签「$trimmed」")
        }
    }

    override suspend fun addRootTag(name: String, icon: String?): Long {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "标签名不可为空" }
        require(trimmed == IncomeTags.INCOME_ROOT_NAME) { "仅支持预置根类" }
        val all = tagDao.getAll()
        if (all.any { it.parentId == null && it.name == trimmed }) {
            throw DuplicateTagNameException("根标签「$trimmed」已存在")
        }
        val sortOrder = all.count { it.parentId == null }
        val now = System.currentTimeMillis()
        return tagDao.insert(
            TagEntity(
                id = 0L,
                name = trimmed,
                parentId = null,
                sortOrder = sortOrder,
                icon = icon,
                createdAt = now,
                updatedAt = now,
            ),
        )
    }

    override suspend fun renameTag(tagId: Long, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) throw IllegalArgumentException("标签名不可为空")
        tagWrite.run {
            val all = tagDao.getAll()
            val target = all.firstOrNull { it.id == tagId }
                ?: throw IllegalArgumentException("标签不存在：$tagId")
            if (target.parentId == null) throw IllegalArgumentException("根标签不可重命名")
            if (target.name == trimmed) return@run
            if (all.any { it.id != tagId && it.parentId == target.parentId && it.name == trimmed }) {
                throw DuplicateTagNameException("父标签 ${target.parentId} 下已存在同名标签「$trimmed」")
            }
            val affected = tagDao.renameById(tagId, trimmed, System.currentTimeMillis())
            if (affected == 0) throw IllegalArgumentException("标签不存在：$tagId")
        }
    }

    override suspend fun getDeleteImpact(tagId: Long): TagDeleteImpact {
        val all = tagDao.getAll()
        val byId = all.associateBy { it.id }
        if (byId[tagId] == null) throw IllegalArgumentException("标签不存在：$tagId")
        val ids = subtreeIds(all, tagId)
        return TagDeleteImpact(
            subtreeNodeCount = ids.size,
            affectedTransactionCount = ids.chunked(TAG_ID_BATCH_SIZE).sumOf { transactionDao.countByTagIds(it) },
            subtreeNames = ids.map { byId.getValue(it).name },
        )
    }

    private fun subtreeIds(all: List<TagEntity>, tagId: Long): List<Long> {
        val childrenByParent = all.groupBy { it.parentId }
        val visited = linkedSetOf<Long>()
        val queue = ArrayDeque<Long>()
        queue.add(tagId)
        while (queue.isNotEmpty()) {
            val current = queue.removeFirst()
            if (!visited.add(current)) continue
            childrenByParent[current]?.forEach { queue.add(it.id) }
        }
        return visited.toList()
    }

    override suspend fun countTransactionsByTagIds(tagIds: Collection<Long>): Map<Long, Int> {
        if (tagIds.isEmpty()) return emptyMap()
        val ids = tagIds.distinct()
        val counted = transactionDao.countGroupedByTagIds(ids).associate { it.tagId to it.cnt }
        return ids.associateWith { counted[it] ?: 0 }
    }

    override suspend fun deleteTag(tagId: Long) {
        tagWrite.run {
            val all = tagDao.getAll()
            val target = all.firstOrNull { it.id == tagId }
                ?: throw IllegalArgumentException("标签不存在：$tagId")
            if (target.parentId == null) throw IllegalArgumentException("根标签不可删除")
            tagDao.deleteById(tagId)
        }
    }

    private fun TagEntity.toDomain(): Tag = Tag(
        id = id,
        name = name,
        parentId = parentId,
        sortOrder = sortOrder,
        icon = icon,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

    private companion object {
        const val TAG = "TagRepositoryImpl"
        const val TAG_ID_BATCH_SIZE = 900 // 兼容 SQLite 999 个绑定参数上限
    }
}
