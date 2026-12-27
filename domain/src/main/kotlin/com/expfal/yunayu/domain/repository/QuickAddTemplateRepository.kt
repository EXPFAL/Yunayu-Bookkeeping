package com.expfal.yunayu.domain.repository

import com.expfal.yunayu.domain.model.QuickAddTemplate
import kotlinx.coroutines.flow.Flow

/** 常用记账模板仓储，本机 DataStore 保存。 */
interface QuickAddTemplateRepository {

    fun observeAll(): Flow<List<QuickAddTemplate>>

    suspend fun upsert(template: QuickAddTemplate): Long

    suspend fun delete(id: Long)

    /** 整表替换常用记账模板（备份恢复 / 回滚使用）。 */
    suspend fun replaceAll(templates: List<QuickAddTemplate>) = Unit
}
