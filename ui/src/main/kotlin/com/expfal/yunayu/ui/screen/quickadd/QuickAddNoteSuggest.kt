package com.expfal.yunayu.ui.screen.quickadd

import android.util.Log
import com.expfal.yunayu.domain.model.Tag
import com.expfal.yunayu.domain.nl.SuggestTagsFromNoteUseCase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 从 [QuickAddViewModel] 拆出的备注猜分类调度：防抖 + 超时 + 条件回写。
 * 仍共用同一 [QuickAddUiState]，避免另起 Hilt VM 时确认/保存事件耦合。
 */
internal class QuickAddNoteSuggest(
    private val scope: CoroutineScope,
    private val uiState: MutableStateFlow<QuickAddUiState>,
    private val suggestTagsFromNoteUseCase: SuggestTagsFromNoteUseCase,
    private val tagChosenByUser: () -> Boolean,
) {
    private var job: Job? = null

    fun cancel() {
        job?.cancel()
        job = null
    }

    fun schedule(note: String) {
        job?.cancel()
        val trimmed = note.trim()
        if (trimmed.isEmpty()) {
            uiState.update { it.copy(noteSuggestedTags = emptyList(), noteSuggestLoading = false) }
            return
        }
        job = scope.launch {
            delay(NOTE_SUGGEST_DEBOUNCE_MS)
            val state = uiState.value
            if (state.transferMode || state.nlMode || tagChosenByUser()) {
                uiState.update { it.copy(noteSuggestLoading = false) }
                return@launch
            }
            uiState.update { it.copy(noteSuggestLoading = true) }
            val suggestions: List<Tag> = runCatching {
                withTimeoutOrNull(NOTE_SUGGEST_TIMEOUT_MS) {
                    suggestTagsFromNoteUseCase(trimmed, state.transactionType)
                } ?: emptyList()
            }.onFailure { e ->
                if (e is CancellationException) throw e
                Log.w(TAG, "Note tag suggest failed", e)
            }.getOrDefault(emptyList())
            val latest = uiState.value
            if (!tagChosenByUser() &&
                latest.manualNote.trim() == trimmed && !latest.transferMode && !latest.nlMode
            ) {
                uiState.update {
                    it.copy(noteSuggestedTags = suggestions, noteSuggestLoading = false)
                }
            } else {
                uiState.update { it.copy(noteSuggestLoading = false) }
            }
        }
    }

    private companion object {
        const val TAG = "QuickAddNoteSuggest"
        const val NOTE_SUGGEST_DEBOUNCE_MS = 300L
        const val NOTE_SUGGEST_TIMEOUT_MS = 8_000L
    }
}
