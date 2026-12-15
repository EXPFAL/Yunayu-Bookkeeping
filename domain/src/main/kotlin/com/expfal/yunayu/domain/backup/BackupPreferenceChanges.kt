package com.expfal.yunayu.domain.backup

import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** 不同偏好文件无法与账本共事务。仅回滚尝试过的写入，单项回滚失败不影响其他项。 */
class BackupPreferenceChanges private constructor() {
    private val rollback = ArrayDeque<suspend () -> Unit>()

    suspend fun <T> set(previous: T, replacement: T, write: suspend (T) -> Unit) {
        if (previous == replacement) return
        // 写入可能已落盘，但协程在恢复执行前被取消。
        rollback.addFirst { write(previous) }
        write(replacement)
    }

    companion object {
        suspend fun applyAndCommit(block: suspend BackupPreferenceChanges.() -> Unit) {
            val changes = BackupPreferenceChanges()
            try {
                changes.block()
            } catch (failure: Throwable) {
                withContext(NonCancellable) {
                    for (undo in changes.rollback) {
                        runCatching { undo() }.onFailure { failure.addSuppressed(it) }
                    }
                }
                throw failure
            }
        }
    }
}
