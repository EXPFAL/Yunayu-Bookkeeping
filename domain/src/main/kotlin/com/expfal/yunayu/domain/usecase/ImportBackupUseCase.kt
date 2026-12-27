package com.expfal.yunayu.domain.usecase

import com.expfal.yunayu.domain.backup.LedgerBackupCodec
import com.expfal.yunayu.domain.model.BackupTag
import com.expfal.yunayu.domain.model.LedgerBackup
import com.expfal.yunayu.domain.model.SubscriptionBillingCycle
import com.expfal.yunayu.domain.model.ThemeMode
import com.expfal.yunayu.domain.model.TransactionType
import com.expfal.yunayu.domain.repository.BackupRepository
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.InputStream
import java.io.InputStreamReader

/**
 * 从 JSON 整库替换本机账本。
 *
 * 校验 [LedgerBackup.FORMAT]、[LedgerBackup.FORMAT_VERSION]，以及
 * [LedgerBackup.dbVersion] ∈ [[LedgerBackup.MIN_SUPPORTED_DB_VERSION], [LedgerBackup.CURRENT_DB_VERSION]]。
 * 旧版备份在字段齐全（或编解码侧有默认值）时允许导入；高于当前 schema 的版本拒绝。失败抛
 * [IllegalArgumentException]，不写入。
 */
class ImportBackupUseCase(
    private val backupRepository: BackupRepository,
) {

    suspend operator fun invoke(json: String) {
        restore(LedgerBackupCodec.decode(json))
    }

    /** 在写入前完成读取和关流，UTF-8 解码失败时不以替换字符篡改账本。 */
    suspend operator fun invoke(input: InputStream) {
        val backup = InputStreamReader(input, Charsets.UTF_8.newDecoder()).use { LedgerBackupCodec.decode(it) }
        restore(backup)
    }

    private suspend fun restore(backup: LedgerBackup) {
        require(backup.format == LedgerBackup.FORMAT) {
            "unsupported backup format: ${backup.format}"
        }
        require(backup.formatVersion == LedgerBackup.FORMAT_VERSION) {
            "unsupported backup formatVersion: ${backup.formatVersion}"
        }
        require(backup.dbVersion in LedgerBackup.MIN_SUPPORTED_DB_VERSION..LedgerBackup.CURRENT_DB_VERSION) {
            if (backup.dbVersion > LedgerBackup.CURRENT_DB_VERSION) {
                "backup dbVersion ${backup.dbVersion} is newer than current ${LedgerBackup.CURRENT_DB_VERSION}"
            } else {
                "backup dbVersion ${backup.dbVersion} is older than supported minimum ${LedgerBackup.MIN_SUPPORTED_DB_VERSION}"
            }
        }
        val accountIds = backup.accounts.validIds("账户") { it.id }
        val tagIds = backup.tags.validIds("标签") { it.id }
        backup.transactions.validIds("交易") { it.id }
        backup.transfers.validIds("转账") { it.id }
        backup.subscriptions.validIds("订阅") { it.id }
        backup.reports.validIds("报告") { it.id }
        for (tx in backup.transactions) {
            require(tx.amountCents > 0 && TransactionType.entries.any { it.name == tx.type }) { "交易 ${tx.id} 金额或类型有误" }
            require(tx.accountId == null || tx.accountId in accountIds) { "交易 ${tx.id} 引用的账户不存在" }
            require(tx.tagId == null || tx.tagId in tagIds) { "交易 ${tx.id} 引用的标签不存在" }
        }
        for (transfer in backup.transfers) {
            require(transfer.amountCents > 0 && transfer.fromAccountId != transfer.toAccountId) { "转账 ${transfer.id} 有误" }
            require(transfer.fromAccountId in accountIds && transfer.toAccountId in accountIds) { "转账引用的账户不存在" }
        }
        for (sub in backup.subscriptions) {
            require(sub.amountCents > 0 && SubscriptionBillingCycle.entries.any { it.name == sub.billingCycle }) {
                "订阅 ${sub.id} 金额或周期有误"
            }
            require(sub.tagId == null || sub.tagId in tagIds) { "订阅 ${sub.id} 引用的标签不存在" }
            require(sub.defaultAccountId == null || sub.defaultAccountId in accountIds) {
                "订阅 ${sub.id} 引用的账户不存在"
            }
        }
        if (backup.quickAddTemplates.isNotEmpty()) {
            backup.quickAddTemplates.validIds("常用模板") { it.id }
            for (tpl in backup.quickAddTemplates) {
                require(tpl.amountCents > 0 && TransactionType.entries.any { it.name == tpl.type }) {
                    "常用模板 ${tpl.id} 金额或类型有误"
                }
                require(tpl.tagId == null || tpl.tagId in tagIds) { "常用模板 ${tpl.id} 引用的标签不存在" }
                require(tpl.accountId == null || tpl.accountId in accountIds) {
                    "常用模板 ${tpl.id} 引用的账户不存在"
                }
            }
        }
        backup.themeMode?.let { mode ->
            require(ThemeMode.entries.any { it.name == mode }) { "不支持的主题设置：$mode" }
        }
        val ordered = backup.tags.parentsFirst()
        currentCoroutineContext().ensureActive()
        backupRepository.replaceWithSnapshot(backup.copy(tags = ordered))
    }

    private inline fun <T> List<T>.validIds(table: String, id: (T) -> Long): Set<Long> {
        val ids = HashSet<Long>(size)
        for (row in this) {
            val key = id(row)
            require(key > 0 && ids.add(key)) { "$table ID 无效或重复：$key" }
        }
        return ids
    }

    /** 每个标签只入队一次。未连到根的节点存在环或缺少父节点。 */
    private fun List<BackupTag>.parentsFirst(): List<BackupTag> {
        val children = groupBy { it.parentId }
        val ordered = ArrayList<BackupTag>(size)
        ordered.addAll(children[null].orEmpty())
        var index = 0
        while (index < ordered.size) {
            children[ordered[index++].id]?.let { ordered.addAll(it) }
        }
        require(ordered.size == size) { "备份标签存在循环或缺少父标签" }
        return ordered
    }
}
