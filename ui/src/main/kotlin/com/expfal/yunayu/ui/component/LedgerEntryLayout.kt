package com.expfal.yunayu.ui.component

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * 表单始终在同一滚动容器内，IME 动画或分屏调整不会重新创建输入框。
 * 优先固定保存操作；空间不足时先让数字键盘、再让操作栏随表单滚动。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LedgerEntryLayout(
    modifier: Modifier = Modifier,
    numberPad: @Composable () -> Unit,
    actions: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    val showPad = !WindowInsets.isImeVisible
    BoxWithConstraints(modifier.fillMaxSize().imePadding().padding(horizontal = 24.dp)) {
        // 四行按键 236dp + 操作栏 72dp；固定时至少给表单留出约 180dp。
        val pinPad = maxHeight >= 488.dp
        val pinActions = maxHeight >= 160.dp
        Column(Modifier.fillMaxSize().padding(bottom = 8.dp)) {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 8.dp),
            ) {
                content()
                if (showPad && !pinPad) numberPad()
                if (!pinActions) actions()
            }
            if (showPad && pinPad) numberPad()
            if (pinActions) actions()
        }
    }
}
