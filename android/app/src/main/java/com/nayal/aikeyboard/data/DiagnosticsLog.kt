package com.nayal.aikeyboard.data

import android.util.Log
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

/** In-app engine log (Settings › Diagnostics). Events and timings only — never typed text or keys. */
class DiagnosticsLog {
    enum class Level { Info, Warning, Error }

    @Immutable
    data class Entry(val id: String = UUID.randomUUID().toString(), val timestamp: Long = System.currentTimeMillis(), val level: Level, val message: String)

    private val _entries = MutableStateFlow<List<Entry>>(emptyList())
    val entries: StateFlow<List<Entry>> = _entries.asStateFlow()

    fun info(message: String) = append(Level.Info, message)
    fun warning(message: String) = append(Level.Warning, message)
    fun error(message: String) = append(Level.Error, message)
    fun clear() { _entries.value = emptyList() }

    fun exportText(): String {
        val f = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US)
        return _entries.value.joinToString("\n") { "${f.format(java.util.Date(it.timestamp))} [${it.level}] ${it.message}" }
    }

    private fun append(level: Level, message: String) {
        when (level) {
            Level.Info -> Log.i(TAG, message)
            Level.Warning -> Log.w(TAG, message)
            Level.Error -> Log.e(TAG, message)
        }
        _entries.update { (it + Entry(level = level, message = message)).takeLast(CAPACITY) }
    }

    private companion object {
        const val TAG = "TypeShift"
        const val CAPACITY = 400
    }
}
