package com.expfal.yunayu.domain.usecase

import com.expfal.yunayu.domain.repository.TransactionRepository

/**
 * 删除一笔交易（按主键）。
 */
class DeleteTransactionUseCase(
    private val transactionRepository: TransactionRepository,
) {

    /** 删除 [transactionId] 对应的交易。 */
    suspend operator fun invoke(transactionId: Long) {
        transactionRepository.delete(transactionId)
    }
}
