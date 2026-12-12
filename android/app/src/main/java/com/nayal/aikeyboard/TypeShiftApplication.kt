package com.nayal.aikeyboard

import android.app.Application
import android.content.Context
import com.nayal.aikeyboard.data.ActivityRepository
import com.nayal.aikeyboard.data.CommandRepository
import com.nayal.aikeyboard.data.DiagnosticsLog
import com.nayal.aikeyboard.data.SettingsRepository
import com.nayal.aikeyboard.engine.EngineStateHolder
import com.nayal.aikeyboard.service.ProviderClient
import com.nayal.aikeyboard.service.TransformService
import java.io.File

/** Composition root shared by the app UI and the accessibility service (same process). */
class TypeShiftApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

class AppContainer(context: Context) {
    val settings = SettingsRepository(context)
    val commands = CommandRepository(context)
    val activity = ActivityRepository(File(context.filesDir, "activity.json"))
    val log = DiagnosticsLog()
    val providerClient = ProviderClient()
    val transformService = TransformService(providerClient)
    val engineState = EngineStateHolder()
}

val Context.container: AppContainer get() = (applicationContext as TypeShiftApplication).container

