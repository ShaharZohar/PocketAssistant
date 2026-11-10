package com.example.pocketassistant.service

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

/**
 * Thread-safe event bus bridging system notification actions and background components
 * to the active AssistantViewModel without tight coupling.
 */
object TaskStateHub {

    private val _cancelRequested = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val cancelRequested: SharedFlow<Unit> = _cancelRequested.asSharedFlow()

    fun requestCancel() {
        _cancelRequested.tryEmit(Unit)
    }
}

