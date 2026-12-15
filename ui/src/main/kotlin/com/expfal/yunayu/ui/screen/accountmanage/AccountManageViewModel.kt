package com.expfal.yunayu.ui.screen.accountmanage

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expfal.yunayu.domain.model.Account
import com.expfal.yunayu.domain.model.AccountWithTransactionCount
import com.expfal.yunayu.domain.model.DuplicateAccountNameException
import com.expfal.yunayu.domain.repository.AccountManagementRepository
import com.expfal.yunayu.domain.repository.AccountRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** 删除目标快照：账户 + 将受影响的交易数与转账数。 */
data class AccountDeleteTarget(
    val account: Account,
    val affectedTransactionCount: Int,
    val affectedTransferCount: Int = 0,
)

/** 账户管理屏 UI 状态快照。 */
data class AccountManageUiState(
    val loading: Boolean = true,
    val loadFailed: Boolean = false,
    val accounts: List<AccountWithTransactionCount> = emptyList(),
    val busy: Boolean = false,
    val errorMessage: String? = null,
    val editingAccount: Account? = null,
    val pendingDelete: AccountDeleteTarget? = null,
)

/** 账户管理屏对外暴露的一次性事件。 */
sealed interface AccountManageEvent {

    /** 账户新增成功，列表由观察链自动刷新。 */
    data object Added : AccountManageEvent

    /** 账户编辑（改名 + 期初余额）成功，列表由观察链自动刷新。 */
    data object Updated : AccountManageEvent

    /** 账户删除成功，列表由观察链自动刷新。 */
    data object Deleted : AccountManageEvent

    /** 操作失败，携带面向用户的温和文案。 */
    data class Failed(val message: String) : AccountManageEvent
}

/**
 * 「管理账户」ViewModel：观察账户列表（含每账户交易数），承载增 / 改 / 删。
 *
 * [AccountManagementRepository.observeAccountsWithTransactionCounts] 同时提供账户和最新交易数；
 * 删除确认弹窗仍用 [AccountRepository.getDeleteImpact]（含转账数）。
 */
