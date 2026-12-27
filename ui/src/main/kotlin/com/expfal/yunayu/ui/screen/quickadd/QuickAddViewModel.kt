package com.expfal.yunayu.ui.screen.quickadd

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expfal.yunayu.domain.model.Account
import com.expfal.yunayu.domain.model.IncomeTags
import com.expfal.yunayu.domain.model.QuickAddTemplate
import com.expfal.yunayu.domain.model.Tag
import com.expfal.yunayu.domain.model.TransactionType
import com.expfal.yunayu.domain.repository.AccountRepository
import com.expfal.yunayu.domain.repository.QuickAddTemplateRepository
import com.expfal.yunayu.domain.repository.TagRepository
import com.expfal.yunayu.domain.usecase.AddTransactionUseCase
import com.expfal.yunayu.domain.usecase.GetRecentCategoriesUseCase
import com.expfal.yunayu.domain.usecase.MonthlyBudgetEngine
import com.expfal.yunayu.domain.usecase.RecordTransferUseCase
import com.expfal.yunayu.domain.util.TagTreeLoader
import com.expfal.yunayu.ui.util.appendAmountDigit
import com.expfal.yunayu.ui.util.appendAmountOperator
import com.expfal.yunayu.ui.util.centsToAmountText
import com.expfal.yunayu.ui.util.evaluateAmountExpression
import com.expfal.yunayu.ui.util.resolvedAmountCents
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

/** 「3秒极速记账」快捷录入的 UI 状态快照。 */
data class QuickAddUiState(
    val amountText: String = "",
    val suggestedTags: List<Tag> = emptyList(),
    val selectedTagId: Long? = null,
    val saving: Boolean = false,
    val saveFailed: Boolean = false,
    val confirmRequested: Boolean = false,
    val rootNameById: Map<Long, String> = emptyMap(),
    val allTagsByRoot: Map<Tag, List<Tag>> = emptyMap(),
    val transactionType: TransactionType = TransactionType.EXPENSE,
    val accounts: List<Account> = emptyList(),
    val selectedAccountId: Long? = null,
    val transferMode: Boolean = false,
    val fromAccountId: Long? = null,
    val toAccountId: Long? = null,
    val transferNote: String = "",
    val transferError: String? = null,
    val manualNote: String = "",
    /** 选填的发生时间戳（null 表示「此刻」，落库时现取当前时间）。 */
    val occurredAt: Long? = null,
    val templates: List<QuickAddTemplate> = emptyList(),
)

/** 快捷录入对外暴露的一次性事件。 */
sealed interface QuickAddEvent {

    /**
     * 记账成功，提示 UI 展示反馈并关闭页面。
     *
     * @param weekRemainingCents 保存后「本周还可花」（分）；快照读取失败时为 `null`。
     */
    data class Saved(val weekRemainingCents: Long?) : QuickAddEvent

    /** 记账失败，提示 UI 温和反馈「刚才没记上」。 */
    data object SaveFailed : QuickAddEvent
}

/**
 * 「3秒极速记账」ViewModel：纯离线手动记（支出 / 收入 / 转账）、常用模板、高频分类预选与大额二次确认。
 */
