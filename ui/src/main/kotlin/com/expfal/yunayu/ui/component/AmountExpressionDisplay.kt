package com.expfal.yunayu.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.expfal.yunayu.ui.util.AMOUNT_OPERATORS
import com.expfal.yunayu.ui.util.formatCents
import com.expfal.yunayu.ui.util.resolvedAmountCents

/** 金额大字显示：默认右对齐，含 `+` / `-` / `×` / `÷` 时在下方同步回显求值结果。 */
@Composable
fun AmountExpressionDisplay(
    amountText: String,
    modifier: Modifier = Modifier,
    horizontalAlignment: Alignment.Horizontal = Alignment.End,
) {
    val hasOperator = amountText.any { it in AMOUNT_OPERATORS }
    val resolved = resolvedAmountCents(amountText)
    val textAlign = when (horizontalAlignment) {
        Alignment.Start -> TextAlign.Start
        Alignment.CenterHorizontally -> TextAlign.Center
        else -> TextAlign.End
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalAlignment = horizontalAlignment,
    ) {
        Text(
            text = if (amountText.isEmpty()) "0" else amountText,
            style = MaterialTheme.typography.displayLarge,
            color = if (amountText.isEmpty()) {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            textAlign = textAlign,
            maxLines = 1,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = when {
                hasOperator && resolved != null -> "= ¥ ${formatCents(resolved)}"
                hasOperator -> "输入中"
                resolved != null -> "¥ ${formatCents(resolved)}"
                else -> "输入金额"
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = textAlign,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
