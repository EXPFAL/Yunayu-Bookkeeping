package com.expfal.yunayu.ui.screen.transactionmanage

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
import com.expfal.yunayu.ui.screen.organize.OrganizeScreen
import com.expfal.yunayu.ui.util.formatCents
import com.expfal.yunayu.ui.util.formatTime
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * 「收支管理」全屏：顶部时间 / 账户 / 标签 / 备注四组筛选，下方交易列表，行尾删除入口。
 *
 * 列表复用 [TransactionRow]，删除经二次确认弹窗后由 ViewModel 执行并发出事件驱动 Snackbar；
 * 标签筛选经 [ModalBottomSheet] 内嵌 [TagTreeList] 多选，点选不关闭弹层、底部「完成」关闭。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransactionManageScreen(
    onBack: () -> Unit,
    initialStartMs: Long? = null,
    initialEndMs: Long? = null,
    initialTagIds: Set<Long> = emptySet(),
    initialEditTransactionId: Long? = null,
    viewModel: TransactionManageViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showTagSheet by remember { mutableStateOf(false) }
    var showDateRangePicker by remember { mutableStateOf(false) }
    var showOrganize by remember { mutableStateOf(false) }
    var editingTransactionId by remember { mutableStateOf(initialEditTransactionId) }
    var editingTransferId by remember { mutableStateOf<Long?>(null) }
    // 首页最近记录直达编辑：返回 / 保存后应出栈回首页，而不是落在收支管理列表
    val exitToCallerOnEditClose = remember { initialEditTransactionId != null }

    LaunchedEffect(initialStartMs, initialEndMs, initialTagIds) {
        val start = initialStartMs
        val end = initialEndMs
        if (start != null && end != null) {
            viewModel.applyWindowFilter(start, end, initialTagIds)
        }
    }

    // 首页最近记录点击进入：首帧直接打开对应交易编辑页（与列表行点击同一路径）
    LaunchedEffect(initialEditTransactionId) {
        if (initialEditTransactionId != null) {
            editingTransactionId = initialEditTransactionId
        }
    }

    Crossfade(
        targetState = editingTransactionId to editingTransferId,
        modifier = Modifier.background(MaterialTheme.colorScheme.surface),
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
            showOrganize -> OrganizeScreen(onBack = { showOrganize = false })
            else -> TransactionManageContent(
                uiState = uiState,
                viewModel = viewModel,
                snackbarHostState = snackbarHostState,
                showTagSheet = showTagSheet,
                onBack = onBack,
                onShowOrganize = { showOrganize = true },
                onOpenTagSheet = { showTagSheet = true },
                onDismissTagSheet = { showTagSheet = false },
                onOpenDateRange = { showDateRangePicker = true },
                onEditTransaction = { editingTransactionId = it },
                onEditTransfer = { editingTransferId = it },
            )
        }
    }

    if (showDateRangePicker) {
        CustomDateRangeDialog(
            onConfirm = { start, end ->
                viewModel.applyCustomDateRange(start, end)
                showDateRangePicker = false
            },
            onDismiss = { showDateRangePicker = false },
        )
    }
}

