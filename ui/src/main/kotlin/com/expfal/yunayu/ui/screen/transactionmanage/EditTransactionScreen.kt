package com.expfal.yunayu.ui.screen.transactionmanage

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.expfal.yunayu.ui.component.AccountChipsRow
import com.expfal.yunayu.ui.component.DateTimePickerFlow
import com.expfal.yunayu.ui.component.LedgerNoteField
import com.expfal.yunayu.ui.util.formatCents
import com.expfal.yunayu.ui.util.formatTime
import com.expfal.yunayu.ui.util.parseAmountToCents
import com.expfal.yunayu.ui.util.vibrateSuccess

/**
 * 「交易编辑」全屏页面，与转账编辑共用可滚动的 [EditEntryLayout]。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditTransactionScreen(
    transactionId: Long,
    onBack: () -> Unit,
    onSaved: () -> Unit,
    viewModel: EditTransactionViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showTagPicker by remember { mutableStateOf(false) }
    var showDateTimePicker by remember { mutableStateOf(false) }

    LaunchedEffect(transactionId) {
        viewModel.open(transactionId)
    }

    LaunchedEffect(viewModel, context) {
        viewModel.events.collect { event ->
            when (event) {
                EditTransactionEvent.Saved -> {
                    context.vibrateSuccess()
                    onSaved()
                }
                EditTransactionEvent.SaveFailed -> Unit
            }
        }
    }

    BackHandler {
        if (!uiState.saving) onBack()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("编辑记录") },
                navigationIcon = {
                    IconButton(onClick = { if (!uiState.saving) onBack() }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回",
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
        ) {
            when {
                uiState.loading -> {
                    // 加载中显示空表单骨架，避免闪烁
                    Column(modifier = Modifier.padding(horizontal = 24.dp)) {
                        EditTypeToggle(
                            transactionType = uiState.transactionType,
                            onTypeChange = viewModel::setType,
                        )
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = "¥ 0",
                            style = MaterialTheme.typography.displayLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(16.dp))
                        LedgerNoteField(note = "", onNoteChange = {}, enabled = false)
                    }
                }
                uiState.loadFailed -> {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("加载失败，请重试")
                    }
                }
                else -> {
                    EditEntryLayout(
                        saving = uiState.saving,
                        saveFailed = uiState.saveFailed,
                        onDigit = viewModel::onDigit,
                        onDelete = viewModel::onDelete,
                        onSave = viewModel::onSave,
                        onCancel = onBack,
                    ) {
                        EditTypeToggle(
                            transactionType = uiState.transactionType,
                            onTypeChange = viewModel::setType,
                        )
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = "¥ " + formatCents(
                                parseAmountToCents(uiState.amountText) ?: 0L,
                            ),
                            style = MaterialTheme.typography.displayLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(16.dp))
                        LedgerNoteField(
                            note = uiState.note,
                            onNoteChange = viewModel::onNoteChange,
                            enabled = !uiState.saving,
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "时间  " + formatTime(uiState.occurredAt),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !uiState.saving) {
                                    showDateTimePicker = true
                                }
                                .padding(vertical = 8.dp),
                        )
                        Spacer(Modifier.height(12.dp))
                        EditTagChipsRow(
                            selectedTagId = uiState.selectedTagId,
                            selectedTagName = uiState.selectedTagName,
                            onSelectTag = viewModel::onSelectTag,
                            onOpenTagPicker = { showTagPicker = true },
                        )
                        AccountChipsRow(
                            accounts = uiState.accounts,
                            selectedAccountId = uiState.selectedAccountId,
                            onSelect = viewModel::onSelectAccount,
                            modifier = Modifier.padding(top = 12.dp),
                        )
                    }
                }
            }
        }
    }

    if (showTagPicker) {
        EditTagPickerSheet(
            allTagsByRoot = uiState.allTagsByRoot,
            selectedTagId = uiState.selectedTagId,
            onSelect = { tagId ->
                viewModel.onSelectTag(tagId)
                showTagPicker = false
            },
            onDismiss = { showTagPicker = false },
        )
    }

    if (showDateTimePicker) {
        DateTimePickerFlow(
            initialMillis = uiState.occurredAt,
            onConfirm = { millis ->
                viewModel.onOccurredAtChange(millis)
                showDateTimePicker = false
            },
            onDismiss = { showDateTimePicker = false },
        )
    }
}
