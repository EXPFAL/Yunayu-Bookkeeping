package com.expfal.yunayu.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.expfal.yunayu.data.local.entity.ReportEntity
import kotlinx.coroutines.flow.Flow

/** 报告基础 DAO。 */
@Dao
interface ReportDao {

    /** 观察指定周期类型的报告，按期键倒序。 */
    @Query("SELECT * FROM reports WHERE report_type = :type ORDER BY period_key DESC")
    fun observeByType(type: String): Flow<List<ReportEntity>>

    /** 一次性获取全部报告（备份导出）。 */
    @Query("SELECT * FROM reports ORDER BY id ASC")
    suspend fun getAll(): List<ReportEntity>

    /** 按周期类型 + 期键一次性查询报告；不存在返回 `null`。 */
    @Query("SELECT * FROM reports WHERE report_type = :type AND period_key = :periodKey LIMIT 1")
    suspend fun getByKey(type: String, periodKey: String): ReportEntity?

    /** 插入或更新报告（冲突判定依赖唯一索引 `(report_type, period_key)`）。 */
    @Upsert
    suspend fun upsert(report: ReportEntity)

    @Insert
    suspend fun insertAll(reports: List<ReportEntity>): List<Long>

    /** 清空报告表（备份导入前使用）。 */
    @Query("DELETE FROM reports")
    suspend fun deleteAll()

    /**
     * 将窗口覆盖 [epochMillis] 的报告状态置为 STALE。
     *
     * 覆盖口径为半开区间 `[window_start_ms, window_end_ms)`，月报与年报窗口均按此口径存储，
     * 因此单条更新天然同时命中月报与年报（供报告页手动重试前标脏）。
     */
    @Query(
        "UPDATE reports SET status = 'STALE' " +
            "WHERE window_start_ms <= :epochMillis AND window_end_ms > :epochMillis",
    )
    suspend fun invalidateWhereWindowContains(epochMillis: Long)

    /**
     * 批量将窗口覆盖任一时间戳的报告标脏；在同一事务内逐条调用
     * [invalidateWhereWindowContains]，避免中途可见半标脏。
     */
    @Transaction
    suspend fun invalidateWhereAnyWindowContains(epochs: List<Long>) {
        for (epoch in epochs) {
            invalidateWhereWindowContains(epoch)
        }
    }
}
