package com.expfal.yunayu.domain.usecase

import com.expfal.yunayu.domain.model.BackupTransaction
import com.expfal.yunayu.domain.model.BackupTransfer
import com.expfal.yunayu.domain.model.LedgerBackup
import com.expfal.yunayu.domain.repository.BackupRepository
import java.io.OutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs

/** 将交易与转账导出为 CSV（日期、类型、金额、标签、账户、备注）。 */
class ExportLedgerCsvUseCase(
    private val backupRepository: BackupRepository,
) {

    suspend operator fun invoke(openOutput: () -> OutputStream) {
        val snapshot = backupRepository.loadSnapshot()
        openOutput().bufferedWriter(Charsets.UTF_8).use { writer ->
            writer.write("\uFEFF")
            writer.appendLine(HEADER)
            rows(snapshot).forEach { writer.appendLine(it) }
        }
    }

    internal fun rows(snapshot: LedgerBackup): List<String> {
        val tagNames = snapshot.tags.associate { it.id to it.name }
        val accountNames = snapshot.accounts.associate { it.id to it.name }
        val transactions = snapshot.transactions.map { tx ->
            CsvRow(
                occurredAt = tx.occurredAt,
                line = transactionLine(tx, tagNames, accountNames),
            )
        }
        val transfers = snapshot.transfers.map { transfer ->
            CsvRow(
                occurredAt = transfer.occurredAt,
                line = transferLine(transfer, accountNames),
            )
        }
        return (transactions + transfers)
            .sortedBy { it.occurredAt }
            .map { it.line }
    }

    private fun transactionLine(
        tx: BackupTransaction,
        tagNames: Map<Long, String>,
        accountNames: Map<Long, String>,
    ): String = listOf(
        formatDate(tx.occurredAt),
        if (tx.type == "INCOME") "收入" else "支出",
        formatAmount(tx.amountCents),
        tx.tagId?.let { tagNames[it] }.orEmpty(),
        tx.accountId?.let { accountNames[it] }.orEmpty(),
        tx.note.orEmpty(),
    ).joinToString(",") { csvEscape(it) }

    private fun transferLine(
        transfer: BackupTransfer,
        accountNames: Map<Long, String>,
    ): String {
        val from = accountNames[transfer.fromAccountId].orEmpty()
        val to = accountNames[transfer.toAccountId].orEmpty()
        return listOf(
            formatDate(transfer.occurredAt),
            "转账",
            formatAmount(transfer.amountCents),
            "",
            "$from → $to",
            transfer.note.orEmpty(),
        ).joinToString(",") { csvEscape(it) }
    }

    private fun formatDate(epochMillis: Long): String =
        DATE_FORMAT.format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()))

    private fun formatAmount(cents: Long): String {
        val sign = if (cents < 0L) "-" else ""
        val absCents = abs(cents)
        val fraction = (absCents % 100L).toString().padStart(2, '0')
        return "$sign${absCents / 100L}.$fraction"
    }

    private fun csvEscape(value: String): String {
        val sanitized = if (value.isNotEmpty() && value.first() in FORMULA_PREFIXES) "'$value" else value
        val needsQuotes = sanitized.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        val escaped = sanitized.replace("\"", "\"\"")
        return if (needsQuotes) "\"$escaped\"" else escaped
    }

    private data class CsvRow(val occurredAt: Long, val line: String)

    private companion object {
        const val HEADER = "日期,类型,金额,标签,账户,备注"
        val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
        val FORMULA_PREFIXES = setOf('=', '+', '-', '@')
    }
}
