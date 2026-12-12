package com.nayal.aikeyboard

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nayal.aikeyboard.data.AppearancePreference
import com.nayal.aikeyboard.design.LensTheme
import com.nayal.aikeyboard.ui.AppViewModel
import com.nayal.aikeyboard.ui.DemoMode
import com.nayal.aikeyboard.ui.TypeShiftRoot

class MainActivity : ComponentActivity() {
    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) DemoMode.apply(intent, vm)
        showUi()
    }

    override fun onResume() {
        super.onResume()
        // The user may have just toggled the service in system Settings.
        vm.refreshServiceState()
    }

    private fun showUi() = setContent {
        val settings by vm.settings.state.collectAsStateWithLifecycle()
        val dark = when (settings.appearance) {
            AppearancePreference.System -> isSystemInDarkTheme()
            AppearancePreference.Light -> false
            AppearancePreference.Dark -> true
        }
        // The in-app appearance can differ from the system's, so set bar icon contrast explicitly.
        val view = LocalView.current
        SideEffect {
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
        LensTheme(darkTheme = dark) {
            TypeShiftRoot(vm)
        }
    }
}
