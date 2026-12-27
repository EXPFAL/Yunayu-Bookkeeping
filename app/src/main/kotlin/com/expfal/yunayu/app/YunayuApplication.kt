package com.expfal.yunayu.app

import android.app.Application
import android.util.Log
import com.expfal.yunayu.app.notify.SubscriptionReminderNotifyWorker
import com.expfal.yunayu.app.notify.WeeklyReportNotifyWorker
import com.expfal.yunayu.domain.repository.TagRepository
import com.expfal.yunayu.domain.usecase.EnsureAccountsUseCase
import com.expfal.yunayu.domain.usecase.EnsureExpenseTagsUseCase
import com.expfal.yunayu.domain.usecase.EnsureIncomeTagsUseCase
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Hilt 入口。纯离线启动：仅做数据库初始化校验、本地种子补齐与本地通知调度。 */
@HiltAndroidApp
class YunayuApplication : Application() {

    @Inject
    lateinit var tagRepository: TagRepository

    @Inject
    lateinit var ensureIncomeTagsUseCase: EnsureIncomeTagsUseCase

    @Inject
    lateinit var ensureExpenseTagsUseCase: EnsureExpenseTagsUseCase

    @Inject
    lateinit var ensureAccountsUseCase: EnsureAccountsUseCase

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        verifyDatabase()
        WeeklyReportNotifyWorker.schedule(this)
        SubscriptionReminderNotifyWorker.schedule(this)
        applicationScope.launch {
            delay(COLD_START_DEFER_MS)
            ensureIncomeTags()
            ensureExpenseTags()
            ensureAccounts()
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
        private const val COLD_START_DEFER_MS = 400L
    }
}
