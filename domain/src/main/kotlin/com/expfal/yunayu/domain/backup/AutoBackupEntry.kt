package com.expfal.yunayu.domain.backup

import com.expfal.yunayu.domain.model.AutoBackupConfig

/** SAF 目录中的自动备份文件摘要。 */
data class AutoBackupEntry(
    val id: String,
    val displayName: String,
    val lastModifiedMs: Long,
)

/**
 * 选出超过滚动保留上限的旧自动备份文件。
 *
 * 仅匹配前缀 [AutoBackupConfig.AUTO_BACKUP_PREFIX] 且后缀 [AutoBackupConfig.AUTO_BACKUP_SUFFIX] 的文件，
 * 绝不触碰用户目录里的其他文件或手动备份。
 */
fun selectAutoBackupEntriesToDelete(
    entries: List<AutoBackupEntry>,
    maxKeepCount: Int = AutoBackupConfig.DEFAULT_MAX_KEEP_COUNT,
): List<AutoBackupEntry> {
    val keep = maxKeepCount.coerceAtLeast(1)
    val candidates = entries
        .filter { entry ->
            entry.displayName.startsWith(AutoBackupConfig.AUTO_BACKUP_PREFIX) &&
                entry.displayName.endsWith(AutoBackupConfig.AUTO_BACKUP_SUFFIX)
        }
        .sortedWith(
            compareByDescending<AutoBackupEntry> { it.displayName }
                .thenByDescending { it.lastModifiedMs },
        )
    return if (candidates.size <= keep) emptyList() else candidates.drop(keep)
}
