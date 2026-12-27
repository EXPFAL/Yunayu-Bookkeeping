package com.expfal.yunayu.domain.backup

import com.expfal.yunayu.domain.backup.BackupJsonReader.Row
import com.expfal.yunayu.domain.model.BackupAccount
import com.expfal.yunayu.domain.model.BackupQuickAddTemplate
import com.expfal.yunayu.domain.model.BackupReport
import com.expfal.yunayu.domain.model.BackupSubscription
import com.expfal.yunayu.domain.model.BackupTag
import com.expfal.yunayu.domain.model.BackupTransaction
import com.expfal.yunayu.domain.model.BackupTransfer
import com.expfal.yunayu.domain.model.LedgerBackup
import java.io.Reader

/** 备份 v1。流由调用方关闭；字符串入口供小快照和测试使用。 */
object LedgerBackupCodec {

    fun encode(backup: LedgerBackup): String = buildString { encodeTo(backup, this) }

    fun encodeTo(backup: LedgerBackup, output: Appendable) = with(output) {
        append('{')
        appendJsonString("format", backup.format)
        append(',')
        appendJsonNumber("formatVersion", backup.formatVersion.toLong())
        append(',')
        appendJsonNumber("dbVersion", backup.dbVersion.toLong())
        append(',')
        appendJsonNumber("exportedAt", backup.exportedAt)
        append(',')
        append("\"accounts\":[")
        backup.accounts.forEachIndexed { i, a ->
            if (i > 0) append(',')
            appendAccount(a)
        }
        append("],\"tags\":[")
        backup.tags.forEachIndexed { i, t ->
            if (i > 0) append(',')
            appendTag(t)
        }
        append("],\"transactions\":[")
        backup.transactions.forEachIndexed { i, t ->
            if (i > 0) append(',')
            appendTransaction(t)
        }
        append("],\"transfers\":[")
        backup.transfers.forEachIndexed { i, t ->
            if (i > 0) append(',')
            appendTransfer(t)
        }
        append("],\"subscriptions\":[")
        backup.subscriptions.forEachIndexed { i, s ->
            if (i > 0) append(',')
            appendSubscription(s)
        }
        append("],\"reports\":[")
        backup.reports.forEachIndexed { i, r ->
            if (i > 0) append(',')
            appendReport(r)
        }
        append("],")
        appendJsonNumber("monthlyBudgetCents", backup.monthlyBudgetCents)
        append(',')
        if (backup.lastUsedAccountId == null) {
            append("\"lastUsedAccountId\":null")
        } else {
            appendJsonNumber("lastUsedAccountId", backup.lastUsedAccountId)
        }
        append(",\"subscriptionReminderKeys\":[")
        backup.subscriptionReminderKeys.forEachIndexed { i, key ->
            if (i > 0) append(',')
            append('"').append(escape(key)).append('"')
        }
        append("],\"quickAddTemplates\":[")
        backup.quickAddTemplates.forEachIndexed { i, t ->
            if (i > 0) append(',')
            appendQuickAddTemplate(t)
        }
        append("],")
        if (backup.themeMode == null) {
            append("\"themeMode\":null")
        } else {
            appendJsonString("themeMode", backup.themeMode)
        }
        append('}')
        Unit
    }

    fun decode(json: String): LedgerBackup = decode(json.reader())

