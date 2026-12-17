package com.nayal.aikeyboard.engine

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Rect
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import com.nayal.aikeyboard.AppContainer
import com.nayal.aikeyboard.MainActivity
import com.nayal.aikeyboard.domain.ActivityItem
import com.nayal.aikeyboard.domain.TransformRequest
import com.nayal.aikeyboard.domain.TriggerAction
import com.nayal.aikeyboard.domain.TriggerMatch
import com.nayal.aikeyboard.service.ProviderError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Detection → AI request → replacement for the accessibility service.
 * Runs on the main thread; network work is suspended off it by [com.nayal.aikeyboard.service.ProviderClient].
 */
class TransformEngine(
    private val service: AccessibilityService,
    private val app: AppContainer,
    private val scope: CoroutineScope,
) {
    private val overlay = OverlayController(service, scope)
    private val replacer = TextReplacer(service, app.log)
    private var pendingCheck: Job? = null
    private var current: Job? = null
    private var undo: UndoRecord? = null
    /** Text we just wrote — its own TEXT_CHANGED event must not re-trigger. */
    private var ignoreText: String? = null

    private data class UndoRecord(val packageName: String, val viewId: String?, val body: String, val result: String)

    init {
        overlay.onCancel = { cancel() }
        overlay.onUndo = { undoLast() }
        overlay.onAction = { openApp() }
    }

    fun onEvent(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == service.packageName) return               // the app's own playground handles itself
        val settings = app.settings.state.value
        if (!settings.engineEnabled || current?.isActive == true) return
        val node = event.source ?: return
        if (node.isPassword) return
        val text = node.text?.toString() ?: return
        if (text == ignoreText) return
        // Cheap pre-check before doing any work: the last token must contain a "?".
        val trimmed = text.trimEnd()
        val lastSpace = trimmed.indexOfLast { it.isWhitespace() }
        if (trimmed.indexOf('?', startIndex = lastSpace + 1) < 0) return

        pendingCheck?.cancel()
        val parser = app.commands.parser
        val match = parser.match(text, settings.triggerScope)
        // If a longer trigger could still be typed (?fix → ?fixall), wait for a pause first.
        val wait = when {
            match == null && parser.endsWithPartialTrigger(text) -> return
            match == null -> return
            isAmbiguous(text) -> AMBIGUOUS_DELAY
            else -> SETTLE_DELAY
        }
        pendingCheck = scope.launch {
            delay(wait)
            if (!node.refresh()) return@launch
            val latest = node.text?.toString() ?: return@launch
            val confirmed = app.commands.parser.match(latest, app.settings.state.value.triggerScope) ?: return@launch
            handle(confirmed, node, pkg, latest)
        }
    }

    private fun isAmbiguous(text: String): Boolean {
        val token = text.trimEnd().substringAfterLast('?', "").lowercase()
        val trigger = "?$token"
        return app.commands.all.any { it.trigger != trigger && it.trigger.startsWith(trigger) }
    }

    private fun handle(match: TriggerMatch, node: AccessibilityNodeInfo, pkg: String, text: String) {
        val anchor = Rect().also { node.getBoundsInScreen(it) }
        when (val action = match.action) {
            is TriggerAction.Undo -> performTypedUndo(match, node, pkg, text, anchor)
            is TriggerAction.Transform -> run(action.request, match, node, pkg, anchor)
        }
    }

    private fun run(request: TransformRequest, match: TriggerMatch, node: AccessibilityNodeInfo, pkg: String, anchor: Rect) {
        val config = app.settings.activeConfig
        config.missingRequirement?.let {
            notify(OverlayPhase.Failure(it, actionTitle = "Set up"), anchor, autoHideMillis = 5000)
            app.log.warning("Provider not ready: $it")
            return
        }
        notify(OverlayPhase.Working(request.title), anchor)
        app.engineState.update { it.copy(workingTitle = request.title) }
        app.log.info("${request.title}: ${match.body.length} chars in $pkg")
        val started = System.nanoTime()
        val label = appLabel(pkg)

        current = scope.launch {
            try {
                val result = app.transformService.run(request, match.body, config)
                val ms = (System.nanoTime() - started) / 1_000_000
                val target = ReplaceTarget(node, match.replaceStart, match.replaceEnd, match.replacedText)
                ignoreText = null
                when (val outcome = replacer.replace(target, result)) {
                    is ReplaceOutcome.Replaced -> {
                        ignoreText = outcome.newText
                        undo = UndoRecord(pkg, node.viewIdResourceName, match.body, result)
                        app.log.info("Replaced via ${outcome.method} in $ms ms")
                        notify(OverlayPhase.Success(request.title, canUndo = true), anchor, autoHideMillis = 2600)
                    }
                    ReplaceOutcome.Stale, ReplaceOutcome.Failed -> {
                        replacer.copyToClipboard(result)
                        val msg = if (outcome == ReplaceOutcome.Stale) "Text changed — result copied" else "Couldn't edit this field — result copied"
                        notify(OverlayPhase.Info(msg), anchor, autoHideMillis = 3500)
                    }
                }
                app.activity.add(ActivityItem(
                    commandId = request.commandId, commandTitle = request.title, appLabel = label,
                    source = ActivityItem.Source.Typed, original = match.body, result = result, durationMs = ms,
                ))
            } catch (e: CancellationException) {
                overlay.hide()
                app.log.info("Cancelled")
                throw e
            } catch (e: Exception) {
                val message = (e as? ProviderError)?.message ?: "Something went wrong"
                app.log.error("${request.title} failed: ${(e as? ProviderError)?.short ?: e.javaClass.simpleName}")
                notify(
                    OverlayPhase.Failure(message, actionTitle = if (e is ProviderError.Unauthorized || e is ProviderError.NotConfigured) "Fix" else null),
                    anchor, autoHideMillis = 5000,
                )
                app.activity.add(ActivityItem(
                    commandId = request.commandId, commandTitle = request.title, appLabel = label,
                    source = ActivityItem.Source.Typed, original = match.body, result = null,
                    errorMessage = (e as? ProviderError)?.short ?: "Error",
                ))
            } finally {
                app.engineState.update { it.copy(workingTitle = null) }
            }
        }
    }

    private fun performTypedUndo(match: TriggerMatch, node: AccessibilityNodeInfo, pkg: String, text: String, anchor: Rect) {
        val record = undo
        val before = text.substring(0, match.replaceStart).trimEnd()
        if (record == null || record.packageName != pkg || !before.endsWith(record.result)) {
            notify(OverlayPhase.Info("Nothing to undo here"), anchor, autoHideMillis = 2000)
            return
        }
        val start = before.length - record.result.length
        val target = ReplaceTarget(node, start, text.length, text.substring(start))
        current = scope.launch {
            val outcome = replacer.replace(target, record.body)
            if (outcome is ReplaceOutcome.Replaced) {
                ignoreText = outcome.newText
                undo = null
                notify(OverlayPhase.Info("Restored original"), anchor, autoHideMillis = 1800)
            }
        }
    }

    /** From the overlay's Undo button, right after a replacement. */
    private fun undoLast() {
        val record = undo ?: return
        val root = service.rootInActiveWindow ?: return
        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return
        val text = focused.text?.toString() ?: return
        val idx = text.lastIndexOf(record.result)
        if (idx < 0) return
        current = scope.launch {
            val outcome = replacer.replace(ReplaceTarget(focused, idx, idx + record.result.length, record.result), record.body)
            if (outcome is ReplaceOutcome.Replaced) {
                ignoreText = outcome.newText
                undo = null
                notify(OverlayPhase.Info("Restored original"), null, autoHideMillis = 1800)
            }
        }
    }

    /**
     * The pill when it's switched on in Settings. Otherwise progress and success stay silent and
     * only messages the user must see (errors, "result copied", undo) fall back to a toast.
     */
    private fun notify(phase: OverlayPhase, anchor: Rect?, autoHideMillis: Long? = null) {
        if (app.settings.state.value.overlayEnabled) {
            overlay.show(phase, anchor, autoHideMillis)
            return
        }
        overlay.hide()
        val message = when (phase) {
            is OverlayPhase.Failure -> phase.message
            is OverlayPhase.Info -> phase.message
            is OverlayPhase.Working, is OverlayPhase.Success -> return
        }
        Toast.makeText(service, message, Toast.LENGTH_SHORT).show()
    }

    fun cancel() {
        pendingCheck?.cancel()
        current?.cancel()
    }

    fun destroy() {
        cancel()
        overlay.destroy()
    }

    private fun openApp() {
        overlay.hide()
        service.startActivity(Intent(service, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    @Suppress("DEPRECATION")
    private fun appLabel(pkg: String): String? = runCatching {
        val pm = service.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    }.getOrNull()

    private companion object {
        const val SETTLE_DELAY = 120L
        const val AMBIGUOUS_DELAY = 650L
    }
}
