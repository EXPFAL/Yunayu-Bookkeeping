package com.expfal.yunayu.ui.screen.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.expfal.yunayu.domain.model.RecentTransaction
import com.expfal.yunayu.domain.model.TransactionType
import com.expfal.yunayu.ui.component.TransactionRow
import com.expfal.yunayu.ui.util.formatCents
import com.expfal.yunayu.ui.util.formatDayHeader
import com.expfal.yunayu.ui.util.localDateOf
import java.time.LocalDate

/** 首页「最近记录」：按天分组为独立纯白卡片，顶部带当日收支小计，行内统一色点与时刻。 */
@Composable
fun RecentTransactionsCard(
    uiState: HomeUiState,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState(),
    onTransactionClick: ((Long) -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(bottom = 104.dp),
) {
    Column(modifier.fillMaxWidth()) {
        when {
            uiState.loading -> Text(
                "加载中…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp),
            )
            uiState.recent.isEmpty() -> Text(
                "暂无记录",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp),
            )
            else -> {
                val groups = remember(uiState.recent) { groupRecentByDay(uiState.recent) }
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = contentPadding,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(groups, key = { it.date.toString() }) { group ->
                        DayGroupCard(
                            group = group,
                            onTransactionClick = onTransactionClick,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DayGroupCard(
    group: RecentDayGroup,
    onTransactionClick: ((Long) -> Unit)?,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.55f))
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = group.label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = group.summaryText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            group.items.forEachIndexed { index, tx ->
                TransactionRow(
                    transaction = tx,
                    onClick = onTransactionClick?.let { click -> { click(tx.id) } },
                    showDate = false,
                )
                if (index < group.items.lastIndex) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f),
                    )
                }
            }
        }
    }
}

private data class RecentDayGroup(
    val date: LocalDate,
    val label: String,
    val summaryText: String,
    val items: List<RecentTransaction>,
)

private fun groupRecentByDay(recent: List<RecentTransaction>): List<RecentDayGroup> {
    val grouped = LinkedHashMap<LocalDate, MutableList<RecentTransaction>>()
    recent.forEach { tx ->
        val date = localDateOf(tx.occurredAt)
        grouped.getOrPut(date) { mutableListOf() }.add(tx)
    }
    return grouped.map { (date, items) ->
        val expense = items.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountCents }
        val income = items.filter { it.type == TransactionType.INCOME }.sumOf { it.amountCents }
        val summary = buildList {
            if (expense > 0L) add("支出 ¥${formatCents(expense)}")
            if (income > 0L) add("收入 ¥${formatCents(income)}")
        }.joinToString(" · ")
        RecentDayGroup(
            date = date,
            label = formatDayHeader(items.first().occurredAt),
            summaryText = summary,
            items = items,
        )
    }
}
