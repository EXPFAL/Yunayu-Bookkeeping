package com.expfal.yunayu.ui.screen.subscription

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.expfal.yunayu.domain.model.Account
import com.expfal.yunayu.domain.model.Subscription
import com.expfal.yunayu.domain.model.SubscriptionBillingCycle
import com.expfal.yunayu.domain.model.Tag
import com.expfal.yunayu.domain.model.displayLabel
import com.expfal.yunayu.domain.model.initialBillingStartAt
import com.expfal.yunayu.domain.model.monthlyAmortizedCents
import com.expfal.yunayu.domain.util.TagTreeLoader
import com.expfal.yunayu.ui.component.AccountChipsRow
import com.expfal.yunayu.ui.component.TagTreeList
import com.expfal.yunayu.ui.component.YunayuDateSheet
import com.expfal.yunayu.ui.util.centsToInitialBalanceText
import com.expfal.yunayu.ui.util.filterBudgetInput
import com.expfal.yunayu.ui.util.formatCents
import com.expfal.yunayu.ui.util.formatDate
import com.expfal.yunayu.ui.util.localDateOf
import com.expfal.yunayu.ui.util.parseInitialBalanceToCents
import java.time.LocalDate
import java.time.ZoneId

@Composable
internal fun SubscriptionFormDialog(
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
    var billingStartAt by remember(initial) {
        mutableStateOf(initial?.billingStartAt ?: initialBillingStartAt())
    }
    var lastPostedDueAt by remember(initial) { mutableStateOf(initial?.lastPostedDueAt) }
    var tagId by remember(initial) { mutableStateOf(initial?.tagId) }
    var defaultAccountId by remember(initial) { mutableStateOf(initial?.defaultAccountId) }
    var showTagPicker by remember { mutableStateOf(false) }
    var showStartDatePicker by remember { mutableStateOf(false) }
    var showLastPostedDatePicker by remember { mutableStateOf(false) }
    val amountCents = parseInitialBalanceToCents(amountText)
    val lastPostedBeforeStart = lastPostedDueAt != null && lastPostedDueAt!! < billingStartAt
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
                DatePickerFieldCard(
                    label = "起始日",
                    valueText = formatDate(billingStartAt),
                    placeholder = "点击选择起始日",
                    isError = false,
                    onClick = { showStartDatePicker = true },
                )
                Spacer(Modifier.height(8.dp))
                DatePickerFieldCard(
                    label = "已记至（可选）",
                    valueText = lastPostedDueAt?.let { formatDate(it) },
                    placeholder = "未设置（点击选择）",
                    isError = lastPostedBeforeStart,
                    onClick = { showLastPostedDatePicker = true },
                    onClear = if (lastPostedDueAt != null) {
                        { lastPostedDueAt = null }
                    } else {
                        null
                    },
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (lastPostedBeforeStart) {
                        "不能早于起始日"
                    } else {
                        "已在收支里记过的填这里，避免重复记一笔"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (lastPostedBeforeStart) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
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
                    if (amountCents != null && !lastPostedBeforeStart) {
                        onConfirm(
                            name, amountCents, cycle, note, isActive, billingStartAt, lastPostedDueAt,
                            tagId, defaultAccountId,
                        )
                    }
                },
                enabled = name.isNotBlank() && amountCents != null && amountCents > 0 && !lastPostedBeforeStart,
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

    if (showStartDatePicker) {
        YunayuDateSheet(
            title = "选择起始日",
            initialDate = localDateOf(billingStartAt),
            allowClear = false,
            onConfirm = { date ->
                billingStartAt = date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
                showStartDatePicker = false
            },
            onDismiss = { showStartDatePicker = false },
        )
    }

    if (showLastPostedDatePicker) {
        YunayuDateSheet(
            title = "选择已记至日期",
            initialDate = lastPostedDueAt?.let(::localDateOf) ?: LocalDate.now(),
            allowClear = true,
            onConfirm = { date ->
                lastPostedDueAt = date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
                showLastPostedDatePicker = false
            },
            onClear = {
                lastPostedDueAt = null
                showLastPostedDatePicker = false
            },
            onDismiss = { showLastPostedDatePicker = false },
        )
    }
}

@Composable
private fun DatePickerFieldCard(
    label: String,
    valueText: String?,
    placeholder: String,
    isError: Boolean,
    onClick: () -> Unit,
    onClear: (() -> Unit)? = null,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Default.DateRange,
                contentDescription = null,
                tint = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = valueText ?: placeholder,
                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                    color = if (valueText != null) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
            if (onClear != null) {
                IconButton(
                    onClick = onClear,
                    modifier = Modifier.size(28.dp),
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "清除日期",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
            } else {
                Text(
                    text = "›",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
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
