package com.expfal.yunayu.data.di

import com.expfal.yunayu.domain.repository.TagRepository
import com.expfal.yunayu.domain.repository.TransactionRepository
import com.expfal.yunayu.domain.stats.LoadPeriodStatsUseCase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** 实时「统计」用例装配模块。 */
@Module
@InstallIn(SingletonComponent::class)
object ReportModule {

    @Provides
    fun provideLoadPeriodStatsUseCase(
        transactionRepository: TransactionRepository,
        tagRepository: TagRepository,
    ): LoadPeriodStatsUseCase = LoadPeriodStatsUseCase(transactionRepository, tagRepository)
}
