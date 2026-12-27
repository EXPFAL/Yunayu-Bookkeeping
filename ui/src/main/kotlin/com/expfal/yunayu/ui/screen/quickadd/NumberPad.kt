package com.expfal.yunayu.ui.screen.quickadd

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private val KEY_HEIGHT = 54.dp
private val OPERATOR_KEY_HEIGHT = 38.dp
private val KEY_GAP = 8.dp

/**
 * 参考小米计算器的圆形数字键盘。
 *
 * - 当传入 [onSave]（记一笔 / 编辑主流程）时，采用 4×4 圆形布局：左侧 3 列为 `7-9 / 4-6 / 1-3 / 宽0·.`，
 *   右侧第 4 列为 `⌫`、`C` 与跨两行的高亮竖胶囊「保存」键；传入 [onOperator] 时在顶部追加轻量 `+ - × ÷ =` 胶囊条。
 * - 当 [onSave] 为 null 时，采用简洁 3×4 圆形布局。
 */
@Composable
fun NumberPad(
    onDigit: (Char) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    onClear: (() -> Unit)? = null,
    onOperator: ((Char) -> Unit)? = null,
    onEvaluate: (() -> Unit)? = null,
    onSave: (() -> Unit)? = null,
    saveEnabled: Boolean = false,
    saving: Boolean = false,
) {
    if (onSave != null) {
        FourColumnCircularPad(
            onDigit = onDigit,
            onDelete = onDelete,
            onClear = onClear ?: {},
            onOperator = onOperator,
            onEvaluate = onEvaluate,
            onSave = onSave,
            saveEnabled = saveEnabled,
            saving = saving,
            modifier = modifier,
        )
    } else {
        ThreeColumnCircularPad(
            onDigit = onDigit,
            onDelete = onDelete,
            modifier = modifier,
        )
    }
}

@Composable
private fun FourColumnCircularPad(
    onDigit: (Char) -> Unit,
    onDelete: () -> Unit,
    onClear: () -> Unit,
    onOperator: ((Char) -> Unit)?,
    onEvaluate: (() -> Unit)?,
    onSave: () -> Unit,
    saveEnabled: Boolean,
    saving: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(KEY_GAP),
    ) {
        if (onOperator != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(KEY_GAP),
            ) {
                listOf('+', '-', '×', '÷').forEach { op ->
                    OperatorPillKey(
                        text = op.toString(),
                        onClick = { onOperator(op) },
                        modifier = Modifier.weight(1f),
                    )
                }
                OperatorPillKey(
                    text = "=",
                    onClick = { onEvaluate?.invoke() },
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(KEY_GAP)) {
            CircularKey("7", { onDigit('7') }, Modifier.weight(1f))
            CircularKey("8", { onDigit('8') }, Modifier.weight(1f))
            CircularKey("9", { onDigit('9') }, Modifier.weight(1f))
            CircularKey("⌫", onDelete, Modifier.weight(1f), accent = true)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(KEY_GAP)) {
            CircularKey("4", { onDigit('4') }, Modifier.weight(1f))
            CircularKey("5", { onDigit('5') }, Modifier.weight(1f))
            CircularKey("6", { onDigit('6') }, Modifier.weight(1f))
            CircularKey("C", onClear, Modifier.weight(1f), accent = true)
        }
        Row(
            modifier = Modifier.fillMaxWidth().height(KEY_HEIGHT * 2 + KEY_GAP),
            horizontalArrangement = Arrangement.spacedBy(KEY_GAP),
        ) {
            Column(
                modifier = Modifier.weight(3f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(KEY_GAP),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(KEY_GAP)) {
                    CircularKey("1", { onDigit('1') }, Modifier.weight(1f))
                    CircularKey("2", { onDigit('2') }, Modifier.weight(1f))
                    CircularKey("3", { onDigit('3') }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(KEY_GAP)) {
                    CircularKey("0", { onDigit('0') }, Modifier.weight(2f))
                    CircularKey(".", { onDigit('.') }, Modifier.weight(1f))
                }
            }
            val actionBg = if (saveEnabled) {
                MaterialTheme.colorScheme.secondary
            } else {
                MaterialTheme.colorScheme.surfaceContainerHigh
            }
            val actionFg = if (saveEnabled) {
                MaterialTheme.colorScheme.onSecondary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
            }
            Surface(
                onClick = onSave,
                enabled = saveEnabled,
                modifier = Modifier.weight(1f).fillMaxHeight(),
                shape = RoundedCornerShape(30.dp),
                color = actionBg,
                contentColor = actionFg,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = if (saving) "…" else "保存",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
private fun OperatorPillKey(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier.height(OPERATOR_KEY_HEIGHT),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.primary,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = text,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}

@Composable
private fun ThreeColumnCircularPad(
    onDigit: (Char) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(KEY_GAP),
    ) {
        listOf(
            listOf('7', '8', '9'),
            listOf('4', '5', '6'),
            listOf('1', '2', '3'),
        ).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(KEY_GAP)) {
                row.forEach { digit ->
                    CircularKey(digit.toString(), { onDigit(digit) }, Modifier.weight(1f))
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(KEY_GAP)) {
            CircularKey(".", { onDigit('.') }, Modifier.weight(1f))
            CircularKey("0", { onDigit('0') }, Modifier.weight(1f))
            CircularKey("⌫", onDelete, Modifier.weight(1f), accent = true)
        }
    }
}

@Composable
private fun CircularKey(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Boolean = false,
) {
    val bg: Color = if (accent) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surface
    }
    val fg: Color = if (accent) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    Surface(
        onClick = onClick,
        modifier = modifier.height(KEY_HEIGHT),
        shape = CircleShape,
        color = bg,
        contentColor = fg,
        border = if (accent) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = text,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
        }
    }
}
