package com.expfal.yunayu.ui.screen.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.expfal.yunayu.domain.model.AccountBalance
import com.expfal.yunayu.domain.model.MonthlyBudgetSnapshot
import com.expfal.yunayu.domain.model.ThemeMode
import com.expfal.yunayu.ui.screen.accountmanage.AccountManageScreen
import com.expfal.yunayu.ui.screen.backup.BackupScreen
import com.expfal.yunayu.ui.screen.budget.MonthlyBudgetSheet
import com.expfal.yunayu.ui.screen.budget.MonthlyBudgetUiState
import com.expfal.yunayu.ui.screen.budget.MonthlyBudgetViewModel
import com.expfal.yunayu.ui.screen.quickadd.QuickAddScreen
import com.expfal.yunayu.ui.screen.report.ReportScreen
import com.expfal.yunayu.ui.screen.report.ReportViewModel
import com.expfal.yunayu.ui.screen.subscription.SubscriptionManageScreen
import com.expfal.yunayu.ui.screen.tagmanage.TagManageScreen
import com.expfal.yunayu.ui.screen.transactionmanage.TransactionManageScreen
import com.expfal.yunayu.ui.theme.ThemeViewModel
import com.expfal.yunayu.ui.util.formatCents
import kotlinx.coroutines.launch
import java.time.LocalDate

private const val PAGE_TRANSITION_MILLIS = 280
private const val PAGE_NUDGE_PERCENT = 8

private enum class FullScreen {
    NONE,
    TAG_MANAGE,
    BACKUP,
    REPORT,
    TRANSACTIONS,
    ACCOUNT_MANAGE,
    SUBSCRIPTION_MANAGE,
    QUICK_ADD,
}

/** Intent extra：周日通知点击后打开本周统计。 */
const val EXTRA_OPEN_WEEKLY_REPORT = "com.expfal.yunayu.OPEN_WEEKLY_REPORT"

/** Intent extra：订阅提醒点击后打开订阅管理。 */
const val EXTRA_OPEN_SUBSCRIPTION_MANAGE = "com.expfal.yunayu.OPEN_SUBSCRIPTION_MANAGE"

