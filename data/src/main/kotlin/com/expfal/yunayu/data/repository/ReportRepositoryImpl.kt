package com.expfal.yunayu.data.repository

import com.expfal.yunayu.data.local.dao.ReportDao
import com.expfal.yunayu.data.local.entity.ReportEntity
import com.expfal.yunayu.domain.report.model.CategoryShare
import com.expfal.yunayu.domain.report.model.LocalInsight
import com.expfal.yunayu.domain.report.model.LocalInsightKind
import com.expfal.yunayu.domain.report.model.Report
import com.expfal.yunayu.domain.report.model.ReportPeriodType
import com.expfal.yunayu.domain.report.model.ReportStatus
import com.expfal.yunayu.domain.repository.ReportRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

/** [ReportRepository] 的 Room 实现。 */
@Singleton
class ReportRepositoryImpl @Inject constructor(
    private val reportDao: ReportDao,
) : ReportRepository {

    override fun observeByType(type: ReportPeriodType): Flow<List<Report>> =
        reportDao.observeByType(type.name).map { entities -> entities.map { it.toDomain() } }

    override suspend fun getByKey(periodType: ReportPeriodType, periodKey: String): Report? =
        reportDao.getByKey(periodType.name, periodKey)?.toDomain()

    override suspend fun upsert(report: Report) {
        reportDao.upsert(report.toEntity())
    }

    override suspend fun invalidateWhereWindowContains(epochMillis: Long) {
        reportDao.invalidateWhereWindowContains(epochMillis)
    }

    override suspend fun invalidateWhereAnyWindowContains(epochs: Collection<Long>) {
        for (epoch in epochs.distinct()) {
            reportDao.invalidateWhereWindowContains(epoch)
        }
    }

    private fun ReportEntity.toDomain(): Report = Report(
        id = id,
        periodType = runCatching { ReportPeriodType.valueOf(reportType) }
            .getOrDefault(ReportPeriodType.MONTHLY),
        periodKey = periodKey,
        windowStartMs = windowStartMs,
        windowEndMs = windowEndMs,
        incomeCents = incomeCents,
        expenseCents = expenseCents,
        topCategories = parseTopCategories(topCategories),
        prevIncomeCents = prevIncomeCents,
        prevExpenseCents = prevExpenseCents,
        analysisText = analysisText,
        localInsights = parseLocalInsights(localInsights),
        status = runCatching { ReportStatus.valueOf(status) }
            .getOrDefault(ReportStatus.FAILED),
        generatedAtMs = generatedAt,
    )

    private fun Report.toEntity(): ReportEntity = ReportEntity(
        id = id,
        reportType = periodType.name,
        periodKey = periodKey,
        windowStartMs = windowStartMs,
        windowEndMs = windowEndMs,
        incomeCents = incomeCents,
        expenseCents = expenseCents,
        topCategories = serializeTopCategories(topCategories),
        prevIncomeCents = prevIncomeCents,
        prevExpenseCents = prevExpenseCents,
        analysisText = analysisText,
        status = status.name,
        engine = ENGINE,
        contentVersion = CONTENT_VERSION,
        generatedAt = generatedAtMs,
        localInsights = serializeLocalInsights(localInsights),
    )

    companion object {
        /** 生成引擎标识：本地结构化 + 叙事（深读另写 analysisText）。 */
        const val ENGINE = "local"

        /** 报告内容版本（本地事实核 + 额度 Hero 口径）。 */
        const val CONTENT_VERSION = "2"

        /** JSON 序列化前缀，与 legacy `name:cents:percent;` 区分。 */
        private const val JSON_PREFIX = "j1:"

        /**
         * 序列化分类占比：`j1:` + JSONArray of `{n,c,p[,i]}`（未分类 `n` 为空串；可选 `i`=tagId）。
         * 名称可含任意字符，不再做冒号/分号转义。
         */
        internal fun serializeTopCategories(categories: List<CategoryShare>): String {
            val array = JSONArray()
            for (share in categories) {
                val obj = JSONObject()
                    .put("n", share.tagName.orEmpty())
                    .put("c", share.cents)
                    .put("p", share.percent)
                if (share.tagId != null) {
                    obj.put("i", share.tagId)
                }
                array.put(obj)
            }
            return JSON_PREFIX + array.toString()
        }

        /**
         * 反序列化分类占比：`j1:` 前缀走 JSON；否则按 legacy 分号格式。
         * 单个条目非法即跳过，整体失败回退空列表。
         */
        internal fun parseTopCategories(raw: String): List<CategoryShare> {
            if (raw.startsWith(JSON_PREFIX)) {
                return parseJsonTopCategories(raw.removePrefix(JSON_PREFIX))
            }
            return raw.split(';').mapNotNull { entry -> parseLegacyEntry(entry) }
        }

        /**
         * 序列化本地洞察：`j1:` + JSONArray of `{k,t,d}`（kind / title / detail）。
         */
        internal fun serializeLocalInsights(insights: List<LocalInsight>): String {
            val array = JSONArray()
            for (insight in insights) {
                array.put(
                    JSONObject()
                        .put("k", insight.kind.name)
                        .put("t", insight.title)
                        .put("d", insight.detail),
                )
            }
            return JSON_PREFIX + array.toString()
        }

        /**
         * 反序列化本地洞察：空串 / `[]` / 非法整体回退空列表；`j1:` 前缀可选。
         */
        internal fun parseLocalInsights(raw: String): List<LocalInsight> {
            if (raw.isBlank() || raw == "[]") return emptyList()
            val json = if (raw.startsWith(JSON_PREFIX)) raw.removePrefix(JSON_PREFIX) else raw
            return runCatching {
                val array = JSONArray(json)
                buildList {
                    for (i in 0 until array.length()) {
                        val obj = array.optJSONObject(i) ?: continue
                        val kindName = obj.optString("k", "")
                        val kind = runCatching { LocalInsightKind.valueOf(kindName) }.getOrNull()
                            ?: continue
                        val title = obj.optString("t", "")
                        val detail = obj.optString("d", "")
                        if (title.isEmpty()) continue
                        add(LocalInsight(kind = kind, title = title, detail = detail))
                    }
                }
            }.getOrDefault(emptyList())
        }

        private fun parseJsonTopCategories(json: String): List<CategoryShare> =
            runCatching {
                val array = JSONArray(json)
                buildList {
                    for (i in 0 until array.length()) {
                        val obj = array.optJSONObject(i) ?: continue
                        val cents = obj.optLong("c", Long.MIN_VALUE)
                        if (cents == Long.MIN_VALUE) continue
                        if (!obj.has("p")) continue
                        val percent = obj.optInt("p")
                        val name = obj.optString("n", "")
                        val tagId = if (obj.has("i") && !obj.isNull("i")) obj.optLong("i") else null
                        add(
                            CategoryShare(
                                tagName = name.takeIf { it.isNotEmpty() },
                                cents = cents,
                                percent = percent,
                                tagId = tagId,
                            ),
                        )
                    }
                }
            }.getOrDefault(emptyList())

        private fun parseLegacyEntry(entry: String): CategoryShare? {
            val parts = entry.split(':')
            if (parts.size != 3) return null
            val cents = parts[1].toLongOrNull() ?: return null
            val percent = parts[2].toIntOrNull() ?: return null
            return CategoryShare(
                tagName = parts[0].takeIf { it.isNotEmpty() },
                cents = cents,
                percent = percent,
            )
        }
    }
}
