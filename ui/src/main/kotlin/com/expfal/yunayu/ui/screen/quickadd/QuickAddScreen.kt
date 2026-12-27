package com.expfal.yunayu.ui.screen.quickadd

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.expfal.yunayu.domain.model.Account
import com.expfal.yunayu.domain.model.QuickAddTemplate
import com.expfal.yunayu.domain.model.Tag
import com.expfal.yunayu.domain.model.TransactionType
import com.expfal.yunayu.ui.component.AccountChipsRow
import com.expfal.yunayu.ui.component.LedgerNoteField
import com.expfal.yunayu.ui.component.TagTreeList
import com.expfal.yunayu.ui.component.categoryColorFor
import com.expfal.yunayu.ui.util.formatCents
import com.expfal.yunayu.ui.util.parseAmountToCents
import com.expfal.yunayu.ui.util.tagDisplayName
import com.expfal.yunayu.ui.util.vibrateSuccess

/**
 * 「记一笔」全屏页面：单层顶栏切换（支出/收入/转账）+ 右对齐大额区 + 轻胶囊选分类/账户/备注 + 圆形 4×4 键盘。
 */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun QuickAddScreen(
    onBack: () -> Unit,
    onSaved: (feedbackMessage: String?) -> Unit,
    viewModel: QuickAddViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var showTagPicker by remember { mutableStateOf(false) }

    val resetDone = remember { mutableStateOf(false) }
    if (!resetDone.value) {
        viewModel.resetForOpen()
        resetDone.value = true
    }

    LaunchedEffect(viewModel, context) {
        viewModel.events.collect { event ->
            when (event) {
                is QuickAddEvent.Saved -> {
                    context.vibrateSuccess()
                    val message = event.weekRemainingCents?.let { remaining ->
                        "已记下 · 本周还可花 ¥${formatCents(remaining)}"
                    }
                    onSaved(message)
                }
                QuickAddEvent.SaveFailed -> snackbarHostState.showSnackbar("刚才没记上，再试一次")
            }
        }
    }

    BackHandler {
        if (uiState.confirmRequested) viewModel.onDismissConfirm() else onBack()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Default.Close, contentDescription = "关闭")
                    }
                },
                title = {
                    Box(modifier = Modifier.fillMaxWidth().padding(end = 40.dp), contentAlignment = Alignment.Center) {
                        TypeSwitcherPill(
                            transactionType = uiState.transactionType,
                            transferMode = uiState.transferMode,
                            onTypeChange = viewModel::setType,
                            onTransfer = viewModel::setTransferMode,
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        val showPad = !WindowInsets.isImeVisible
        val canSave = !uiState.saving &&
            parseAmountToCents(uiState.amountText) != null &&
            (!uiState.transferMode || (uiState.fromAccountId != null && uiState.toAccountId != null))

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding)
                .imePadding()
                .navigationBarsPadding(),
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
            ) {
                Spacer(Modifier.height(4.dp))
                // 右对齐小米计算器风金额区
                AmountHeader(amountText = uiState.amountText)
                Spacer(Modifier.height(10.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.height(12.dp))

                if (uiState.transferMode) {
                    TransferFields(
                        accounts = uiState.accounts,
                        fromAccountId = uiState.fromAccountId,
                        toAccountId = uiState.toAccountId,
                        note = uiState.transferNote,
                        error = uiState.transferError,
                        enabled = !uiState.saving,
                        onSelectFrom = viewModel::onSelectFromAccount,
                        onSelectTo = viewModel::onSelectToAccount,
                        onNoteChange = viewModel::onTransferNoteChange,
                    )
                } else {
                    CategoryQuickRow(
                        tags = uiState.suggestedTags,
                        selectedTagId = uiState.selectedTagId,
                        isIncome = uiState.transactionType == TransactionType.INCOME,
                        rootNameById = uiState.rootNameById,
                        onSelectTag = viewModel::onSelectTag,
                        onMoreClick = {
                            viewModel.loadAllTags()
                            showTagPicker = true
                        },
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
                        note = uiState.manualNote,
                        onNoteChange = viewModel::onManualNoteChange,
                        enabled = !uiState.saving,
                    )
                    Spacer(Modifier.height(10.dp))
                    TemplateStrip(
                        templates = uiState.templates,
                        canSaveTemplate = parseAmountToCents(uiState.amountText) != null,
                        onApply = viewModel::applyTemplate,
                        onDelete = viewModel::deleteTemplate,
                        onSaveCurrent = viewModel::saveCurrentAsTemplate,
                    )
                }
                Spacer(Modifier.height(12.dp))
            }

            if (showPad) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    NumberPad(
                        onDigit = viewModel::onDigit,
                        onDelete = viewModel::onDelete,
                        onClear = viewModel::onClear,
                        onSave = viewModel::onSave,
                        saveEnabled = canSave,
                        saving = uiState.saving,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp),
                    )
                }
            }
        }
    }

    if (uiState.confirmRequested) {
        val cents = parseAmountToCents(uiState.amountText) ?: 0L
        AlertDialog(
            onDismissRequest = viewModel::onDismissConfirm,
            title = { Text("确认这笔大额记录") },
            text = { Text("金额 ¥${formatCents(cents)}，确认要记下来吗？") },
            confirmButton = {
                TextButton(onClick = viewModel::onConfirmNecessary) { Text("确认记下") }
            },
            dismissButton = {
                TextButton(onClick = viewModel::onDismissConfirm) { Text("再想想") }
            },
        )
    }

    if (showTagPicker) {
        ModalBottomSheet(
            containerColor = MaterialTheme.colorScheme.surface,
            onDismissRequest = { showTagPicker = false },
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                Text(
                    "选择分类",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 20.dp),
                )
                Spacer(Modifier.height(10.dp))
                TagTreeList(
                    allTagsByRoot = uiState.allTagsByRoot,
                    selectedIds = setOfNotNull(uiState.selectedTagId),
                    onToggleSelect = { id ->
                        viewModel.onSelectTag(id)
                        showTagPicker = false
                    },
                )
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun TypeSwitcherPill(
    transactionType: TransactionType,
    transferMode: Boolean,
    onTypeChange: (TransactionType) -> Unit,
    onTransfer: () -> Unit,
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(modifier = Modifier.padding(3.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            TypePillTab("支出", !transferMode && transactionType == TransactionType.EXPENSE) {
                onTypeChange(TransactionType.EXPENSE)
            }
            TypePillTab("收入", !transferMode && transactionType == TransactionType.INCOME) {
                onTypeChange(TransactionType.INCOME)
            }
            TypePillTab("转账", transferMode) { onTransfer() }
        }
    }
}

@Composable
private fun TypePillTab(label: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) MaterialTheme.colorScheme.surface else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun AmountHeader(amountText: String) {
    val cents = parseAmountToCents(amountText)
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        horizontalAlignment = Alignment.End,
    ) {
        Text(
            text = if (amountText.isEmpty()) "0" else amountText,
            style = MaterialTheme.typography.displayLarge,
            color = if (amountText.isEmpty()) {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            textAlign = TextAlign.End,
            maxLines = 1,
        )
        Text(
            text = if (cents != null) "¥ ${formatCents(cents)}" else "输入金额",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun CategoryQuickRow(
    tags: List<Tag>,
    selectedTagId: Long?,
    isIncome: Boolean,
    rootNameById: Map<Long, String>,
    onSelectTag: (Long?) -> Unit,
    onMoreClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        tags.forEach { tag ->
            val selected = tag.id == selectedTagId
            val dotColor = categoryColorFor(tag.name, isIncome = isIncome)
            Surface(
                onClick = { onSelectTag(if (selected) null else tag.id) },
                shape = CircleShape,
                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    width = 1.dp,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                ),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(dotColor),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = tagDisplayName(tag, rootNameById),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Surface(
            onClick = onMoreClick,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        ) {
            Text(
                text = "更多 ›",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
        }
    }
}

@Composable
private fun TemplateStrip(
    templates: List<QuickAddTemplate>,
    canSaveTemplate: Boolean,
    onApply: (QuickAddTemplate) -> Unit,
    onDelete: (Long) -> Unit,
    onSaveCurrent: () -> Unit,
) {
    var pendingDelete by remember { mutableStateOf<QuickAddTemplate?>(null) }
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        templates.forEach { template ->
            val dotColor = categoryColorFor(template.name, isIncome = template.type == TransactionType.INCOME)
            Surface(
                onClick = { onApply(template) },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Row(
                    modifier = Modifier.padding(start = 10.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(dotColor))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "${template.name} ¥${formatCents(template.amountCents)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "删除常用",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(14.dp)
                            .clickable { pendingDelete = template },
                    )
                }
            }
        }
        if (canSaveTemplate) {
            Surface(
                onClick = onSaveCurrent,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Text(
                    text = "+ 存常用",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
        }
    }

    pendingDelete?.let { template ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除常用") },
            text = { Text("删除「${template.name}」？") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDelete(template.id)
                        pendingDelete = null
                    },
                ) { Text("删除") }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("取消") } },
        )
    }
}

@Composable
private fun TransferFields(
    accounts: List<Account>,
    fromAccountId: Long?,
    toAccountId: Long?,
    note: String,
    error: String?,
    enabled: Boolean,
    onSelectFrom: (Long) -> Unit,
    onSelectTo: (Long) -> Unit,
    onNoteChange: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("转出账户", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TransferAccountRow(accounts, fromAccountId, onSelectFrom)
        Text("转入账户", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TransferAccountRow(accounts, toAccountId, onSelectTo)
        LedgerNoteField(note = note, onNoteChange = onNoteChange, enabled = enabled)
        error?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
    }
}

@Composable
private fun TransferAccountRow(
    accounts: List<Account>,
    selectedId: Long?,
    onSelect: (Long) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        accounts.forEach { account ->
            val selected = account.id == selectedId
            Surface(
                onClick = { onSelect(account.id) },
                shape = CircleShape,
                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    1.dp,
                    if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                ),
            ) {
                Text(
                    text = account.name,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
    }
}
