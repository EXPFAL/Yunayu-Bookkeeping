package com.expfal.yunayu.domain.model

/**
 * 账本备份快照（整库替换用）。不含 API Key。
 *
 * [format] / [formatVersion] / [dbVersion] 用于导入前校验。
 * [dbVersion] 允许 [MIN_SUPPORTED_DB_VERSION]..[CURRENT_DB_VERSION]：旧版备份在字段有默认值时仍可导入；
 * 高于当前 schema 的版本拒绝，避免静默丢字段。
 *
 * 编解码缺省语义（见 [com.expfal.yunayu.domain.backup.LedgerBackupCodec]）：
 * JSON 缺 `monthlyBudgetCents` → `0`；缺 `lastUsedAccountId` → `null`；
 * 缺 `subscriptionReminderKeys` → 空集。与 Room 表字段齐全的旧备份一并接受。
 */
data class LedgerBackup(
    val format: String = FORMAT,
    val formatVersion: Int = FORMAT_VERSION,
    val dbVersion: Int,
    val exportedAt: Long,
    val accounts: List<BackupAccount>,
    val tags: List<BackupTag>,
    val transactions: List<BackupTransaction>,
    val transfers: List<BackupTransfer>,
    val subscriptions: List<BackupSubscription>,
    val reports: List<BackupReport>,
    val monthlyBudgetCents: Long,
    val lastUsedAccountId: Long?,
    val subscriptionReminderKeys: Set<String>,
    val quickAddTemplates: List<BackupQuickAddTemplate> = emptyList(),
    val themeMode: String? = null,
) {
    companion object {
        const val FORMAT = "yunayu-backup"
        const val FORMAT_VERSION = 1

        /** 与 [com.expfal.yunayu.data.local.YunayuDatabase] version 对齐。 */
        const val CURRENT_DB_VERSION = 11

        /**
         * 可接受的最旧 Room schema 版本：更早的备份字段集合可能不完整，拒绝导入。
         * 当前快照模型对缺省字段已有默认值，故 [MIN_SUPPORTED_DB_VERSION]..[CURRENT_DB_VERSION] 可导入。
         */
        const val MIN_SUPPORTED_DB_VERSION = 7
    }
}

data class BackupAccount(
    val id: Long,
    val name: String,
    val createdAt: Long,
    val initialBalanceCents: Long,
)

data class BackupTag(
    val id: Long,
    val name: String,
    val parentId: Long?,
    val sortOrder: Int,
    val icon: String?,
    val createdAt: Long,
    val updatedAt: Long,
)

data class BackupTransaction(
    val id: Long,
    val amountCents: Long,
    val type: String,
    val note: String?,
    val tagId: Long?,
    val accountId: Long?,
    val occurredAt: Long,
    val createdAt: Long,
)

data class BackupTransfer(
    val id: Long,
    val fromAccountId: Long,
    val toAccountId: Long,
    val amountCents: Long,
    val note: String?,
    val occurredAt: Long,
    val createdAt: Long,
)

data class BackupSubscription(
    val id: Long,
    val name: String,
    val amountCents: Long,
    val billingCycle: String,
    val note: String?,
    val isActive: Boolean,
    val billingStartAt: Long,
    val lastPostedDueAt: Long?,
    val lastPostedAt: Long?,
    val createdAt: Long,
    val updatedAt: Long,
    val tagId: Long? = null,
    val defaultAccountId: Long? = null,
)

data class BackupReport(
    val id: Long,
    val reportType: String,
    val periodKey: String,
    val windowStartMs: Long,
    val windowEndMs: Long,
    val incomeCents: Long,
    val expenseCents: Long,
    val topCategories: String,
    val prevIncomeCents: Long,
    val prevExpenseCents: Long,
    val analysisText: String?,
    val status: String,
    val engine: String,
    val contentVersion: String,
    val generatedAt: Long,
    val localInsights: String,
)

data class BackupQuickAddTemplate(
    val id: Long,
    val name: String,
    val amountCents: Long,
    val type: String,
    val tagId: Long?,
    val accountId: Long?,
    val note: String,
)
