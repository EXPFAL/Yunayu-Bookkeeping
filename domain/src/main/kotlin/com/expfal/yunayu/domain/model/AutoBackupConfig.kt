package com.expfal.yunayu.domain.model

/** 本地定时自动备份配置（基于 SAF 目录，零新增危险权限）。 */
data class AutoBackupConfig(
    val enabled: Boolean = false,
    val treeUri: String? = null,
    val folderLabel: String? = null,
    val maxKeepCount: Int = DEFAULT_MAX_KEEP_COUNT,
    val lastRunAt: Long? = null,
    val lastError: String? = null,
) {
    val hasDirectory: Boolean
        get() = !treeUri.isNullOrBlank()

    companion object {
        const val AUTO_BACKUP_PREFIX = "yunayu-auto-backup-"
        const val AUTO_BACKUP_SUFFIX = ".json"
        const val DEFAULT_MAX_KEEP_COUNT = 5
    }
}
