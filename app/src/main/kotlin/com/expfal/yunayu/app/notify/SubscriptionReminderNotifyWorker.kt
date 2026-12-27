package com.expfal.yunayu.app.notify

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.expfal.yunayu.app.MainActivity
import com.expfal.yunayu.app.R
import com.expfal.yunayu.domain.repository.NotificationPreferencesRepository
import com.expfal.yunayu.domain.usecase.CheckSubscriptionRemindersUseCase
import com.expfal.yunayu.domain.util.DailyTenSchedule
import com.expfal.yunayu.ui.screen.home.EXTRA_OPEN_SUBSCRIPTION_MANAGE
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.concurrent.TimeUnit

/**
 * 每日 10:00 扫描订阅：扣费日进入提醒窗口且尚未推送时发一条轻通知。
 * 点击打开 [MainActivity] 并带 [EXTRA_OPEN_SUBSCRIPTION_MANAGE]。
 */
class SubscriptionReminderNotifyWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        ensureChannel(applicationContext)
        if (!LocalNotifications.canPost(applicationContext)) {
            return Result.success()
        }
        val entry = EntryPointAccessors.fromApplication(
            applicationContext,
            SubscriptionReminderEntryPoint::class.java,
        )
        val reminders = entry.checkSubscriptionRemindersUseCase().invoke()
        val zoneId = ZoneId.systemDefault()
        val today = Instant.now().atZone(zoneId).toLocalDate()
        reminders.forEach { reminder ->
            val dueDate = Instant.ofEpochMilli(reminder.chargeDueAt).atZone(zoneId).toLocalDate()
            val days = ChronoUnit.DAYS.between(today, dueDate)
            val body = when {
                days <= 0L -> "「${reminder.name}」今天扣费"
                days == 1L -> "「${reminder.name}」明天扣费"
                else -> "「${reminder.name}」将在 $days 天后扣费"
            }
            if (postReminder(reminder.subscriptionId, body)) {
                entry.notificationPreferencesRepository().markSubscriptionReminderSent(reminder.reminderKey)
            }
        }
        return Result.success()
    }

    private fun postReminder(subscriptionId: Long, body: String): Boolean {
        val intent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_SUBSCRIPTION_MANAGE, true)
        }
        val pending = PendingIntent.getActivity(
            applicationContext,
            REQUEST_CODE_BASE + subscriptionId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("云娅记账")
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        return runCatching {
            NotificationManagerCompat.from(applicationContext)
                .notify(NOTIFICATION_ID_BASE + subscriptionId.toInt(), notification)
        }.isSuccess
    }

    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface SubscriptionReminderEntryPoint {
        fun checkSubscriptionRemindersUseCase(): CheckSubscriptionRemindersUseCase
        fun notificationPreferencesRepository(): NotificationPreferencesRepository
    }

    companion object {
        const val UNIQUE_WORK = "subscription_reminder_notify"
        const val CHANNEL_ID = "subscription_reminder"
        private const val NOTIFICATION_ID_BASE = 2200
        private const val REQUEST_CODE_BASE = 2200

        /** 注册每日一次、首次对齐到下一个 10:00 的 PeriodicWork。 */
        fun schedule(context: Context) {
            ensureChannel(context)
            val request = PeriodicWorkRequestBuilder<SubscriptionReminderNotifyWorker>(1, TimeUnit.DAYS)
                .setInitialDelay(DailyTenSchedule.millisUntilNext10(), TimeUnit.MILLISECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_WORK,
                ExistingPeriodicWorkPolicy.UPDATE,
                request,
            )
        }

        private fun ensureChannel(context: Context) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "订阅扣费",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "订阅即将扣费时提醒"
            }
            manager.createNotificationChannel(channel)
        }
    }
}
