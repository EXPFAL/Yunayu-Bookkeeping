package com.expfal.yunayu.ui.screen.budget

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expfal.yunayu.domain.model.MonthlyBudgetSnapshot
import com.expfal.yunayu.domain.model.monthlyAmortizedCents
import com.expfal.yunayu.domain.repository.MonthlyBudgetRepository
import com.expfal.yunayu.domain.repository.SubscriptionRepository
import com.expfal.yunayu.domain.usecase.MonthlyBudgetEngine
import com.expfal.yunayu.domain.usecase.RecentMonthExpense
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

/** 基于近两月实际开支推导出的月度预算推荐档位。 */
data class BudgetRecommendation(
    val label: String,
    val yuanText: String,
    val cents: Long,
)

/** 月度预算看板 UI 状态快照。 */
data class MonthlyBudgetUiState(
    val loading: Boolean = true,
    val budgetCents: Long = 0L,
    val snapshot: MonthlyBudgetSnapshot? = null,
    val recentExpenses: List<RecentMonthExpense> = emptyList(),
    val recommendations: List<BudgetRecommendation> = emptyList(),
    val activeSubscriptionCount: Int = 0,
    val monthlySubscriptionCents: Long = 0L,
    val saving: Boolean = false,
)

/** 月度预算看板对外暴露的一次性事件。 */
sealed interface MonthlyBudgetEvent {

    /** 预算保存成功，提示 UI 关闭设置弹层并触发震动反馈。 */
    data object Saved : MonthlyBudgetEvent

    /** 预算保存失败，提示 UI 温和反馈「没保存上」。 */
    data object SaveFailed : MonthlyBudgetEvent
}

/**
 * 月度预算看板 ViewModel：观察预算额度与其月度快照，推导近两月智能推荐，并承载保存动作。
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
open class MonthlyBudgetViewModel @Inject constructor(
    private val monthlyBudgetRepository: MonthlyBudgetRepository,
    private val monthlyBudgetEngine: MonthlyBudgetEngine,
    private val subscriptionRepository: SubscriptionRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(MonthlyBudgetUiState())
    val uiState: StateFlow<MonthlyBudgetUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<MonthlyBudgetEvent>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val events: Flow<MonthlyBudgetEvent> = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            todayTicks()
                .flatMapLatest { now ->
                    val today = todayFromMillis(now)
                    val recent = runCatching { monthlyBudgetEngine.getRecentMonthsExpenses(today) }
                        .onFailure { throwable ->
                            if (throwable is CancellationException) throw throwable
                            Log.w(TAG, "Failed to load recent month expenses", throwable)
                        }
                        .getOrDefault(emptyList())
                    val recommendations = buildBudgetRecommendations(recent)
                    combine(
                        monthlyBudgetRepository.observeMonthlyBudgetCents(),
                        monthlyBudgetEngine.observeSnapshot(today),
                        subscriptionRepository.observeAll()
                            .catch { throwable ->
                                if (throwable is CancellationException) throw throwable
                                Log.w(TAG, "Failed to observe subscriptions in budget", throwable)
                                emit(emptyList())
                            },
                    ) { budgetCents, snapshot, subscriptions ->
                        val active = subscriptions.filter { it.isActive }
                        MonthlyBudgetUiState(
                            loading = false,
                            budgetCents = budgetCents,
                            snapshot = snapshot,
                            recentExpenses = recent,
                            recommendations = recommendations,
                            activeSubscriptionCount = active.size,
                            monthlySubscriptionCents = active.sumOf { it.monthlyAmortizedCents },
                        )
                    }
                }
                .catch { throwable ->
                    if (throwable is CancellationException) throw throwable
                    Log.e(TAG, "Failed to observe monthly budget state", throwable)
                    _uiState.update { it.copy(loading = false) }
                }
                .collect { emitted -> _uiState.update { prev -> emitted.copy(saving = prev.saving) } }
        }
    }

    /**
     * 保存月度预算额度：saving 同步置位防重入；非正数非法输入直接发射 [MonthlyBudgetEvent.SaveFailed]
     * 且不落库；成功经 [MonthlyBudgetRepository.saveMonthlyBudgetCents] 后发射 [MonthlyBudgetEvent.Saved]。
     */
    fun saveMonthlyBudget(cents: Long) {
        if (_uiState.value.saving) return
        if (cents <= 0L) {
            Log.w(TAG, "Rejected non-positive monthly budget")
            _events.tryEmit(MonthlyBudgetEvent.SaveFailed)
            return
        }
        _uiState.update { it.copy(saving = true) }
        viewModelScope.launch {
            runCatching { monthlyBudgetRepository.saveMonthlyBudgetCents(cents) }
                .onSuccess {
                    _events.tryEmit(MonthlyBudgetEvent.Saved)
                    _uiState.update { it.copy(saving = false) }
                }
                .onFailure { throwable ->
                    if (throwable is CancellationException) throw throwable
                    Log.e(TAG, "Failed to save monthly budget", throwable)
                    _events.tryEmit(MonthlyBudgetEvent.SaveFailed)
                    _uiState.update { it.copy(saving = false) }
                }
        }
    }

    /** 以 systemDefault 口径从毫秒派生 LocalDate，供快照计算同源复用。 */
    private fun todayFromMillis(millis: Long): LocalDate =
        Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()

    /**
     * 立即发射当前毫秒，随后 delay 到本地次日零点循环发射，跨午夜自动推进 today。
     *
     * 声明为 `internal open` 以便单测用有限 ticker 子类覆盖，规避 `runTest` 的
     * `advanceUntilIdle` 对无限 delay 循环的挂起。
     */
    internal open fun todayTicks(): Flow<Long> = flow {
        while (true) {
            val now = System.currentTimeMillis()
            emit(now)
            delay(nextMidnightMillis(now) - now)
        }
    }

    private companion object {
        const val TAG = "MonthlyBudgetViewModel"
    }
}

