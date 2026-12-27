package com.expfal.yunayu.ui.screen.transactionmanage

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.expfal.yunayu.domain.model.Account
import com.expfal.yunayu.domain.model.AccountFilter
import com.expfal.yunayu.domain.model.RecentTransaction
import com.expfal.yunayu.domain.model.Tag
import com.expfal.yunayu.domain.model.TransactionType
import com.expfal.yunayu.domain.model.WindowTotals
import com.expfal.yunayu.ui.component.TagTreeList
import com.expfal.yunayu.ui.component.TransactionRow
import com.expfal.yunayu.ui.component.YunayuDateRangeSheet
import com.expfal.yunayu.ui.util.formatCents
import com.expfal.yunayu.ui.util.formatDayHeader
import com.expfal.yunayu.ui.util.formatTime
import com.expfal.yunayu.ui.util.localDateOf
import java.time.LocalDate

/**
 * 「收支管理」全屏：顶栏内嵌「收支/转账」切换 + 搜索框与可折叠「筛选 ▾」+ 白色汇总卡 + 按天分组纯白列表。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionManageScreen(
    onBack: () -> Unit,
    initialStartMs: Long? = null,
    initialEndMs: Long? = null,
    initialTagIds: Set<Long> = emptySet(),
    initialTypeFilter: TransactionType? = null,
    initialUncategorizedOnly: Boolean = false,
    initialEditTransactionId: Long? = null,
    viewModel: TransactionManageViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showTagSheet by remember { mutableStateOf(false) }
    var showDateRangePicker by remember { mutableStateOf(false) }
    var editingTransactionId by remember { mutableStateOf(initialEditTransactionId) }
    var editingTransferId by remember { mutableStateOf<Long?>(null) }
    val exitToCallerOnEditClose = remember { initialEditTransactionId != null }

    LaunchedEffect(initialStartMs, initialEndMs, initialTagIds, initialTypeFilter, initialUncategorizedOnly) {
        val start = initialStartMs
        val end = initialEndMs
        if (start != null && end != null) {
            viewModel.applyWindowFilter(start, end, initialTagIds, initialTypeFilter, initialUncategorizedOnly)
        }
    }

    LaunchedEffect(initialEditTransactionId) {
        if (initialEditTransactionId != null) {
            editingTransactionId = initialEditTransactionId
        }
    }

    Crossfade(
        targetState = editingTransactionId to editingTransferId,
        modifier = Modifier.background(MaterialTheme.colorScheme.background),
        label = "txManageSubpage",
    ) { (txId, tfId) ->
        when {
            txId != null -> EditTransactionScreen(
                transactionId = txId,
                onBack = {
                    if (exitToCallerOnEditClose) onBack() else editingTransactionId = null
                },
                onSaved = {
                    if (exitToCallerOnEditClose) onBack() else editingTransactionId = null
                },
            )
            tfId != null -> EditTransferScreen(
                transferId = tfId,
                onBack = { editingTransferId = null },
                onSaved = { editingTransferId = null },
            )
            else -> TransactionManageContent(
                uiState = uiState,
                viewModel = viewModel,
                snackbarHostState = snackbarHostState,
                showTagSheet = showTagSheet,
                onBack = onBack,
                onOpenTagSheet = { showTagSheet = true },
                onDismissTagSheet = { showTagSheet = false },
                onOpenDateRange = { showDateRangePicker = true },
                onEditTransaction = { editingTransactionId = it },
                onEditTransfer = { editingTransferId = it },
            )
        }
    }

    if (showDateRangePicker) {
        YunayuDateRangeSheet(
            onConfirm = { start, end ->
                viewModel.applyCustomDateRange(start, end)
                showDateRangePicker = false
            },
            onDismiss = { showDateRangePicker = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TransactionManageContent(
    uiState: TransactionManageUiState,
    viewModel: TransactionManageViewModel,
    snackbarHostState: SnackbarHostState,
    showTagSheet: Boolean,
    onBack: () -> Unit,
    onOpenTagSheet: () -> Unit,
    onDismissTagSheet: () -> Unit,
    onOpenDateRange: () -> Unit,
    onEditTransaction: (Long) -> Unit,
    onEditTransfer: (Long) -> Unit,
) {
    BackHandler {
        if (uiState.selectionMode) viewModel.exitSelectionMode() else onBack()
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                TransactionManageEvent.Deleted -> snackbarHostState.showSnackbar("已删除")
                is TransactionManageEvent.BatchUpdated -> snackbarHostState.showSnackbar(event.message)
                TransactionManageEvent.Failed -> snackbarHostState.showSnackbar("操作失败，请重试")
            }
        }
    }

    var filtersExpanded by rememberSaveable { mutableStateOf(false) }
    var showBatchTagSheet by remember { mutableStateOf(false) }
    var showBatchAccountSheet by remember { mutableStateOf(false) }
    val visibleAllSelected = uiState.transactions.isNotEmpty() &&
        uiState.transactions.all { it.id in uiState.selectedTransactionIds }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            if (uiState.selectionMode) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
                    title = {
                        Text(
                            text = "已选 ${uiState.selectedTransactionIds.size} 笔",
                            fontWeight = FontWeight.Bold,
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = viewModel::exitSelectionMode) {
                            Icon(Icons.Default.Close, contentDescription = "取消多选")
                        }
                    },
                    actions = {
                        TextButton(onClick = viewModel::toggleSelectAllVisible) {
                            Text(if (visibleAllSelected) "取消全选" else "全选")
                        }
                    },
                )
            } else {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
                    title = { Text("收支管理", fontWeight = FontWeight.Bold) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                        }
                    },
                    actions = {
                        ManageTabPill(
                            selected = uiState.tab,
                            onSelect = viewModel::selectTab,
                            modifier = Modifier.padding(end = 16.dp),
                        )
                    },
                )
            }
        },
        bottomBar = {
            if (uiState.selectionMode) {
                BatchActionBar(
                    enabled = uiState.selectedTransactionIds.isNotEmpty() && !uiState.busy,
                    onAssignTag = { showBatchTagSheet = true },
                    onAssignAccount = { showBatchAccountSheet = true },
                    onDelete = viewModel::requestBatchDelete,
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 20.dp),
        ) {
            if (uiState.tab == ManageTab.TRANSACTIONS) {
                if (!uiState.selectionMode) {
                    SearchAndFilterBar(
                        keyword = uiState.keyword,
                        expanded = filtersExpanded,
                        hasExtraFilter = hasSecondaryFilter(uiState),
                        onKeywordChange = viewModel::onKeywordChange,
                        onToggleExpanded = { filtersExpanded = !filtersExpanded },
                    )
                }
            } else {
                TimeFilterRow(
                    timeRange = uiState.timeRange,
                    onTimeRangeSelect = viewModel::selectTimeRange,
                    onOpenDateRange = onOpenDateRange,
                )
            }

            if (uiState.tab == ManageTab.TRANSACTIONS) {
                if (!uiState.selectionMode) {
                    AnimatedVisibility(visible = filtersExpanded) {
                        CollapsibleFilterCard(
                            uiState = uiState,
                            viewModel = viewModel,
                            onOpenTagSheet = onOpenTagSheet,
                            onOpenDateRange = onOpenDateRange,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    SummaryCard(
                        totals = uiState.filterTotals,
                        timeLabel = uiState.timeRange.label(),
                        showBatchEntry = uiState.transactions.isNotEmpty(),
                        onEnterBatch = { viewModel.enterSelectionMode() },
                    )
                    Spacer(Modifier.height(12.dp))
                } else {
                    Spacer(Modifier.height(4.dp))
                }
                val loadMore = if (uiState.hasMore && !uiState.selectionMode) viewModel::loadMore else null
                when {
                    uiState.loading -> LoadingState()
                    uiState.transactions.isEmpty() -> EmptyState(hasActiveFilter = hasActiveFilter(uiState))
                    else -> GroupedTransactionList(
                        transactions = uiState.transactions,
                        selectionMode = uiState.selectionMode,
                        selectedIds = uiState.selectedTransactionIds,
                        onLoadMore = loadMore,
                        onDeleteRequest = viewModel::requestDelete,
                        onEditRequest = { onEditTransaction(it.id) },
                        onToggleSelect = { viewModel.toggleTransactionSelection(it.id) },
                        onLongPress = { viewModel.enterSelectionMode(it.id) },
                    )
                }
            } else {
                Spacer(Modifier.height(12.dp))
                val loadMore = if (uiState.hasMore) viewModel::loadMore else null
                when {
                    uiState.loading -> LoadingState()
                    uiState.transfers.isEmpty() -> EmptyState(hasActiveFilter = uiState.timeRange != TimeFilter.ALL)
                    else -> TransferList(
                        transfers = uiState.transfers,
                        onLoadMore = loadMore,
                        onDeleteRequest = viewModel::requestDeleteTransfer,
                        onEditRequest = { onEditTransfer(it.id) },
                    )
                }
            }
        }
    }

    ManageDialogs(
        uiState = uiState,
        viewModel = viewModel,
        showTagSheet = showTagSheet,
        onDismissTagSheet = onDismissTagSheet,
    )

    if (showBatchTagSheet) {
        BatchTagSheet(
            allTagsByRoot = uiState.allTagsByRoot,
            onSelect = { tagId ->
                showBatchTagSheet = false
                viewModel.batchAssignTag(tagId)
            },
            onDismiss = { showBatchTagSheet = false },
        )
    }

    if (showBatchAccountSheet) {
        BatchAccountSheet(
            accounts = uiState.accounts,
            onSelect = { accountId ->
                showBatchAccountSheet = false
                viewModel.batchAssignAccount(accountId)
            },
            onDismiss = { showBatchAccountSheet = false },
        )
    }

    if (uiState.pendingBatchDelete) {
        AlertDialog(
            onDismissRequest = viewModel::cancelBatchDelete,
            title = { Text("确认批量删除") },
            text = { Text("将删除选中的 ${uiState.selectedTransactionIds.size} 笔记录，删除后无法恢复。") },
            confirmButton = {
                TextButton(onClick = viewModel::confirmBatchDelete) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::cancelBatchDelete) { Text("取消") }
            },
        )
    }
}

@Composable
private fun ManageTabPill(
    selected: ManageTab,
    onSelect: (ManageTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(modifier = Modifier.padding(3.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            listOf(ManageTab.TRANSACTIONS to "收支", ManageTab.TRANSFERS to "转账").forEach { (tab, label) ->
                val isSelected = selected == tab
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (isSelected) MaterialTheme.colorScheme.surface else Color.Transparent)
                        .clickable { onSelect(tab) }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchAndFilterBar(
    keyword: String,
    expanded: Boolean,
    hasExtraFilter: Boolean,
    onKeywordChange: (String) -> Unit,
    onToggleExpanded: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        OutlinedTextField(
            value = keyword,
            onValueChange = onKeywordChange,
            placeholder = { Text("搜索备注关键词") },
            singleLine = true,
            shape = CircleShape,
            modifier = Modifier.weight(1f),
        )
        Surface(
            onClick = onToggleExpanded,
            shape = CircleShape,
            color = if (expanded || hasExtraFilter) {
                MaterialTheme.colorScheme.primaryContainer
            } else {
                MaterialTheme.colorScheme.surface
            },
            border = BorderStroke(
                1.dp,
                if (expanded || hasExtraFilter) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                },
            ),
        ) {
            Text(
                text = if (expanded) "筛选 ▴" else "筛选 ▾",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                color = if (expanded || hasExtraFilter) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
            )
        }
    }
}

@Composable
private fun CollapsibleFilterCard(
    uiState: TransactionManageUiState,
    viewModel: TransactionManageViewModel,
    onOpenTagSheet: () -> Unit,
    onOpenDateRange: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TimeFilterRow(
                timeRange = uiState.timeRange,
                onTimeRangeSelect = viewModel::selectTimeRange,
                onOpenDateRange = onOpenDateRange,
            )
            AccountFilterRow(
                accounts = uiState.accounts,
                selected = uiState.accountFilter,
                onSelect = viewModel::selectAccountFilter,
            )
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = uiState.typeFilter == null,
                    onClick = { viewModel.selectTypeFilter(null) },
                    label = { Text("全部类型") },
                )
                FilterChip(
                    selected = uiState.typeFilter == TransactionType.EXPENSE,
                    onClick = { viewModel.selectTypeFilter(TransactionType.EXPENSE) },
                    label = { Text("支出") },
                )
                FilterChip(
                    selected = uiState.typeFilter == TransactionType.INCOME,
                    onClick = { viewModel.selectTypeFilter(TransactionType.INCOME) },
                    label = { Text("收入") },
                )
                FilterChip(
                    selected = uiState.uncategorizedOnly,
                    onClick = viewModel::toggleUncategorizedOnly,
                    label = { Text("未分类") },
                )
                FilterChip(
                    selected = uiState.selectedTagIds.isNotEmpty(),
                    onClick = onOpenTagSheet,
                    label = {
                        Text(
                            if (uiState.selectedTagIds.isEmpty()) "标签" else "标签（${uiState.selectedTagIds.size}）",
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun SummaryCard(
    totals: WindowTotals,
    timeLabel: String,
    showBatchEntry: Boolean,
    onEnterBatch: () -> Unit,
) {
    val net = totals.incomeCents - totals.expenseCents
    val netSign = if (net >= 0L) "+" else "-"
    val netAbs = if (net >= 0L) net else -net
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SummaryCell("$timeLabel 收入", "¥ ${formatCents(totals.incomeCents)}", MaterialTheme.colorScheme.tertiary)
                SummaryCell("支出", "¥ ${formatCents(totals.expenseCents)}", MaterialTheme.colorScheme.onSurface)
                SummaryCell("结余", "$netSign¥ ${formatCents(netAbs)}", MaterialTheme.colorScheme.primary)
            }
            if (showBatchEntry) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    Surface(
                        onClick = onEnterBatch,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Text(
                            text = "批量整理",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SummaryCell(label: String, value: String, color: Color) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(2.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = color)
    }
}

@Composable
private fun TimeFilterRow(
    timeRange: TimeFilter,
    onTimeRangeSelect: (TimeFilter) -> Unit,
    onOpenDateRange: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TimeFilter.entries.filter { it != TimeFilter.CUSTOM }.forEach { filter ->
            FilterChip(
                selected = timeRange == filter,
                onClick = { onTimeRangeSelect(filter) },
                label = { Text(filter.label()) },
            )
        }
        FilterChip(
            selected = timeRange == TimeFilter.CUSTOM,
            onClick = onOpenDateRange,
            label = { Text(if (timeRange == TimeFilter.CUSTOM) "自选日期" else "自选") },
        )
    }
}

@Composable
private fun AccountFilterRow(
    accounts: List<Account>,
    selected: AccountFilter,
    onSelect: (AccountFilter) -> Unit,
) {
    if (accounts.isEmpty()) return
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(
            selected = selected == AccountFilter.All,
            onClick = { onSelect(AccountFilter.All) },
            label = { Text("全部账户") },
        )
        accounts.forEach { account ->
            val target = AccountFilter.Specific(account.id)
            FilterChip(
                selected = selected == target,
                onClick = { onSelect(target) },
                label = { Text(account.name) },
            )
        }
        FilterChip(
            selected = selected == AccountFilter.Unspecified,
            onClick = { onSelect(AccountFilter.Unspecified) },
            label = { Text("未指定") },
        )
    }
}

@Composable
private fun GroupedTransactionList(
    transactions: List<RecentTransaction>,
    selectionMode: Boolean,
    selectedIds: Set<Long>,
    onLoadMore: (() -> Unit)?,
    onDeleteRequest: (RecentTransaction) -> Unit,
    onEditRequest: (RecentTransaction) -> Unit,
    onToggleSelect: (RecentTransaction) -> Unit,
    onLongPress: (RecentTransaction) -> Unit,
) {
    val groups = remember(transactions) { groupTransactionsByDay(transactions) }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(groups, key = { it.date.toString() }) { group ->
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f))
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = group.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = group.summary,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    group.items.forEachIndexed { index, tx ->
                        val selected = tx.id in selectedIds
                        TransactionRow(
                            transaction = tx,
                            onClick = { if (selectionMode) onToggleSelect(tx) else onEditRequest(tx) },
                            onLongClick = { if (!selectionMode) onLongPress(tx) },
                            showDate = false,
                            leading = if (selectionMode) {
                                { SelectionCheckCircle(selected = selected) }
                            } else {
                                null
                            },
                            trailing = if (selectionMode) {
                                null
                            } else {
                                {
                                    IconButton(onClick = { onDeleteRequest(tx) }) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = "删除",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            },
                        )
                        if (index < group.items.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 14.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f),
                            )
                        }
                    }
                }
            }
        }
        if (onLoadMore != null) {
            item(key = "load-more-transactions") {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TextButton(onClick = onLoadMore) { Text("加载更早记录") }
                }
            }
        }
    }
}

@Composable
private fun TransferList(
    transfers: List<TransferRow>,
    onLoadMore: (() -> Unit)?,
    onDeleteRequest: (TransferRow) -> Unit,
    onEditRequest: (TransferRow) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(transfers, key = { it.id }) { row ->
            Surface(
                modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable { onEditRequest(row) },
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "${row.fromAccountName} → ${row.toAccountName}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = listOfNotNull(
                                row.note?.takeIf { it.isNotBlank() },
                                formatTime(row.occurredAt),
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "¥ ${formatCents(row.amountCents)}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    IconButton(onClick = { onDeleteRequest(row) }) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "删除",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        if (onLoadMore != null) {
            item(key = "load-more-transfers") {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    TextButton(onClick = onLoadMore) { Text("加载更早记录") }
                }
            }
        }
    }
}

@Composable
private fun ManageDialogs(
    uiState: TransactionManageUiState,
    viewModel: TransactionManageViewModel,
    showTagSheet: Boolean,
    onDismissTagSheet: () -> Unit,
) {
    if (showTagSheet) {
        TagFilterSheet(
            allTagsByRoot = uiState.allTagsByRoot,
            selectedIds = uiState.selectedTagIds,
            onToggleSelect = viewModel::toggleTagSelection,
            onClear = viewModel::clearTagSelection,
            onDone = onDismissTagSheet,
        )
    }
    if (uiState.tab == ManageTab.TRANSACTIONS) {
        uiState.pendingDelete?.let {
            AlertDialog(
                onDismissRequest = viewModel::cancelDelete,
                title = { Text("确认删除") },
                text = { Text("删除后将从账本中移除，无法恢复。") },
                confirmButton = { TextButton(onClick = viewModel::confirmDelete) { Text("删除") } },
                dismissButton = { TextButton(onClick = viewModel::cancelDelete) { Text("取消") } },
            )
        }
    }
    if (uiState.tab == ManageTab.TRANSFERS) {
        uiState.pendingTransferDelete?.let {
            AlertDialog(
                onDismissRequest = viewModel::cancelDeleteTransfer,
                title = { Text("确认删除转账") },
                text = { Text("删除后两账户余额将相应回退。") },
                confirmButton = { TextButton(onClick = viewModel::confirmDeleteTransfer) { Text("删除") } },
                dismissButton = { TextButton(onClick = viewModel::cancelDeleteTransfer) { Text("取消") } },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TagFilterSheet(
    allTagsByRoot: Map<Tag, List<Tag>>,
    selectedIds: Set<Long>,
    onToggleSelect: (Long) -> Unit,
    onClear: () -> Unit,
    onDone: () -> Unit,
) {
    ModalBottomSheet(
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = onDone,
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("筛选标签", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                if (selectedIds.isNotEmpty()) {
                    TextButton(onClick = onClear) { Text("清空") }
                }
            }
            TagTreeList(
                allTagsByRoot = allTagsByRoot,
                selectedIds = selectedIds,
                onToggleSelect = onToggleSelect,
            )
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                TextButton(onClick = onDone) { Text("完成") }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SelectionCheckCircle(selected: Boolean) {
    Surface(
        modifier = Modifier.size(22.dp),
        shape = CircleShape,
        color = if (selected) MaterialTheme.colorScheme.secondary else Color.Transparent,
        border = if (selected) null else BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline),
    ) {
        if (selected) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondary,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

@Composable
private fun BatchActionBar(
    enabled: Boolean,
    onAssignTag: () -> Unit,
    onAssignAccount: () -> Unit,
    onDelete: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth().navigationBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                onClick = onAssignTag,
                enabled = enabled,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier = Modifier.padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "改分类",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = if (enabled) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                        },
                    )
                }
            }
            Surface(
                onClick = onAssignAccount,
                enabled = enabled,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier = Modifier.padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "改账户",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = if (enabled) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                        },
                    )
                }
            }
            Surface(
                onClick = onDelete,
                enabled = enabled,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.weight(1f),
            ) {
                Box(
                    modifier = Modifier.padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "删除",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = if (enabled) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                        },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BatchTagSheet(
    allTagsByRoot: Map<Tag, List<Tag>>,
    onSelect: (Long?) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = onDismiss,
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("批量修改分类", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                TextButton(onClick = { onSelect(null) }) { Text("设为未分类") }
            }
            Spacer(Modifier.height(6.dp))
            TagTreeList(
                allTagsByRoot = allTagsByRoot,
                selectedIds = emptySet(),
                onToggleSelect = { id -> onSelect(id) },
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BatchAccountSheet(
    accounts: List<Account>,
    onSelect: (Long?) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        containerColor = MaterialTheme.colorScheme.surface,
        onDismissRequest = onDismiss,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("批量修改账户", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Surface(
                onClick = { onSelect(null) },
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = "未指定账户",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                )
            }
            accounts.forEach { account ->
                Surface(
                    onClick = { onSelect(account.id) },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = account.name,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun LoadingState() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text("加载中…", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun EmptyState(hasActiveFilter: Boolean) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = if (hasActiveFilter) "没有符合条件的记录" else "暂无记录",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

private data class ManageDayGroup(
    val date: LocalDate,
    val label: String,
    val summary: String,
    val items: List<RecentTransaction>,
)

private fun groupTransactionsByDay(transactions: List<RecentTransaction>): List<ManageDayGroup> {
    val grouped = LinkedHashMap<LocalDate, MutableList<RecentTransaction>>()
    transactions.forEach { tx ->
        grouped.getOrPut(localDateOf(tx.occurredAt)) { mutableListOf() }.add(tx)
    }
    return grouped.map { (date, items) ->
        val expense = items.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountCents }
        val income = items.filter { it.type == TransactionType.INCOME }.sumOf { it.amountCents }
        val summary = buildList {
            if (expense > 0L) add("支出 ¥${formatCents(expense)}")
            if (income > 0L) add("收入 ¥${formatCents(income)}")
        }.joinToString(" · ")
        ManageDayGroup(
            date = date,
            label = formatDayHeader(items.first().occurredAt),
            summary = summary,
            items = items,
        )
    }
}

private fun hasSecondaryFilter(uiState: TransactionManageUiState): Boolean =
    uiState.timeRange != TimeFilter.THIS_MONTH ||
        uiState.selectedTagIds.isNotEmpty() ||
        uiState.uncategorizedOnly ||
        uiState.typeFilter != null ||
        uiState.accountFilter != AccountFilter.All

private fun hasActiveFilter(uiState: TransactionManageUiState): Boolean =
    uiState.timeRange != TimeFilter.ALL ||
        uiState.selectedTagIds.isNotEmpty() ||
        uiState.uncategorizedOnly ||
        uiState.typeFilter != null ||
        uiState.keyword.isNotBlank() ||
        uiState.accountFilter != AccountFilter.All

private fun TimeFilter.label(): String = when (this) {
    TimeFilter.ALL -> "全部"
    TimeFilter.LAST_7_DAYS -> "近 7 天"
    TimeFilter.LAST_30_DAYS -> "近 30 天"
    TimeFilter.THIS_MONTH -> "本月"
    TimeFilter.CUSTOM -> "自选"
}
