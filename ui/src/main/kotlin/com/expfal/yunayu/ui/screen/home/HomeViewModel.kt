package com.expfal.yunayu.ui.screen.home

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expfal.yunayu.domain.model.AccountBalance
import com.expfal.yunayu.domain.model.RecentTransaction
import com.expfal.yunayu.domain.repository.AccountRepository
import com.expfal.yunayu.domain.repository.BackupReminderRepository
import com.expfal.yunayu.domain.repository.TransactionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** 首页事件，用于一次性指令（如保存后自动滚动 / 记后反馈）。 */
sealed interface HomeEvent {
    /**
     * 记账保存成功：滚动到最新记录；[feedbackMessage] 非空时由首页 Snackbar 展示
     * （例如「已记下 · 本周还可花 ¥…」）。
     */
    data class Saved(val feedbackMessage: String? = null) : HomeEvent
}

/** 首页最近记录列表 UI 状态快照。 */
data class HomeUiState(
    val loading: Boolean = true,
    val recent: List<RecentTransaction> = emptyList(),
    val heldCents: Long = 0L,
    val heldByAccount: List<AccountBalance> = emptyList(),
    /** 账户余额观察已给出第一次结果（含失败降级）。在此之前首页不摆最近记录。 */
    val accountsReady: Boolean = false,
    val showBackupReminder: Boolean = false,
)

/**
 * 首页 ViewModel：观察最近 [RECENT_LIMIT] 笔交易摘要、持有资金（累计收入−累计支出）
 * 与按账户分组的余额。
 *
 * 三路 Flow 经 [combine] 合成单次 [HomeUiState] 发射，避免记账后各自
 * `_uiState.update` 造成连续重组。任一源失败经 [catchToFallback] 降级并发射
 * 回退后挂起（避免该路上游完成导致整条 combine 结束）：
 * 最近记录 → 空列表；持有资金 → `0`；账户分组 → 空列表且 [HomeUiState.accountsReady]=true。
 */
@HiltViewModel
class HomeViewModel @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val accountRepository: AccountRepository,
    private val backupReminderRepository: BackupReminderRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    private val _events = Channel<HomeEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    init {
        observeHomeState()
    }

    /** 发送保存成功事件，触发 UI 滚动；可选 [feedbackMessage] 由首页 Snackbar 展示。 */
    fun notifySaved(feedbackMessage: String? = null) {
        _events.trySend(HomeEvent.Saved(feedbackMessage))
    }

    fun dismissBackupReminder() {
        viewModelScope.launch {
            runCatching { backupReminderRepository.dismissHomeHint() }
                .onFailure { throwable ->
                    if (throwable is CancellationException) throw throwable
                    Log.e(TAG, "Failed to dismiss backup reminder", throwable)
                }
        }
    }

    /** 合并最近记录 / 持有资金 / 按账户余额为单一状态流。 */
    private fun observeHomeState() {
        viewModelScope.launch {
            combine(
                transactionRepository.observeRecent(RECENT_LIMIT)
                    .catchToFallback(emptyList(), "Failed to observe recent transactions"),
                transactionRepository.observeHeldCents()
                    .catchToFallback(0L, "Failed to observe held cents"),
                accountRepository.observeBalances()
                    .catchToFallback(emptyList(), "Failed to observe held balances by account"),
                backupReminderRepository.observeLastSuccessfulBackupAt()
                    .catchToFallback(null, "Failed to observe last backup time"),
                backupReminderRepository.observeHomeHintDismissed()
                    .catchToFallback(true, "Failed to observe backup hint dismiss"),
            ) { recent, heldCents, balances, lastBackupAt, hintDismissed ->
                HomeUiState(
                    loading = false,
                    recent = recent,
                    heldCents = heldCents,
                    heldByAccount = balances,
                    accountsReady = true,
                    showBackupReminder = BackupReminderRepository.isOverdue(lastBackupAt) && !hintDismissed,
                )
            }.collect { emitted ->
                _uiState.value = emitted
            }
        }
    }

    /**
     * 失败时发射 [fallback] 后 [awaitCancellation]，保持 Flow 不结束，
     * 以免 [combine] 因单路上游完成而整体停止。
     * 该路在 ViewModel 存活期内不再重订阅；需进程重建或重新进入首页才会恢复。
     */
    private fun <T> Flow<T>.catchToFallback(fallback: T, errorMessage: String): Flow<T> =
        catch { throwable ->
            if (throwable is CancellationException) throw throwable
            Log.e(TAG, errorMessage, throwable)
            emit(fallback)
            awaitCancellation()
        }

    private companion object {
        const val TAG = "HomeViewModel"
        const val RECENT_LIMIT = 20
    }
}