    fun decode(input: Reader): LedgerBackup {
        val reader = BackupJsonReader(input)
        var accounts: List<BackupAccount>? = null
        var tags: List<BackupTag>? = null
        var transactions: List<BackupTransaction>? = null
        var transfers: List<BackupTransfer>? = null
        var subscriptions: List<BackupSubscription>? = null
        var reports: List<BackupReport>? = null
        var reminderKeys = emptySet<String>()
        var quickAddTemplates = emptyList<BackupQuickAddTemplate>()
        val root = reader.readRoot { key ->
            when (key) {
                "accounts" -> accounts = reader.rows(::parseAccount)
                "tags" -> tags = reader.rows(::parseTag)
                "transactions" -> transactions = reader.rows(::parseTransaction)
                "transfers" -> transfers = reader.rows(::parseTransfer)
                "subscriptions" -> subscriptions = reader.rows(::parseSubscription)
                "reports" -> reports = reader.rows(::parseReport)
                "subscriptionReminderKeys" -> reminderKeys = reader.strings()
                "quickAddTemplates" -> quickAddTemplates = reader.rows(::parseQuickAddTemplate)
                else -> return@readRoot false
            }
            true
        }
        val dbVersion = root.int("dbVersion")
        return LedgerBackup(
            format = root.string("format"),
            formatVersion = root.int("formatVersion"),
            dbVersion = dbVersion,
            exportedAt = root.long("exportedAt"),
            accounts = requireNotNull(accounts) { "备份缺少账户表" },
            tags = requireNotNull(tags) { "备份缺少标签表" },
            transactions = requireNotNull(transactions) { "备份缺少交易表" },
            transfers = requireNotNull(transfers) { "备份缺少转账表" },
            // v7 没有订阅表，v8 的不同分支可能没有；v9 起必有。
            subscriptions = if (dbVersion < 9) subscriptions.orEmpty() else requireNotNull(subscriptions) { "备份缺少订阅表" },
            reports = requireNotNull(reports) { "备份缺少报告表" },
            monthlyBudgetCents = root.long("monthlyBudgetCents", 0L),
            lastUsedAccountId = root.longOrNull("lastUsedAccountId"),
            subscriptionReminderKeys = reminderKeys,
            quickAddTemplates = quickAddTemplates,
            themeMode = root.stringOrNull("themeMode"),
        )
    }

    private fun Appendable.appendAccount(a: BackupAccount) {
        append('{')
        appendJsonNumber("id", a.id)
        append(',')
        appendJsonString("name", a.name)
        append(',')
        appendJsonNumber("createdAt", a.createdAt)
        append(',')
        appendJsonNumber("initialBalanceCents", a.initialBalanceCents)
        append('}')
    }

    private fun Appendable.appendTag(t: BackupTag) {
        append('{')
        appendJsonNumber("id", t.id)
        append(',')
        appendJsonString("name", t.name)
        append(',')
        if (t.parentId == null) append("\"parentId\":null") else appendJsonNumber("parentId", t.parentId)
        append(',')
        appendJsonNumber("sortOrder", t.sortOrder.toLong())
        append(',')
        if (t.icon == null) append("\"icon\":null") else appendJsonString("icon", t.icon)
        append(',')
        appendJsonNumber("createdAt", t.createdAt)
        append(',')
        appendJsonNumber("updatedAt", t.updatedAt)
        append('}')
    }

    private fun Appendable.appendTransaction(t: BackupTransaction) {
        append('{')
        appendJsonNumber("id", t.id)
        append(',')
        appendJsonNumber("amountCents", t.amountCents)
        append(',')
        appendJsonString("type", t.type)
        append(',')
        if (t.note == null) append("\"note\":null") else appendJsonString("note", t.note)
        append(',')
        if (t.tagId == null) append("\"tagId\":null") else appendJsonNumber("tagId", t.tagId)
        append(',')
        if (t.accountId == null) append("\"accountId\":null") else appendJsonNumber("accountId", t.accountId)
        append(',')
        appendJsonNumber("occurredAt", t.occurredAt)
        append(',')
        appendJsonNumber("createdAt", t.createdAt)
        append('}')
    }

    private fun Appendable.appendTransfer(t: BackupTransfer) {
        append('{')
        appendJsonNumber("id", t.id)
        append(',')
        appendJsonNumber("fromAccountId", t.fromAccountId)
        append(',')
        appendJsonNumber("toAccountId", t.toAccountId)
        append(',')
        appendJsonNumber("amountCents", t.amountCents)
        append(',')
        if (t.note == null) append("\"note\":null") else appendJsonString("note", t.note)
        append(',')
        appendJsonNumber("occurredAt", t.occurredAt)
        append(',')
        appendJsonNumber("createdAt", t.createdAt)
        append('}')
    }