/** 「收支 / 转账」Tab 分支内容：转账列表，或收支筛选区 + 交易列表。 */
@Composable
private fun ManageTabContent(
    uiState: TransactionManageUiState,
    viewModel: TransactionManageViewModel,
    onOpenTagSheet: () -> Unit,
    onOpenDateRange: () -> Unit,
    onEditTransaction: (Long) -> Unit,
    onEditTransfer: (Long) -> Unit,
) {
    TimeFilterRow(uiState.timeRange, viewModel::selectTimeRange, onOpenDateRange)
    Spacer(Modifier.height(8.dp))
    val loadMore = if (uiState.hasMore) viewModel::loadMore else null
    if (uiState.tab == ManageTab.TRANSFERS) {
        when {
            uiState.loading -> LoadingState()
            uiState.transfers.isEmpty() -> EmptyTransferState()
            else -> TransferList(
                transfers = uiState.transfers,
                onLoadMore = loadMore,
                onDeleteRequest = viewModel::requestDeleteTransfer,
                onEditRequest = onEditTransfer,
            )
        }
    } else {
        FilterSection(
            selectedTagIds = uiState.selectedTagIds,
            typeFilter = uiState.typeFilter,
            uncategorizedOnly = uiState.uncategorizedOnly,
            keyword = uiState.keyword,
            accounts = uiState.accounts,
            accountFilter = uiState.accountFilter,
            onAccountFilterSelect = viewModel::selectAccountFilter,
            onTypeFilterSelect = viewModel::selectTypeFilter,
            onToggleUncategorized = viewModel::toggleUncategorizedOnly,
            onOpenTagSheet = onOpenTagSheet,
            onKeywordChange = viewModel::onKeywordChange,
        )
        Spacer(Modifier.height(8.dp))
        FilterTotalsRow(uiState.filterTotals)
        Spacer(Modifier.height(12.dp))
        when {
            uiState.loading -> LoadingState()
            uiState.transactions.isEmpty() -> EmptyState(hasActiveFilter = hasActiveFilter(uiState))
            else -> TransactionList(
                transactions = uiState.transactions,
                onLoadMore = loadMore,
                onDeleteRequest = viewModel::requestDelete,
                onEditRequest = { onEditTransaction(it.id) },
            )
        }
    }
}

/** 收支管理主内容：Scaffold + 筛选区 + 列表 + 弹窗。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TransactionManageContent(
    uiState: TransactionManageUiState,
    viewModel: TransactionManageViewModel,
    snackbarHostState: SnackbarHostState,
    showTagSheet: Boolean,
    onBack: () -> Unit,
    onShowOrganize: () -> Unit,
    onOpenTagSheet: () -> Unit,
    onDismissTagSheet: () -> Unit,
    onOpenDateRange: () -> Unit,
    onEditTransaction: (Long) -> Unit,
    onEditTransfer: (Long) -> Unit,
) {
    BackHandler(onBack = onBack)

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                TransactionManageEvent.Deleted -> snackbarHostState.showSnackbar("已删除")
                TransactionManageEvent.Failed -> snackbarHostState.showSnackbar("删除失败，请重试")
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("收支管理") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    OrganizeAction(
                        count = uiState.uncategorizedCount,
                        onClick = onShowOrganize,
                    )
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 24.dp),
        ) {
            ManageTabRow(
                selected = uiState.tab,
                onSelect = viewModel::selectTab,
            )
            Spacer(Modifier.height(12.dp))
            ManageTabContent(
                uiState = uiState,
                viewModel = viewModel,
                onOpenTagSheet = onOpenTagSheet,
                onOpenDateRange = onOpenDateRange,
                onEditTransaction = onEditTransaction,
                onEditTransfer = onEditTransfer,
            )
        }
    }

    ManageDialogs(
        uiState = uiState,
        viewModel = viewModel,
        showTagSheet = showTagSheet,
        onDismissTagSheet = onDismissTagSheet,
    )
}

/** 弹窗挂载：标签筛选层 + 两侧删除确认弹窗（按 Tab 匹配）。 */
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
            DeleteTransactionDialog(
                onConfirm = viewModel::confirmDelete,
                onDismiss = viewModel::cancelDelete,
            )
        }
    }
    if (uiState.tab == ManageTab.TRANSFERS) {
        uiState.pendingTransferDelete?.let {
            DeleteTransferDialog(
                onConfirm = viewModel::confirmDeleteTransfer,
                onDismiss = viewModel::cancelDeleteTransfer,
            )
        }
    }
}

/** 「整理」入口按钮：文案「整理 N」，无未分类时禁用并隐藏计数。 */
@Composable
private fun OrganizeAction(
    count: Int,
    onClick: () -> Unit,
) {
    TextButton(onClick = onClick, enabled = count > 0) {
        Text(if (count > 0) "整理 $count" else "整理")
    }
}

