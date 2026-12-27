package com.expfal.yunayu.ui.screen.backup

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expfal.yunayu.domain.repository.BackupReminderRepository
import com.expfal.yunayu.domain.usecase.ExportBackupUseCase
import com.expfal.yunayu.domain.usecase.ExportLedgerCsvUseCase
import com.expfal.yunayu.domain.usecase.ImportBackupUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream
import javax.inject.Inject

data class BackupUiState(
    val busy: Boolean = false,
    val message: String? = null,
    val error: String? = null,
    val lastSuccessfulBackupAt: Long? = null,
    val backupOverdue: Boolean = false,
)

@HiltViewModel
class BackupViewModel @Inject constructor(
    private val exportBackupUseCase: ExportBackupUseCase,
    private val exportLedgerCsvUseCase: ExportLedgerCsvUseCase,
    private val importBackupUseCase: ImportBackupUseCase,
    private val backupReminderRepository: BackupReminderRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(BackupUiState())
    val uiState: StateFlow<BackupUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            backupReminderRepository.observeLastSuccessfulBackupAt().collect { last ->
                _uiState.value = _uiState.value.copy(
                    lastSuccessfulBackupAt = last,
                    backupOverdue = BackupReminderRepository.isOverdue(last),
                )
            }
        }
    }

    fun onExport(openOutput: () -> OutputStream) = runBackup("导出", "备份文件已保存") {
        exportBackupUseCase(openOutput)
        backupReminderRepository.markSuccessfulBackup()
    }

    fun onExportCsv(openOutput: () -> OutputStream) = runBackup("导出 CSV", "CSV 已保存") {
        exportLedgerCsvUseCase(openOutput)
    }

    /** 只在用户确认替换后打开文件。 */
    fun onImport(openInput: () -> InputStream) = runBackup("恢复", "恢复完成。API 设置未更改。") {
        importBackupUseCase(openInput())
    }

    private fun runBackup(operation: String, success: String, action: suspend () -> Unit) {
        if (_uiState.value.busy) return
        val last = _uiState.value.lastSuccessfulBackupAt
        val overdue = _uiState.value.backupOverdue
        _uiState.value = BackupUiState(busy = true, lastSuccessfulBackupAt = last, backupOverdue = overdue)
        viewModelScope.launch {
            _uiState.value = try {
                withContext(Dispatchers.IO) { action() }
                val latest = backupReminderRepository.observeLastSuccessfulBackupAt().first()
                BackupUiState(
                    message = success,
                    lastSuccessfulBackupAt = latest,
                    backupOverdue = BackupReminderRepository.isOverdue(latest),
                )
            } catch (e: CancellationException) {
                _uiState.value = BackupUiState(
                    lastSuccessfulBackupAt = last,
                    backupOverdue = overdue,
                )
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "$operation 失败", e)
                BackupUiState(
                    error = "$operation 失败：${e.message ?: "未知错误"}",
                    lastSuccessfulBackupAt = last,
                    backupOverdue = overdue,
                )
            }
        }
    }

    private companion object {
        const val TAG = "BackupViewModel"
    }
}
