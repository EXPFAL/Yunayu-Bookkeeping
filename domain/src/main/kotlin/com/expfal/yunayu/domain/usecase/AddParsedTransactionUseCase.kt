package com.expfal.yunayu.domain.usecase

import com.expfal.yunayu.domain.nl.model.NlTransactionDraft

/** 将已确认的解析草稿交给手动记账的同一条校验、写入和报告更新路径。 */
class AddParsedTransactionUseCase(
    private val addTransaction: AddTransactionUseCase,
) {
    suspend operator fun invoke(draft: NlTransactionDraft): Long = addTransaction(
        amountCents = draft.amountCents,
        type = draft.type,
        note = draft.note,
        tagId = draft.tagId,
        accountId = draft.accountId,
        occurredAt = draft.occurredAtEpochMillis,
    )
}
