package com.expfal.yunayu.domain.repository

import kotlinx.coroutines.flow.Flow

/** 上次成功 JSON 备份时间与首页提醒关闭状态。 */
interface BackupReminderRepository {

    fun observeLastSuccessfulBackupAt(): Flow<Long?>

    suspend fun markSuccessfulBackup(atEpochMillis: Long = System.currentTimeMillis())

    fun observeHomeHintDismissed(): Flow<Boolean>

    suspend fun dismissHomeHint()

    companion object {
        const val OVERDUE_AFTER_MS = 14L * 24 * 60 * 60 * 1000

        fun isOverdue(lastSuccessfulBackupAt: Long?, nowEpochMillis: Long = System.currentTimeMillis()): Boolean {
            val last = lastSuccessfulBackupAt ?: return true
            return nowEpochMillis - last > OVERDUE_AFTER_MS
        }
    }
}
