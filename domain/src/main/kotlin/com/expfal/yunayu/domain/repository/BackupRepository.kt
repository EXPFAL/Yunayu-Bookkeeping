package com.expfal.yunayu.domain.repository

import com.expfal.yunayu.domain.model.LedgerBackup

/** 账本备份仓储：加载快照与整库替换（不含 API Key）。 */
interface BackupRepository {

    /** 从本机 Room + DataStore 组装快照。 */
    suspend fun loadSnapshot(): LedgerBackup

    /**
     * 用 [backup] 整库替换本机账本与相关偏好。
     * 调用方须已校验 format / formatVersion / dbVersion。
     * 实现侧先写 DataStore 偏好再 Room 整库替换；Room 失败时回滚偏好，避免「库已换、偏好仍旧」。
     */
    suspend fun replaceWithSnapshot(backup: LedgerBackup)
}
