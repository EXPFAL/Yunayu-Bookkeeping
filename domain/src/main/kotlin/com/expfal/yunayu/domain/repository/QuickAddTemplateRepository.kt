package com.expfal.yunayu.domain.repository

import com.expfal.yunayu.domain.model.QuickAddTemplate
import kotlinx.coroutines.flow.Flow

/** 常用记账模板仓储，本机 DataStore 保存。 */
interface QuickAddTemplateRepository {

    fun observeAll(): Flow<List<QuickAddTemplate>>

    suspend fun upsert(template: QuickAddTemplate): Long

    suspend fun delete(id: Long)
}
