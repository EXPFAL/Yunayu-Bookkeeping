package com.expfal.yunayu.domain.usecase

import com.expfal.yunayu.domain.backup.LedgerBackupCodec
import com.expfal.yunayu.domain.model.LedgerBackup
import com.expfal.yunayu.domain.repository.BackupRepository

/**
 * 从 JSON 整库替换本机账本。
 *
 * 校验 [LedgerBackup.FORMAT]、[LedgerBackup.FORMAT_VERSION]，以及
 * [LedgerBackup.dbVersion] ∈ [[LedgerBackup.MIN_SUPPORTED_DB_VERSION], [LedgerBackup.CURRENT_DB_VERSION]]。
 * 旧版备份在字段齐全（或编解码侧有默认值）时允许导入；高于当前 schema 的版本拒绝。失败抛
 * [IllegalArgumentException]，不写入。
 */
class ImportBackupUseCase(
    private val backupRepository: BackupRepository,
) {

    suspend operator fun invoke(json: String) {
        val backup = LedgerBackupCodec.decode(json)
        require(backup.format == LedgerBackup.FORMAT) {
            "unsupported backup format: ${backup.format}"
        }
        require(backup.formatVersion == LedgerBackup.FORMAT_VERSION) {
            "unsupported backup formatVersion: ${backup.formatVersion}"
        }
        require(backup.dbVersion in LedgerBackup.MIN_SUPPORTED_DB_VERSION..LedgerBackup.CURRENT_DB_VERSION) {
            if (backup.dbVersion > LedgerBackup.CURRENT_DB_VERSION) {
                "backup dbVersion ${backup.dbVersion} is newer than current ${LedgerBackup.CURRENT_DB_VERSION}"
            } else {
                "backup dbVersion ${backup.dbVersion} is older than supported minimum ${LedgerBackup.MIN_SUPPORTED_DB_VERSION}"
            }
        }
        backupRepository.replaceWithSnapshot(backup)
    }
}
