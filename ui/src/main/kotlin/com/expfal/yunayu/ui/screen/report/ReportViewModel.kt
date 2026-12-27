package com.expfal.yunayu.ui.screen.report

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expfal.yunayu.domain.model.MonthlyBudgetSnapshot
import com.expfal.yunayu.domain.model.TransactionType
import com.expfal.yunayu.domain.report.model.ReportPeriodType
import com.expfal.yunayu.domain.stats.LoadPeriodStatsUseCase
import com.expfal.yunayu.domain.stats.PeriodStats
import com.expfal.yunayu.domain.usecase.MonthlyBudgetEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import javax.inject.Inject

/** 单页实时「统计」UI 状态快照。 */
data class ReportUiState(
    val periodType: ReportPeriodType = ReportPeriodType.WEEKLY,
    val anchorDate: LocalDate = LocalDate.now(),
    val loading: Boolean = true,
    val stats: PeriodStats? = null,
    val budgetSnapshot: MonthlyBudgetSnapshot? = null,
    val categoryDirection: TransactionType = TransactionType.EXPENSE,
    val groupByRoot: Boolean = false,
)

/**
 * 单页实时「统计」ViewModel：按周/月/年即时查询 SQLite，无离线落库、无标脏刷新。
 */
@HiltViewModel
class ReportViewModel @Inject constructor(
    private val loadPeriodStatsUseCase: LoadPeriodStatsUseCase,
    private val monthlyBudgetEngine: MonthlyBudgetEngine,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ReportUiState())
    val uiState: StateFlow<ReportUiState> = _uiState.asStateFlow()

    private var loadJob: Job? = null
    private var budgetStarted = false

    fun ensureStarted() {
        if (!budgetStarted) {
            budgetStarted = true
            observeBudget()
        }
        reload()
    }

    fun openThisWeek() {
        val today = LocalDate.now()
        _uiState.update { it.copy(periodType = ReportPeriodType.WEEKLY, anchorDate = today) }
        ensureStarted()
    }

    fun selectPeriodType(type: ReportPeriodType) {
        if (_uiState.value.periodType == type && _uiState.value.stats != null) return
        _uiState.update { it.copy(periodType = type, anchorDate = LocalDate.now()) }
        reload()
    }

    fun openMonth(monthAnchor: LocalDate) {
        _uiState.update {
            it.copy(
                periodType = ReportPeriodType.MONTHLY,
                anchorDate = monthAnchor.withDayOfMonth(1),
            )
        }
        reload()
    }

    fun selectCategoryDirection(type: TransactionType) {
        if (_uiState.value.categoryDirection == type) return
        _uiState.update { it.copy(categoryDirection = type) }
    }

    fun setGroupByRoot(enabled: Boolean) {
        if (_uiState.value.groupByRoot == enabled) return
        _uiState.update { it.copy(groupByRoot = enabled) }
    }

    fun stepPeriod(delta: Int) {
        val state = _uiState.value
        val today = LocalDate.now()
        val candidate = when (state.periodType) {
            ReportPeriodType.WEEKLY -> state.anchorDate.with(DayOfWeek.MONDAY).plusWeeks(delta.toLong())
            ReportPeriodType.MONTHLY -> state.anchorDate.withDayOfMonth(1).plusMonths(delta.toLong())
            ReportPeriodType.ANNUAL -> state.anchorDate.withDayOfYear(1).plusYears(delta.toLong())
        }
        val maxAnchor = when (state.periodType) {
            ReportPeriodType.WEEKLY -> today.with(DayOfWeek.MONDAY)
            ReportPeriodType.MONTHLY -> today.withDayOfMonth(1)
            ReportPeriodType.ANNUAL -> today.withDayOfYear(1)
        }
        val clamped = if (candidate.isAfter(maxAnchor)) maxAnchor else candidate
        if (clamped == state.anchorDate) return
        _uiState.update { it.copy(anchorDate = clamped) }
        reload()
    }

    fun selectAnchorDate(date: LocalDate) {
        if (date == _uiState.value.anchorDate) return
        _uiState.update { it.copy(anchorDate = date) }
        reload()
    }

    fun reload() {
        val type = _uiState.value.periodType
        val anchor = _uiState.value.anchorDate
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.update { it.copy(loading = it.stats == null) }
            val result = runCatching { loadPeriodStatsUseCase(type, anchor) }
                .onFailure { throwable ->
                    if (throwable is CancellationException) throw throwable
                    Log.e(TAG, "Failed to load period stats", throwable)
                }
                .getOrNull()
            _uiState.update { it.copy(loading = false, stats = result ?: it.stats) }
        }
    }

    private fun observeBudget() {
        viewModelScope.launch {
            monthlyBudgetEngine.observeSnapshot(LocalDate.now())
                .catch { throwable ->
                    if (throwable is CancellationException) throw throwable
                    Log.w(TAG, "Failed to observe budget in stats", throwable)
                }
                .collect { snapshot ->
                    _uiState.update { it.copy(budgetSnapshot = snapshot) }
                }
        }
    }

    private companion object {
        const val TAG = "ReportViewModel"
    }
}
