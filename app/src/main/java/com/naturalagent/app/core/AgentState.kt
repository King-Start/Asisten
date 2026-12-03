package com.naturalagent.app.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Hasil satu kali pembacaan layar. Tidak pernah disimpan permanen. */
data class ScreenSnapshot(
    val summary: String,
    val tree: String,
    val capturedAt: Long = System.currentTimeMillis()
)

/**
 * Status global aplikasi, diamati oleh UI.
 * Transien (hierarki layar, status perangkat) tidak pernah dipersisten.
 */
object AgentState {

    private val _serviceConnected = MutableStateFlow(false)
    val serviceConnected: StateFlow<Boolean> = _serviceConnected.asStateFlow()

    private val _lastSnapshot = MutableStateFlow<ScreenSnapshot?>(null)
    val lastSnapshot: StateFlow<ScreenSnapshot?> = _lastSnapshot.asStateFlow()

    private val _log = MutableStateFlow<List<String>>(emptyList())
    val log: StateFlow<List<String>> = _log.asStateFlow()

    private val _serverRunning = MutableStateFlow(false)
    val serverRunning: StateFlow<Boolean> = _serverRunning.asStateFlow()

    private val _serverEndpoint = MutableStateFlow<String?>(null)
    val serverEndpoint: StateFlow<String?> = _serverEndpoint.asStateFlow()

    private val _serverError = MutableStateFlow<String?>(null)
    val serverError: StateFlow<String?> = _serverError.asStateFlow()

    fun setServiceConnected(value: Boolean) {
        _serviceConnected.value = value
    }

    fun publishSnapshot(snapshot: ScreenSnapshot) {
        _lastSnapshot.value = snapshot
    }

    fun addLog(line: String) {
        _log.update { (it + line).takeLast(50) }
        AppLog.log("state", line)
    }

    fun setServerRunning(endpoint: String) {
        _serverEndpoint.value = endpoint
        _serverError.value = null
        _serverRunning.value = true
    }

    fun setServerFailed(message: String) {
        _serverRunning.value = false
        _serverEndpoint.value = null
        _serverError.value = message
    }

    /** Server berhenti; pesan error terakhir (jika ada) dipertahankan. */
    fun markServerStopped() {
        _serverRunning.value = false
        _serverEndpoint.value = null
    }

    fun clearServerError() {
        _serverError.value = null
    }
}
