package com.nayal.aikeyboard

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import com.nayal.aikeyboard.engine.TransformEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/**
 * Entry point for the system. The class name and package are part of the user's Accessibility
 * grant (stored by component name), so they must not change.
 */
class AiAccessibilityService : AccessibilityService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var engine: TransformEngine? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        engine = TransformEngine(this, container, scope)
        container.engineState.update { it.copy(serviceConnected = true) }
        container.log.info("Accessibility service connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        engine?.onEvent(event)
    }

    override fun onInterrupt() {
        engine?.cancel()
    }

    override fun onDestroy() {
        engine?.destroy()
        engine = null
        scope.cancel()
        container.engineState.update { it.copy(serviceConnected = false) }
        container.log.info("Accessibility service stopped")
        super.onDestroy()
    }
}
