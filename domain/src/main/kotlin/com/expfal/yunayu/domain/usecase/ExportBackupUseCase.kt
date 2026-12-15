package com.expfal.yunayu.domain.usecase

import com.expfal.yunayu.domain.backup.LedgerBackupCodec
import com.expfal.yunayu.domain.repository.BackupRepository
import java.io.File
import java.io.OutputStream

/** 快照成功后才打开目标，逐行写出 UTF-8 JSON 并关闭输出流。 */
class ExportBackupUseCase(
    private val backupRepository: BackupRepository,
) {

    suspend operator fun invoke(openOutput: () -> OutputStream) {
        val snapshot = backupRepository.loadSnapshot()
        openOutput().bufferedWriter().use { LedgerBackupCodec.encodeTo(snapshot, it) }
    }

    suspend operator fun invoke(targetFile: File): File {
        invoke {
            targetFile.parentFile?.mkdirs()
            targetFile.outputStream()
        }
        return targetFile
    }
}