/** 首页：奶油画布 + 1 张纯白 Hero 主卡 + 按天分组记录 + 悬浮胶囊底栏。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    modifier: Modifier = Modifier,
    openWeeklyReport: Boolean = false,
    onOpenWeeklyReportConsumed: () -> Unit = {},
    openSubscriptionManage: Boolean = false,
    onOpenSubscriptionManageConsumed: () -> Unit = {},
) {
    var showBudgetSetup by remember { mutableStateOf(false) }
    val pageStackHolder = remember { mutableStateOf(listOf(FullScreen.NONE)) }
    var pageStack by pageStackHolder
    var pendingFullScreen by remember { mutableStateOf<FullScreen?>(null) }
    var drillStartMs by remember { mutableStateOf<Long?>(null) }
    var drillEndMs by remember { mutableStateOf<Long?>(null) }
    var drillTagIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var editTransactionId by remember { mutableStateOf<Long?>(null) }
    val budgetViewModel: MonthlyBudgetViewModel = viewModel()
    val homeViewModel: HomeViewModel = viewModel()
    val reportViewModel: ReportViewModel = viewModel()
    val themeViewModel: ThemeViewModel = viewModel()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    LaunchedEffect(openWeeklyReport) {
        if (!openWeeklyReport) return@LaunchedEffect
        reportViewModel.openThisWeek()
        pageStackHolder.value = listOf(FullScreen.NONE, FullScreen.REPORT)
        onOpenWeeklyReportConsumed()
    }

    LaunchedEffect(openSubscriptionManage) {
        if (!openSubscriptionManage) return@LaunchedEffect
        pageStackHolder.value = listOf(FullScreen.NONE, FullScreen.SUBSCRIPTION_MANAGE)
        onOpenSubscriptionManageConsumed()
    }

    LaunchedEffect(drawerState) {
        snapshotFlow { drawerState.currentValue to pendingFullScreen }
            .collect { (value, pending) ->
                if (value == DrawerValue.Closed && pending != null && pageStackHolder.value.last() == FullScreen.NONE) {
                    pendingFullScreen = null
                    pageStackHolder.value = pageStackHolder.value + pending
                }
            }
    }

    val popPage = remember {
        {
            val stack = pageStackHolder.value
            if (stack.size > 1) {
                val leaving = stack.last()
                pageStackHolder.value = stack.dropLast(1)
                if (leaving == FullScreen.TRANSACTIONS) {
                    drillStartMs = null
                    drillEndMs = null
                    drillTagIds = emptySet()
                    editTransactionId = null
                }
            }
        }
    }

    AnimatedContent(
        targetState = pageStack,
        modifier = modifier
            .fillMaxSize()
            .clipToBounds(),
        transitionSpec = {
            val pushing = targetState.size > initialState.size
            val fromRight = if (pushing) {
                targetState.last() == FullScreen.QUICK_ADD
            } else {
                initialState.last() == FullScreen.QUICK_ADD
            }
            val slide = tween<IntOffset>(PAGE_TRANSITION_MILLIS, easing = FastOutSlowInEasing)
            val nudge: (Int) -> Int = { fullWidth -> fullWidth * PAGE_NUDGE_PERCENT / 100 }
            val enter = if (pushing) {
                slideInHorizontally(slide) { fullWidth -> if (fromRight) fullWidth else -fullWidth }
            } else {
                slideInHorizontally(slide) { fullWidth -> if (fromRight) -nudge(fullWidth) else nudge(fullWidth) }
            }
            val exit = if (pushing) {
                slideOutHorizontally(slide) { fullWidth -> if (fromRight) -nudge(fullWidth) else nudge(fullWidth) }
            } else {
                slideOutHorizontally(slide) { fullWidth -> if (fromRight) fullWidth else -fullWidth }
            }
            (enter togetherWith exit).apply {
                targetContentZIndex = if (pushing) 1f else 0f
            }.using(SizeTransform(clip = true) { _, _ -> snap() })
        },
        label = "fullScreen",
    ) { stack ->
        val screen = stack.last()
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            when (screen) {
                FullScreen.TAG_MANAGE -> TagManageScreen(onBack = popPage)
                FullScreen.BACKUP -> BackupScreen(onBack = popPage)
                FullScreen.REPORT -> ReportScreen(
                    onBack = popPage,
                    onDrillToTransactions = { start, end, tagId ->
                        drillStartMs = start
                        drillEndMs = end
                        drillTagIds = tagId?.let { setOf(it) } ?: emptySet()
                        pageStack = pageStack + FullScreen.TRANSACTIONS
                    },
                    onEditTransaction = { id ->
                        editTransactionId = id
                        pageStack = pageStack + FullScreen.TRANSACTIONS
                    },
                    viewModel = reportViewModel,
                )
                FullScreen.TRANSACTIONS -> TransactionManageScreen(
                    onBack = popPage,
                    initialStartMs = drillStartMs,
                    initialEndMs = drillEndMs,
                    initialTagIds = drillTagIds,
                    initialEditTransactionId = editTransactionId,
                )
                FullScreen.ACCOUNT_MANAGE -> AccountManageScreen(onBack = popPage)
                FullScreen.SUBSCRIPTION_MANAGE -> SubscriptionManageScreen(onBack = popPage)
                FullScreen.QUICK_ADD -> QuickAddScreen(
                    onBack = popPage,
                    onSaved = { feedbackMessage ->
                        popPage()
                        homeViewModel.notifySaved(feedbackMessage)
                    },
                )
                FullScreen.NONE -> HomeMainContent(
                    modifier = Modifier.fillMaxSize(),
                    homeViewModel = homeViewModel,
                    budgetViewModel = budgetViewModel,
                    themeViewModel = themeViewModel,
                    drawerState = drawerState,
                    scope = scope,
                    listState = listState,
                    onDrawerDestination = { pendingFullScreen = it },
                    onNavigateDirect = { dest -> pageStack = pageStack + dest },
                    onShowBudgetSetup = { showBudgetSetup = true },
                    onTransactionClick = { id ->
                        editTransactionId = id
                        pageStack = pageStack + FullScreen.TRANSACTIONS
                    },
                )
            }
        }
    }

    if (showBudgetSetup) {
        MonthlyBudgetSheet(
            viewModel = budgetViewModel,
            onDismissRequest = { showBudgetSetup = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeMainContent(
    modifier: Modifier,
    homeViewModel: HomeViewModel,
    budgetViewModel: MonthlyBudgetViewModel,
    themeViewModel: ThemeViewModel,
    drawerState: androidx.compose.material3.DrawerState,
    scope: kotlinx.coroutines.CoroutineScope,
    listState: LazyListState,
    onDrawerDestination: (FullScreen) -> Unit,
    onNavigateDirect: (FullScreen) -> Unit,
    onShowBudgetSetup: () -> Unit,
    onTransactionClick: (Long) -> Unit,
) {
    val homeState by homeViewModel.uiState.collectAsStateWithLifecycle()
    val budgetState by budgetViewModel.uiState.collectAsStateWithLifecycle()
    val themeMode by themeViewModel.themeMode.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(homeViewModel) {
        homeViewModel.events.collect { event ->
            when (event) {
                is HomeEvent.Saved -> {
                    listState.animateScrollToItem(0)
                    event.feedbackMessage?.let { snackbarHostState.showSnackbar(it) }
                }
            }
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            HomeDrawerContent(
                themeMode = themeMode,
                onThemeModeChange = themeViewModel::setThemeMode,
                onItemClick = { selectedFullScreen ->
                    onDrawerDestination(selectedFullScreen)
                    scope.launch { drawerState.close() }
                },
            )
        },
    ) {
        Scaffold(
            modifier = modifier,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                    ),
                    title = {
                        Text(
                            text = "Yunayu",
                            fontWeight = FontWeight.Bold,
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(
                                imageVector = Icons.Default.Menu,
                                contentDescription = "菜单",
                            )
                        }
                    },
                    actions = {
                        val month = remember { LocalDate.now().monthValue }
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .padding(end = 16.dp)
                                .clickable { onNavigateDirect(FullScreen.REPORT) },
                        ) {
                            Text(
                                text = "$month 月",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    },
                )
            },
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                HomeContent(
                    modifier = Modifier.fillMaxSize(),
                    homeState = homeState,
                    budgetState = budgetState,
                    listState = listState,
                    onShowBudgetSetup = onShowBudgetSetup,
                    onTransactionClick = onTransactionClick,
                    onDismissBackupReminder = homeViewModel::dismissBackupReminder,
                    onOpenBackup = { onNavigateDirect(FullScreen.BACKUP) },
                    onOpenAllTransactions = { onNavigateDirect(FullScreen.TRANSACTIONS) },
                )
                HomeFloatingDock(
                    onOpenTransactions = { onNavigateDirect(FullScreen.TRANSACTIONS) },
                    onOpenReport = { onNavigateDirect(FullScreen.REPORT) },
                    onOpenSubscriptions = { onNavigateDirect(FullScreen.SUBSCRIPTION_MANAGE) },
                    onQuickAdd = { onNavigateDirect(FullScreen.QUICK_ADD) },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                )
            }
        }
    }
}

@Composable
private fun HomeContent(
    modifier: Modifier,
    homeState: HomeUiState,
    budgetState: MonthlyBudgetUiState,
    listState: LazyListState,
    onShowBudgetSetup: () -> Unit,
    onTransactionClick: (Long) -> Unit,
    onDismissBackupReminder: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenAllTransactions: () -> Unit,
) {
    var heroExpanded by rememberSaveable { mutableStateOf(false) }
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 4.dp),
    ) {
        HomeHeroCard(
            budgetState = budgetState,
            homeState = homeState,
            expanded = heroExpanded,
            onToggleExpanded = { heroExpanded = !heroExpanded },
            onSetupBudget = onShowBudgetSetup,
        )
        Spacer(modifier = Modifier.height(12.dp))
        if (homeState.showBackupReminder) {
            BackupReminderHint(
                onOpenBackup = onOpenBackup,
                onDismiss = onDismissBackupReminder,
            )
            Spacer(modifier = Modifier.height(10.dp))
        }
        if (!budgetState.loading && homeState.accountsReady) {
            if (!homeState.loading && homeState.recent.isEmpty()) {
                FirstRunHint()
                Spacer(modifier = Modifier.height(10.dp))
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "最近记录",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                if (homeState.recent.isNotEmpty()) {
                    Text(
                        text = "全部 ›",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(onClick = onOpenAllTransactions)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            RecentTransactionsCard(
                uiState = homeState,
                modifier = Modifier.weight(1f),
                listState = listState,
                onTransactionClick = onTransactionClick,
                contentPadding = PaddingValues(bottom = 104.dp),
            )
        }
    }
}

/** 首页唯一视觉主卡：本周还可花 + 进度条 + 底部可展开的持有资金栏。 */
@Composable
private fun HomeHeroCard(
    budgetState: MonthlyBudgetUiState,
    homeState: HomeUiState,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onSetupBudget: () -> Unit,
) {
    val surface = MaterialTheme.colorScheme.surface
    val softAccent = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 2.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(listOf(surface, softAccent)))
                .padding(20.dp),
        ) {
            when {
                budgetState.loading -> Text(
                    "加载中…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                budgetState.budgetCents == 0L || budgetState.snapshot == null -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "设置每月预算",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                "看清本周还能花多少",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TextButton(onClick = onSetupBudget) { Text("去设置") }
                    }
                }
                else -> ActiveBudgetSection(
                    snapshot = budgetState.snapshot,
                    onEdit = onSetupBudget,
                )
            }
            Spacer(Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f))
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onToggleExpanded)
                    .padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "持有资金",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = formatHeldAmount(homeState.heldCents),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (homeState.heldCents < 0L) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                    Spacer(Modifier.width(4.dp))
                    Icon(
                        imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                        contentDescription = if (expanded) "收起明细" else "展开明细",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            AnimatedVisibility(visible = expanded) {
                HeroExpandedDetails(
                    snapshot = budgetState.snapshot,
                    heldByAccount = homeState.heldByAccount,
                )
            }
        }
    }
}

