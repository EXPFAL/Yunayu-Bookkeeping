package com.expfal.yunayu.app.di

import com.expfal.yunayu.app.backup.AndroidAutoBackupController
import com.expfal.yunayu.domain.repository.AutoBackupController
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** 绑定本地定时自动备份控制器实现。 */
@Module
@InstallIn(SingletonComponent::class)
abstract class AutoBackupModule {

    @Binds
    @Singleton
    abstract fun bindAutoBackupController(impl: AndroidAutoBackupController): AutoBackupController
}
