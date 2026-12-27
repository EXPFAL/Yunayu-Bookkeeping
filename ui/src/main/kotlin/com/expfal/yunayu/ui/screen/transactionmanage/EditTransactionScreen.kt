package com.expfal.yunayu.ui.screen.transactionmanage

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.expfal.yunayu.domain.model.TransactionType
import com.expfal.yunayu.ui.component.AccountChipsRow
import com.expfal.yunayu.ui.component.AmountExpressionDisplay
import com.expfal.yunayu.ui.component.DateTimePickerFlow
import com.expfal.yunayu.ui.component.LedgerNoteField
import com.expfal.yunayu.ui.util.resolvedAmountCents
import com.expfal.yunayu.ui.util.vibrateSuccess

/**
 * 「交易编辑」全屏页面：风格与「记一笔」完全统一。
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
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
                navigationIcon = {
                    IconButton(onClick = { if (!uiState.saving) onBack() }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回",
                        )
                    }
                },
                title = {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = 40.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        EditTypeToggle(
                            transactionType = uiState.transactionType,
                            onTypeChange = viewModel::setType,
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
                    Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                        Spacer(Modifier.height(4.dp))
                        AmountExpressionDisplay(amountText = "")
                        Spacer(Modifier.height(10.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Spacer(Modifier.height(12.dp))
                        LedgerNoteField(note = "", onNoteChange = {}, enabled = false)
                    }
                }
                uiState.loadFailed -> {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("加载失败，请重试", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                else -> {
                    val saveEnabled = !uiState.saving && resolvedAmountCents(uiState.amountText) != null
                    EditEntryLayout(
                        saving = uiState.saving,
                        saveEnabled = saveEnabled,
                        saveFailed = uiState.saveFailed,
                        onDigit = viewModel::onDigit,
                        onDelete = viewModel::onDelete,
                        onClear = viewModel::onClear,
                        onOperator = viewModel::onOperator,
                        onEvaluate = viewModel::onEvaluate,
                        onSave = viewModel::onSave,
                    ) {
                        Spacer(Modifier.height(4.dp))
                        AmountExpressionDisplay(amountText = uiState.amountText)
                        Spacer(Modifier.height(10.dp))
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Spacer(Modifier.height(12.dp))
                        EditTagChipsRow(
                            selectedTagId = uiState.selectedTagId,
                            selectedTagName = uiState.selectedTagName,
                            isIncome = uiState.transactionType == TransactionType.INCOME,
                            onSelectTag = viewModel::onSelectTag,
                            onOpenTagPicker = { showTagPicker = true },
                        )
                        if (uiState.accounts.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            AccountChipsRow(
                                accounts = uiState.accounts,
                                selectedAccountId = uiState.selectedAccountId,
                                onSelect = viewModel::onSelectAccount,
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        LedgerNoteField(
                            note = uiState.note,
                            onNoteChange = viewModel::onNoteChange,
                            enabled = !uiState.saving,
                        )
                        Spacer(Modifier.height(10.dp))
                        EditTimePill(
                            occurredAt = uiState.occurredAt,
                            enabled = !uiState.saving,
                            onClick = { showDateTimePicker = true },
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
