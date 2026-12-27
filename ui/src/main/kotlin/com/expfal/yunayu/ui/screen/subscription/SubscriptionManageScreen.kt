package com.expfal.yunayu.ui.screen.subscription

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.expfal.yunayu.domain.model.Subscription
import com.expfal.yunayu.ui.component.AccountChipsRow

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
private fun LoadingState(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("加载中…", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
