package com.expfal.yunayu.ui.screen.report

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.expfal.yunayu.domain.model.MonthlyBudgetSnapshot
import com.expfal.yunayu.domain.model.RecentTransaction
import com.expfal.yunayu.domain.model.TransactionType
import com.expfal.yunayu.domain.report.model.CategoryShare
import com.expfal.yunayu.domain.report.model.ReportPeriodType
import com.expfal.yunayu.domain.stats.PeriodStats
import com.expfal.yunayu.domain.stats.PeriodTrendPoint
import com.expfal.yunayu.domain.stats.RootCategoryShare
import com.expfal.yunayu.ui.component.CategoryBadge
import com.expfal.yunayu.ui.component.categoryColorFor
import com.expfal.yunayu.ui.util.formatCents
import com.expfal.yunayu.ui.util.formatTime
import java.time.LocalDate

/**
 * 单页实时「统计」：周/月/年切换 + 概览与趋势 + 支出/收入分类占比（大类/细项可切换并下钻）+ 本期大额支出。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportScreen(
    onBack: () -> Unit,
    onDrillToTransactions: (
        startMs: Long,
        endMs: Long,
        tagIds: Set<Long>,
        typeFilter: TransactionType?,
        uncategorizedOnly: Boolean,
    ) -> Unit,
    onEditTransaction: (Long) -> Unit,
    viewModel: ReportViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    BackHandler(onBack = onBack)

    LaunchedEffect(viewModel) {
        viewModel.ensureStarted()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
                title = { Text("统计", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    PeriodSwitchPill(
                        selected = uiState.periodType,
                        onSelect = viewModel::selectPeriodType,
                        modifier = Modifier.padding(end = 16.dp),
                    )
                },
            )
        },
    ) { innerPadding ->
        val stats = uiState.stats
        if (uiState.loading && stats == null) {
            Box(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                Text("加载中…", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else if (stats != null) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item("nav") {
                    PeriodNavigatorRow(
                        label = stats.label,
                        canGoNext = !stats.isCurrentPeriod,
                        onPrev = { viewModel.stepPeriod(-1) },
                        onNext = { viewModel.stepPeriod(1) },
                    )
                }
                item("overview") {
                    OverviewAndTrendCard(
                        stats = stats,
                        budgetSnapshot = if (stats.isCurrentPeriod && stats.periodType != ReportPeriodType.ANNUAL) {
                            uiState.budgetSnapshot
                        } else {
                            null
                        },
                        onSelectPeriod = { anchor ->
                            if (stats.periodType == ReportPeriodType.ANNUAL) {
                                viewModel.openMonth(anchor)
                            } else {
                                viewModel.selectAnchorDate(anchor)
                            }
                        },
                    )
                }
                item("categories") {
                    CategoryShareCard(
                        stats = stats,
                        direction = uiState.categoryDirection,
                        groupByRoot = uiState.groupByRoot,
                        onDirectionChange = viewModel::selectCategoryDirection,
                        onGroupByRootChange = viewModel::setGroupByRoot,
                        onLeafClick = { share, direction ->
                            val isUncategorized = share.tagId == null
                            onDrillToTransactions(
                                stats.windowStartMs,
                                stats.windowEndMs,
                                if (isUncategorized) emptySet() else setOf(share.tagId!!),
                                direction,
                                isUncategorized,
                            )
                        },
                        onRootClick = { root ->
                            val isUncategorized = root.rootTagId == null
                            onDrillToTransactions(
                                stats.windowStartMs,
                                stats.windowEndMs,
                                if (isUncategorized) emptySet() else root.leafTagIds,
                                TransactionType.EXPENSE,
                                isUncategorized,
                            )
                        },
                    )
                }
                item("top") {
                    TopExpensesCard(
                        topExpenses = stats.topExpenses,
                        onItemClick = { onEditTransaction(it.id) },
                    )
                }
                item("bottomSpacer") {
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }
}

@Composable
private fun PeriodSwitchPill(
    selected: ReportPeriodType,
    onSelect: (ReportPeriodType) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(modifier = Modifier.padding(3.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            listOf(
                ReportPeriodType.WEEKLY to "周",
                ReportPeriodType.MONTHLY to "月",
                ReportPeriodType.ANNUAL to "年",
            ).forEach { (type, text) ->
                val isSelected = selected == type
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (isSelected) MaterialTheme.colorScheme.surface else Color.Transparent)
                        .clickable { onSelect(type) }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = text,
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
private fun PeriodNavigatorRow(
    label: String,
    canGoNext: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onPrev) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "上一期")
        }
        Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
        )
        IconButton(onClick = onNext, enabled = canGoNext) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "下一期")
        }
    }
}

@Composable
private fun OverviewAndTrendCard(
    stats: PeriodStats,
    budgetSnapshot: MonthlyBudgetSnapshot?,
    onSelectPeriod: (LocalDate) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = when (stats.periodType) {
                        ReportPeriodType.WEEKLY -> "本周支出"
                        ReportPeriodType.MONTHLY -> "本月支出"
                        ReportPeriodType.ANNUAL -> "年度支出"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                stats.expenseDeltaPercent?.let { delta ->
                    val prefix = if (delta > 0) "+" else ""
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Text(
                            text = "较上期 $prefix$delta%",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = "¥ ${formatCents(stats.expenseCents)}",
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                MetricItem("收入", "¥ ${formatCents(stats.incomeCents)}", MaterialTheme.colorScheme.tertiary)
                val netSign = if (stats.netCents >= 0L) "+" else "-"
                val netAbs = if (stats.netCents >= 0L) stats.netCents else -stats.netCents
                MetricItem("结余", "$netSign¥ ${formatCents(netAbs)}", MaterialTheme.colorScheme.onSurface)
                MetricItem("日均", "¥ ${formatCents(stats.dailyAvgExpenseCents)}", MaterialTheme.colorScheme.onSurface)
            }
            if (budgetSnapshot != null && budgetSnapshot.monthlyBudgetCents > 0L) {
                Spacer(Modifier.height(14.dp))
                val remaining = if (stats.periodType == ReportPeriodType.WEEKLY) {
                    budgetSnapshot.weeklyRemainingCents
                } else {
                    budgetSnapshot.remainingCents
                }
                val quota = if (stats.periodType == ReportPeriodType.WEEKLY) {
                    budgetSnapshot.weeklyQuotaCents
                } else {
                    budgetSnapshot.monthlyBudgetCents + budgetSnapshot.budgetOffsetIncomeCents
                }
                val spent = if (stats.periodType == ReportPeriodType.WEEKLY) {
                    budgetSnapshot.spentThisWeekCents
                } else {
                    budgetSnapshot.spentCents
                }
                val ratio = if (quota > 0L) (spent.toFloat() / quota).coerceIn(0f, 1f) else 0f
                val budgetLabel = if (stats.periodType == ReportPeriodType.WEEKLY) "本周还可花" else "本月剩余"
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        budgetLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "¥ ${formatCents(remaining)}",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Spacer(Modifier.height(6.dp))
                LinearProgressIndicator(
                    progress = { ratio },
                    color = if (ratio >= 1f) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                )
            }
            if (stats.trend.isNotEmpty()) {
                Spacer(Modifier.height(18.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.height(14.dp))
                TrendBarRow(
                    points = stats.trend,
                    onSelect = onSelectPeriod,
                )
                if (stats.periodType == ReportPeriodType.ANNUAL) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "轻点任意月份可查看月度明细",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricItem(label: String, value: String, valueColor: Color) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = valueColor,
        )
    }
}

@Composable
private fun TrendBarRow(
    points: List<PeriodTrendPoint>,
    onSelect: (LocalDate) -> Unit,
) {
    val isDense = points.size > 6
    val maxExpense = points.maxOfOrNull { it.expenseCents }.orEmptyPositive()
    Row(
        modifier = Modifier.fillMaxWidth().height(if (isDense) 96.dp else 112.dp),
        horizontalArrangement = Arrangement.spacedBy(if (isDense) 3.dp else 8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        points.forEachIndexed { index, point ->
            val fraction = if (maxExpense > 0L) {
                (point.expenseCents.toFloat() / maxExpense).coerceIn(0.08f, 1f)
            } else {
                0.08f
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onSelect(point.anchorDate) }
                    .padding(vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom,
            ) {
                if (!isDense && point.expenseCents > 0L) {
                    Text(
                        text = compactYuan(point.expenseCents),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (point.isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(4.dp))
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth(if (isDense) 0.72f else 0.56f)
                        .height((64 * fraction).dp)
                        .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 4.dp, bottomEnd = 4.dp))
                        .background(
                            if (point.isSelected) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHigh
                            },
                        ),
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = if (isDense) "${index + 1}" else point.shortLabel,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (point.isSelected) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (point.isSelected) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun CategoryShareCard(
    stats: PeriodStats,
    direction: TransactionType,
    groupByRoot: Boolean,
    onDirectionChange: (TransactionType) -> Unit,
    onGroupByRootChange: (Boolean) -> Unit,
    onLeafClick: (CategoryShare, TransactionType) -> Unit,
    onRootClick: (RootCategoryShare) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                InlineSegmentPill(
                    options = listOf(
                        TransactionType.EXPENSE to "支出分类",
                        TransactionType.INCOME to "收入来源",
                    ),
                    selected = direction,
                    onSelect = onDirectionChange,
                )
                if (direction == TransactionType.EXPENSE && stats.expenseRootCategories.isNotEmpty()) {
                    InlineSegmentPill(
                        options = listOf(
                            false to "细项",
                            true to "大类",
                        ),
                        selected = groupByRoot,
                        onSelect = onGroupByRootChange,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            when {
                direction == TransactionType.INCOME -> {
                    val items = stats.incomeCategories
                    if (items.isEmpty()) {
                        EmptyCategoryHint("本期暂无收入记录")
                    } else {
                        items.forEachIndexed { index, share ->
                            val label = share.tagName ?: "未分类"
                            CategoryBarItem(
                                label = label,
                                cents = share.cents,
                                percent = share.percent,
                                isIncome = true,
                                onClick = { onLeafClick(share, TransactionType.INCOME) },
                            )
                            if (index < items.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                            }
                        }
                    }
                }
                groupByRoot && stats.expenseRootCategories.isNotEmpty() -> {
                    val items = stats.expenseRootCategories
                    items.forEachIndexed { index, root ->
                        CategoryBarItem(
                            label = root.rootName,
                            cents = root.cents,
                            percent = root.percent,
                            isIncome = false,
                            onClick = { onRootClick(root) },
                        )
                        if (index < items.lastIndex) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                        }
                    }
                }
                else -> {
                    val items = stats.categories
                    if (items.isEmpty()) {
                        EmptyCategoryHint("本期暂无支出记录")
                    } else {
                        items.forEachIndexed { index, share ->
                            val label = share.tagName ?: "未分类"
                            CategoryBarItem(
                                label = label,
                                cents = share.cents,
                                percent = share.percent,
                                isIncome = false,
                                onClick = { onLeafClick(share, TransactionType.EXPENSE) },
                            )
                            if (index < items.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun <T> InlineSegmentPill(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Row(modifier = Modifier.padding(2.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            options.forEach { (value, label) ->
                val isSelected = value == selected
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (isSelected) MaterialTheme.colorScheme.surface else Color.Transparent)
                        .clickable { onSelect(value) }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelMedium,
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
private fun CategoryBarItem(
    label: String,
    cents: Long,
    percent: Int,
    isIncome: Boolean,
    onClick: () -> Unit,
) {
    val dotColor = categoryColorFor(label, isIncome = isIncome)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CategoryBadge(tagName = label, isIncome = isIncome, size = 28.dp)
            Spacer(Modifier.width(10.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "$percent%",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = "¥ ${formatCents(cents)}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }
        Spacer(Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(5.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth((percent / 100f).coerceIn(0.03f, 1f))
                    .height(5.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
        }
    }
}

@Composable
private fun EmptyCategoryHint(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun TopExpensesCard(
    topExpenses: List<RecentTransaction>,
    onItemClick: (RecentTransaction) -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(18.dp)) {
            Text(
                text = if (topExpenses.isEmpty()) "本期大额支出" else "本期最贵的 ${topExpenses.size} 笔",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(10.dp))
            if (topExpenses.isEmpty()) {
                Text(
                    text = "本期暂无大额支出",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                topExpenses.forEachIndexed { index, tx ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onItemClick(tx) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CategoryBadge(tagName = tx.tagName, isIncome = false, size = 34.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tx.tagName ?: "未分类",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            val sub = listOfNotNull(
                                tx.note?.takeIf { it.isNotBlank() },
                                formatTime(tx.occurredAt),
                            ).joinToString(" · ")
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "-¥ ${formatCents(tx.amountCents)}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    if (index < topExpenses.lastIndex) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                    }
                }
            }
        }
    }
}

private fun Long?.orEmptyPositive(): Long = (this ?: 0L).coerceAtLeast(0L)

private fun compactYuan(cents: Long): String {
    val yuan = cents / 100L
    return if (yuan >= 1000L) "%.1fk".format(yuan / 1000.0) else "$yuan"
}
