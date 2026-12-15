package com.expfal.yunayu.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.expfal.yunayu.data.local.entity.ReportEntity
import com.expfal.yunayu.domain.report.ReportSeriesCalculator
import com.expfal.yunayu.domain.util.TimeWindows
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.ZoneId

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

    /** 周/月报引用近六期趋势；年报只比较上年。按自然周期计算首个不再受影响的窗口起点。 */
    suspend fun invalidateWhereWindowContains(epochMillis: Long) {
        val date = Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).toLocalDate()
        val length = ReportSeriesCalculator.DEFAULT_SERIES_LENGTH.toLong()
        invalidateDependentReports(
            epochMillis,
            TimeWindows.weekStartMillis(date.plusWeeks(length)),
            TimeWindows.monthStartMillis(date.plusMonths(length)),
            TimeWindows.yearWindow(date.year + 1).endExclusiveMs,
        )
    }

    @Query(
        """
        UPDATE reports SET status = 'STALE'
        WHERE status != 'STALE' AND window_end_ms > :epochMillis
          AND (window_start_ms <= :epochMillis
            OR (report_type = 'WEEKLY' AND window_start_ms < :weekEnd)
            OR (report_type = 'MONTHLY' AND window_start_ms < :monthEnd)
            OR (report_type = 'ANNUAL' AND window_start_ms < :yearEnd))
        """,
    )
    suspend fun invalidateDependentReports(epochMillis: Long, weekEnd: Long, monthEnd: Long, yearEnd: Long)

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
