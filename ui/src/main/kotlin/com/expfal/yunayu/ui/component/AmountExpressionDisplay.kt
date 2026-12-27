package com.expfal.yunayu.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import com.expfal.yunayu.ui.util.formatCents
import com.expfal.yunayu.ui.util.resolvedAmountCents

/** 金额大字显示；含 `+` / `-` 时同步回显原始表达式。 */
@Composable
fun AmountExpressionDisplay(
    amountText: String,
    modifier: Modifier = Modifier,
) {
    val hasOperator = amountText.any { it == '+' || it == '-' }
    val resolved = resolvedAmountCents(amountText)
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "¥ " + formatCents(resolved ?: 0L),
            style = MaterialTheme.typography.displayLarge,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        if (hasOperator) {
            Text(
                text = if (resolved != null) "$amountText  =  ¥ ${formatCents(resolved)}" else amountText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
