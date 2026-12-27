package com.expfal.yunayu.app.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.expfal.yunayu.app.MainActivity
import com.expfal.yunayu.app.R
import com.expfal.yunayu.domain.repository.MonthlyBudgetRepository
import com.expfal.yunayu.domain.repository.TransactionRepository
import com.expfal.yunayu.domain.usecase.MonthlyBudgetEngine
import com.expfal.yunayu.ui.screen.home.ACTION_QUICK_ADD
import com.expfal.yunayu.ui.util.formatCents
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first
import java.time.LocalDate

private val COMPACT_SIZE = DpSize(140.dp, 110.dp)
private val WIDE_SIZE = DpSize(250.dp, 110.dp)

private val COLOR_PRIMARY_TEXT = ColorProvider(day = Color(0xFF3D2E2B), night = Color(0xFFF5E9E6))
private val COLOR_MUTED_TEXT = ColorProvider(day = Color(0xFF8C7672), night = Color(0xFFB8A29E))
private val COLOR_ACCENT_TEXT = ColorProvider(day = Color(0xFF7A4F4F), night = Color(0xFFF2B8C6))
private val COLOR_OVER_BUDGET = ColorProvider(day = Color(0xFFB3261E), night = Color(0xFFF2B8B5))
private val COLOR_ON_ACTION = ColorProvider(day = Color(0xFFFFFFFF), night = Color(0xFF3A1D25))

/**
 * 桌面小组件：奶油白 × 樱粉小卡片，直显「本周还可花 / 持有资金」并提供一键「+ 记一笔」入口。
 */
class YunayuBudgetWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Responsive(setOf(COMPACT_SIZE, WIDE_SIZE))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val state = loadWidgetState(context)
        provideContent {
            val size = LocalSize.current
            BudgetWidgetContent(
                context = context,
                state = state,
                isWide = size.width >= WIDE_THRESHOLD,
            )
        }
    }

    private suspend fun loadWidgetState(context: Context): WidgetState {
        return runCatching {
            val entry = EntryPointAccessors.fromApplication(
                context.applicationContext,
                WidgetEntryPoint::class.java,
            )
            val budgetCents = entry.monthlyBudgetRepository().observeMonthlyBudgetCents().first()
            if (budgetCents > 0L) {
                val snapshot = entry.monthlyBudgetEngine().observeSnapshot(LocalDate.now()).first()
                WidgetState(
                    hasBudget = true,
                    weeklyRemainingCents = snapshot.weeklyRemainingCents,
                    monthlyRemainingCents = snapshot.remainingCents,
                    heldCents = 0L,
                    isOverBudget = snapshot.weeklyRemainingCents <= 0L && snapshot.spentThisWeekCents > 0L,
                )
            } else {
                val held = entry.transactionRepository().observeHeldCents().first()
                WidgetState(
                    hasBudget = false,
                    weeklyRemainingCents = 0L,
                    monthlyRemainingCents = 0L,
                    heldCents = held,
                    isOverBudget = false,
                )
            }
        }.getOrDefault(
            WidgetState(
                hasBudget = false,
                weeklyRemainingCents = 0L,
                monthlyRemainingCents = 0L,
                heldCents = 0L,
                isOverBudget = false,
            ),
        )
    }

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface WidgetEntryPoint {
        fun monthlyBudgetRepository(): MonthlyBudgetRepository
        fun monthlyBudgetEngine(): MonthlyBudgetEngine
        fun transactionRepository(): TransactionRepository
    }

    companion object {
        private val WIDE_THRESHOLD = 220.dp
    }
}

private data class WidgetState(
    val hasBudget: Boolean,
    val weeklyRemainingCents: Long,
    val monthlyRemainingCents: Long,
    val heldCents: Long,
    val isOverBudget: Boolean,
)

@Composable
private fun BudgetWidgetContent(
    context: Context,
    state: WidgetState,
    isWide: Boolean,
) {
    val openHomeIntent = Intent(context, MainActivity::class.java).apply {
        action = Intent.ACTION_MAIN
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    val openQuickAddIntent = Intent(context, MainActivity::class.java).apply {
        action = ACTION_QUICK_ADD
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }

    val title = if (state.hasBudget) "本周还可花" else "持有资金"
    val amountCents = if (state.hasBudget) state.weeklyRemainingCents else state.heldCents
    val amountText = "¥ ${formatCents(amountCents)}"
    val amountColor = when {
        state.isOverBudget -> COLOR_OVER_BUDGET
        state.hasBudget -> COLOR_PRIMARY_TEXT
        else -> COLOR_ACCENT_TEXT
    }
    val subtitle = if (state.hasBudget) {
        "本月剩 ¥${formatCents(state.monthlyRemainingCents)}"
    } else {
        "点此设置月度预算"
    }

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ImageProvider(R.drawable.bg_widget_card))
            .clickable(actionStartActivity(openHomeIntent))
            .padding(16.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (isWide) {
            Row(
                modifier = GlanceModifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = GlanceModifier.defaultWeight(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = title,
                        style = TextStyle(color = COLOR_MUTED_TEXT, fontSize = 12.sp),
                        maxLines = 1,
                    )
                    Spacer(modifier = GlanceModifier.height(2.dp))
                    Text(
                        text = amountText,
                        style = TextStyle(
                            color = amountColor,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        maxLines = 1,
                    )
                    Spacer(modifier = GlanceModifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = TextStyle(color = COLOR_MUTED_TEXT, fontSize = 11.sp),
                        maxLines = 1,
                    )
                }
                Spacer(modifier = GlanceModifier.width(12.dp))
                QuickAddPill(
                    intent = openQuickAddIntent,
                    modifier = GlanceModifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }
        } else {
            Column(
                modifier = GlanceModifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = TextStyle(color = COLOR_MUTED_TEXT, fontSize = 12.sp),
                    maxLines = 1,
                )
                Spacer(modifier = GlanceModifier.height(2.dp))
                Text(
                    text = amountText,
                    style = TextStyle(
                        color = amountColor,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                )
                Spacer(modifier = GlanceModifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = TextStyle(color = COLOR_MUTED_TEXT, fontSize = 11.sp),
                    maxLines = 1,
                )
                Spacer(modifier = GlanceModifier.defaultWeight())
                QuickAddPill(
                    intent = openQuickAddIntent,
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun QuickAddPill(
    intent: Intent,
    modifier: GlanceModifier = GlanceModifier,
) {
    Box(
        modifier = GlanceModifier
            .background(ImageProvider(R.drawable.bg_widget_action_pill))
            .clickable(actionStartActivity(intent))
            .then(modifier),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "+ 记一笔",
            style = TextStyle(
                color = COLOR_ON_ACTION,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
            ),
            maxLines = 1,
        )
    }
}