/** 收支与转账共享时间窗口，两边都能看见和切换。 */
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
private fun FilterSection(
    selectedTagIds: Set<Long>,
    typeFilter: TransactionType?,
    uncategorizedOnly: Boolean,
    keyword: String,
    accounts: List<Account>,
    accountFilter: AccountFilter,
    onAccountFilterSelect: (AccountFilter) -> Unit,
    onTypeFilterSelect: (TransactionType?) -> Unit,
    onToggleUncategorized: () -> Unit,
    onOpenTagSheet: () -> Unit,
    onKeywordChange: (String) -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        AccountFilterRow(
            accounts = accounts,
            selected = accountFilter,
            onSelect = onAccountFilterSelect,
        )
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(
                selected = typeFilter == null,
                onClick = { onTypeFilterSelect(null) },
                label = { Text("全部类型") },
            )
            FilterChip(
                selected = typeFilter == TransactionType.EXPENSE,
                onClick = { onTypeFilterSelect(TransactionType.EXPENSE) },
                label = { Text("支出") },
            )
            FilterChip(
                selected = typeFilter == TransactionType.INCOME,
                onClick = { onTypeFilterSelect(TransactionType.INCOME) },
                label = { Text("收入") },
            )
            FilterChip(
                selected = uncategorizedOnly,
                onClick = onToggleUncategorized,
                label = { Text("未分类") },
            )
            FilterChip(
                selected = selectedTagIds.isNotEmpty(),
                onClick = onOpenTagSheet,
                label = { Text(if (selectedTagIds.isEmpty()) "标签" else "标签（${selectedTagIds.size}）") },
            )
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = keyword,
            onValueChange = onKeywordChange,
            placeholder = { Text("搜索备注关键词") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** 账户单选 chips 行：全部 / 各账户名 / 未指定，横向滚动。 */
@Composable
private fun AccountFilterRow(
    accounts: List<Account>,
    selected: AccountFilter,
    onSelect: (AccountFilter) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterChip(
            selected = selected == AccountFilter.All,
            onClick = { onSelect(AccountFilter.All) },
            label = { Text("全部账户") },
        )
        accounts.forEach { account ->
            FilterChip(
                selected = selected == AccountFilter.Specific(account.id),
                onClick = { onSelect(AccountFilter.Specific(account.id)) },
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

/** 标签多选弹层：内嵌 [TagTreeList]，点选不关闭、底部「完成」关闭，有选中时提供「清除」。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TagFilterSheet(
    allTagsByRoot: Map<Tag, List<Tag>>,
    selectedIds: Set<Long>,
    onToggleSelect: (Long) -> Unit,
    onClear: () -> Unit,
    onDone: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDone) {
        Column(Modifier.fillMaxWidth()) {
            Text(
                text = "按标签筛选",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            Spacer(Modifier.height(8.dp))
            if (allTagsByRoot.isEmpty()) {
                Text(
                    text = "暂无可用标签",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                )
            } else {
                TagTreeList(
                    allTagsByRoot = allTagsByRoot,
                    selectedIds = selectedIds,
                    onToggleSelect = onToggleSelect,
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (selectedIds.isNotEmpty()) {
                    TextButton(onClick = onClear) { Text("清除") }
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDone) { Text("完成") }
            }
        }
    }
}

/** 交易列表：行尾删除图标入口，整行点击进入编辑。 */
@Composable
private fun TransactionList(
    transactions: List<RecentTransaction>,
    onLoadMore: (() -> Unit)?,
    onDeleteRequest: (RecentTransaction) -> Unit,
    onEditRequest: (RecentTransaction) -> Unit,
) {
    LazyColumn(Modifier.fillMaxSize()) {
        items(transactions, key = { it.id }) { transaction ->
            TransactionRow(
                transaction = transaction,
                modifier = Modifier.clickable { onEditRequest(transaction) },
                trailing = {
                    IconButton(onClick = { onDeleteRequest(transaction) }) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "删除",
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                },
            )
        }
        if (onLoadMore != null) item { LoadMoreButton(onLoadMore) }
    }
}

@Composable
private fun LoadMoreButton(onClick: () -> Unit) {
    TextButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) { Text("加载更早的记录") }
}

/** 删除二次确认弹窗：删除用错误色突出。 */
@Composable
private fun DeleteTransactionDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("删除记录") },
        text = { Text("删除这笔记录？删除后不可恢复") },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("删除", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("再想想") } },
    )
}