@HiltViewModel
class QuickAddViewModel @Inject constructor(
    private val accountRepository: AccountRepository,
    private val tagRepository: TagRepository,
    private val getRecentCategoriesUseCase: GetRecentCategoriesUseCase,
    private val addTransactionUseCase: AddTransactionUseCase,
    private val recordTransferUseCase: RecordTransferUseCase,
    private val monthlyBudgetEngine: MonthlyBudgetEngine,
    private val templateRepository: QuickAddTemplateRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(QuickAddUiState())
    val uiState: StateFlow<QuickAddUiState> = _uiState.asStateFlow()

    private var tagChosenByUser = false
    private var accountChosenByUser = false
    private var suggestedTagsJob: Job? = null
    private var allTagsJob: Job? = null
    private var accountsJob: Job? = null

    init {
        viewModelScope.launch {
            templateRepository.observeAll().collect { templates ->
                _uiState.update { it.copy(templates = templates) }
            }
        }
    }

    private val _events = MutableSharedFlow<QuickAddEvent>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val events: Flow<QuickAddEvent> = _events.asSharedFlow()

    /** 每次打开记一笔页面时重置陈旧输入，并按当前方向刷新高频分类与账户记忆。 */
    fun resetForOpen() {
        tagChosenByUser = false
        accountChosenByUser = false
        accountsJob?.cancel()
        allTagsJob?.cancel()
        _uiState.update {
            QuickAddUiState(
                accounts = it.accounts,
                selectedAccountId = it.selectedAccountId,
                templates = it.templates,
            )
        }
        accountsJob = viewModelScope.launch { reloadAccounts() }
        refreshSuggestedTags()
    }

    private suspend fun reloadAccounts() {
        val accounts = runCatching { accountRepository.getAccounts() }
            .onFailure { throwable ->
                if (throwable is CancellationException) throw throwable
                Log.w(TAG, "Failed to load accounts", throwable)
            }
            .getOrDefault(emptyList())
        val lastUsed = runCatching { accountRepository.observeLastUsedAccountId().first() }
            .onFailure { throwable ->
                if (throwable is CancellationException) throw throwable
                Log.w(TAG, "Failed to read last used account id", throwable)
            }
            .getOrNull()
        _uiState.update { current ->
            val selected = if (accountChosenByUser) {
                current.selectedAccountId?.takeIf { id -> accounts.any { it.id == id } }
            } else {
                lastUsed?.takeIf { id -> accounts.any { it.id == id } }
            }
            current.copy(accounts = accounts, selectedAccountId = selected)
        }
    }

    /** 刷新最近常用分类；[preselectTagId] 非空时保留指定选中态。 */
    fun refreshSuggestedTags(preselectTagId: Long? = null) {
        val type = _uiState.value.transactionType
        suggestedTagsJob?.cancel()
        suggestedTagsJob = viewModelScope.launch {
            val tags = runCatching { getRecentCategoriesUseCase(type = type) }
                .onFailure { throwable ->
                    if (throwable is CancellationException) throw throwable
                    Log.w(TAG, "Failed to load recent categories", throwable)
                }
                .getOrNull()
                .orEmpty()
                .ifEmpty { loadRootTagsFallback(type) }

            val rootNameById = runCatching {
                tagRepository.getChildren(parentId = null).associate { it.id to it.name }
            }
                .onFailure { throwable ->
                    if (throwable is CancellationException) throw throwable
                    Log.w(TAG, "Failed to load root tag names", throwable)
                }
                .getOrDefault(emptyMap())

            _uiState.update { current ->
                if (current.transactionType != type) return@update current
                val nextSelected = when {
                    preselectTagId != null -> preselectTagId
                    tagChosenByUser -> current.selectedTagId
                    else -> tags.firstOrNull()?.id
                }
                current.copy(
                    suggestedTags = tags,
                    selectedTagId = nextSelected,
                    rootNameById = rootNameById,
                )
            }
        }
    }

    /** 按需加载当前方向下的全部标签树（供「更多分类」弹层展示）。 */
    fun loadAllTags(type: TransactionType = _uiState.value.transactionType) {
        allTagsJob?.cancel()
        allTagsJob = viewModelScope.launch {
            val mapping = runCatching {
                TagTreeLoader.loadByRoot(
                    tagRepository = tagRepository,
                    rootFilter = { root ->
                        when (type) {
                            TransactionType.INCOME -> root.name == IncomeTags.INCOME_ROOT_NAME
                            TransactionType.EXPENSE -> root.name != IncomeTags.INCOME_ROOT_NAME
                        }
                    },
                    onChildFailure = { rootId, throwable ->
                        Log.w(TAG, "Failed to load children for root $rootId", throwable)
                    },
                )
            }
                .onFailure { throwable ->
                    if (throwable is CancellationException) throw throwable
                    Log.w(TAG, "Failed to load all tags", throwable)
                }
                .getOrDefault(emptyMap())

            _uiState.update { current ->
                if (current.transactionType != type) return@update current
                current.copy(allTagsByRoot = mapping)
            }
        }
    }

    private suspend fun loadRootTagsFallback(type: TransactionType): List<Tag> =
        runCatching {
            tagRepository.getChildren(parentId = null).filter { root ->
                when (type) {
                    TransactionType.INCOME -> root.name == IncomeTags.INCOME_ROOT_NAME
                    TransactionType.EXPENSE -> root.name != IncomeTags.INCOME_ROOT_NAME
                }
            }
        }
            .onFailure { throwable ->
                if (throwable is CancellationException) throw throwable
                Log.w(TAG, "Failed to load root tags fallback", throwable)
            }
            .getOrDefault(emptyList())

    /** 追加一位数字或小数点（整数 ≤7 位、小数 ≤2 位）。 */
    fun onDigit(digit: Char) {
        if (_uiState.value.saving) return
        _uiState.update { state -> state.copy(amountText = appendAmountDigit(state.amountText, digit)) }
    }

    /** 删除最后一位输入。 */
    fun onDelete() {
        if (_uiState.value.saving) return
        _uiState.update { state -> state.copy(amountText = state.amountText.dropLast(1)) }
    }

    /** 清空金额输入（对应计算器 `C` 键）。 */
    fun onClear() {
        if (_uiState.value.saving) return
        _uiState.update { it.copy(amountText = "") }
    }

    /** 追加 `+` / `-` / `×` / `÷` 运算符。 */
    fun onOperator(operator: Char) {
        if (_uiState.value.saving) return
        _uiState.update { state -> state.copy(amountText = appendAmountOperator(state.amountText, operator)) }
    }

    /** 将当前表达式求值为普通金额文本（对应 `=` 键）。 */
    fun onEvaluate() {
        if (_uiState.value.saving) return
        val evaluated = evaluateAmountExpression(_uiState.value.amountText) ?: return
        _uiState.update { it.copy(amountText = evaluated) }
    }

    /** 设置发生时间；传 `null` 恢复为「此刻」。 */
    fun onOccurredAtChange(occurredAt: Long?) {
        if (_uiState.value.saving) return
        _uiState.update { it.copy(occurredAt = occurredAt) }
    }

    fun applyTemplate(template: QuickAddTemplate) {
        if (_uiState.value.saving) return
        viewModelScope.launch {
            val tagId = template.tagId?.takeIf { id ->
                runCatching { tagRepository.getAll().any { it.id == id } }.getOrDefault(false)
            }
            val accountId = template.accountId?.takeIf { id ->
                runCatching { accountRepository.getAccounts().any { it.id == id } }.getOrDefault(false)
            }
            val typeChanged = _uiState.value.transactionType != template.type || _uiState.value.transferMode
            tagChosenByUser = tagId != null
            accountChosenByUser = accountId != null
            if (typeChanged) {
                allTagsJob?.cancel()
            }
            _uiState.update {
                it.copy(
                    transferMode = false,
                    amountText = centsToAmountText(template.amountCents),
                    transactionType = template.type,
                    selectedTagId = tagId,
                    selectedAccountId = accountId,
                    manualNote = template.note,
                    suggestedTags = if (typeChanged) emptyList() else it.suggestedTags,
                    allTagsByRoot = if (typeChanged) emptyMap() else it.allTagsByRoot,
                )
            }
            if (typeChanged) {
                refreshSuggestedTags()
            }
        }
    }

    fun deleteTemplate(id: Long) {
        viewModelScope.launch {
            runCatching { templateRepository.delete(id) }
                .onFailure { throwable ->
                    if (throwable is CancellationException) throw throwable
                    Log.w(TAG, "Failed to delete template", throwable)
                }
        }
    }

    fun saveCurrentAsTemplate() {
        val state = _uiState.value
        if (state.saving || state.transferMode) return
        val amountCents = resolvedAmountCents(state.amountText) ?: return
        val name = state.manualNote.trim().ifEmpty {
            state.selectedTagId?.let { id ->
                state.allTagsByRoot.values.flatten().firstOrNull { it.id == id }?.name
                    ?: state.suggestedTags.firstOrNull { it.id == id }?.name
            } ?: "常用"
        }
        viewModelScope.launch {
            runCatching {
                templateRepository.upsert(
                    QuickAddTemplate(
                        id = 0L,
                        name = name,
                        amountCents = amountCents,
                        type = state.transactionType,
                        tagId = state.selectedTagId,
                        accountId = state.selectedAccountId,
                        note = state.manualNote,
                    ),
                )
            }.onFailure { throwable ->
                if (throwable is CancellationException) throw throwable
                Log.w(TAG, "Failed to save template", throwable)
            }
        }
    }

    /** 切换选中的分类标签。 */
    fun onSelectTag(tagId: Long?) {
        if (_uiState.value.saving) return
        tagChosenByUser = true
        _uiState.update { it.copy(selectedTagId = tagId) }
    }

    /** 切换选中的账户；`null` 表示未指定。 */
    fun onSelectAccount(accountId: Long?) {
        if (_uiState.value.saving) return
        accountChosenByUser = true
        _uiState.update { it.copy(selectedAccountId = accountId) }
    }

    /** 切换支出 / 收入方向。 */
    fun setType(type: TransactionType) {
        val state = _uiState.value
        if (state.saving || state.confirmRequested) return
        if (!state.transferMode && state.transactionType == type) return
        tagChosenByUser = false
        allTagsJob?.cancel()
        _uiState.update {
            it.copy(
                transactionType = type,
                selectedTagId = null,
                suggestedTags = emptyList(),
                allTagsByRoot = emptyMap(),
                transferMode = false,
                transferError = null,
            )
        }
        refreshSuggestedTags()
    }

    /** 进入转账模式。 */
    fun setTransferMode() {
        val state = _uiState.value
        if (state.saving || state.confirmRequested) return
        if (state.transferMode) return
        _uiState.update { it.copy(transferMode = true, transferError = null) }
    }

    fun onSelectFromAccount(accountId: Long) {
        if (_uiState.value.saving) return
        _uiState.update { it.copy(fromAccountId = accountId, transferError = null) }
    }

    fun onSelectToAccount(accountId: Long) {
        if (_uiState.value.saving) return
        _uiState.update { it.copy(toAccountId = accountId, transferError = null) }
    }

    fun onTransferNoteChange(note: String) {
        _uiState.update { it.copy(transferNote = note) }
    }

    fun onManualNoteChange(note: String) {
        _uiState.update { it.copy(manualNote = note) }
    }

    /** 保存记账或转账；大额支出先弹二次确认。 */
    fun onSave() {
        val state = _uiState.value
        if (state.saving) return
        val amountCents = resolvedAmountCents(state.amountText) ?: return
        if (state.transferMode) {
            persistTransfer(amountCents)
            return
        }
        if (amountCents > NECESSARY_THRESHOLD_CENTS && !state.confirmRequested) {
            _uiState.update { it.copy(confirmRequested = true) }
            return
        }
        persist(amountCents)
    }

    /** 确认大额必要支出后落库。 */
    fun onConfirmNecessary() {
        if (_uiState.value.saving) return
        val amountCents = resolvedAmountCents(_uiState.value.amountText) ?: return
        persist(amountCents)
    }

    fun onDismissConfirm() {
        _uiState.update { it.copy(confirmRequested = false) }
    }

    fun createSubTag(rootId: Long, name: String, onCreated: ((Long) -> Unit)? = null) {
        val state = _uiState.value
        if (state.saving) return
        viewModelScope.launch {
            runCatching { tagRepository.addSubTag(parentId = rootId, name = name, icon = null) }
                .onSuccess { newId ->
                    tagChosenByUser = true
                    _uiState.update { it.copy(selectedTagId = newId) }
                    refreshSuggestedTags(preselectTagId = newId)
                    onCreated?.invoke(newId)
                }
                .onFailure { throwable ->
                    if (throwable is CancellationException) throw throwable
                    Log.w(TAG, "Failed to create sub tag", throwable)
                }
        }
    }

    private fun persist(amountCents: Long) {
        val type = _uiState.value.transactionType
        val selectedAccountId = _uiState.value.selectedAccountId
        _uiState.update { it.copy(saving = true, saveFailed = false) }
        viewModelScope.launch {
            val note = _uiState.value.manualNote.trim().ifBlank { null }
            runCatching {
                addTransactionUseCase(
                    amountCents = amountCents,
                    tagId = _uiState.value.selectedTagId,
                    occurredAt = _uiState.value.occurredAt ?: System.currentTimeMillis(),
                    type = type,
                    accountId = selectedAccountId,
                    note = note,
                )
            }.onSuccess {
                tagChosenByUser = false
                _events.tryEmit(QuickAddEvent.Saved(weekRemainingCents = currentWeekRemainingCents()))
                _uiState.update { state ->
                    state.copy(
                        amountText = "",
                        selectedTagId = null,
                        saving = false,
                        saveFailed = false,
                        confirmRequested = false,
                        manualNote = "",
                        occurredAt = null,
                    )
                }
                rememberLastUsedAccount(selectedAccountId)
            }.onFailure { throwable ->
                if (throwable is CancellationException) throw throwable
                Log.e(TAG, "Failed to save transaction", throwable)
                _events.tryEmit(QuickAddEvent.SaveFailed)
                _uiState.update { it.copy(saving = false, saveFailed = true, confirmRequested = false) }
                refreshSuggestedTags()
            }
        }
    }

    private fun persistTransfer(amountCents: Long) {
        val state = _uiState.value
        val fromAccountId = state.fromAccountId
        val toAccountId = state.toAccountId
        when {
            fromAccountId == null -> {
                _uiState.update { it.copy(transferError = "请选择转出账户") }
                return
            }
            toAccountId == null -> {
                _uiState.update { it.copy(transferError = "请选择转入账户") }
                return
            }
            fromAccountId == toAccountId -> {
                _uiState.update { it.copy(transferError = "转出与转入账户不能相同") }
                return
            }
        }
        val note = state.transferNote.trim().ifBlank { null }
        _uiState.update { it.copy(saving = true, saveFailed = false, transferError = null) }
        viewModelScope.launch {
            runCatching {
                recordTransferUseCase(
                    fromAccountId = fromAccountId,
                    toAccountId = toAccountId,
                    amountCents = amountCents,
                    note = note,
                    occurredAt = state.occurredAt ?: System.currentTimeMillis(),
                )
            }.onSuccess {
                _events.tryEmit(QuickAddEvent.Saved(weekRemainingCents = currentWeekRemainingCents()))
                _uiState.update { current ->
                    current.copy(
                        amountText = "",
                        transferMode = false,
                        fromAccountId = null,
                        toAccountId = null,
                        transferNote = "",
                        transferError = null,
                        saving = false,
                        saveFailed = false,
                        confirmRequested = false,
                        occurredAt = null,
                    )
                }
            }.onFailure { throwable ->
                if (throwable is CancellationException) throw throwable
                Log.e(TAG, "Failed to save transfer", throwable)
                _events.tryEmit(QuickAddEvent.SaveFailed)
                _uiState.update { it.copy(saving = false, saveFailed = true, confirmRequested = false) }
            }
        }
    }

    private fun rememberLastUsedAccount(accountId: Long?) {
        viewModelScope.launch {
            runCatching { accountRepository.saveLastUsedAccountId(accountId) }
                .onFailure { throwable ->
                    if (throwable is CancellationException) throw throwable
                    Log.w(TAG, "Failed to save last used account id", throwable)
                }
        }
    }

    private suspend fun currentWeekRemainingCents(): Long? =
        runCatching {
            monthlyBudgetEngine.observeSnapshot(LocalDate.now()).first().weeklyRemainingCents
        }
            .onFailure { throwable ->
                if (throwable is CancellationException) throw throwable
                Log.w(TAG, "Failed to read weekly remaining after save", throwable)
            }
            .getOrNull()

    companion object {
        private const val TAG = "QuickAddViewModel"
        private const val NECESSARY_THRESHOLD_CENTS = 10_000L
    }
}
