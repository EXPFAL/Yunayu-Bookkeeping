package com.expfal.yunayu.app

import android.app.Application
import android.util.Log
import com.expfal.yunayu.app.notify.SubscriptionReminderNotifyWorker
import com.expfal.yunayu.app.notify.WeeklyReportNotifyWorker
import com.expfal.yunayu.app.widget.YunayuWidgetUpdater
import com.expfal.yunayu.domain.repository.AutoBackupController
import com.expfal.yunayu.domain.repository.AutoBackupPreferencesRepository
import com.expfal.yunayu.domain.repository.TagRepository
import com.expfal.yunayu.domain.repository.TransactionRepository
import com.expfal.yunayu.domain.usecase.EnsureAccountsUseCase
import com.expfal.yunayu.domain.usecase.EnsureExpenseTagsUseCase
import com.expfal.yunayu.domain.usecase.EnsureIncomeTagsUseCase
import com.expfal.yunayu.domain.usecase.MonthlyBudgetEngine
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

/** Hilt 入口。纯离线启动：仅做数据库初始化校验、本地种子补齐、本地通知调度与桌面小组件刷新。 */
@HiltAndroidApp
class YunayuApplication : Application() {

    @Inject
    lateinit var tagRepository: TagRepository

    @Inject
    lateinit var transactionRepository: TransactionRepository

    @Inject
    lateinit var monthlyBudgetEngine: MonthlyBudgetEngine

    @Inject
    lateinit var ensureIncomeTagsUseCase: EnsureIncomeTagsUseCase

    @Inject
    lateinit var ensureExpenseTagsUseCase: EnsureExpenseTagsUseCase

    @Inject
    lateinit var ensureAccountsUseCase: EnsureAccountsUseCase

    @Inject
    lateinit var autoBackupPreferencesRepository: AutoBackupPreferencesRepository

    @Inject
    lateinit var autoBackupController: AutoBackupController

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        verifyDatabase()
        WeeklyReportNotifyWorker.schedule(this)
        SubscriptionReminderNotifyWorker.schedule(this)
        observeWidgetUpdates()
        applicationScope.launch {
            delay(COLD_START_DEFER_MS)
            ensureIncomeTags()
            ensureExpenseTags()
            ensureAccounts()
            syncAutoBackupSchedule()
        }
    }

    private fun syncAutoBackupSchedule() {
        applicationScope.launch {
            runCatching {
                val config = autoBackupPreferencesRepository.observeConfig().first()
                autoBackupController.syncSchedule(config.enabled && config.hasDirectory)
            }.onFailure { throwable ->
                if (throwable is CancellationException) throw throwable
                Log.w(AUTO_BACKUP_TAG, "Failed to sync auto backup schedule", throwable)
            }
        }
    }

    private fun observeWidgetUpdates() {
        applicationScope.launch {
            combine(
                monthlyBudgetEngine.observeSnapshot(LocalDate.now()),
                transactionRepository.observeHeldCents(),
            ) { snapshot, held -> snapshot to held }
                .distinctUntilChanged()
                .drop(1)
                .catch { throwable ->
                    if (throwable is CancellationException) throw throwable
                    Log.w(WIDGET_TAG, "Failed to observe widget updates", throwable)
                }
                .collect {
                    YunayuWidgetUpdater.updateAllIfPresent(this@YunayuApplication)
                }
        }
    }

    private fun verifyDatabase() {
        applicationScope.launch {
            runCatching {
                val roots = tagRepository.getChildren(parentId = null)
                Log.i(TAG, "Room 初始化成功，根标签(${roots.size}): " + roots.joinToString { it.name })
            }.onFailure { error ->
                Log.e(TAG, "Room 初始化失败", error)
            }
        }
    }

    private fun ensureIncomeTags() {
        applicationScope.launch {
            runCatching { ensureIncomeTagsUseCase() }
                .onFailure { Log.e(INCOME_TAGS_TAG, "收入标签补齐失败", it) }
        }
    }

    private fun ensureExpenseTags() {
        applicationScope.launch {
            runCatching {
                val result = ensureExpenseTagsUseCase()
                if (!result.rootFound) {
                    Log.w(EXPENSE_TAGS_TAG, "生活根缺失，跳过支出种子补齐")
                }
            }.onFailure { Log.e(EXPENSE_TAGS_TAG, "支出标签补齐失败", it) }
        }
    }

    private fun ensureAccounts() {
        applicationScope.launch {
            runCatching { ensureAccountsUseCase() }
                .onFailure { Log.e(ACCOUNTS_TAG, "预置账户补齐失败", it) }
        }
    }

    companion object {
        private const val TAG = "YunayuDB"
        private const val INCOME_TAGS_TAG = "YunayuIncomeTags"
        private const val EXPENSE_TAGS_TAG = "YunayuExpenseTags"
        private const val ACCOUNTS_TAG = "YunayuAccounts"
        private const val WIDGET_TAG = "YunayuWidget"
        private const val AUTO_BACKUP_TAG = "YunayuAutoBackup"
        private const val COLD_START_DEFER_MS = 400L
    }
}
