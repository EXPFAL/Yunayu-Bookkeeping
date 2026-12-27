package com.expfal.yunayu.ui.screen.subscription

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.expfal.yunayu.domain.model.Account
import com.expfal.yunayu.domain.model.SUBSCRIPTION_DUE_WINDOW_DAYS
import com.expfal.yunayu.domain.model.Subscription
import com.expfal.yunayu.domain.model.SubscriptionBillingCycle
import com.expfal.yunayu.domain.model.Tag
import com.expfal.yunayu.domain.model.displayLabel
import com.expfal.yunayu.domain.model.initialBillingStartAt
import com.expfal.yunayu.domain.model.monthlyAmortizedCents
import com.expfal.yunayu.domain.util.TagTreeLoader
import com.expfal.yunayu.ui.component.AccountChipsRow
import com.expfal.yunayu.ui.component.CategoryBadge
import com.expfal.yunayu.ui.component.TagTreeList
import com.expfal.yunayu.ui.util.centsToInitialBalanceText
import com.expfal.yunayu.ui.util.filterBudgetInput
import com.expfal.yunayu.ui.util.formatCents
import com.expfal.yunayu.ui.util.formatDate
import com.expfal.yunayu.ui.util.parseDateToStartOfDayMillis
import com.expfal.yunayu.ui.util.parseInitialBalanceToCents

