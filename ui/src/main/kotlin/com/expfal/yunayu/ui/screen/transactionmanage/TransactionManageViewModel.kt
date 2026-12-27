package com.expfal.yunayu.ui.screen.transactionmanage

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expfal.yunayu.domain.model.Account
import com.expfal.yunayu.domain.model.AccountFilter
import com.expfal.yunayu.domain.model.RecentTransaction
import com.expfal.yunayu.domain.model.Tag
import com.expfal.yunayu.domain.model.TransactionType
import com.expfal.yunayu.domain.model.WindowTotals
import com.expfal.yunayu.domain.repository.AccountRepository
import com.expfal.yunayu.domain.repository.TagRepository
import com.expfal.yunayu.domain.repository.TransactionRepository
import com.expfal.yunayu.domain.repository.TransferRepository
import com.expfal.yunayu.domain.usecase.DeleteTransactionUseCase
import com.expfal.yunayu.domain.usecase.DeleteTransferUseCase
import com.expfal.yunayu.domain.util.LedgerListLimits
import com.expfal.yunayu.domain.util.TagTreeLoader
import com.expfal.yunayu.domain.util.TimeWindows
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

/** 收支管理时间筛选维度。 */
enum class TimeFilter {
    ALL,
    LAST_7_DAYS,
    LAST_30_DAYS,
    THIS_MONTH,

    /** 报告下钻等外部传入的自定义半开区间。 */
    CUSTOM,
}

/** 收支管理列表切换维度。 */
enum class ManageTab {
    TRANSACTIONS,
    TRANSFERS,
}

/** 转账列表行：转出/转入账户名已解析，删除提示与展示直接消费。 */
data class TransferRow(
    val id: Long,
    val fromAccountName: String,
    val toAccountName: String,
    val amountCents: Long,
    val note: String?,
    val occurredAt: Long,
)

/** 收支管理屏 UI 状态快照。 */
data class TransactionManageUiState(
    val transactions: List<RecentTransaction> = emptyList(),
    val loading: Boolean = true,
    val hasMore: Boolean = false,
    val timeRange: TimeFilter = TimeFilter.THIS_MONTH,
    val customWindow: Pair<Long, Long>? = null,
    val selectedTagIds: Set<Long> = emptySet(),
    val typeFilter: TransactionType? = null,
    val uncategorizedOnly: Boolean = false,
    val filterTotals: WindowTotals = WindowTotals(0L, 0L),
    val keyword: String = "",
    val accounts: List<Account> = emptyList(),
    val accountFilter: AccountFilter = AccountFilter.All,
    val allTagsByRoot: Map<Tag, List<Tag>> = emptyMap(),
    val pendingDelete: RecentTransaction? = null,
    val busy: Boolean = false,
    val uncategorizedCount: Int = 0,
    val tab: ManageTab = ManageTab.TRANSACTIONS,
    val transfers: List<TransferRow> = emptyList(),
    val pendingTransferDelete: TransferRow? = null,
    val selectionMode: Boolean = false,
    val selectedTransactionIds: Set<Long> = emptySet(),
    val pendingBatchDelete: Boolean = false,
)

/** 收支管理屏对外暴露的一次性事件。 */
sealed interface TransactionManageEvent {

    /** 交易删除成功，列表由观察链自动刷新。 */
    data object Deleted : TransactionManageEvent

    /** 批量整理操作成功，提示 UI 温和反馈。 */
    data class BatchUpdated(val message: String) : TransactionManageEvent

    /** 交易删除或批量操作失败，提示 UI 温和反馈。 */
    data object Failed : TransactionManageEvent
}

/** 观察链组装结果：时间窗 + 标签集合 + 备注关键词 + 账户筛选 + 可选自定义半开区间。 */
private data class FilterParams(
    val tab: ManageTab,
    val timeRange: TimeFilter,
    val tagIds: Set<Long>,
    val accountFilter: AccountFilter,
    val customWindow: Pair<Long, Long>?,
    val typeFilter: TransactionType?,
    val uncategorizedOnly: Boolean,
)

