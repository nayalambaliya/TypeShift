package com.nayal.aikeyboard.engine

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** What the service is doing right now, observed by the app UI. */
data class EngineSnapshot(
    val serviceConnected: Boolean = false,
    val workingTitle: String? = null,
)

class EngineStateHolder {
    private val _state = MutableStateFlow(EngineSnapshot())
    val state: StateFlow<EngineSnapshot> = _state.asStateFlow()

    fun update(transform: (EngineSnapshot) -> EngineSnapshot) = _state.update(transform)
}