@Composable
private fun ActiveBudgetSection(
    snapshot: MonthlyBudgetSnapshot,
    onEdit: () -> Unit,
) {
    val effectiveBudget = snapshot.monthlyBudgetCents + snapshot.budgetOffsetIncomeCents
    val ratio = if (effectiveBudget > 0L) snapshot.spentCents.toFloat() / effectiveBudget else 0f
    val progressColor = when {
        ratio >= 1f -> MaterialTheme.colorScheme.error
        ratio >= 0.8f -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.secondary
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "本周还可花",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Text(
                    text = "月剩 ¥${formatCents(snapshot.remainingCents)}",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = "¥ ${formatCents(snapshot.weeklyRemainingCents)}",
            style = MaterialTheme.typography.headlineLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(12.dp))
        LinearProgressIndicator(
            progress = { ratio.coerceIn(0f, 1f) },
            color = progressColor,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier
                .fillMaxWidth()
                .height(7.dp)
                .clip(CircleShape),
        )
        if (ratio >= 1f) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = "本月预算已用完，先照常记录，周末一起复盘",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

@Composable
private fun HeroExpandedDetails(
    snapshot: MonthlyBudgetSnapshot?,
    heldByAccount: List<AccountBalance>,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
        if (snapshot != null && snapshot.monthlyBudgetCents > 0L) {
            HeroDetailLine(
                label = "本周已花 / 额度",
                value = "¥ ${formatCents(snapshot.spentThisWeekCents)} / ${formatCents(snapshot.weeklyQuotaCents)}",
            )
            HeroDetailLine(
                label = "本月已花 · 剩 ${snapshot.remainingDays} 天",
                value = "¥ ${formatCents(snapshot.spentCents)}",
            )
        }
        val showBreakdown = heldByAccount.any { it.accountId != null }
        if (showBreakdown) {
            val (named, unspecified) = heldByAccount.partition { it.accountId != null }
            (named + unspecified).forEach { balance ->
                HeroDetailLine(
                    label = balance.accountName ?: "未指定",
                    value = formatHeldAmount(balance.balanceCents),
                )
            }
        }
    }
}

@Composable
private fun HeroDetailLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
    }
}

