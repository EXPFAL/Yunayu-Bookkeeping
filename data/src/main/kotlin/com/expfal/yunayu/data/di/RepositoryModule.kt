package com.expfal.yunayu.data.di

import com.expfal.yunayu.data.crypto.AndroidApiKeyCipher
import com.expfal.yunayu.data.crypto.ApiKeyCipher
import com.expfal.yunayu.data.repository.AccountRepositoryImpl
import com.expfal.yunayu.data.repository.BackupReminderRepositoryImpl
import com.expfal.yunayu.data.repository.BackupRepositoryImpl
import com.expfal.yunayu.data.repository.MonthlyBudgetRepositoryImpl
import com.expfal.yunayu.data.repository.NlApiConfigRepositoryImpl
import com.expfal.yunayu.data.repository.NotificationPreferencesRepositoryImpl
import com.expfal.yunayu.data.repository.QuickAddTemplateRepositoryImpl
import com.expfal.yunayu.data.repository.ReportRepositoryImpl
import com.expfal.yunayu.data.repository.RoomTagMergeExecutor
import com.expfal.yunayu.data.repository.SubscriptionRepositoryImpl
import com.expfal.yunayu.data.repository.TagMergeExecutor
import com.expfal.yunayu.data.repository.TagRepositoryImpl
import com.expfal.yunayu.data.repository.ThemePreferencesRepositoryImpl
import com.expfal.yunayu.data.repository.TransactionRepositoryImpl
import com.expfal.yunayu.data.repository.TransferRepositoryImpl
import com.expfal.yunayu.domain.repository.AccountRepository
import com.expfal.yunayu.domain.repository.BackupReminderRepository
import com.expfal.yunayu.domain.repository.BackupRepository
import com.expfal.yunayu.domain.repository.MonthlyBudgetRepository
import com.expfal.yunayu.domain.repository.NlApiConfigRepository
import com.expfal.yunayu.domain.repository.NotificationPreferencesRepository
import com.expfal.yunayu.domain.repository.QuickAddTemplateRepository
import com.expfal.yunayu.domain.repository.ReportRepository
import com.expfal.yunayu.domain.repository.SubscriptionRepository
import com.expfal.yunayu.domain.repository.TagRepository
import com.expfal.yunayu.domain.repository.ThemePreferencesRepository
import com.expfal.yunayu.domain.repository.TransactionRepository
import com.expfal.yunayu.domain.repository.TransferRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** 仓储接口绑定模块：:ui 面向 :domain 接口编程，经 Hilt 注入具体实现。 */
@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindAccountRepository(impl: AccountRepositoryImpl): AccountRepository

    @Binds
    @Singleton
    abstract fun bindSubscriptionRepository(impl: SubscriptionRepositoryImpl): SubscriptionRepository

    @Binds
    @Singleton
    abstract fun bindNotificationPreferencesRepository(
        impl: NotificationPreferencesRepositoryImpl,
    ): NotificationPreferencesRepository

    @Binds
    @Singleton
    abstract fun bindTagRepository(impl: TagRepositoryImpl): TagRepository

    @Binds
    @Singleton
    abstract fun bindTransactionRepository(impl: TransactionRepositoryImpl): TransactionRepository

    @Binds
    @Singleton
    abstract fun bindTransferRepository(impl: TransferRepositoryImpl): TransferRepository

    @Binds
    @Singleton
    abstract fun bindMonthlyBudgetRepository(impl: MonthlyBudgetRepositoryImpl): MonthlyBudgetRepository

    @Binds
    @Singleton
    abstract fun bindNlApiConfigRepository(impl: NlApiConfigRepositoryImpl): NlApiConfigRepository

    @Binds
    @Singleton
    abstract fun bindQuickAddTemplateRepository(impl: QuickAddTemplateRepositoryImpl): QuickAddTemplateRepository

    @Binds
    @Singleton
    abstract fun bindReportRepository(impl: ReportRepositoryImpl): ReportRepository

    @Binds
    @Singleton
    abstract fun bindTagMergeExecutor(impl: RoomTagMergeExecutor): TagMergeExecutor

    @Binds
    @Singleton
    abstract fun bindBackupRepository(impl: BackupRepositoryImpl): BackupRepository

    @Binds
    @Singleton
    abstract fun bindBackupReminderRepository(impl: BackupReminderRepositoryImpl): BackupReminderRepository

    @Binds
    @Singleton
    abstract fun bindThemePreferencesRepository(impl: ThemePreferencesRepositoryImpl): ThemePreferencesRepository

    @Binds
    @Singleton
    abstract fun bindApiKeyCipher(impl: AndroidApiKeyCipher): ApiKeyCipher
}
