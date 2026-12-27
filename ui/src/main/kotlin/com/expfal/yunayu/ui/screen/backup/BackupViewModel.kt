package com.expfal.yunayu.ui.screen.backup

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expfal.yunayu.domain.model.AutoBackupConfig
import com.expfal.yunayu.domain.repository.AutoBackupController
import com.expfal.yunayu.domain.repository.AutoBackupPreferencesRepository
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
import kotlinx.coroutines.flow.combine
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
    val autoBackup: AutoBackupConfig = AutoBackupConfig(),
)

@HiltViewModel
class BackupViewModel @Inject constructor(
    private val exportBackupUseCase: ExportBackupUseCase,
    private val exportLedgerCsvUseCase: ExportLedgerCsvUseCase,
    private val importBackupUseCase: ImportBackupUseCase,
    private val backupReminderRepository: BackupReminderRepository,
    private val autoBackupPreferencesRepository: AutoBackupPreferencesRepository,
    private val autoBackupController: AutoBackupController,
) : ViewModel() {

    private val _uiState = MutableStateFlow(BackupUiState())
    val uiState: StateFlow<BackupUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                backupReminderRepository.observeLastSuccessfulBackupAt(),
                autoBackupPreferencesRepository.observeConfig(),
            ) { last, autoConfig -> last to autoConfig }
                .collect { (last, autoConfig) ->
                    _uiState.value = _uiState.value.copy(
                        lastSuccessfulBackupAt = last,
                        backupOverdue = BackupReminderRepository.isOverdue(last),
                        autoBackup = autoConfig,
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
    fun onImport(openInput: () -> InputStream) = runBackup("恢复", "恢复完成，账本、常用模板与主题已更新。") {
        importBackupUseCase(openInput())
    }

    fun onAutoBackupDirectorySelected(treeUri: String, folderLabel: String) {
        viewModelScope.launch {
            runCatching {
                autoBackupPreferencesRepository.saveDirectory(treeUri, folderLabel)
                autoBackupController.syncSchedule(true)
            }.onSuccess {
                _uiState.value = _uiState.value.copy(
                    message = "已开启每周自动备份到「$folderLabel」",
                    error = null,
                )
            }.onFailure { throwable ->
                if (throwable is CancellationException) throw throwable
                Log.e(TAG, "保存自动备份目录失败", throwable)
                _uiState.value = _uiState.value.copy(
                    error = "设置自动备份目录失败：${throwable.message ?: "未知错误"}",
                )
            }
        }
    }

    fun onToggleAutoBackup(enabled: Boolean) {
        viewModelScope.launch {
            val hasDir = _uiState.value.autoBackup.hasDirectory
            val effective = enabled && hasDir
            runCatching {
                autoBackupPreferencesRepository.setEnabled(effective)
                autoBackupController.syncSchedule(effective)
            }.onFailure { throwable ->
                if (throwable is CancellationException) throw throwable
                Log.e(TAG, "切换自动备份开关失败", throwable)
            }
        }
    }

    fun onClearAutoBackupDirectory() {
        viewModelScope.launch {
            runCatching {
                autoBackupPreferencesRepository.clearDirectory()
                autoBackupController.syncSchedule(false)
            }.onFailure { throwable ->
                if (throwable is CancellationException) throw throwable
                Log.e(TAG, "清除自动备份目录失败", throwable)
            }
        }
    }

    fun onRunAutoBackupNow() = runBackup("自动备份", "已自动备份到本机文件夹") {
        autoBackupController.runBackupNow().getOrThrow()
    }

    private fun runBackup(operation: String, success: String, action: suspend () -> Unit) {
        if (_uiState.value.busy) return
        val last = _uiState.value.lastSuccessfulBackupAt
        val overdue = _uiState.value.backupOverdue
        val autoConfig = _uiState.value.autoBackup
        _uiState.value = BackupUiState(
            busy = true,
            lastSuccessfulBackupAt = last,
            backupOverdue = overdue,
            autoBackup = autoConfig,
        )
        viewModelScope.launch {
            _uiState.value = try {
                withContext(Dispatchers.IO) { action() }
                val latest = backupReminderRepository.observeLastSuccessfulBackupAt().first()
                val latestAuto = autoBackupPreferencesRepository.observeConfig().first()
                BackupUiState(
                    message = success,
                    lastSuccessfulBackupAt = latest,
                    backupOverdue = BackupReminderRepository.isOverdue(latest),
                    autoBackup = latestAuto,
                )
            } catch (e: CancellationException) {
                _uiState.value = BackupUiState(
                    lastSuccessfulBackupAt = last,
                    backupOverdue = overdue,
                    autoBackup = autoConfig,
                )
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "$operation 失败", e)
                val latestAuto = runCatching { autoBackupPreferencesRepository.observeConfig().first() }
                    .getOrDefault(autoConfig)
                BackupUiState(
                    error = "$operation 失败：${e.message ?: "未知错误"}",
                    lastSuccessfulBackupAt = last,
                    backupOverdue = overdue,
                    autoBackup = latestAuto,
                )
            }
        }
    }

    private companion object {
        const val TAG = "BackupViewModel"
    }
}
