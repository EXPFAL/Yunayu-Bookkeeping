package com.expfal.yunayu.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.expfal.yunayu.app.notify.LocalNotifications
import com.expfal.yunayu.app.widget.YunayuWidgetUpdater
import com.expfal.yunayu.domain.model.ThemeMode
import com.expfal.yunayu.ui.screen.home.ACTION_QUICK_ADD
import com.expfal.yunayu.ui.screen.home.ACTION_WEEKLY_REPORT
import com.expfal.yunayu.ui.screen.home.EXTRA_OPEN_QUICK_ADD
import com.expfal.yunayu.ui.screen.home.EXTRA_OPEN_SUBSCRIPTION_MANAGE
import com.expfal.yunayu.ui.screen.home.EXTRA_OPEN_WEEKLY_REPORT
import com.expfal.yunayu.ui.screen.home.HomeScreen
import com.expfal.yunayu.ui.theme.ThemeViewModel
import com.expfal.yunayu.ui.theme.YunayuTheme
import dagger.hilt.android.AndroidEntryPoint

/** 应用入口：setContent 展示首页（含「3秒极速记账」快捷入口）。 */
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private var openWeeklyReport by mutableStateOf(false)
    private var openSubscriptionManage by mutableStateOf(false)
    private var openQuickAdd by mutableStateOf(false)
    private val themeViewModel: ThemeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        openWeeklyReport = intent.consumeOpenWeeklyReport()
        openSubscriptionManage = intent.consumeOpenSubscriptionManage()
        openQuickAdd = intent.consumeOpenQuickAdd()
        enableEdgeToEdge()
        LocalNotifications.requestIfNeeded(this)
        setContent {
            val themeMode by themeViewModel.themeMode.collectAsStateWithLifecycle()
            val darkTheme = when (themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            YunayuTheme(darkTheme = darkTheme) {
                HomeScreen(
                    openWeeklyReport = openWeeklyReport,
                    onOpenWeeklyReportConsumed = { openWeeklyReport = false },
                    openSubscriptionManage = openSubscriptionManage,
                    onOpenSubscriptionManageConsumed = { openSubscriptionManage = false },
                    openQuickAdd = openQuickAdd,
                    onOpenQuickAddConsumed = { openQuickAdd = false },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        YunayuWidgetUpdater.requestUpdate(applicationContext)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.consumeOpenWeeklyReport()) {
            openWeeklyReport = true
        }
        if (intent.consumeOpenSubscriptionManage()) {
            openSubscriptionManage = true
        }
        if (intent.consumeOpenQuickAdd()) {
            openQuickAdd = true
        }
    }

    private fun Intent?.consumeOpenWeeklyReport(): Boolean {
        if (this == null) return false
        val byAction = action == ACTION_WEEKLY_REPORT
        val byExtra = getBooleanExtra(EXTRA_OPEN_WEEKLY_REPORT, false)
        if (!byAction && !byExtra) return false
        removeExtra(EXTRA_OPEN_WEEKLY_REPORT)
        if (byAction) action = Intent.ACTION_MAIN
        return true
    }

    private fun Intent?.consumeOpenSubscriptionManage(): Boolean {
        if (this == null || !getBooleanExtra(EXTRA_OPEN_SUBSCRIPTION_MANAGE, false)) return false
        removeExtra(EXTRA_OPEN_SUBSCRIPTION_MANAGE)
        return true
    }

    private fun Intent?.consumeOpenQuickAdd(): Boolean {
        if (this == null) return false
        val byAction = action == ACTION_QUICK_ADD
        val byExtra = getBooleanExtra(EXTRA_OPEN_QUICK_ADD, false)
        if (!byAction && !byExtra) return false
        removeExtra(EXTRA_OPEN_QUICK_ADD)
        if (byAction) action = Intent.ACTION_MAIN
        return true
    }
}
