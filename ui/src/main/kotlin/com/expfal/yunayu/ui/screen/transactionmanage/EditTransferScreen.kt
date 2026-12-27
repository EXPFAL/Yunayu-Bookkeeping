package com.expfal.yunayu.ui.screen.transactionmanage

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.expfal.yunayu.domain.model.Account
import com.expfal.yunayu.ui.component.AmountExpressionDisplay
import com.expfal.yunayu.ui.component.DateTimePickerFlow
import com.expfal.yunayu.ui.component.LedgerNoteField
import com.expfal.yunayu.ui.util.resolvedAmountCents
import com.expfal.yunayu.ui.util.vibrateSuccess

/** 「转账编辑」全屏：风格与「记一笔」转账模式完全统一。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditTransferScreen(
    transferId: Long,
    onBack: () -> Unit,
    onSaved: () -> Unit,
    viewModel: EditTransferViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showDateTimePicker by remember { mutableStateOf(false) }

    LaunchedEffect(transferId) {
        viewModel.open(transferId)
    }

    LaunchedEffect(viewModel, context) {
        viewModel.events.collect { event ->
            when (event) {
                EditTransferEvent.Saved -> {
                    context.vibrateSuccess()
                    onSaved()
                }
                EditTransferEvent.SaveFailed -> Unit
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
                title = { Text("编辑转账", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = { if (!uiState.saving) onBack() }) {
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
                .consumeWindowInsets(innerPadding),
        ) {
            when {
                uiState.loading -> {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("加载中…", color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                    val saveEnabled = !uiState.saving &&
                        resolvedAmountCents(uiState.amountText) != null &&
                        uiState.fromAccountId != null &&
                        uiState.toAccountId != null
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
                        Text(
                            "转出账户",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(6.dp))
                        AccountPickRow(
                            accounts = uiState.accounts,
                            selectedId = uiState.fromAccountId,
                            onSelect = viewModel::onSelectFrom,
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "转入账户",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(6.dp))
                        AccountPickRow(
                            accounts = uiState.accounts,
                            selectedId = uiState.toAccountId,
                            onSelect = viewModel::onSelectTo,
                        )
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
                        uiState.validationError?.let {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = it,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDateTimePicker) {
        DateTimePickerFlow(
            initialMillis = uiState.occurredAt,
            onConfirm = {
                viewModel.onOccurredAtChange(it)
                showDateTimePicker = false
            },
            onDismiss = { showDateTimePicker = false },
        )
    }
}

@Composable
private fun AccountPickRow(
    accounts: List<Account>,
    selectedId: Long?,
    onSelect: (Long) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        accounts.forEach { account ->
            val selected = selectedId == account.id
            Surface(
                onClick = { onSelect(account.id) },
                shape = CircleShape,
                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                ),
            ) {
                Text(
                    text = account.name,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
    }
}
