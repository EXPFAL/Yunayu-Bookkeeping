package com.expfal.yunayu.data.local

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.expfal.yunayu.data.repository.ReportRepositoryImpl
import com.expfal.yunayu.domain.report.model.Report
import com.expfal.yunayu.domain.report.model.ReportPeriodType
import com.expfal.yunayu.domain.report.model.ReportStatus
import com.expfal.yunayu.domain.util.TimeWindow
import com.expfal.yunayu.domain.util.TimeWindows
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReportDaoTest {
    private val db = Room.inMemoryDatabaseBuilder(
        InstrumentationRegistry.getInstrumentation().targetContext,
        YunayuDatabase::class.java,
    ).build()
    private val reports = ReportRepositoryImpl(db.reportDao())

    @After
    fun close() = db.close()

    @Test
    fun backfillMarksOnlyReportsThatUseTheChangedPeriod() = runBlocking {
        val changed = TimeWindows.monthWindowByKey("2025-12")
        val cases = listOf(
            Triple(ReportPeriodType.MONTHLY, TimeWindows.monthWindowByKey("2025-11"), ReportStatus.SUCCESS),
            Triple(ReportPeriodType.MONTHLY, changed, ReportStatus.STALE),
            Triple(ReportPeriodType.MONTHLY, TimeWindows.monthWindowByKey("2026-05"), ReportStatus.STALE),
            Triple(ReportPeriodType.MONTHLY, TimeWindows.monthWindowByKey("2026-06"), ReportStatus.SUCCESS),
            Triple(ReportPeriodType.WEEKLY, TimeWindows.weekWindowByKey("2026-W06"), ReportStatus.STALE),
            Triple(ReportPeriodType.WEEKLY, TimeWindows.weekWindowByKey("2026-W07"), ReportStatus.SUCCESS),
            Triple(ReportPeriodType.ANNUAL, TimeWindows.yearWindow(2026), ReportStatus.STALE),
            Triple(ReportPeriodType.ANNUAL, TimeWindows.yearWindow(2027), ReportStatus.SUCCESS),
        )
        for ((type, window) in cases) reports.upsert(report(type, window))
        reports.invalidateWhereWindowContains(changed.endExclusiveMs - 1L)
        for ((type, window, expected) in cases) {
            assertEquals(window.periodKey, expected, reports.getByKey(type, window.periodKey)?.status)
        }
    }

    private fun report(type: ReportPeriodType, window: TimeWindow) = Report(
        periodType = type,
        periodKey = window.periodKey,
        windowStartMs = window.startInclusiveMs,
        windowEndMs = window.endExclusiveMs,
        incomeCents = 0,
        expenseCents = 0,
        topCategories = emptyList(),
        prevIncomeCents = 0,
        prevExpenseCents = 0,
        analysisText = null,
        status = ReportStatus.SUCCESS,
        generatedAtMs = window.endExclusiveMs,
    )
}
