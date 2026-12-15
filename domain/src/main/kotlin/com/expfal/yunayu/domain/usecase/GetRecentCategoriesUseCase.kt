package com.expfal.yunayu.domain.usecase

import com.expfal.yunayu.domain.model.IncomeTags
import com.expfal.yunayu.domain.model.Tag
import com.expfal.yunayu.domain.model.TransactionType
import com.expfal.yunayu.domain.repository.TagRepository
import com.expfal.yunayu.domain.util.TagTreeLoader
import kotlinx.coroutines.CancellationException

/** 最近七天的高频叶子优先，按标签排序和收支方向补足；根名与分类面板共用同一次查询。 */
class GetRecentCategoriesUseCase(
    private val tagRepository: TagRepository,
) {

    data class Snapshot(
        val suggestions: List<Tag>,
        val rootNameById: Map<Long, String>,
        val tagsByRoot: Map<Tag, List<Tag>>,
    )

    suspend operator fun invoke(type: TransactionType, nowEpochMillis: Long = System.currentTimeMillis()): List<Tag> =
        load(type, nowEpochMillis).suggestions

    suspend fun load(type: TransactionType, nowEpochMillis: Long = System.currentTimeMillis()): Snapshot {
        val recent = try {
            tagRepository.getRecentUsedTags(nowEpochMillis - SEVEN_DAYS_MILLIS, type, DEFAULT_LIMIT)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
        val tree = TagTreeLoader.loadByRoot(tagRepository)
        val visible = tree.filterKeys { (it.name == IncomeTags.INCOME_ROOT_NAME) == (type == TransactionType.INCOME) }
        val parents = tree.filterValues { it.isNotEmpty() }.keys.mapTo(mutableSetOf()) { it.id }
        val fallback = visible.asSequence().flatMap { (root, children) -> children.ifEmpty { listOf(root) } }
        val suggestions = (recent.asSequence().filterNot { it.id in parents } + fallback)
            .distinctBy { it.id }
            .take(DEFAULT_LIMIT)
            .toList()
        return Snapshot(suggestions, tree.keys.associate { it.id to it.name }, visible)
    }

    private companion object {
        /** 最近常用标签回溯窗口：7 天（毫秒）。 */
        const val SEVEN_DAYS_MILLIS = 7L * 24 * 60 * 60 * 1000

        /** 快捷入口最多展示的标签数。 */
        const val DEFAULT_LIMIT = 4
    }
}
