package com.expfal.yunayu.domain.model

/** 账户管理列表快照，交易数不含转账。 */
data class AccountWithTransactionCount(
    val account: Account,
    val transactionCount: Int,
)
