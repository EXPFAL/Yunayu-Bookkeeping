package com.expfal.yunayu.ui.screen.backup

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.expfal.yunayu.ui.util.formatDate
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** 「备份与恢复」全屏：SAF 导出 JSON / 导入整库替换（不含 API Key）。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupScreen(
    onBack: () -> Unit,
    viewModel: BackupViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val resolver = LocalContext.current.applicationContext.contentResolver
    var pendingImport by rememberSaveable { mutableStateOf<Uri?>(null) }

    BackHandler { if (!uiState.busy) onBack() }

    val createDoc = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.onExport { resolver.openOutputStream(uri, "wt") ?: error("无法打开输出文件") }
        }
    }

    val createCsv = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv"),
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.onExportCsv { resolver.openOutputStream(uri, "wt") ?: error("无法打开输出文件") }
        }
    }

    val openDoc = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        pendingImport = uri
    }

    pendingImport?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { Text("确认恢复？") },
            text = {
                Text("将替换本机全部账本数据。备份不含 API Key，本机 API 设置保持不变。")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingImport = null
                        viewModel.onImport { resolver.openInputStream(uri) ?: error("无法打开备份文件") }
                    },
                    enabled = !uiState.busy,
                ) { Text("替换并恢复") }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingImport = null },
                    enabled = !uiState.busy,
                ) { Text("取消") }
            },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("备份与恢复") },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        enabled = !uiState.busy,
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 24.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "导出一份 JSON 到文件管理器，换机或清数据后可整库恢复。备份不含 API Key，也不含常用记账模板。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (uiState.backupOverdue) {
                Text(
                    text = if (uiState.lastSuccessfulBackupAt == null) {
                        "还没有成功备份过，建议尽快导出一份 JSON。"
                    } else {
                        "距上次成功备份已超过 14 天，建议再导出一份。"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            uiState.lastSuccessfulBackupAt?.let { at ->
                Text(
                    text = "上次成功备份：${formatDate(at)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = {
                    val date = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE)
                    createDoc.launch("yunayu-backup-$date.json")
                },
                enabled = !uiState.busy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (uiState.busy) "处理中…" else "导出备份")
            }
            OutlinedButton(
                onClick = {
                    val date = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE)
                    createCsv.launch("yunayu-ledger-$date.csv")
                },
                enabled = !uiState.busy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("导出 CSV")
            }
            OutlinedButton(
                onClick = { openDoc.launch(arrayOf("application/json", "text/*", "*/*")) },
                enabled = !uiState.busy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("从文件恢复")
            }
            if (uiState.busy) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.CenterHorizontally))
            }
            uiState.message?.let {
                Text(it, color = MaterialTheme.colorScheme.primary)
            }
            uiState.error?.let {
                Text(it, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}