    private fun Appendable.appendSubscription(s: BackupSubscription) {
        append('{')
        appendJsonNumber("id", s.id)
        append(',')
        appendJsonString("name", s.name)
        append(',')
        appendJsonNumber("amountCents", s.amountCents)
        append(',')
        appendJsonString("billingCycle", s.billingCycle)
        append(',')
        if (s.note == null) append("\"note\":null") else appendJsonString("note", s.note)
        append(',')
        append("\"isActive\":").append(s.isActive.toString())
        append(',')
        appendJsonNumber("billingStartAt", s.billingStartAt)
        append(',')
        if (s.lastPostedDueAt == null) {
            append("\"lastPostedDueAt\":null")
        } else {
            appendJsonNumber("lastPostedDueAt", s.lastPostedDueAt)
        }
        append(',')
        if (s.lastPostedAt == null) {
            append("\"lastPostedAt\":null")
        } else {
            appendJsonNumber("lastPostedAt", s.lastPostedAt)
        }
        append(',')
        appendJsonNumber("createdAt", s.createdAt)
        append(',')
        appendJsonNumber("updatedAt", s.updatedAt)
        append(',')
        if (s.tagId == null) append("\"tagId\":null") else appendJsonNumber("tagId", s.tagId)
        append(',')
        if (s.defaultAccountId == null) {
            append("\"defaultAccountId\":null")
        } else {
            appendJsonNumber("defaultAccountId", s.defaultAccountId)
        }
        append('}')
    }

    private fun Appendable.appendReport(r: BackupReport) {
        append('{')
        appendJsonNumber("id", r.id)
        append(',')
        appendJsonString("reportType", r.reportType)
        append(',')
        appendJsonString("periodKey", r.periodKey)
        append(',')
        appendJsonNumber("windowStartMs", r.windowStartMs)
        append(',')
        appendJsonNumber("windowEndMs", r.windowEndMs)
        append(',')
        appendJsonNumber("incomeCents", r.incomeCents)
        append(',')
        appendJsonNumber("expenseCents", r.expenseCents)
        append(',')
        appendJsonString("topCategories", r.topCategories)
        append(',')
        appendJsonNumber("prevIncomeCents", r.prevIncomeCents)
        append(',')
        appendJsonNumber("prevExpenseCents", r.prevExpenseCents)
        append(',')
        if (r.analysisText == null) {
            append("\"analysisText\":null")
        } else {
            appendJsonString("analysisText", r.analysisText)
        }
        append(',')
        appendJsonString("status", r.status)
        append(',')
        appendJsonString("engine", r.engine)
        append(',')
        appendJsonString("contentVersion", r.contentVersion)
        append(',')
        appendJsonNumber("generatedAt", r.generatedAt)
        append(',')
        appendJsonString("localInsights", r.localInsights)
        append('}')
    }

    private fun Appendable.appendQuickAddTemplate(t: BackupQuickAddTemplate) {
        append('{')
        appendJsonNumber("id", t.id)
        append(',')
        appendJsonString("name", t.name)
        append(',')
        appendJsonNumber("amountCents", t.amountCents)
        append(',')
        appendJsonString("type", t.type)
        append(',')
        if (t.tagId == null) append("\"tagId\":null") else appendJsonNumber("tagId", t.tagId)
        append(',')
        if (t.accountId == null) append("\"accountId\":null") else appendJsonNumber("accountId", t.accountId)
        append(',')
        appendJsonString("note", t.note)
        append('}')
    }

    private fun Appendable.appendJsonString(key: String, value: String) {
        append('"').append(key).append("\":\"").append(escape(value)).append('"')
    }