/**
 * 「订阅开支」全屏：顶部纯白总览主卡（月均摊 / 折合年费 / 一键记入到期项），下方订阅项卡片列表。
 *
 * 年付、季付项按 12 / 3 折算月均摊，便于与月度预算对照；支持暂停单项而不删除。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubscriptionManageScreen(
    onBack: () -> Unit,
    viewModel: SubscriptionManageViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showAddDialog by remember { mutableStateOf(false) }
    var addSubmitted by remember { mutableStateOf(false) }

    val handleBack = {
        viewModel.cancelDelete()
        viewModel.dismissEdit()
        viewModel.clearError()
        onBack()
    }
    BackHandler(onBack = handleBack)

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                SubscriptionManageEvent.Saved -> snackbarHostState.showSnackbar("已保存")
                SubscriptionManageEvent.Deleted -> snackbarHostState.showSnackbar("已删除")
                is SubscriptionManageEvent.Posted -> snackbarHostState.showSnackbar("「${event.name}」已记入最近记录")
                is SubscriptionManageEvent.PostedAll -> snackbarHostState.showSnackbar("已记 ${event.count} 笔订阅")
                is SubscriptionManageEvent.Failed -> snackbarHostState.showSnackbar(event.message)
            }
        }
    }

    LaunchedEffect(uiState.busy, uiState.errorMessage) {
        if (addSubmitted && !uiState.busy) {
            if (uiState.errorMessage == null) showAddDialog = false
            addSubmitted = false
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
                title = { Text("订阅开支", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = handleBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    Surface(
                        onClick = {
                            showAddDialog = true
                            addSubmitted = false
                            viewModel.clearError()
                        },
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.padding(end = 16.dp),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "添加",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        when {
            uiState.loading -> LoadingState(Modifier.fillMaxSize().padding(innerPadding))
            else -> SubscriptionContent(
                uiState = uiState,
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                onEdit = viewModel::requestEdit,
                onDelete = viewModel::requestDelete,
                onPostCharge = viewModel::postCharge,
                onPostAllDue = viewModel::postAllDue,
                onSelectAccount = viewModel::onSelectAccount,
            )
        }
    }

    if (showAddDialog) {
        SubscriptionFormDialog(
            title = "添加订阅",
            confirmLabel = "添加",
            errorMessage = uiState.errorMessage,
            accounts = uiState.accounts,
            allTagsByRoot = uiState.allTagsByRoot,
            onConfirm = { name, cents, cycle, note, active, billingStartAt, lastPostedDueAt, tagId, defaultAccountId ->
                addSubmitted = true
                viewModel.addSubscription(
                    name, cents, cycle, note, active, billingStartAt, lastPostedDueAt, tagId, defaultAccountId,
                )
            },
            onDismiss = {
                showAddDialog = false
                viewModel.clearError()
            },
        )
    }

    uiState.editingSubscription?.let { subscription ->
        SubscriptionFormDialog(
            title = "编辑订阅",
            confirmLabel = "保存",
            initial = subscription,
            accounts = uiState.accounts,
            allTagsByRoot = uiState.allTagsByRoot,
            errorMessage = uiState.errorMessage,
            onConfirm = { name, cents, cycle, note, active, billingStartAt, lastPostedDueAt, tagId, defaultAccountId ->
                viewModel.updateSubscription(
                    id = subscription.id,
                    name = name,
                    amountCents = cents,
                    billingCycle = cycle,
                    note = note,
                    isActive = active,
                    billingStartAt = billingStartAt,
                    lastPostedDueAt = lastPostedDueAt,
                    lastPostedAt = subscription.lastPostedAt,
                    createdAt = subscription.createdAt,
                    tagId = tagId,
                    defaultAccountId = defaultAccountId,
                )
            },
            onDismiss = { viewModel.dismissEdit() },
        )
    }

    uiState.pendingDelete?.let { subscription ->
        AlertDialog(
            onDismissRequest = { viewModel.cancelDelete() },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.large,
            title = { Text("删除订阅", fontWeight = FontWeight.Bold) },
            text = { Text("删除「${subscription.name}」？此操作不可恢复") },
            confirmButton = {
                TextButton(onClick = { viewModel.confirmDelete() }) {
                    Text("删除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { viewModel.cancelDelete() }) { Text("取消") } },
        )
    }
}

@Composable
private fun SubscriptionContent(
    uiState: SubscriptionManageUiState,
    modifier: Modifier = Modifier,
    onEdit: (Subscription) -> Unit,
    onDelete: (Subscription) -> Unit,
    onPostCharge: (Long) -> Unit,
    onPostAllDue: () -> Unit,
    onSelectAccount: (Long?) -> Unit,
) {
    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "summary") {
            SubscriptionSummaryCard(
                totalMonthlyCents = uiState.totalMonthlyCents,
                activeCount = uiState.activeCount,
                dueCount = uiState.dueCount,
                onPostAllDue = onPostAllDue,
                busy = uiState.busy,
            )
        }
        if (uiState.accounts.isNotEmpty()) {
            item(key = "account") {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "记一笔默认账户",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                    AccountChipsRow(
                        accounts = uiState.accounts,
                        selectedAccountId = uiState.selectedAccountId,
                        onSelect = onSelectAccount,
                    )
                }
            }
        }
        if (uiState.subscriptions.isEmpty()) {
            item(key = "empty") {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        "暂无订阅项，点右上角「添加」新建",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 28.dp),
                    )
                }
            }
        } else {
            items(uiState.subscriptions, key = { it.id }) { subscription ->
                SubscriptionRow(
                    subscription = subscription,
                    tagName = resolveSubscriptionLeafTagName(uiState.allTagsByRoot, subscription.tagId),
                    onEdit = { onEdit(subscription) },
                    onDelete = { onDelete(subscription) },
                    onPostCharge = { onPostCharge(subscription.id) },
                    busy = uiState.busy,
                )
            }
        }
    }
}

@Composable
private fun SubscriptionSummaryCard(
    totalMonthlyCents: Long,
    activeCount: Int,
    dueCount: Int,
    onPostAllDue: () -> Unit,
    busy: Boolean,
) {
    val yearlyCents = totalMonthlyCents * 12
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "月均摊",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Surface(
                    shape = CircleShape,
                    color = if (dueCount > 0) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                ) {
                    Text(
                        text = when {
                            dueCount > 0 -> "$dueCount 项待记"
                            activeCount > 0 -> "$activeCount 项生效"
                            else -> "暂无生效"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = if (dueCount > 0) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                text = "¥ ${formatCents(totalMonthlyCents)}",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = "折合年费 ¥ ${formatCents(yearlyCents)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (dueCount > 0) {
                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = onPostAllDue,
                    enabled = !busy,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary,
                    ),
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                ) {
                    Text("一键记入到期订阅（$dueCount）", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun SubscriptionRow(
    subscription: Subscription,
    tagName: String?,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onPostCharge: () -> Unit,
    busy: Boolean,
) {
    val alphaColor = if (subscription.isActive) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val dueWithinWindow = subscription.isActive && subscription.isDueWithin(SUBSCRIPTION_DUE_WINDOW_DAYS)
    val overdue = subscription.isActive && subscription.isOverdue()
    val dueLabel = when {
        !subscription.isActive -> null
        overdue -> "已到期"
        subscription.daysUntilDue() == 0L -> "今天扣费"
        subscription.daysUntilDue() > 0L -> "${subscription.daysUntilDue()} 天后"
        else -> null
    }

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CategoryBadge(
                        tagName = tagName ?: "软件订阅",
                        isIncome = false,
                        size = 38.dp,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = subscription.name,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = alphaColor,
                            )
                            if (!subscription.isActive) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                ) {
                                    Text(
                                        text = "已暂停",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "¥${formatCents(subscription.amountCents)} / ${subscription.billingCycle.displayLabel()}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "月均",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "¥${formatCents(subscription.monthlyAmortizedCents)}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (subscription.isActive) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "下期扣费 ${formatDate(subscription.nextChargeDueAt())}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (dueLabel != null) {
                        val badgeBg = when {
                            overdue -> MaterialTheme.colorScheme.errorContainer
                            dueWithinWindow -> MaterialTheme.colorScheme.tertiaryContainer
                            else -> MaterialTheme.colorScheme.surfaceContainerHigh
                        }
                        val badgeFg = when {
                            overdue -> MaterialTheme.colorScheme.error
                            dueWithinWindow -> MaterialTheme.colorScheme.tertiary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        Surface(shape = CircleShape, color = badgeBg) {
                            Text(
                                text = dueLabel,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                color = badgeFg,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                subscription.note?.let { note ->
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 16.dp),
                color = MaterialTheme.colorScheme.outlineVariant,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "起始 ${formatDate(subscription.billingStartAt)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                if (dueWithinWindow) {
                    Surface(
                        onClick = onPostCharge,
                        enabled = !busy,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.padding(end = 4.dp),
                    ) {
                        Text(
                            text = "记一笔",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
                IconButton(onClick = onEdit, modifier = Modifier.size(38.dp)) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "编辑",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
                IconButton(onClick = onDelete, modifier = Modifier.size(38.dp)) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "删除",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SubscriptionFormDialog(
    title: String,
    confirmLabel: String,
    errorMessage: String?,
    onConfirm: (String, Long, SubscriptionBillingCycle, String?, Boolean, Long, Long?, Long?, Long?) -> Unit,
    onDismiss: () -> Unit,
    accounts: List<Account>,
    allTagsByRoot: Map<Tag, List<Tag>>,
    initial: Subscription? = null,
) {
    var name by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
    var amountText by remember(initial) {
        mutableStateOf(initial?.let { centsToInitialBalanceText(it.amountCents) }.orEmpty())
    }
    var cycle by remember(initial) { mutableStateOf(initial?.billingCycle ?: SubscriptionBillingCycle.YEARLY) }
    var note by remember(initial) { mutableStateOf(initial?.note.orEmpty()) }
    var isActive by remember(initial) { mutableStateOf(initial?.isActive ?: true) }
    var billingStartText by remember(initial) {
        mutableStateOf(formatDate(initial?.billingStartAt ?: initialBillingStartAt()))
    }
    var lastPostedDueText by remember(initial) {
        mutableStateOf(initial?.lastPostedDueAt?.let { formatDate(it) }.orEmpty())
    }
    var tagId by remember(initial) { mutableStateOf(initial?.tagId) }
    var defaultAccountId by remember(initial) { mutableStateOf(initial?.defaultAccountId) }
    var showTagPicker by remember { mutableStateOf(false) }
    val amountCents = parseInitialBalanceToCents(amountText)
    val billingStartAt = parseDateToStartOfDayMillis(billingStartText)
    val lastPostedDueAt = lastPostedDueText.trim().takeIf { it.isNotEmpty() }?.let { parseDateToStartOfDayMillis(it) }
    val lastPostedDueInvalid = lastPostedDueText.trim().isNotEmpty() && lastPostedDueAt == null
    val lastPostedBeforeStart = billingStartAt != null && lastPostedDueAt != null && lastPostedDueAt < billingStartAt
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = MaterialTheme.colorScheme.surface,
        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
        focusedBorderColor = MaterialTheme.colorScheme.primary,
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .imePadding(),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("名称") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = filterBudgetInput(it) },
                    label = { Text("单次扣费（元）") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "计费周期",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SubscriptionBillingCycle.entries.forEach { option ->
                        FormPill(
                            label = option.displayLabel(),
                            selected = cycle == option,
                            onClick = { cycle = option },
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("备注（可选）") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "记账标签（可选）",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (tagId != null) {
                        FormPill(
                            label = resolveSubscriptionTagName(allTagsByRoot, tagId) ?: "已选标签",
                            selected = true,
                            onClick = { tagId = null },
                        )
                    }
                    FormPill(
                        label = if (tagId == null) "选择标签 ›" else "更换 ›",
                        selected = false,
                        onClick = { showTagPicker = true },
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "未选时记一笔仍挂「学习 · 软件订阅」",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (accounts.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        "默认账户（可选）",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    AccountChipsRow(
                        accounts = accounts,
                        selectedAccountId = defaultAccountId,
                        onSelect = { defaultAccountId = it },
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "未选时记一笔使用页面上当场选择的账户",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = billingStartText,
                    onValueChange = { billingStartText = it },
                    label = { Text("起始日（yyyy-MM-dd）") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = lastPostedDueText,
                    onValueChange = { lastPostedDueText = it },
                    label = { Text("已记至（可选）") },
                    placeholder = { Text("账本已记过的最后一期扣费日") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth(),
                    isError = lastPostedDueInvalid || lastPostedBeforeStart,
                    supportingText = {
                        when {
                            lastPostedDueInvalid -> Text("日期格式须为 yyyy-MM-dd")
                            lastPostedBeforeStart -> Text("不能早于起始日")
                            else -> Text("已在收支里记过的填这里，避免重复记一笔")
                        }
                    },
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("计入总览", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = isActive, onCheckedChange = { isActive = it })
                }
                if (amountCents != null && amountCents > 0) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "月均摊约 ¥${formatCents(cycle.monthlyAmortizedCents(amountCents))}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (errorMessage != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(errorMessage, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    if (amountCents != null && billingStartAt != null && !lastPostedDueInvalid && !lastPostedBeforeStart) {
                        onConfirm(
                            name, amountCents, cycle, note, isActive, billingStartAt, lastPostedDueAt,
                            tagId, defaultAccountId,
                        )
                    }
                },
                enabled = name.isNotBlank() && amountCents != null && amountCents > 0 &&
                    billingStartAt != null && !lastPostedDueInvalid && !lastPostedBeforeStart,
            ) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )

    if (showTagPicker) {
        AlertDialog(
            onDismissRequest = { showTagPicker = false },
            containerColor = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.large,
            title = { Text("选择标签", fontWeight = FontWeight.Bold) },
            text = {
                if (allTagsByRoot.isEmpty()) {
                    Text("暂无可用标签", color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    TagTreeList(
                        allTagsByRoot = allTagsByRoot,
                        selectedIds = setOfNotNull(tagId),
                        onToggleSelect = { selected ->
                            tagId = selected
                            showTagPicker = false
                        },
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showTagPicker = false }) { Text("关闭") }
            },
        )
    }
}

@Composable
private fun FormPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
        )
    }
}

private fun resolveSubscriptionTagName(allTagsByRoot: Map<Tag, List<Tag>>, tagId: Long?): String? {
    if (tagId == null) return null
    allTagsByRoot.forEach { (root, children) ->
        if (root.id == tagId) return root.name
        children.firstOrNull { it.id == tagId }?.let { child ->
            return TagTreeLoader.displayName(child, mapOf(root.id to root.name))
        }
    }
    return null
}

private fun resolveSubscriptionLeafTagName(allTagsByRoot: Map<Tag, List<Tag>>, tagId: Long?): String? {
    if (tagId == null) return null
    allTagsByRoot.forEach { (root, children) ->
        if (root.id == tagId) return root.name
        children.firstOrNull { it.id == tagId }?.let { child ->
            return child.name
        }
    }
    return null
}

@Composable
private fun LoadingState(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("加载中…", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
