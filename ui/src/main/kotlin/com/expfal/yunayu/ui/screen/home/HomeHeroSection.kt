package com.expfal.yunayu.ui.screen.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.expfal.yunayu.domain.model.AccountBalance
import com.expfal.yunayu.domain.model.MonthlyBudgetSnapshot
import com.expfal.yunayu.ui.screen.budget.MonthlyBudgetUiState
import com.expfal.yunayu.ui.util.formatCents

/** 首页唯一视觉主卡：本周还可花 + 进度条 + 底部可展开的持有资金栏。 */
@Composable
internal fun HomeHeroCard(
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

@Composable
internal fun BackupReminderHint(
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
internal fun FirstRunHint(modifier: Modifier = Modifier) {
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

private fun formatHeldAmount(cents: Long): String {
    val overspent = cents < 0L
    val amount = formatCents(if (overspent) -cents else cents)
    return if (overspent) "-¥ $amount" else "¥ $amount"
}
