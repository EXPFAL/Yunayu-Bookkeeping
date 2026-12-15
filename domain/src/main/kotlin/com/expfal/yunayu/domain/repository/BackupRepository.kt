package com.expfal.yunayu.domain.repository

import com.expfal.yunayu.domain.model.LedgerBackup

/** 账本备份仓储：加载快照与整库替换（不含 API Key）。 */
interface BackupRepository {

    /** 从本机 Room + DataStore 组装快照。 */
    suspend fun loadSnapshot(): LedgerBackup

    /**
     * 用 [backup] 整库替换本机账本与相关偏好。
     * 调用方须已校验 format / formatVersion / dbVersion。
     *
     * DataStore 与 Room 无法共事务：实现侧先写偏好再替换 Room；Room 失败时回滚偏好。
     * 进程若在「偏好已写、Room 未提交」之间被杀，仍可能留下 prefs≠库（跨存储固有窗口）。
     */
    suspend fun replaceWithSnapshot(backup: LedgerBackup)
}
