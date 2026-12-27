package com.expfal.yunayu.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.expfal.yunayu.data.local.entity.ReportEntity

/** 历史 reports 表最小 DAO（仅保留备份导出 / 恢复读写，以兼容 schema v11 与旧 JSON 备份）。 */
@Dao
interface ReportDao {

    /** 一次性获取全部报告（备份导出）。 */
    @Query("SELECT * FROM reports ORDER BY id ASC")
    suspend fun getAll(): List<ReportEntity>

    @Insert
    suspend fun insertAll(reports: List<ReportEntity>): List<Long>

    /** 清空报告表（备份导入前使用）。 */
    @Query("DELETE FROM reports")
    suspend fun deleteAll()
}
