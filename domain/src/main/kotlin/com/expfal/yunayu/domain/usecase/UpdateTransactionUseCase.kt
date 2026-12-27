package com.expfal.yunayu.domain.usecase

import com.expfal.yunayu.domain.model.Transaction
import com.expfal.yunayu.domain.model.TransactionType
import com.expfal.yunayu.domain.repository.TransactionRepository

/**
 * 更新一笔交易的金额 / 类型 / 备注 / 标签 / 账户 / 发生时间。
 *
 * 校验规则：主键 [Transaction.id] 必须非 0、[Transaction.amountCents] 必须为正、
 * [Transaction.type] 必须是合法枚举值。校验失败抛 [IllegalArgumentException]，不产生任何写入。
 */
class UpdateTransactionUseCase(
    private val transactionRepository: TransactionRepository,
) {

    suspend operator fun invoke(transaction: Transaction) {
        require(transaction.id != 0L) { "transaction id must be non-zero" }
        require(transaction.amountCents > 0L) { "amountCents must be positive" }
        require(transaction.type in TransactionType.entries) { "invalid transaction type: ${transaction.type}" }
        transactionRepository.updateTransaction(transaction)
    }
}
