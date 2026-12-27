package com.expfal.yunayu.domain.repository

/** 本地定时自动备份调度与执行控制器（由 :app 实现 SAF 与 WorkManager）。 */
interface AutoBackupController {

    /** 依据开关同步 WorkManager 周期任务。 */
    fun syncSchedule(enabled: Boolean)

    /** 立即向已选 SAF 目录写入一份自动备份并滚动清理旧文件；成功返回文件名。 */
    suspend fun runBackupNow(): Result<String>
}