    private fun Appendable.appendJsonNumber(key: String, value: Long) {
        append('"').append(key).append("\":").append(value.toString())
    }

    private fun escape(value: String): String = buildString(value.length) {
        value.forEach { ch ->
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (ch.code < 0x20) {
                    append("\\u").append(ch.code.toString(16).padStart(4, '0'))
                } else {
                    append(ch)
                }
            }
        }
    }

    private fun parseAccount(o: Row): BackupAccount = BackupAccount(
        id = o.long("id"),
        name = o.string("name"),
        createdAt = o.long("createdAt", 0L),
        initialBalanceCents = o.long("initialBalanceCents", 0L),
    )

    private fun parseTag(o: Row): BackupTag = BackupTag(
        id = o.long("id"),
        name = o.string("name"),
        parentId = o.longOrNull("parentId"),
        sortOrder = o.int("sortOrder", 0),
        icon = o.stringOrNull("icon"),
        createdAt = o.long("createdAt", 0L),
        updatedAt = o.long("updatedAt", 0L),
    )

    private fun parseTransaction(o: Row): BackupTransaction = BackupTransaction(
        id = o.long("id"),
        amountCents = o.long("amountCents"),
        type = o.string("type"),
        note = o.stringOrNull("note"),
        tagId = o.longOrNull("tagId"),
        accountId = o.longOrNull("accountId"),
        occurredAt = o.long("occurredAt"),
        createdAt = o.long("createdAt", 0L),
    )

    private fun parseTransfer(o: Row): BackupTransfer = BackupTransfer(
        id = o.long("id"),
        fromAccountId = o.long("fromAccountId"),
        toAccountId = o.long("toAccountId"),
        amountCents = o.long("amountCents"),
        note = o.stringOrNull("note"),
        occurredAt = o.long("occurredAt"),
        createdAt = o.long("createdAt", 0L),
    )

    private fun parseSubscription(o: Row): BackupSubscription = BackupSubscription(
        id = o.long("id"),
        name = o.string("name"),
        amountCents = o.long("amountCents"),
        billingCycle = o.string("billingCycle"),
        note = o.stringOrNull("note"),
        isActive = o.bool("isActive", true),
        billingStartAt = o.long("billingStartAt", 0L),
        lastPostedDueAt = o.longOrNull("lastPostedDueAt"),
        lastPostedAt = o.longOrNull("lastPostedAt"),
        createdAt = o.long("createdAt", 0L),
        updatedAt = o.long("updatedAt", 0L),
        tagId = o.longOrNull("tagId"),
        defaultAccountId = o.longOrNull("defaultAccountId"),
    )

    private fun parseReport(o: Row): BackupReport = BackupReport(
        id = o.long("id"),
        reportType = o.string("reportType"),
        periodKey = o.string("periodKey"),
        windowStartMs = o.long("windowStartMs", 0L),
        windowEndMs = o.long("windowEndMs", 0L),
        incomeCents = o.long("incomeCents", 0L),
        expenseCents = o.long("expenseCents", 0L),
        topCategories = o.string("topCategories", ""),
        prevIncomeCents = o.long("prevIncomeCents", 0L),
        prevExpenseCents = o.long("prevExpenseCents", 0L),
        analysisText = o.stringOrNull("analysisText"),
        status = o.string("status", ""),
        engine = o.string("engine", ""),
        contentVersion = o.string("contentVersion", ""),
        generatedAt = o.long("generatedAt", 0L),
        localInsights = o.string("localInsights", ""),
    )

    private fun parseQuickAddTemplate(o: Row): BackupQuickAddTemplate = BackupQuickAddTemplate(
        id = o.long("id"),
        name = o.string("name"),
        amountCents = o.long("amountCents"),
        type = o.string("type"),
        tagId = o.longOrNull("tagId"),
        accountId = o.longOrNull("accountId"),
        note = o.string("note", ""),
    )
}
