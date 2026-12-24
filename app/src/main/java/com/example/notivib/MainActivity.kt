package com.example.notivib

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import com.example.notivib.framework.receiver.ScheduleReceiver
import com.example.notivib.framework.utils.AlarmState
import com.example.notivib.framework.utils.shouldCloseAlarmScreen
import com.example.notivib.presentation.alarm.AlarmActivity
import com.example.notivib.framework.utils.EngineState
import com.example.notivib.presentation.navigation.AppNavigation
import com.example.notivib.presentation.theme.NotiVibTheme
import dagger.hilt.android.AndroidEntryPoint

import com.example.notivib.framework.utils.XiaomiDeviceHelper

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val navTarget = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // On recreation the original intent is still attached; reading it again would re-navigate.
        if (savedInstanceState == null) navTarget.value = intent?.getStringExtra(EXTRA_DESTINATION)
        setContent {
            val initialMode = EngineState.getThemeMode(this)
            val themeMode by EngineState.themeModeFlow.collectAsState()
            val darkTheme = when (themeMode ?: initialMode) {
                EngineState.THEME_LIGHT -> false
                EngineState.THEME_DARK -> true
                else -> isSystemInDarkTheme()
            }
            NotiVibTheme(darkTheme = darkTheme) {
                AppNavigation(
                    navTarget = navTarget.value,
                    onClearNavTarget = { navTarget.value = null }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra(EXTRA_DESTINATION)?.let {
            navTarget.value = it
        }
    }

    override fun onResume() {
        super.onResume()
        XiaomiDeviceHelper.requestRebindListener(this)
        // Re-arm schedule + reminder alarms whenever the app is opened. Alarms use
        // FLAG_UPDATE_CURRENT with fixed request codes, so this broadcast is idempotent.
        sendBroadcast(Intent(this, ScheduleReceiver::class.java))
        // A ringing alarm must be stoppable even when its notification is blocked or was never shown.
        // Not for an expired one: its screen closes itself at once, which would resume this activity again and loop.
        if (!shouldCloseAlarmScreen(AlarmState.snapshot.value, System.currentTimeMillis())) {
            startActivity(Intent(this, AlarmActivity::class.java))
        }
    }

    companion object {
        const val EXTRA_DESTINATION = "extra_destination"
        const val DESTINATION_PROTECTED_NOTICES = "protected_notices"
    }
}
