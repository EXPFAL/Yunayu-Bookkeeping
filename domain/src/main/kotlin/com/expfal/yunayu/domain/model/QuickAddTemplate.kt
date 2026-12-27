package com.expfal.yunayu.domain.model

/** 常用记账模板：点选后填入记一笔表单，不直接落库。 */
data class QuickAddTemplate(
    val id: Long,
    val name: String,
    val amountCents: Long,
    val type: TransactionType,
    val tagId: Long?,
    val accountId: Long?,
    val note: String,
)
