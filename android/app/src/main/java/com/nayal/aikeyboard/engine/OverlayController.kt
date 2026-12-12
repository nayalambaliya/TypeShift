package com.nayal.aikeyboard.engine

import android.accessibilityservice.AccessibilityService
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.WindowManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

sealed interface OverlayPhase {
    data class Working(val title: String) : OverlayPhase
    data class Success(val title: String, val canUndo: Boolean) : OverlayPhase
    data class Info(val message: String) : OverlayPhase
    data class Failure(val message: String, val actionTitle: String? = null) : OverlayPhase
}

/**
 * The floating progress pill drawn over other apps (TYPE_ACCESSIBILITY_OVERLAY needs no extra
 * permission). It never takes focus, so typing continues normally while it's visible.
 */
class OverlayController(
    private val service: AccessibilityService,
    private val scope: CoroutineScope,
) {
    var onCancel: (() -> Unit)? = null
    var onUndo: (() -> Unit)? = null
    var onAction: (() -> Unit)? = null

    private val windowManager = service.getSystemService(WindowManager::class.java)
    private var view: ComposeView? = null
    private var owner: OverlayOwner? = null
    private var phase by mutableStateOf<OverlayPhase?>(null)
    private var hideJob: Job? = null

    fun show(next: OverlayPhase, anchor: Rect?, autoHideMillis: Long? = null) {
        hideJob?.cancel()
        ensureView(anchor)
        phase = next
        if (next is OverlayPhase.Success) view?.performHapticFeedback(
            if (Build.VERSION.SDK_INT >= 30) HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.KEYBOARD_TAP
        )
        if (next is OverlayPhase.Failure && Build.VERSION.SDK_INT >= 30) view?.performHapticFeedback(HapticFeedbackConstants.REJECT)
        if (autoHideMillis != null) hideJob = scope.launch {
            delay(autoHideMillis)
            hide()
        }
    }

    fun hide() {
        hideJob?.cancel()
        phase = null
        // Let the exit animation play, then remove the window.
        hideJob = scope.launch {
            delay(260)
            removeView()
        }
    }

    fun destroy() = removeView()

    private fun ensureView(anchor: Rect?) {
        val params = layoutParams(anchor)
        view?.let {
            runCatching { windowManager.updateViewLayout(it, params) }
            return
        }
        val o = OverlayOwner().also { it.start() }
        val v = ComposeView(service).apply {
            setViewTreeLifecycleOwner(o)
            setViewTreeSavedStateRegistryOwner(o)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                OverlayPill(
                    phase = phase,
                    onCancel = { onCancel?.invoke() },
                    onUndo = { onUndo?.invoke() },
                    onAction = { onAction?.invoke() },
                    onDismiss = { hide() },
                )
            }
        }
        runCatching { windowManager.addView(v, params) }.onSuccess {
            view = v
            owner = o
        }.onFailure { o.stop() }
    }

    private fun removeView() {
        view?.let { runCatching { windowManager.removeView(it) } }
        owner?.stop()
        view = null
        owner = null
    }

    private fun layoutParams(anchor: Rect?): WindowManager.LayoutParams {
        val metrics = service.resources.displayMetrics
        val density = metrics.density
        val pillHeight = (72 * density).toInt()          // pill + its shadow padding
        val statusBar = (32 * density).toInt()
        val gap = (4 * density).toInt()
        // The soft keyboard usually covers the lower ~40% of the screen.
        val visibleBottom = (metrics.heightPixels * 0.55f).toInt()
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            // Never cover the text being edited: above the field, else just below it,
            // else (a tall field filling the screen) under the status bar.
            y = when {
                anchor == null -> statusBar + gap
                anchor.top - pillHeight - gap > statusBar -> anchor.top - pillHeight - gap
                anchor.bottom + gap + pillHeight < visibleBottom -> anchor.bottom + gap
                else -> statusBar + gap
            }
            title = "TypeShift"
        }
    }
}

/** Minimal lifecycle + saved-state owner so Compose can run outside an Activity. */
private class OverlayOwner : LifecycleOwner, SavedStateRegistryOwner {
    private val registry = LifecycleRegistry(this)
    private val savedState = SavedStateRegistryController.create(this)
    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = savedState.savedStateRegistry

    fun start() {
        savedState.performRestore(null)
        registry.currentState = Lifecycle.State.RESUMED
    }

    fun stop() {
        registry.currentState = Lifecycle.State.DESTROYED
    }
}