/** 收支管理：以界面状态为筛选来源，只订阅当前标签页。 */
@OptIn(FlowPreview::class)
@HiltViewModel
class TransactionManageViewModel @Inject constructor(
    private val transactionRepository: TransactionRepository,
    private val accountRepository: AccountRepository,
    private val tagRepository: TagRepository,
    private val deleteTransactionUseCase: DeleteTransactionUseCase,
    private val deleteTransferUseCase: DeleteTransferUseCase,
    private val transferRepository: TransferRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(TransactionManageUiState())
    val uiState: StateFlow<TransactionManageUiState> = _uiState.asStateFlow()

    private val rowLimit = MutableStateFlow(LedgerListLimits.MANAGE)

    private val _events = MutableSharedFlow<TransactionManageEvent>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val events: Flow<TransactionManageEvent> = _events.asSharedFlow()

    init {
        observeRows()
        loadAllTags()
        observeUncategorizedCount()
        observeAccounts()
    }

    /** 切换时间筛选维度，立即重查；清除自定义下钻窗口。 */
    fun selectTimeRange(filter: TimeFilter) {
        if (filter == TimeFilter.CUSTOM) return
        _uiState.update { it.copy(timeRange = filter, customWindow = null) }
    }

    /**
     * 应用报告下钻窗口：自定义半开区间 + 标签集合（可空集合表示不过滤标签）+ 可选收支类型与未分类条件。
     */
    fun applyWindowFilter(
        startMs: Long,
        endMs: Long,
        tagIds: Set<Long>,
        typeFilter: TransactionType? = null,
        uncategorizedOnly: Boolean = false,
    ) {
        _uiState.update {
            it.copy(
                tab = ManageTab.TRANSACTIONS,
                timeRange = TimeFilter.CUSTOM,
                customWindow = startMs to endMs,
                selectedTagIds = if (uncategorizedOnly) emptySet() else tagIds,
                typeFilter = typeFilter,
                uncategorizedOnly = uncategorizedOnly,
                keyword = "",
                accountFilter = AccountFilter.All,
                selectionMode = false,
                selectedTransactionIds = emptySet(),
                pendingBatchDelete = false,
            )
        }
    }

    /** 切换标签选中态：已选则移除、未选则加入（多选）。 */
    fun toggleTagSelection(tagId: Long) {
        _uiState.update {
            val ids = it.selectedTagIds
            it.copy(
                selectedTagIds = if (tagId in ids) ids - tagId else ids + tagId,
                uncategorizedOnly = false,
            )
        }
    }

    /** 清空标签筛选。 */
    fun clearTagSelection() {
        _uiState.update { it.copy(selectedTagIds = emptySet()) }
    }

    /** 切换收支类型筛选；`null` 表示全部。 */
    fun selectTypeFilter(type: TransactionType?) {
        _uiState.update { it.copy(typeFilter = type) }
    }

    /** 切换「未分类」快捷筛选，并与标签多选互斥。 */
    fun toggleUncategorizedOnly() {
        _uiState.update {
            val next = !it.uncategorizedOnly
            it.copy(
                uncategorizedOnly = next,
                selectedTagIds = if (next) emptySet() else it.selectedTagIds,
            )
        }
    }

    /** 应用用户自选的闭区间日期，内部转为本地半开时间窗。 */
    fun applyCustomDateRange(startInclusive: LocalDate, endInclusive: LocalDate) {
        val start = minOf(startInclusive, endInclusive)
        val end = maxOf(startInclusive, endInclusive)
        val zone = ZoneId.systemDefault()
        val startMs = start.atStartOfDay(zone).toInstant().toEpochMilli()
        val endMs = end.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        _uiState.update {
            it.copy(
                timeRange = TimeFilter.CUSTOM,
                customWindow = startMs to endMs,
            )
        }
    }

    /** 更新备注关键词（经防抖后触发重查）。 */
    fun onKeywordChange(keyword: String) {
        _uiState.update { it.copy(keyword = keyword) }
    }

    /** 切换账户筛选维度，立即重查。 */
    fun selectAccountFilter(filter: AccountFilter) {
        _uiState.update { it.copy(accountFilter = filter) }
    }

    fun loadMore() {
        if (!_uiState.value.hasMore) return
        _uiState.update { it.copy(hasMore = false) }
        rowLimit.update { it + LedgerListLimits.MANAGE }
    }

    /** 请求删除一笔交易，置入 [TransactionManageUiState.pendingDelete] 供 UI 二次确认。 */
    fun requestDelete(transaction: RecentTransaction) {
        _uiState.update { it.copy(pendingDelete = transaction) }
    }

    /** 确认删除：成功后清空 pendingDelete 并发 [TransactionManageEvent.Deleted]，失败发 [TransactionManageEvent.Failed]。 */
    fun confirmDelete() {
        val pending = _uiState.value.pendingDelete ?: return
        if (_uiState.value.busy) return
        _uiState.update { it.copy(busy = true) }
        viewModelScope.launch {
            runCatching { deleteTransactionUseCase(pending.id) }
                .onSuccess {
                    _events.tryEmit(TransactionManageEvent.Deleted)
                    _uiState.update { it.copy(busy = false, pendingDelete = null) }
                }
                .onFailure { throwable ->
                    if (throwable is CancellationException) throw throwable
                    Log.e(TAG, "Failed to delete transaction", throwable)
                    _events.tryEmit(TransactionManageEvent.Failed)
                    _uiState.update { it.copy(busy = false, pendingDelete = null) }
                }
        }
    }

    /** 取消删除确认，清空 [TransactionManageUiState.pendingDelete]。 */
    fun cancelDelete() {
        _uiState.update { it.copy(pendingDelete = null) }
    }

    /** 切换「收支 / 转账」列表维度；清空两侧待确认删除与多选状态，避免跨 Tab 弹窗叠加。 */
    fun selectTab(tab: ManageTab) {
        _uiState.update {
            it.copy(
                tab = tab,
                pendingDelete = null,
                pendingTransferDelete = null,
                selectionMode = false,
                selectedTransactionIds = emptySet(),
                pendingBatchDelete = false,
            )
        }
    }

    /** 进入批量多选模式（长按某笔交易时带入 [initialId]）。 */
    fun enterSelectionMode(initialId: Long? = null) {
        if (_uiState.value.tab != ManageTab.TRANSACTIONS) return
        _uiState.update { state ->
            state.copy(
                selectionMode = true,
                selectedTransactionIds = initialId?.let { setOf(it) } ?: emptySet(),
                pendingBatchDelete = false,
            )
        }
    }

    /** 退出批量多选模式并清空已选集合。 */
    fun exitSelectionMode() {
        _uiState.update {
            it.copy(
                selectionMode = false,
                selectedTransactionIds = emptySet(),
                pendingBatchDelete = false,
            )
        }
    }

    /** 切换单笔交易选中态。 */
    fun toggleTransactionSelection(id: Long) {
        _uiState.update { state ->
            val next = if (id in state.selectedTransactionIds) {
                state.selectedTransactionIds - id
            } else {
                state.selectedTransactionIds + id
            }
            state.copy(selectedTransactionIds = next)
        }
    }

    /** 全选或取消全选当前可见交易列表。 */
    fun toggleSelectAllVisible() {
        _uiState.update { state ->
            val visibleIds = state.transactions.map { it.id }.toSet()
            if (visibleIds.isEmpty()) return@update state
            val allSelected = visibleIds.all { it in state.selectedTransactionIds }
            state.copy(selectedTransactionIds = if (allSelected) emptySet() else visibleIds)
        }
    }

    /** 批量修改所选交易分类；传 `null` 表示设为未分类。 */
    fun batchAssignTag(tagId: Long?) {
        val ids = _uiState.value.selectedTransactionIds.toList()
        if (ids.isEmpty() || _uiState.value.busy) return
        runBatchAction(
            successMessage = "已更新 ${ids.size} 笔分类",
            logTag = "Failed to batch assign tag",
        ) {
            transactionRepository.updateTagForIds(ids, tagId)
        }
    }

    /** 批量修改所选交易账户；传 `null` 表示未指定账户。 */
    fun batchAssignAccount(accountId: Long?) {
        val ids = _uiState.value.selectedTransactionIds.toList()
        if (ids.isEmpty() || _uiState.value.busy) return
        runBatchAction(
            successMessage = "已更新 ${ids.size} 笔账户",
            logTag = "Failed to batch assign account",
        ) {
            transactionRepository.updateAccountForIds(ids, accountId)
        }
    }

    fun requestBatchDelete() {
        if (_uiState.value.selectedTransactionIds.isEmpty()) return
        _uiState.update { it.copy(pendingBatchDelete = true) }
    }

    fun cancelBatchDelete() {
        _uiState.update { it.copy(pendingBatchDelete = false) }
    }

    fun confirmBatchDelete() {
        val ids = _uiState.value.selectedTransactionIds.toList()
        if (ids.isEmpty() || _uiState.value.busy) return
        runBatchAction(
            successMessage = "已删除 ${ids.size} 笔记录",
            logTag = "Failed to batch delete transactions",
        ) {
            transactionRepository.deleteByIds(ids)
        }
    }

    private fun runBatchAction(
        successMessage: String,
        logTag: String,
        action: suspend () -> Unit,
    ) {
        _uiState.update { it.copy(busy = true, pendingBatchDelete = false) }
        viewModelScope.launch {
            runCatching { action() }
                .onSuccess {
                    _events.tryEmit(TransactionManageEvent.BatchUpdated(successMessage))
                    _uiState.update {
                        it.copy(
                            busy = false,
                            selectionMode = false,
                            selectedTransactionIds = emptySet(),
                            pendingBatchDelete = false,
                        )
                    }
                }
                .onFailure { throwable ->
                    if (throwable is CancellationException) throw throwable
                    Log.e(TAG, logTag, throwable)
                    _events.tryEmit(TransactionManageEvent.Failed)
                    _uiState.update { it.copy(busy = false, pendingBatchDelete = false) }
                }
        }
    }

    /** 请求删除一笔转账，置入 [TransactionManageUiState.pendingTransferDelete] 供 UI 二次确认。 */
    fun requestDeleteTransfer(transfer: TransferRow) {
        _uiState.update { it.copy(pendingTransferDelete = transfer) }
    }

    /** 确认删除转账：成功后清空 pending 并发 [TransactionManageEvent.Deleted]，失败发 [TransactionManageEvent.Failed]。 */
    fun confirmDeleteTransfer() {
        val pending = _uiState.value.pendingTransferDelete ?: return
        if (_uiState.value.busy) return
        _uiState.update { it.copy(busy = true) }
        viewModelScope.launch {
            runCatching { deleteTransferUseCase(pending.id) }
                .onSuccess {
                    _events.tryEmit(TransactionManageEvent.Deleted)
                    _uiState.update { it.copy(busy = false, pendingTransferDelete = null) }
                }
                .onFailure { throwable ->
                    if (throwable is CancellationException) throw throwable
                    Log.e(TAG, "Failed to delete transfer", throwable)
                    _events.tryEmit(TransactionManageEvent.Failed)
                    _uiState.update { it.copy(busy = false, pendingTransferDelete = null) }
                }
        }
    }

    /** 取消删除转账确认，清空 [TransactionManageUiState.pendingTransferDelete]。 */
    fun cancelDeleteTransfer() {
        _uiState.update { it.copy(pendingTransferDelete = null) }
    }

    /** 观察未分类交易数供「整理」入口展示；失败降级为 0，取消异常直接重抛。 */
    private fun observeUncategorizedCount() {
        viewModelScope.launch {
            transactionRepository.observeUncategorizedCount()
                .catch { throwable ->
                    if (throwable is CancellationException) throw throwable
                    Log.e(TAG, "Failed to observe uncategorized count", throwable)
                    _uiState.update { it.copy(uncategorizedCount = 0) }
                }
                .collect { count ->
                    _uiState.update { it.copy(uncategorizedCount = count) }
                }
        }
    }

    /** 每次筛选从首批开始；多读一条判定是否还有更早的记录，不另查 COUNT。 */
    private fun observeRows() {
        viewModelScope.launch {
            val filters = uiState.map {
                FilterParams(
                    it.tab,
                    it.timeRange,
                    it.selectedTagIds,
                    it.accountFilter,
                    it.customWindow,
                    it.typeFilter,
                    it.uncategorizedOnly,
                )
            }.distinctUntilChanged()
            val keywords = uiState.map { it.keyword }.distinctUntilChanged()
                .debounce { if (it.isBlank()) 0L else KEYWORD_DEBOUNCE_MILLIS }
            combine(filters, keywords) { params, keyword ->
                params to keyword.takeIf { params.tab == ManageTab.TRANSACTIONS && it.isNotBlank() }
            }.distinctUntilChanged().collectLatest { (params, keyword) ->
                val (start, end) = params.customWindow ?: windowFor(params.timeRange)
                rowLimit.value = LedgerListLimits.MANAGE
                _uiState.update {
                    it.copy(loading = true, hasMore = false, transactions = emptyList(), transfers = emptyList())
                }
                rowLimit.collectLatest { limit ->
                    try {
                        if (params.tab == ManageTab.TRANSFERS) {
                            collectTransfers(start, end, limit)
                        } else {
                            combine(
                                transactionRepository.observeFiltered(
                                    start,
                                    end,
                                    params.tagIds.toList(),
                                    keyword,
                                    params.accountFilter,
                                    limit + 1,
                                    params.typeFilter,
                                    params.uncategorizedOnly,
                                ),
                                transactionRepository.observeFilteredTotals(
                                    start,
                                    end,
                                    params.tagIds.toList(),
                                    keyword,
                                    params.accountFilter,
                                    params.typeFilter,
                                    params.uncategorizedOnly,
                                ),
                            ) { rows, totals -> rows to totals }.collect { (rows, totals) ->
                                _uiState.update {
                                    it.copy(
                                        loading = false,
                                        transactions = rows.take(limit),
                                        hasMore = rows.size > limit,
                                        filterTotals = totals,
                                    )
                                }
                            }
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e(TAG, "Failed to load ${params.tab}", e)
                        _uiState.update { it.copy(loading = false) }
                    }
                }
            }
        }
    }

    /** 账户删除时清除失效的筛选条件。 */
    private fun observeAccounts() {
        viewModelScope.launch {
            accountRepository.observeAccounts()
                .catch { throwable ->
                    if (throwable is CancellationException) throw throwable
                    Log.w(TAG, "Failed to observe accounts", throwable)
                }
                .collect { accounts ->
                    _uiState.update {
                        val current = it.accountFilter
                        val missing = current is AccountFilter.Specific && accounts.none { a -> a.id == current.accountId }
                        it.copy(accounts = accounts, accountFilter = if (missing) AccountFilter.All else current)
                    }
                }
        }
    }

    /** 账户重命名时仅刷新展示名，不重订阅转账 SQL。 */
    private suspend fun collectTransfers(start: Long?, end: Long?, limit: Int) {
        val names = uiState.map { it.accounts }.distinctUntilChanged().map { list -> list.associate { it.id to it.name } }
        combine(transferRepository.observeFiltered(start, end, limit + 1), names) { rows, nameById ->
            val visible = rows.take(limit).map { transfer ->
                TransferRow(
                    id = transfer.id,
                    fromAccountName = nameById[transfer.fromAccountId] ?: "已删除账户",
                    toAccountName = nameById[transfer.toAccountId] ?: "已删除账户",
                    amountCents = transfer.amountCents,
                    note = transfer.note,
                    occurredAt = transfer.occurredAt,
                )
            }
            visible to (rows.size > limit)
        }.collect { (rows, more) ->
            _uiState.update { it.copy(loading = false, transfers = rows, hasMore = more) }
        }
    }

    /** 加载全部标签并按根分组，供标签筛选弹层展示；失败降级为空映射。 */
    private fun loadAllTags() {
        viewModelScope.launch {
            val mapping = runCatching {
                TagTreeLoader.loadByRoot(
                    tagRepository = tagRepository,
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
            _uiState.update { it.copy(allTagsByRoot = mapping) }
        }
    }

    /** 半开区间以本地日历为准，排除下月或明日以后的交易。 */
    private fun windowFor(filter: TimeFilter): Pair<Long?, Long?> {
        val today = LocalDate.now()
        return when (filter) {
            TimeFilter.ALL -> null to null
            TimeFilter.LAST_7_DAYS, TimeFilter.LAST_30_DAYS -> {
                val days = if (filter == TimeFilter.LAST_7_DAYS) 7 else 30
                val tomorrow = today.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
                TimeWindows.lastNDaysStartMillis(today, days) to tomorrow
            }
            TimeFilter.THIS_MONTH -> TimeWindows.monthStartMillis(today) to TimeWindows.nextMonthStartMillis(today)
            TimeFilter.CUSTOM -> null to null
        }
    }

    private companion object {
        const val TAG = "TransactionManageViewModel"
        const val KEYWORD_DEBOUNCE_MILLIS = 300L
    }
}
