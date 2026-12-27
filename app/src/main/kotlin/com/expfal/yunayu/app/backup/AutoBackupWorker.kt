package com.expfal.yunayu.app.backup

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.expfal.yunayu.domain.repository.AutoBackupController
import com.expfal.yunayu.domain.repository.AutoBackupPreferencesRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit

/** 每周自动将整库 JSON 备份写入用户选定的本机 SAF 目录。 */
class AutoBackupWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val entry = EntryPointAccessors.fromApplication(
            applicationContext,
            AutoBackupEntryPoint::class.java,
        )
        val config = entry.autoBackupPreferencesRepository().observeConfig().first()
        if (!config.enabled || !config.hasDirectory) {
            return Result.success()
        }
        entry.autoBackupController().runBackupNow()
        return Result.success()
    }

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface AutoBackupEntryPoint {
        fun autoBackupPreferencesRepository(): AutoBackupPreferencesRepository
        fun autoBackupController(): AutoBackupController
    }

    companion object {
        const val UNIQUE_WORK = "weekly_local_auto_backup"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(7, TimeUnit.DAYS)
                .setInitialDelay(1, TimeUnit.DAYS)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_WORK,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK)
        }
    }
}
