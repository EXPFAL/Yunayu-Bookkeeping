package com.expfal.yunayu.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import com.expfal.yunayu.data.local.entity.TagEntity
import com.expfal.yunayu.domain.model.Tag
import kotlinx.coroutines.flow.Flow

/** 标签 DAO（需求点见 SCAFFOLD.md 4.4）。 */
@Dao
interface TagDao {

    /** 按 parentId 查子节点；根节点查询传 `parentId = null`，按 sortOrder 升序。 */
    @Query("SELECT * FROM tags WHERE parent_id IS :parentId ORDER BY sort_order ASC")
    fun observeChildren(parentId: Long?): Flow<List<TagEntity>>

    /** 按 parentId 一次性查子节点（种子化校验等场景使用）。 */
    @Query("SELECT * FROM tags WHERE parent_id IS :parentId ORDER BY sort_order ASC")
    suspend fun getChildren(parentId: Long?): List<TagEntity>

    @Query("UPDATE tags SET sort_order = :sortOrder, updated_at = :updatedAt WHERE id = :tagId")
    suspend fun updateOrderById(tagId: Long, sortOrder: Int, updatedAt: Long): Int

    /** 只接受完整同级快照。拖拽期间若发生增删、移动或另一次排序，整批放弃；改名等非排序字段保留。 */
    @Transaction
    suspend fun updateSortOrder(tags: List<Tag>, updatedAt: Long) {
        if (tags.isEmpty()) return
        val parentId = tags.first().parentId
        val siblings = getChildren(parentId).associateBy { it.id }
        require(tags.size == siblings.size && tags.distinctBy { it.id }.size == tags.size) { "标签列表已变化" }
        tags.forEach { tag ->
            val current = siblings[tag.id]
            require(
                tag.parentId == parentId && current != null &&
                    current.createdAt == tag.createdAt && current.sortOrder == tag.sortOrder,
            ) { "标签列表已变化" }
        }
        tags.forEachIndexed { index, tag ->
            val timestamp = maxOf(updatedAt, siblings.getValue(tag.id).updatedAt)
            check(updateOrderById(tag.id, index, timestamp) == 1) { "标签排序未完整保存" }
        }
    }

    @Insert
    suspend fun insert(tag: TagEntity): Long

    @Insert
    suspend fun insertAll(tags: List<TagEntity>): List<Long>

    /** 全量加载标签（影响面计算时用于在内存中构建父子邻接表）。 */
    @Query("SELECT * FROM tags ORDER BY sort_order ASC, id ASC")
    suspend fun getAll(): List<TagEntity>

    /** 观察全部标签（任一增删改后重发），供标签管理树单 Flow 组装。 */
    @Query("SELECT * FROM tags ORDER BY sort_order ASC, id ASC")
    fun observeAll(): Flow<List<TagEntity>>

    /** 统计指定父节点下同名标签数量（重名校验，父节点为根不适用）。 */
    @Query("SELECT COUNT(*) FROM tags WHERE parent_id = :parentId AND name = :name")
    suspend fun countByName(parentId: Long, name: String): Int

    /** 取指定父节点下下一个可用 sortOrder（无子节点时从 0 开始）。 */
    @Query("SELECT COALESCE(MAX(sort_order), -1) + 1 FROM tags WHERE parent_id = :parentId")
    suspend fun nextSortOrder(parentId: Long): Int

    /** 按 id 重命名标签并更新 updatedAt，返回受影响行数（0 表示目标不存在）。 */
    @Query("UPDATE tags SET name = :name, updated_at = :updatedAt WHERE id = :tagId")
    suspend fun renameById(tagId: Long, name: String, updatedAt: Long): Int

    /** 按 id 删除标签（子树级联由外键 ON DELETE CASCADE 执行）。 */
    @Query("DELETE FROM tags WHERE id = :tagId")
    suspend fun deleteById(tagId: Long)

    /** 清空标签表（备份导入前使用）。 */
    @Query("DELETE FROM tags")
    suspend fun deleteAll()
}
