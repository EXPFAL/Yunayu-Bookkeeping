package com.expfal.yunayu.ui.screen.transactionmanage

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.expfal.yunayu.domain.model.Tag
import com.expfal.yunayu.domain.model.TransactionType
import com.expfal.yunayu.ui.component.LedgerEntryLayout
import com.expfal.yunayu.ui.component.TagTreeList
import com.expfal.yunayu.ui.screen.quickadd.NumberPad

/** 收/支方向切换控件，样式与快捷记账的 [com.expfal.yunayu.ui.screen.quickadd.QuickAddScreen] 对齐。 */
@Composable
internal fun EditTypeToggle(
    transactionType: TransactionType,
    onTypeChange: (TransactionType) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(
            selected = transactionType == TransactionType.EXPENSE,
            onClick = { onTypeChange(TransactionType.EXPENSE) },
            label = { Text("支出") },
        )
        FilterChip(
            selected = transactionType == TransactionType.INCOME,
            onClick = { onTypeChange(TransactionType.INCOME) },
            label = { Text("收入") },
        )
    }
}

/** 交易和转账共用数字键盘、操作栏及错误反馈。 */
@Composable
internal fun EditEntryLayout(
    saving: Boolean,
    saveFailed: Boolean,
    onDigit: (Char) -> Unit,
    onDelete: () -> Unit,
    onOperator: (Char) -> Unit,
    onEvaluate: () -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
    fields: @Composable () -> Unit,
) {
    LedgerEntryLayout(
        numberPad = {
            NumberPad(
                onDigit = onDigit,
                onDelete = onDelete,
                onOperator = onOperator,
                onEvaluate = onEvaluate,
            )
        },
        actions = {
            Spacer(Modifier.height(12.dp))
            EditActionsRow(saving, onSave, onCancel)
        },
    ) {
        fields()
        if (saveFailed) {
            Text("刚才没保存上，再试一次", color = MaterialTheme.colorScheme.error)
        }
    }
}

/** 标签选择行：已选标签以选中态 chip 展示（再次点击取消），「更多」展开标签树选择层。 */
@Composable
internal fun EditTagChipsRow(
    selectedTagId: Long?,
    selectedTagName: String?,
    onSelectTag: (Long) -> Unit,
    onOpenTagPicker: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (selectedTagId != null) {
            FilterChip(
                selected = true,
                onClick = { onSelectTag(selectedTagId) },
                label = { Text(selectedTagName ?: "已选标签") },
            )
        }
        AssistChip(
            onClick = onOpenTagPicker,
            label = { Text(if (selectedTagId == null) "选择标签" else "更多") },
        )
    }
}

/** 保存 / 取消操作行。 */
@Composable
private fun EditActionsRow(
    saving: Boolean,
    onSave: () -> Unit,
    onCancel: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedButton(
            onClick = onCancel,
            enabled = !saving,
            modifier = Modifier
                .weight(1f)
                .height(52.dp),
        ) {
            Text("取消")
        }
        Button(
            onClick = onSave,
            enabled = !saving,
            modifier = Modifier
                .weight(1f)
                .height(52.dp),
        ) {
            Text(if (saving) "保存中…" else "保存")
        }
    }
}

/** 标签选择层：按根分组折叠展示子标签（仅子类可选，父类仅作分组头），点选即选中并关闭。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditTagPickerSheet(
    allTagsByRoot: Map<Tag, List<Tag>>,
    selectedTagId: Long?,
    onSelect: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Text(
            text = "选择标签",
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
                selectedIds = setOfNotNull(selectedTagId),
                onToggleSelect = onSelect,
                modifier = Modifier.padding(bottom = 28.dp),
            )
        }
    }
}
