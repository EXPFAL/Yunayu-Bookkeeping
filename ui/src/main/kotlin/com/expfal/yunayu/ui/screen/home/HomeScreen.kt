package com.expfal.yunayu.ui.screen.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.DrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.expfal.yunayu.domain.model.TransactionType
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.time.LocalDate

private const val PAGE_TRANSITION_MILLIS = 280
private const val PAGE_NUDGE_PERCENT = 8

internal enum class FullScreen {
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

/** Intent extra：小组件 / 快捷入口点击后直接打开「记一笔」。 */
const val EXTRA_OPEN_QUICK_ADD = "com.expfal.yunayu.OPEN_QUICK_ADD"

/** Intent action：系统快捷方式 / 快捷磁贴 / 小组件直达「记一笔」。 */
const val ACTION_QUICK_ADD = "com.expfal.yunayu.action.QUICK_ADD"

/** Intent action：系统快捷方式直达本周统计。 */
const val ACTION_WEEKLY_REPORT = "com.expfal.yunayu.action.WEEKLY_REPORT"

/** 首页：奶油画布 + 1 张纯白 Hero 主卡 + 按天分组记录 + 悬浮胶囊底栏。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    modifier: Modifier = Modifier,
    openWeeklyReport: Boolean = false,
    onOpenWeeklyReportConsumed: () -> Unit = {},
    openSubscriptionManage: Boolean = false,
    onOpenSubscriptionManageConsumed: () -> Unit = {},
    openQuickAdd: Boolean = false,
    onOpenQuickAddConsumed: () -> Unit = {},
) {
    var showBudgetSetup by remember { mutableStateOf(false) }
    val pageStackHolder = remember { mutableStateOf(listOf(FullScreen.NONE)) }
    var pageStack by pageStackHolder
    var pendingFullScreen by remember { mutableStateOf<FullScreen?>(null) }
    var drillStartMs by remember { mutableStateOf<Long?>(null) }
    var drillEndMs by remember { mutableStateOf<Long?>(null) }
    var drillTagIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var drillTypeFilter by remember { mutableStateOf<TransactionType?>(null) }
    var drillUncategorizedOnly by remember { mutableStateOf(false) }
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

    LaunchedEffect(openQuickAdd) {
        if (!openQuickAdd) return@LaunchedEffect
        pageStackHolder.value = listOf(FullScreen.NONE, FullScreen.QUICK_ADD)
        onOpenQuickAddConsumed()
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
                    drillTypeFilter = null
                    drillUncategorizedOnly = false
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
                    onDrillToTransactions = { start, end, tagIds, typeFilter, uncategorizedOnly ->
                        drillStartMs = start
                        drillEndMs = end
                        drillTagIds = tagIds
                        drillTypeFilter = typeFilter
                        drillUncategorizedOnly = uncategorizedOnly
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
                    initialTypeFilter = drillTypeFilter,
                    initialUncategorizedOnly = drillUncategorizedOnly,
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
    drawerState: DrawerState,
    scope: CoroutineScope,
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
                    title = { Text(text = "Yunayu", fontWeight = FontWeight.Bold) },
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(imageVector = Icons.Default.Menu, contentDescription = "菜单")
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
