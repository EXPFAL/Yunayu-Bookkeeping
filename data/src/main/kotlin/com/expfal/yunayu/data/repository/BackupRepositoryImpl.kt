package com.expfal.yunayu.data.repository

import androidx.room.withTransaction
import com.expfal.yunayu.data.local.YunayuDatabase
import com.expfal.yunayu.data.local.dao.AccountDao
import com.expfal.yunayu.data.local.dao.ReportDao
import com.expfal.yunayu.data.local.dao.SubscriptionDao
import com.expfal.yunayu.data.local.dao.TagDao
import com.expfal.yunayu.data.local.dao.TransactionDao
import com.expfal.yunayu.data.local.dao.TransferDao
import com.expfal.yunayu.data.local.entity.AccountEntity
import com.expfal.yunayu.data.local.entity.ReportEntity
import com.expfal.yunayu.data.local.entity.SubscriptionEntity
import com.expfal.yunayu.data.local.entity.TagEntity
import com.expfal.yunayu.data.local.entity.TransactionEntity
import com.expfal.yunayu.data.local.entity.TransferEntity
import com.expfal.yunayu.domain.backup.BackupPreferenceChanges
import com.expfal.yunayu.domain.model.BackupAccount
import com.expfal.yunayu.domain.model.BackupQuickAddTemplate
import com.expfal.yunayu.domain.model.BackupReport
import com.expfal.yunayu.domain.model.BackupSubscription
import com.expfal.yunayu.domain.model.BackupTag
import com.expfal.yunayu.domain.model.BackupTransaction
import com.expfal.yunayu.domain.model.BackupTransfer
import com.expfal.yunayu.domain.model.LedgerBackup
import com.expfal.yunayu.domain.model.QuickAddTemplate
import com.expfal.yunayu.domain.model.ThemeMode
import com.expfal.yunayu.domain.model.TransactionType
import com.expfal.yunayu.domain.repository.AccountRepository
import com.expfal.yunayu.domain.repository.BackupRepository
import com.expfal.yunayu.domain.repository.MonthlyBudgetRepository
import com.expfal.yunayu.domain.repository.NotificationPreferencesRepository
import com.expfal.yunayu.domain.repository.QuickAddTemplateRepository
import com.expfal.yunayu.domain.repository.ThemePreferencesRepository
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** [BackupRepository]：Room 全表快照 + DataStore 偏好（含常用记账模板与主题偏好）。 */
@Singleton
class BackupRepositoryImpl @Inject constructor(
    private val database: YunayuDatabase,
    private val accountDao: AccountDao,
    private val tagDao: TagDao,
    private val transactionDao: TransactionDao,
    private val transferDao: TransferDao,
    private val subscriptionDao: SubscriptionDao,
    private val reportDao: ReportDao,
    private val monthlyBudgetRepository: MonthlyBudgetRepository,
    private val accountRepository: AccountRepository,
    private val notificationPreferencesRepository: NotificationPreferencesRepository,
    private val quickAddTemplateRepository: QuickAddTemplateRepository,
    private val themePreferencesRepository: ThemePreferencesRepository,
) : BackupRepository {

    private val backupMutex = Mutex()

    override suspend fun loadSnapshot(): LedgerBackup = backupMutex.withLock {
        val budget = monthlyBudgetRepository.observeMonthlyBudgetCents().first()
        val accountId = accountRepository.observeLastUsedAccountId().first()
        val keys = notificationPreferencesRepository.getSubscriptionReminderKeys()
        val templates = quickAddTemplateRepository.observeAll().first().map { it.toBackup() }
        val themeMode = themePreferencesRepository.observeThemeMode().first().name
        // 同一事务读取各表，避免并发记账产生跨快照的外键引用。
        database.withTransaction {
            LedgerBackup(
                dbVersion = LedgerBackup.CURRENT_DB_VERSION,
                exportedAt = System.currentTimeMillis(),
                accounts = accountDao.getAll().map { it.toBackup() },
                tags = tagDao.getAll().map { it.toBackup() },
                transactions = transactionDao.getAll().map { it.toBackup() },
                transfers = transferDao.getAll().map { it.toBackup() },
                subscriptions = subscriptionDao.getAll().map { it.toBackup() },
                reports = reportDao.getAll().map { it.toBackup() },
                monthlyBudgetCents = budget,
                lastUsedAccountId = accountId,
                subscriptionReminderKeys = keys,
                quickAddTemplates = templates,
                themeMode = themeMode,
            )
        }
    }

    override suspend fun replaceWithSnapshot(backup: LedgerBackup) = backupMutex.withLock {
        val budget = monthlyBudgetRepository.observeMonthlyBudgetCents().first()
        val accountId = accountRepository.observeLastUsedAccountId().first()
        val keys = notificationPreferencesRepository.getSubscriptionReminderKeys()
        val currentTemplates = quickAddTemplateRepository.observeAll().first()
        val currentTheme = themePreferencesRepository.observeThemeMode().first()
        val restoredTemplates = backup.quickAddTemplates.mapNotNull { it.toDomainOrNull() }
        val restoredTheme = backup.themeMode?.let { name ->
            ThemeMode.entries.firstOrNull { it.name == name }
        }
        BackupPreferenceChanges.applyAndCommit {
            set(budget, backup.monthlyBudgetCents, monthlyBudgetRepository::saveMonthlyBudgetCents)
            set(accountId, backup.lastUsedAccountId, accountRepository::saveLastUsedAccountId)
            set(keys, backup.subscriptionReminderKeys, notificationPreferencesRepository::replaceSubscriptionReminderKeys)
            set(currentTemplates, restoredTemplates, quickAddTemplateRepository::replaceAll)
            if (restoredTheme != null) {
                set(currentTheme, restoredTheme, themePreferencesRepository::setThemeMode)
            }
            currentCoroutineContext().ensureActive()
            // 一旦开始提交，必须等到 Room 明确返回，避免提交后收到取消而误回滚偏好。
            withContext(NonCancellable) {
                database.withTransaction { replaceTables(backup) }
            }
        }
    }

    private fun QuickAddTemplate.toBackup() = BackupQuickAddTemplate(
        id = id,
        name = name,
        amountCents = amountCents,
        type = type.name,
        tagId = tagId,
        accountId = accountId,
        note = note,
    )

    private fun BackupQuickAddTemplate.toDomainOrNull(): QuickAddTemplate? {
        val txType = TransactionType.entries.firstOrNull { it.name == type } ?: return null
        return QuickAddTemplate(
            id = id,
            name = name,
            amountCents = amountCents,
            type = txType,
            tagId = tagId,
            accountId = accountId,
            note = note,
        )
    }

    private suspend fun replaceTables(backup: LedgerBackup) {
        transactionDao.deleteAll()
        transferDao.deleteAll()
        reportDao.deleteAll()
        subscriptionDao.deleteAll()
        tagDao.deleteAll()
        accountDao.deleteAll()

        accountDao.insertAll(backup.accounts.map { it.toEntity() })
        tagDao.insertAll(backup.tags.map { it.toEntity() })
        transactionDao.insertAll(backup.transactions.map { it.toEntity() })
        transferDao.insertAll(backup.transfers.map { it.toEntity() })
        subscriptionDao.insertAll(backup.subscriptions.map { it.toEntity() })
        reportDao.insertAll(backup.reports.map { it.toEntity() })
    }

    private fun AccountEntity.toBackup() = BackupAccount(
        id = id,
        name = name,
        createdAt = createdAt,
        initialBalanceCents = initialBalanceCents,
    )

    private fun BackupAccount.toEntity() = AccountEntity(
        id = id,
        name = name,
        createdAt = createdAt,
        initialBalanceCents = initialBalanceCents,
    )

    private fun TagEntity.toBackup() = BackupTag(
        id = id,
        name = name,
        parentId = parentId,
        sortOrder = sortOrder,
        icon = icon,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

    private fun BackupTag.toEntity() = TagEntity(
        id = id,
        name = name,
        parentId = parentId,
        sortOrder = sortOrder,
        icon = icon,
        createdAt = createdAt,
        updatedAt = updatedAt,
    )

    private fun TransactionEntity.toBackup() = BackupTransaction(
        id = id,
        amountCents = amountCents,
        type = type,
        note = note,
        tagId = tagId,
        accountId = accountId,
        occurredAt = occurredAt,
        createdAt = createdAt,
    )

    private fun BackupTransaction.toEntity() = TransactionEntity(
        id = id,
        amountCents = amountCents,
        type = type,
        note = note,
        tagId = tagId,
        accountId = accountId,
        occurredAt = occurredAt,
        createdAt = createdAt,
    )

    private fun TransferEntity.toBackup() = BackupTransfer(
        id = id,
        fromAccountId = fromAccountId,
        toAccountId = toAccountId,
        amountCents = amountCents,
        note = note,
        occurredAt = occurredAt,
        createdAt = createdAt,
    )

    private fun BackupTransfer.toEntity() = TransferEntity(
        id = id,
        fromAccountId = fromAccountId,
        toAccountId = toAccountId,
        amountCents = amountCents,
        note = note,
        occurredAt = occurredAt,
        createdAt = createdAt,
    )

    private fun SubscriptionEntity.toBackup() = BackupSubscription(
        id = id,
        name = name,
        amountCents = amountCents,
        billingCycle = billingCycle,
        note = note,
        isActive = isActive,
        billingStartAt = billingStartAt,
        lastPostedDueAt = lastPostedDueAt,
        lastPostedAt = lastPostedAt,
        createdAt = createdAt,
        updatedAt = updatedAt,
        tagId = tagId,
        defaultAccountId = defaultAccountId,
    )

    private fun BackupSubscription.toEntity() = SubscriptionEntity(
        id = id,
        name = name,
        amountCents = amountCents,
        billingCycle = billingCycle,
        note = note,
        isActive = isActive,
        billingStartAt = billingStartAt,
        lastPostedDueAt = lastPostedDueAt,
        lastPostedAt = lastPostedAt,
        createdAt = createdAt,
        updatedAt = updatedAt,
        tagId = tagId,
        defaultAccountId = defaultAccountId,
    )

    private fun ReportEntity.toBackup() = BackupReport(
        id = id,
        reportType = reportType,
        periodKey = periodKey,
        windowStartMs = windowStartMs,
        windowEndMs = windowEndMs,
        incomeCents = incomeCents,
        expenseCents = expenseCents,
        topCategories = topCategories,
        prevIncomeCents = prevIncomeCents,
        prevExpenseCents = prevExpenseCents,
        analysisText = analysisText,
        status = status,
        engine = engine,
        contentVersion = contentVersion,
        generatedAt = generatedAt,
        localInsights = localInsights,
    )

    private fun BackupReport.toEntity() = ReportEntity(
        id = id,
        reportType = reportType,
        periodKey = periodKey,
        windowStartMs = windowStartMs,
        windowEndMs = windowEndMs,
        incomeCents = incomeCents,
        expenseCents = expenseCents,
        topCategories = topCategories,
        prevIncomeCents = prevIncomeCents,
        prevExpenseCents = prevExpenseCents,
        analysisText = analysisText,
        status = status,
        engine = engine,
        contentVersion = contentVersion,
        generatedAt = generatedAt,
        localInsights = localInsights,
    )
}
