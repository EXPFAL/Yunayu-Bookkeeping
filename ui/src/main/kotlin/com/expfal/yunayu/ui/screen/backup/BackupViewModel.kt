package com.expfal.yunayu.ui.screen.backup

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expfal.yunayu.domain.usecase.ExportBackupUseCase
import com.expfal.yunayu.domain.usecase.ImportBackupUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.io.OutputStream
import javax.inject.Inject

data class BackupUiState(
    val busy: Boolean = false,
    val message: String? = null,
    val error: String? = null,
)

@HiltViewModel
class BackupViewModel @Inject constructor(
    private val exportBackupUseCase: ExportBackupUseCase,
    private val importBackupUseCase: ImportBackupUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(BackupUiState())
    val uiState: StateFlow<BackupUiState> = _uiState.asStateFlow()

    fun onExport(openOutput: () -> OutputStream) = runBackup("导出", "备份文件已保存") {
        exportBackupUseCase(openOutput)
    }

    /** 只在用户确认替换后打开文件。 */
    fun onImport(openInput: () -> InputStream) = runBackup("恢复", "恢复完成。API 设置未更改。") {
        importBackupUseCase(openInput())
    }

    private fun runBackup(operation: String, success: String, action: suspend () -> Unit) {
        if (_uiState.value.busy) return
        _uiState.value = BackupUiState(busy = true)
        viewModelScope.launch {
            _uiState.value = try {
                withContext(Dispatchers.IO) { action() }
                BackupUiState(message = success)
            } catch (e: CancellationException) {
                _uiState.value = BackupUiState()
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "$operation 失败", e)
                BackupUiState(error = "$operation 失败：${e.message ?: "未知错误"}")
            }
        }
    }

    private companion object {
        const val TAG = "BackupViewModel"
    }
}