/** 首页悬浮胶囊底栏：左侧 3 个高频直达，右侧主色「＋ 记一笔」，不浪费左下空间。 */
@Composable
private fun HomeFloatingDock(
    onOpenTransactions: () -> Unit,
    onOpenReport: () -> Unit,
    onOpenSubscriptions: () -> Unit,
    onQuickAdd: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 8.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                DockActionItem(Icons.AutoMirrored.Filled.List, "流水", onOpenTransactions)
                DockActionItem(Icons.Filled.DateRange, "统计", onOpenReport)
                DockActionItem(Icons.Filled.Notifications, "订阅", onOpenSubscriptions)
            }
            Spacer(Modifier.width(6.dp))
            Surface(
                onClick = onQuickAdd,
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "记一笔",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun DockActionItem(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun BackupReminderHint(
    onOpenBackup: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "超过 14 天未备份，建议导出一份 JSON",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onOpenBackup) { Text("备份") }
            TextButton(onClick = onDismiss) { Text("忽略") }
        }
    }
}

@Composable
private fun FirstRunHint(modifier: Modifier = Modifier) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth(),
    ) {
        Text(
            "点右下角「记一笔」，3 秒记下第一笔开销",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeDrawerContent(
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    onItemClick: (FullScreen) -> Unit,
    modifier: Modifier = Modifier,
) {
    ModalDrawerSheet(
        modifier = modifier.widthIn(min = 264.dp, max = 304.dp),
        drawerContainerColor = MaterialTheme.colorScheme.background,
        drawerShape = RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp),
    ) {
        val context = LocalContext.current
        val iconPx = with(LocalDensity.current) { 44.dp.roundToPx() }
        val appIconBitmap = remember(context, iconPx) {
            runCatching {
                context.packageManager
                    .getApplicationIcon(context.applicationInfo)
                    .toBitmap(width = iconPx, height = iconPx)
                    .asImageBitmap()
            }.getOrNull()
        }
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (appIconBitmap != null) {
                Image(
                    bitmap = appIconBitmap,
                    contentDescription = "Yunayu",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp)),
                )
            } else {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(44.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = "Y",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    text = "Yunayu",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "离线个人账本",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        DrawerCard {
            DrawerEntry(Icons.AutoMirrored.Filled.List, "收支管理") { onItemClick(FullScreen.TRANSACTIONS) }
            DrawerDivider()
            DrawerEntry(Icons.Filled.DateRange, "统计") { onItemClick(FullScreen.REPORT) }
            DrawerDivider()
            DrawerEntry(Icons.Filled.Notifications, "订阅开支") { onItemClick(FullScreen.SUBSCRIPTION_MANAGE) }
        }
        Spacer(Modifier.height(12.dp))
        DrawerCard {
            DrawerEntry(Icons.Filled.AccountCircle, "账户管理") { onItemClick(FullScreen.ACCOUNT_MANAGE) }
            DrawerDivider()
            DrawerEntry(Icons.Filled.Star, "标签管理") { onItemClick(FullScreen.TAG_MANAGE) }
            DrawerDivider()
            DrawerEntry(Icons.Filled.Share, "备份与恢复") { onItemClick(FullScreen.BACKUP) }
        }
        Spacer(Modifier.height(12.dp))
        DrawerCard {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = "外观主题",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.background,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        listOf(
                            ThemeMode.SYSTEM to "自动",
                            ThemeMode.LIGHT to "浅色",
                            ThemeMode.DARK to "深色",
                        ).forEach { (mode, label) ->
                            val selected = themeMode == mode
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(CircleShape)
                                    .background(
                                        if (selected) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            androidx.compose.ui.graphics.Color.Transparent
                                        },
                                    )
                                    .clickable { onThemeModeChange(mode) }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (selected) {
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
        }
    }
}

@Composable
private fun DrawerCard(content: @Composable () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        Column(content = { content() })
    }
}

@Composable
private fun DrawerDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(horizontal = 14.dp),
        color = MaterialTheme.colorScheme.outlineVariant,
    )
}

@Composable
private fun DrawerEntry(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(32.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = "›",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
        )
    }
}

private fun formatHeldAmount(cents: Long): String {
    val overspent = cents < 0L
    val amount = formatCents(if (overspent) -cents else cents)
    return if (overspent) "-¥ $amount" else "¥ $amount"
}
