package com.expfal.yunayu.ui.screen.quickadd

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expfal.yunayu.domain.model.Account
import com.expfal.yunayu.domain.model.IncomeTags
import com.expfal.yunayu.domain.model.QuickAddTemplate
import com.expfal.yunayu.domain.model.Tag
import com.expfal.yunayu.domain.model.TransactionType
import com.expfal.yunayu.domain.nl.ParseNaturalLanguageTransactionUseCase
import com.expfal.yunayu.domain.nl.SuggestTagsFromNoteUseCase
import com.expfal.yunayu.domain.nl.model.NlParseFailure
import com.expfal.yunayu.domain.nl.model.NlParseResult
import com.expfal.yunayu.domain.nl.model.NlTransactionDraft
import com.expfal.yunayu.domain.repository.AccountRepository
import com.expfal.yunayu.domain.repository.QuickAddTemplateRepository
import com.expfal.yunayu.domain.repository.TagRepository
import com.expfal.yunayu.domain.usecase.AddParsedTransactionUseCase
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
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import javax.inject.Inject

/** 「3秒极速记账」快捷录入的 UI 状态快照。 */
data class QuickAddUiState(
    val amountText: String = "",
    val suggestedTags: List<Tag> = emptyList(),
    /** 根据备注即时建议的标签（与频次 [suggestedTags] 分区展示）。 */
    val noteSuggestedTags: List<Tag> = emptyList(),
    val noteSuggestLoading: Boolean = false,
    val selectedTagId: Long? = null,
    val saving: Boolean = false,
    val saveFailed: Boolean = false,
    val confirmRequested: Boolean = false,
    val rootNameById: Map<Long, String> = emptyMap(),
    val allTagsByRoot: Map<Tag, List<Tag>> = emptyMap(),
    val nlMode: Boolean = false,
    val nlInputText: String = "",
    val nlParsing: Boolean = false,
    val nlDraft: NlTransactionDraft? = null,
    val nlFailure: NlParseFailure? = null,
    /** NL 模式下最终落库的标签 id，独立于两模式共享的 [selectedTagId]，避免残留预选污染 NL 交易。 */
    val nlTagId: Long? = null,
    /** 数字模式的收/支方向，默认支出；NL 模式忽略，以解析草稿 [nlDraft] 的 type 为准。 */
    val transactionType: TransactionType = TransactionType.EXPENSE,
    /** 弹层打开时加载的账户列表，供账户 chips 展示；为空表示暂无账户或加载失败。 */
    val accounts: List<Account> = emptyList(),
    /** 当前选中的账户 id；`null` 表示「未指定账户」。 */
    val selectedAccountId: Long? = null,
    /** 数字模式是否为「转账」；转账与收支/NL 互斥，转出/转入账户独立于 [selectedAccountId]。 */
    val transferMode: Boolean = false,
    /** 转账转出账户 id；未选择为 `null`。 */
    val fromAccountId: Long? = null,
    /** 转账转入账户 id；未选择为 `null`。 */
    val toAccountId: Long? = null,
    /** 转账备注文本（可空落库时 trim 后为 null）。 */
    val transferNote: String = "",
    /** 转账保存前校验失败的用户可见提示；成功或重新输入时清除。 */
    val transferError: String? = null,
    /** 数字模式收支的可选手动备注；转账模式忽略（转账有独立 [transferNote]）。 */
    val manualNote: String = "",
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
 * 「3秒极速记账」ViewModel：手动记直输金额 + 自动记自然语言记账 + 最近常用分类预选 + 大额二次确认。
 *
 * 手动记金额以文本维护（整数 ≤7 位、小数 ≤2 位），落库前经统一 [parseAmountToCents]
 * 转换为「分」；自动记模式调用 [ParseNaturalLanguageTransactionUseCase] 产出草稿预览，
 * 确认后经 [AddParsedTransactionUseCase] 直通落库。成功保存后经 [events] 发出一次性
 * [QuickAddEvent.Saved]，失败发出 [QuickAddEvent.SaveFailed]。事件流无回放、缓冲为 1 且
 * 满时丢弃最旧，杜绝下次打开弹层回放陈旧事件。
 */
@HiltViewModel
class QuickAddViewModel @Inject constructor(
    private val accountRepository: AccountRepository,
    private val tagRepository: TagRepository,
    private val getRecentCategoriesUseCase: GetRecentCategoriesUseCase,
    private val addTransactionUseCase: AddTransactionUseCase,
    private val parseNaturalLanguageTransactionUseCase: ParseNaturalLanguageTransactionUseCase,
    private val addParsedTransactionUseCase: AddParsedTransactionUseCase,
    private val recordTransferUseCase: RecordTransferUseCase,
    private val suggestTagsFromNoteUseCase: SuggestTagsFromNoteUseCase,
    private val monthlyBudgetEngine: MonthlyBudgetEngine,
    private val templateRepository: QuickAddTemplateRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(QuickAddUiState())
    val uiState: StateFlow<QuickAddUiState> = _uiState.asStateFlow()

    /** 大额确认弹窗当前由 NL 保存触发时为 `true`，供 [onConfirmNecessary] 路由到直通落库。 */
    private var nlConfirmPending = false

    /** 用户是否主动点选过分类（含备注建议）；为 false 时备注输入会清掉频次预选以便建议分类。 */
    private var tagChosenByUser = false

    /** 建议分类刷新任务句柄；连续刷新时先取消旧任务，避免陈旧结果回写覆盖新方向的结果。 */
    private var suggestedTagsJob: Job? = null
    private var allTagsJob: Job? = null
    private var accountsJob: Job? = null
    private var parseJob: Job? = null
    private var accountChosenByUser = false

    private val noteSuggest = QuickAddNoteSuggest(
        scope = viewModelScope,
        uiState = _uiState,
        suggestTagsFromNoteUseCase = suggestTagsFromNoteUseCase,
        tagChosenByUser = { tagChosenByUser },
    )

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

    /**
     * 弹层每次打开时重置所有陈旧输入与 NL 状态，避免跨开闭存活导致上次内容残留；
     * 同时并行加载账户、标签、根名映射，数据异步填充 UI，避免三段式渲染。
     */
    fun resetForOpen() {
        if (_uiState.value.saving) return
        nlConfirmPending = false
        tagChosenByUser = false
        accountChosenByUser = false
        accountsJob?.cancel()
        allTagsJob?.cancel()
        parseJob?.cancel()
        noteSuggest.cancel()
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

    /**
     * 弹层打开时加载账户列表并依据上次使用账户 id 预选：记忆 id 必须存在于当前账户列表，
     * 否则回退「未指定账户」（防止账户被删除后残留失效选中）。账户加载失败降级空列表、
     * 记忆读取失败降级未预选，均记日志且 [kotlinx.coroutines.CancellationException] 直接重抛。
     */
    private suspend fun reloadAccounts() {
        val accounts = runCatching { accountRepository.getAccounts() }
            .onFailure { throwable ->
                if (throwable is CancellationException) throw throwable
                Log.w(TAG, "Failed to load accounts", throwable)
            }
            .getOrDefault(emptyList())
        val rememberedId = runCatching { accountRepository.observeLastUsedAccountId().first() }
            .onFailure { throwable ->
                if (throwable is CancellationException) throw throwable
                Log.w(TAG, "Failed to read last used account id", throwable)
            }
            .getOrNull()
        currentCoroutineContext().ensureActive()
        _uiState.update { state ->
            val selected = if (accountChosenByUser) state.selectedAccountId else rememberedId
            state.copy(accounts = accounts, selectedAccountId = selected?.takeIf { id -> accounts.any { it.id == id } })
        }
    }

    /**
     * 重新加载建议分类与根标签名映射；连续调用会取消上一次尚未完成的刷新，避免陈旧结果覆盖新结果。
     * NL 模式下仅更新建议与根名映射，不触碰 [QuickAddUiState.selectedTagId] 与 [QuickAddUiState.nlTagId]，
     * 防止异步刷新抹掉解析命中或用户手动修正的标签选择。数字模式下默认预选首个建议标签；
     * 用户已手动选分类时保留 [QuickAddUiState.selectedTagId]。
     * [preselectTagId] 非空时优先预选该标签（新建标签成功后保持新标签选中）。
     */
    fun refreshSuggestedTags(preselectTagId: Long? = null) {
        suggestedTagsJob?.cancel()
        suggestedTagsJob = viewModelScope.launch {
            refreshSuggestedTagsInternal(preselectTagId)
        }
    }

    /**
     * 内部刷新建议分类与根名映射的实现，供 [resetForOpen] 和 [refreshSuggestedTags] 共用。
     */
    private suspend fun refreshSuggestedTagsInternal(preselectTagId: Long? = null) {
        val snapshot = getRecentCategoriesUseCase.load(_uiState.value.transactionType)
        currentCoroutineContext().ensureActive()
        _uiState.update { state ->
            val nextSelected = when {
                state.nlMode -> state.selectedTagId
                preselectTagId != null -> preselectTagId
                tagChosenByUser -> state.selectedTagId
                else -> snapshot.suggestions.firstOrNull()?.id
            }
            state.copy(
                suggestedTags = snapshot.suggestions,
                selectedTagId = nextSelected,
                rootNameById = snapshot.rootNameById,
                allTagsByRoot = if (state.nlMode) state.allTagsByRoot else snapshot.tagsByRoot,
            )
        }
    }

    /**
     * 加载全部标签并按根分组，供「更多分类」选择层展示（仅子类可选，父类仅作分组头；筛选宿主除外）。
     *
     * 按 [type] 收支方向过滤根列表：收入仅保留收入根、支出排除收入根。
     */
    fun loadAllTags(type: TransactionType) {
        allTagsJob?.cancel()
        allTagsJob = viewModelScope.launch {
            val mapping = runCatching {
                TagTreeLoader.loadByRoot(
                    tagRepository = tagRepository,
                    rootFilter = when (type) {
                        TransactionType.INCOME -> { root -> root.name == IncomeTags.INCOME_ROOT_NAME }
                        TransactionType.EXPENSE -> { root -> root.name != IncomeTags.INCOME_ROOT_NAME }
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
            currentCoroutineContext().ensureActive()
            _uiState.update { it.copy(allTagsByRoot = mapping) }
        }
    }

    /** 追加一位数字或小数点；超出位数上限或重复小数点时忽略。 */
    fun onDigit(digit: Char) {
        if (_uiState.value.saving) return
        _uiState.update { state -> state.copy(amountText = appendAmountDigit(state.amountText, digit)) }
    }

    fun onOperator(operator: Char) {
        if (_uiState.value.saving) return
        _uiState.update { state -> state.copy(amountText = appendAmountOperator(state.amountText, operator)) }
    }

    fun onEvaluate() {
        if (_uiState.value.saving) return
        val evaluated = evaluateAmountExpression(_uiState.value.amountText) ?: return
        _uiState.update { it.copy(amountText = evaluated) }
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
                    nlMode = false,
                    transferMode = false,
                    amountText = centsToAmountText(template.amountCents),
                    transactionType = template.type,
                    selectedTagId = tagId,
                    selectedAccountId = accountId,
                    manualNote = template.note,
                    suggestedTags = if (typeChanged) emptyList() else it.suggestedTags,
                    allTagsByRoot = if (typeChanged) emptyMap() else it.allTagsByRoot,
                    noteSuggestedTags = emptyList(),
                )
            }
            if (typeChanged) {
                refreshSuggestedTags()
                noteSuggest.schedule(_uiState.value.manualNote)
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
        if (state.saving || state.nlMode || state.transferMode) return
        val amountCents = resolvedAmountCents(state.amountText) ?: return
        val name = state.manualNote.trim().ifEmpty {
            state.selectedTagId?.let { id ->
                state.allTagsByRoot.values.flatten().firstOrNull { it.id == id }?.name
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

    /** 删除最后一位输入。 */
    fun onDelete() {
        if (_uiState.value.saving) return
        _uiState.update { state ->
            if (state.amountText.isEmpty()) state else state.copy(amountText = state.amountText.dropLast(1))
        }
    }

    /** 切换分类选中态：再次点击已选分类则取消选中；NL 模式下同步更新 NL 专属标签态。 */
    fun onSelectTag(tagId: Long) {
        if (_uiState.value.saving) return
        val current = _uiState.value.selectedTagId
        val nextSelected = if (current == tagId) null else tagId
        tagChosenByUser = nextSelected != null
        _uiState.update { state ->
            val clearedNoteSuggest = if (nextSelected != null) emptyList() else state.noteSuggestedTags
            if (state.nlMode) {
                state.copy(
                    selectedTagId = nextSelected,
                    nlTagId = nextSelected,
                    noteSuggestedTags = clearedNoteSuggest,
                )
            } else {
                state.copy(
                    selectedTagId = nextSelected,
                    noteSuggestedTags = clearedNoteSuggest,
                )
            }
        }
    }

    /**
     * 切换账户选中态；saving 期间忽略（对齐 [onSelectTag] 守卫）。
     * [accountId] 为 `null` 时表示切回「未指定账户」。
     */
    fun onSelectAccount(accountId: Long?) {
        if (_uiState.value.saving) return
        accountChosenByUser = true
        _uiState.update { it.copy(selectedAccountId = accountId) }
    }

    /**
     * 切换数字模式收/支方向；saving / nlParsing / confirmRequested 期间忽略（守卫同 [setNlMode]），
     * 方向不变且非转账模式时不刷新。切换后按新方向重新加载建议分类，并退出转账模式。
     */
    fun setType(type: TransactionType) {
        val state = _uiState.value
        if (state.saving || state.nlParsing || state.confirmRequested) return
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
                noteSuggestedTags = emptyList(),
            )
        }
        refreshSuggestedTags()
        noteSuggest.schedule(_uiState.value.manualNote)
    }

    /**
     * 进入数字模式「转账」：saving / nlParsing / confirmRequested 期间忽略；已处于转账模式时无操作。
     * 转账与 NL 模式互斥（NL 入口 [setNlMode] 会退出转账），与收支方向互斥（[setType] 会退出转账）。
     */
    fun setTransferMode() {
        val state = _uiState.value
        if (state.saving || state.nlParsing || state.confirmRequested) return
        if (state.transferMode) return
        _uiState.update { it.copy(transferMode = true, transferError = null) }
    }

    /** 选择转账转出账户；saving 期间忽略。 */
    fun onSelectFromAccount(accountId: Long) {
        if (_uiState.value.saving) return
        _uiState.update { it.copy(fromAccountId = accountId, transferError = null) }
    }

    /** 选择转账转入账户；saving 期间忽略。 */
    fun onSelectToAccount(accountId: Long) {
        if (_uiState.value.saving) return
        _uiState.update { it.copy(toAccountId = accountId, transferError = null) }
    }

    /** 更新转账备注文本。 */
    fun onTransferNoteChange(note: String) {
        _uiState.update { it.copy(transferNote = note) }
    }

    /** 更新数字模式收支的手动备注；非空且用户未主动选分类时触发备注猜分类（不清除频次预选）。 */
    fun onManualNoteChange(note: String) {
        _uiState.update { it.copy(manualNote = note) }
        noteSuggest.schedule(note)
    }

    /**
     * 尝试保存：金额非法或非正数时不响应；金额超过阈值且未确认时仅弹确认；
     * 否则真正落库。转账模式绕过必要支出确认，直接走转账落库。saving 期间重复调用直接忽略。
     */
    fun onSave() {
        val state = _uiState.value
        if (state.saving) return
        val amountCents = resolvedAmountCents(state.amountText) ?: return
        if (state.transferMode) {
            persistTransfer(amountCents)
            return
        }
        if (amountCents > NECESSARY_THRESHOLD_CENTS && !state.confirmRequested) {
            nlConfirmPending = false
            _uiState.update { it.copy(confirmRequested = true) }
            return
        }
        persist(amountCents)
    }

    /** 确认「这笔属于必要支出」，继续落库；据确认来源路由到数字保存或 NL 直通保存。 */
    fun onConfirmNecessary() {
        if (_uiState.value.saving) return
        if (nlConfirmPending) {
            persistNl()
        } else {
            val amountCents = resolvedAmountCents(_uiState.value.amountText) ?: return
            persist(amountCents)
        }
    }

    /** 关闭大额确认弹窗，不落库。 */
    fun onDismissConfirm() {
        nlConfirmPending = false
        _uiState.update { it.copy(confirmRequested = false) }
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
                    occurredAt = System.currentTimeMillis(),
                    type = type,
                    accountId = selectedAccountId,
                    note = note,
                )
            }.onSuccess {
                nlConfirmPending = false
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
                        noteSuggestedTags = emptyList(),
                        noteSuggestLoading = false,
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

    /**
     * 转账落库：转出/转入账户必选且不同，否则设置 [QuickAddUiState.transferError] 供 UI 展示且不写库；
     * 成功后发 [QuickAddEvent.Saved]（对齐收支路径的震动 + 关闭）并复位转账表单，失败发
     * [QuickAddEvent.SaveFailed]。转账不触发报告标脏、不触碰预算/统计，隔离由 [RecordTransferUseCase] 保证。
     */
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

    /**
     * 切换「手动记 / 自动记」输入模式；saving / nlParsing 期间禁止切换。
     * 切换即清空 NL 输入与预览，防止下次进入看到陈旧状态。
     */
    fun setNlMode(enabled: Boolean) {
        if (_uiState.value.saving || _uiState.value.nlParsing) return
        nlConfirmPending = false
        noteSuggest.cancel()
        allTagsJob?.cancel()
        _uiState.update {
            it.copy(
                nlMode = enabled,
                nlInputText = "",
                nlDraft = null,
                nlFailure = null,
                confirmRequested = false,
                nlTagId = null,
                transactionType = TransactionType.EXPENSE,
                transferMode = false,
                transferError = null,
                noteSuggestLoading = false,
                noteSuggestedTags = emptyList(),
                selectedTagId = if (enabled) it.selectedTagId else null,
            )
        }
        if (!enabled) {
            tagChosenByUser = false
            refreshSuggestedTags()
            noteSuggest.schedule(_uiState.value.manualNote)
        }
    }

    /**
     * 在指定根类下新建子标签并选中：saving / nlParsing 期间忽略；成功时 NL 模式同步写
     * [QuickAddUiState.nlTagId] 与 [QuickAddUiState.selectedTagId]、数字模式仅写
     * [QuickAddUiState.selectedTagId]（对齐 [onSelectTag] 语义），随后刷新全量标签与建议分类；
     * [onCreated] 在选中态写入后回调新标签 id。此为底层新建能力，供后续整理等链路复用；
     * 失败仅记日志，[kotlinx.coroutines.CancellationException] 直接重抛。
     */
    fun createSubTag(rootId: Long, name: String, onCreated: ((Long) -> Unit)? = null) {
        val state = _uiState.value
        if (state.saving || state.nlParsing) return
        viewModelScope.launch {
            runCatching { tagRepository.addSubTag(parentId = rootId, name = name, icon = null) }
                .onSuccess { newId ->
                    tagChosenByUser = true
                    _uiState.update { current ->
                        if (current.nlMode) {
                            current.copy(selectedTagId = newId, nlTagId = newId)
                        } else {
                            current.copy(selectedTagId = newId)
                        }
                    }
                    val currentState = _uiState.value
                    if (currentState.nlMode) loadAllTags(currentState.nlDraft?.type ?: TransactionType.EXPENSE)
                    refreshSuggestedTags(preselectTagId = newId)
                    onCreated?.invoke(newId)
                }
                .onFailure { throwable ->
                    if (throwable is CancellationException) throw throwable
                    Log.w(TAG, "Failed to create sub tag", throwable)
                }
        }
    }

    /** 更新自然语言输入文本。 */
    fun onNlInputChange(text: String) {
        val state = _uiState.value
        if (state.saving || state.nlInputText == text) return
        parseJob?.cancel()
        nlConfirmPending = false
        _uiState.update {
            it.copy(
                nlInputText = text,
                nlParsing = false,
                nlDraft = null,
                nlFailure = null,
                nlTagId = null,
                confirmRequested = false,
            )
        }
    }

    /**
     * 解析自然语言文本：先清预览/失败，再调用解析用例；超时或异常统一降级为
     * [NlParseFailure.ENGINE_UNAVAILABLE]。成功后回填草稿并把命中 tagId 写入 NL 专属
     * [QuickAddUiState.nlTagId]（命中时同步高亮 [QuickAddUiState.selectedTagId]，未命中则
     * 置空 nlTagId 且不触碰数字模式预选的 selectedTagId）。
     */
    fun onParseNl() {
        val state = _uiState.value
        if (state.nlParsing || state.saving) return
        val text = state.nlInputText
        _uiState.update { it.copy(nlParsing = true, nlDraft = null, nlFailure = null) }
        parseJob = viewModelScope.launch {
            val outcome = runCatching {
                withTimeoutOrNull(NL_PARSE_TIMEOUT_MILLIS) { parseNaturalLanguageTransactionUseCase(text) }
            }
            currentCoroutineContext().ensureActive()
            val result = outcome.getOrNull()
            if (result == null) {
                val throwable = outcome.exceptionOrNull()
                if (throwable is CancellationException) throw throwable
                if (throwable != null) Log.e(TAG, "Failed to parse NL transaction", throwable)
                _uiState.update {
                    it.copy(nlParsing = false, nlDraft = null, nlFailure = NlParseFailure.ENGINE_UNAVAILABLE)
                }
                return@launch
            }
            _uiState.update { current ->
                when (result) {
                    is NlParseResult.Success -> {
                        val tagId = result.draft.tagId
                        current.copy(
                            nlParsing = false,
                            nlDraft = result.draft,
                            nlFailure = null,
                            nlTagId = tagId,
                            selectedTagId = tagId ?: current.selectedTagId,
                        )
                    }
                    is NlParseResult.Failure -> current.copy(
                        nlParsing = false,
                        nlDraft = null,
                        nlFailure = result.reason,
                    )
                }
            }
        }
    }

    /**
     * 确认保存 NL 预览草稿：金额超阈值且未确认时仅弹大额确认；否则直通落库。
     * 落库 tagId 一律取 NL 专属 [QuickAddUiState.nlTagId]，杜绝残留预选污染。
     */
    fun onSaveNl() {
        val state = _uiState.value
        if (state.saving || state.nlParsing) return
        val draft = state.nlDraft ?: return
        if (draft.amountCents > NECESSARY_THRESHOLD_CENTS && !state.confirmRequested) {
            nlConfirmPending = true
            _uiState.update { it.copy(confirmRequested = true) }
            return
        }
        persistNl()
    }

    /** 将解析草稿直通落库，保留 note/type/occurredAt；成功发出 [QuickAddEvent.Saved]。 */
    private fun persistNl() {
        nlConfirmPending = false
        val state = _uiState.value
        val draft = state.nlDraft ?: return
        val selectedAccountId = state.selectedAccountId
        val finalDraft = draft.copy(tagId = state.nlTagId, accountId = selectedAccountId)
        _uiState.update { it.copy(saving = true, saveFailed = false) }
        viewModelScope.launch {
            runCatching { addParsedTransactionUseCase(finalDraft) }
                .onSuccess {
                    _events.tryEmit(QuickAddEvent.Saved(weekRemainingCents = currentWeekRemainingCents()))
                    _uiState.update { current ->
                        current.copy(
                            amountText = "",
                            selectedTagId = null,
                            saving = false,
                            saveFailed = false,
                            confirmRequested = false,
                            nlDraft = null,
                            nlFailure = null,
                            nlInputText = "",
                            nlTagId = null,
                        )
                    }
                    rememberLastUsedAccount(selectedAccountId)
                }
                .onFailure { throwable ->
                    if (throwable is CancellationException) throw throwable
                    Log.e(TAG, "Failed to save NL transaction", throwable)
                    _events.tryEmit(QuickAddEvent.SaveFailed)
                    _uiState.update { it.copy(saving = false, saveFailed = true, confirmRequested = false) }
                }
        }
    }

    /**
     * 落库成功后异步记忆本次使用的账户 id；fire-and-forget，失败仅记日志，
     * [kotlinx.coroutines.CancellationException] 直接重抛，绝不触碰 saving/saveFailed 状态机。
     */
    private fun rememberLastUsedAccount(accountId: Long?) {
        viewModelScope.launch {
            runCatching { accountRepository.saveLastUsedAccountId(accountId) }
                .onFailure { throwable ->
                    if (throwable is CancellationException) throw throwable
                    Log.w(TAG, "Failed to save last used account id", throwable)
                }
        }
    }

    /**
     * 读取当前本周还可花（分）；快照失败时返回 `null`，不阻塞 Saved 事件。
     * [CancellationException] 直接重抛。
     */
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
        /** 日志标签。 */
        private const val TAG = "QuickAddViewModel"

        /** 超过该金额（分）需二次确认是否属于必要支出。 */
        private const val NECESSARY_THRESHOLD_CENTS = 10_000L

        /** NL 解析最坏耗时上限，超时按引擎不可用降级处理。 */
        private const val NL_PARSE_TIMEOUT_MILLIS = 20_000L
    }
}