/**
 * 依据近期月度实际支出生成最多 3 档去重后的智能预算建议（偏省 / 均值 / 留余量）。
 * 均花 < ¥1000 按 ¥50 取整，否则按 ¥100 取整。
 */
internal fun buildBudgetRecommendations(
    recentExpenses: List<RecentMonthExpense>,
): List<BudgetRecommendation> {
    if (recentExpenses.isEmpty()) return emptyList()
    val avgCents = recentExpenses.sumOf { it.expenseCents } / recentExpenses.size
    if (avgCents <= 0L) return emptyList()
    val step = if (avgCents < 100_000L) 5_000L else 10_000L
    fun roundToStep(cents: Long): Long = ((cents + step / 2) / step).coerceAtLeast(1L) * step
    val baseLabel = if (recentExpenses.size >= 2) "近两月均" else "参考实际"
    val candidates = listOf(
        "偏省" to roundToStep(avgCents * 90 / 100),
        baseLabel to roundToStep(avgCents),
        "留余量" to roundToStep(avgCents * 110 / 100),
    )
    return candidates
        .distinctBy { it.second }
        .map { (label, cents) ->
            BudgetRecommendation(
                label = label,
                yuanText = (cents / 100L).toString(),
                cents = cents,
            )
        }
}

/**
 * 从当前毫秒派生本地次日零点毫秒（systemDefault 口径），供 [MonthlyBudgetViewModel.todayTicks]
 * 计算下一次发射所需的 delay 时长；抽为纯函数以便 JVM 单测直接断言跨午夜推进边界。
 */
internal fun nextMidnightMillis(nowMillis: Long): Long =
    Instant.ofEpochMilli(nowMillis)
        .atZone(ZoneId.systemDefault())
        .toLocalDate()
        .plusDays(1)
        .atStartOfDay(ZoneId.systemDefault())
        .toInstant()
        .toEpochMilli()
