package com.ringgitwise.app

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.ringgitwise.app.data.FinanceRepository
import com.ringgitwise.app.data.WidgetBridge
import com.ringgitwise.app.ui.LaunchAction
import com.ringgitwise.app.ui.RinggitWiseApp
import com.ringgitwise.app.ui.theme.AppThemeMode
import com.ringgitwise.app.ui.theme.RinggitWiseTheme
import com.ringgitwise.app.ui.theme.Season
import com.ringgitwise.app.ui.theme.PackLook
import com.ringgitwise.app.ui.theme.ThemePacks
import com.ringgitwise.app.widget.BillReminderWorker

class MainActivity : ComponentActivity() {

    /** Pending one-shot action coming from the widget or a notification. */
    private val launchAction = mutableStateOf(LaunchAction.NONE)
    private lateinit var repository: FinanceRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        repository = FinanceRepository(applicationContext)
        BillReminderWorker.schedule(applicationContext)
        WidgetBridge.requestRefresh(applicationContext)
        handleIntent(intent)

        setContent {
            val themeMode by repository.themeMode.collectAsState()
            val seasonSetting by repository.seasonalTheme.collectAsState()
            val today by repository.today.collectAsState()
            val season = remember(seasonSetting, today) { Season.showing(seasonSetting, today) }
            val packOn by repository.themePackOn.collectAsState()
            val pack by repository.themePack.collectAsState()
            val leadId by repository.themePackLead.collectAsState()
            val pictureIds by repository.themePackPictures.collectAsState()
            val pictures by repository.themePackImages.collectAsState()
            val look = if (packOn) PackLook(pack, ThemePacks.lead(pack, leadId), pictures, pictureIds) else null
            val systemDark = isSystemInDarkTheme()
            val appTheme = when (themeMode) {
                "light" -> AppThemeMode.LIGHT
                "light_grey" -> AppThemeMode.LIGHT_GREY
                "system" -> if (systemDark) AppThemeMode.DARK else AppThemeMode.LIGHT
                else -> AppThemeMode.DARK
            }
            val isDark = appTheme == AppThemeMode.DARK
            DisposableEffect(isDark) {
                enableEdgeToEdge(
                    statusBarStyle = if (isDark) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    },
                    navigationBarStyle = if (isDark) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    }
                )
                onDispose {}
            }
            RinggitWiseTheme(themeMode = appTheme, season = season, look = look) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    RinggitWiseApp(
                        repository = repository,
                        launchAction = launchAction.value,
                        onLaunchActionConsumed = { launchAction.value = LaunchAction.NONE }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (::repository.isInitialized) {
            repository.reloadFromPrefs()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        when {
            intent?.getBooleanExtra(EXTRA_OPEN_ADD, false) == true -> launchAction.value = LaunchAction.ADD_EXPENSE
            intent?.getBooleanExtra(EXTRA_OPEN_BILLS, false) == true -> launchAction.value = LaunchAction.OPEN_BILLS
            intent?.getBooleanExtra(EXTRA_OPEN_AUTO_CAPTURE, false) == true -> launchAction.value = LaunchAction.OPEN_AUTO_CAPTURE
        }
    }

    companion object {
        const val EXTRA_OPEN_ADD = "open_add_expense"
        const val EXTRA_OPEN_BILLS = "open_bills"
        const val EXTRA_OPEN_AUTO_CAPTURE = "open_auto_capture"
    }
}