/** 顶部「收支 / 转账」Tab 切换。 */
@Composable
private fun ManageTabRow(
    selected: ManageTab,
    onSelect: (ManageTab) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = selected == ManageTab.TRANSACTIONS,
            onClick = { onSelect(ManageTab.TRANSACTIONS) },
            label = { Text("收支") },
        )
        FilterChip(
            selected = selected == ManageTab.TRANSFERS,
            onClick = { onSelect(ManageTab.TRANSFERS) },
            label = { Text("转账") },
        )
    }
}

/** 转账列表：行点击编辑、行尾删除。 */
@Composable
private fun TransferList(
    transfers: List<TransferRow>,
    onLoadMore: (() -> Unit)?,
    onDeleteRequest: (TransferRow) -> Unit,
    onEditRequest: (Long) -> Unit,
) {
    LazyColumn(Modifier.fillMaxSize()) {
        items(transfers, key = { it.id }) { transfer ->
            TransferRowItem(
                transfer = transfer,
                onDelete = { onDeleteRequest(transfer) },
                onEdit = { onEditRequest(transfer.id) },
            )
        }
        if (onLoadMore != null) item { LoadMoreButton(onLoadMore) }
    }
}

/** 转账行：转出账户 → 转入账户 + 金额 + 时间 + 备注 + 行尾删除。 */
@Composable
private fun TransferRowItem(
    transfer: TransferRow,
    onDelete: () -> Unit,
    onEdit: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit)
            .padding(vertical = 8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = "${transfer.fromAccountName} → ${transfer.toAccountName}",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                formatTime(transfer.occurredAt),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val note = transfer.note
            if (!note.isNullOrBlank()) {
                Text(
                    note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Text(
            text = formatCents(transfer.amountCents),
            style = MaterialTheme.typography.bodyMedium,
        )
        IconButton(onClick = onDelete) {
            Icon(
                imageVector = Icons.Default.Delete,
                contentDescription = "删除",
                tint = MaterialTheme.colorScheme.error,
            )
        }
    }
}

/** 删除转账二次确认弹窗：删除后账户余额实时恢复。 */
@Composable
private fun DeleteTransferDialog(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("删除转账") },
        text = { Text("删除这笔转账？删除后账户余额将恢复") },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("删除", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("再想想") } },
    )
}

/** 转账空列表占位。 */
@Composable
private fun EmptyTransferState() {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "暂无转账记录",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 加载态占位。 */
@Composable
private fun LoadingState() {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("加载中…", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** 空列表占位：区分「全部无记录」与「筛选后无结果」。 */
@Composable
private fun EmptyState(hasActiveFilter: Boolean) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = if (hasActiveFilter) "没有符合条件的记录" else "暂无记录",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

/** 是否存在生效中的筛选条件。 */
private fun hasActiveFilter(uiState: TransactionManageUiState): Boolean =
    uiState.timeRange != TimeFilter.ALL ||
        uiState.selectedTagIds.isNotEmpty() ||
        uiState.uncategorizedOnly ||
        uiState.typeFilter != null ||
        uiState.keyword.isNotBlank() ||
        uiState.accountFilter != AccountFilter.All

@Composable
private fun FilterTotalsRow(totals: WindowTotals) {
    val net = totals.incomeCents - totals.expenseCents
    Text(
        text = "收入 ¥${formatCents(totals.incomeCents)}  ·  支出 ¥${formatCents(totals.expenseCents)}  ·  净 ¥${formatCents(net)}",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomDateRangeDialog(
    onConfirm: (LocalDate, LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    val pickerState = rememberDateRangePickerState()
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val startMs = pickerState.selectedStartDateMillis
                    val endMs = pickerState.selectedEndDateMillis ?: startMs
                    if (startMs != null && endMs != null) {
                        onConfirm(startMs.toUtcLocalDate(), endMs.toUtcLocalDate())
                    }
                },
            ) { Text("确定") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    ) {
        DateRangePicker(state = pickerState, modifier = Modifier.height(420.dp))
    }
}

private fun Long.toUtcLocalDate(): LocalDate =
    Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()

/** 时间筛选维度展示文案。 */
private fun TimeFilter.label(): String = when (this) {
    TimeFilter.ALL -> "全部"
    TimeFilter.LAST_7_DAYS -> "近7天"
    TimeFilter.LAST_30_DAYS -> "近30天"
    TimeFilter.THIS_MONTH -> "本月"
    TimeFilter.CUSTOM -> "自选日期"
}