@HiltViewModel
class AccountManageViewModel @Inject constructor(
    private val accountRepository: AccountManagementRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AccountManageUiState())
    val uiState: StateFlow<AccountManageUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<AccountManageEvent>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val events: Flow<AccountManageEvent> = _events.asSharedFlow()

    init {
        observeAccounts()
    }

    /** 仅失败终止后允许重新订阅，连点重试也只启动一次。 */
    fun retry() {
        val previous = _uiState.getAndUpdate {
            if (it.loadFailed) it.copy(loading = true, loadFailed = false) else it
        }
        if (previous.loadFailed) observeAccounts()
    }

    private fun observeAccounts() {
        viewModelScope.launch {
            try {
                accountRepository.observeAccountsWithTransactionCounts().collect { rows ->
                    _uiState.update { it.copy(loading = false, accounts = rows) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to observe accounts", e)
                _uiState.update { it.copy(loading = false, loadFailed = true) }
            }
        }
    }

    /**
     * 新增账户并设置期初余额（分）：单次调用 [AccountRepository.addAccount] 原子完成
     * 建户 + 期初写入（期初非 0 时由仓储在同一事务内落库），避免两步写半状态。
     *
     * 负期初余额 / 重名 / 非法入参映射内联错误文案，成功发 [AccountManageEvent.Added]。
     */
    fun addAccount(name: String, initialBalanceCents: Long) {
        if (_uiState.value.busy) return
        if (initialBalanceCents < 0L) {
            _uiState.update { it.copy(errorMessage = "期初余额不能为负") }
            return
        }
        _uiState.update { it.copy(busy = true, errorMessage = null) }
        viewModelScope.launch {
            runCatching { accountRepository.addAccount(name, initialBalanceCents) }
                .onSuccess {
                    _events.tryEmit(AccountManageEvent.Added)
                    _uiState.update { it.copy(busy = false, errorMessage = null) }
                }
                .onFailure { throwable -> handleActionFailure(throwable, "Failed to add account") }
        }
    }

    /** 进入编辑态：记录待编辑账户，供 UI 弹出「编辑账户」弹窗（改名 + 期初余额）。 */
    fun requestEdit(account: Account) {
        if (_uiState.value.busy) return
        _uiState.update { it.copy(editingAccount = account, errorMessage = null) }
    }

    /** 取消编辑态，清空编辑相关错误反馈。 */
    fun dismissEdit() {
        _uiState.update { it.copy(editingAccount = null, errorMessage = null) }
    }

    /**
     * 提交编辑：单次调用 [AccountRepository.updateAccount] 原子完成改名 + 期初写入，
     * 避免两步写半状态（保存统一走原子更新口径）。
     *
     * 负期初余额直接内联拒绝；成功发 [AccountManageEvent.Updated] 并关闭编辑态，
     * 失败保留编辑态并内联错误。
     */
    fun updateAccount(accountId: Long, newName: String, initialBalanceCents: Long) {
        if (_uiState.value.busy) return
        if (initialBalanceCents < 0L) {
            _uiState.update { it.copy(errorMessage = "期初余额不能为负") }
            return
        }
        _uiState.update { it.copy(busy = true, errorMessage = null) }
        viewModelScope.launch {
            runCatching { accountRepository.updateAccount(accountId, newName, initialBalanceCents) }
                .onSuccess {
                    _events.tryEmit(AccountManageEvent.Updated)
                    _uiState.update { it.copy(busy = false, editingAccount = null, errorMessage = null) }
                }
                .onFailure { throwable -> handleActionFailure(throwable, "Failed to update account") }
        }
    }

    /** 计算删除影响面并置入 [AccountManageUiState.pendingDelete]，供 UI 二次确认。 */
    fun requestDelete(account: Account) {
        if (_uiState.value.busy) return
        _uiState.update { it.copy(busy = true, errorMessage = null) }
        viewModelScope.launch {
            runCatching { accountRepository.getDeleteImpact(account.id) }
                .onSuccess { impact ->
                    _uiState.update {
                        it.copy(
                            busy = false,
                            pendingDelete = AccountDeleteTarget(
                                account = account,
                                affectedTransactionCount = impact.affectedTransactionCount,
                                affectedTransferCount = impact.affectedTransferCount,
                            ),
                        )
                    }
                }
                .onFailure { throwable -> handleActionFailure(throwable, "Failed to compute delete impact") }
        }
    }

    /** 确认删除：执行后清空 pendingDelete 并发 [AccountManageEvent.Deleted]；失败发 [AccountManageEvent.Failed]。 */
    fun confirmDelete() {
        val pending = _uiState.value.pendingDelete ?: return
        if (_uiState.value.busy) return
        _uiState.update { it.copy(busy = true) }
        viewModelScope.launch {
            runCatching { accountRepository.deleteAccount(pending.account.id) }
                .onSuccess {
                    _events.tryEmit(AccountManageEvent.Deleted)
                    _uiState.update { it.copy(busy = false, pendingDelete = null, errorMessage = null) }
                }
                .onFailure { throwable ->
                    if (throwable is CancellationException) throw throwable
                    Log.e(TAG, "Failed to delete account", throwable)
                    _events.tryEmit(AccountManageEvent.Failed("删除失败，请重试"))
                    _uiState.update { it.copy(busy = false, pendingDelete = null) }
                }
        }
    }

    /** 取消删除确认，清空 [AccountManageUiState.pendingDelete]。 */
    fun cancelDelete() {
        _uiState.update { it.copy(pendingDelete = null) }
    }

    /** 清空错误反馈（关闭弹窗时调用）。 */
    fun clearError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    /** 变更动作统一失败处理：CancellationException 重抛，其余映射错误文案并复位 busy。 */
    private fun handleActionFailure(throwable: Throwable, logMessage: String) {
        if (throwable is CancellationException) throw throwable
        Log.e(TAG, logMessage, throwable)
        _uiState.update { it.copy(busy = false, errorMessage = accountErrorMessage(throwable)) }
    }

    /** 将仓储异常映射为面向用户的温和文案。 */
    private fun accountErrorMessage(throwable: Throwable): String = when (throwable) {
        is DuplicateAccountNameException -> "同名账户已存在"
        is IllegalArgumentException -> throwable.message ?: "操作不合法"
        else -> "操作失败，请重试"
    }

    private companion object {
        const val TAG = "AccountManageViewModel"
    }
}
