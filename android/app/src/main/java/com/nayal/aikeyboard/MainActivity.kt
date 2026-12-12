package com.nayal.aikeyboard

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
        LaunchedEffect(dark) {
            val style = if (dark) SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
            else SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
            enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
        }
        LensTheme(darkTheme = dark) {
            TypeShiftRoot(vm)
        }
    }
}
