package com.expfal.yunayu.app.widget

import android.content.Context
import android.util.Log
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** 桌面小组件按需刷新入口：未添加到桌面时跳过无谓工作。 */
object YunayuWidgetUpdater {

    private const val TAG = "YunayuWidgetUpdater"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()

    fun requestUpdate(context: Context) {
        val appContext = context.applicationContext
        scope.launch {
            updateAllIfPresent(appContext)
        }
    }

    suspend fun updateAllIfPresent(context: Context) {
        mutex.withLock {
            runCatching {
                val manager = GlanceAppWidgetManager(context)
                val ids = manager.getGlanceIds(YunayuBudgetWidget::class.java)
                if (ids.isEmpty()) return@withLock
                YunayuBudgetWidget().updateAll(context)
            }.onFailure { throwable ->
                if (throwable is CancellationException) throw throwable
                Log.w(TAG, "Failed to update budget widget", throwable)
            }
        }
    }
}
