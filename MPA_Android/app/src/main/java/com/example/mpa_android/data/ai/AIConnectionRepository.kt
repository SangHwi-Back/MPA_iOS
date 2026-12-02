// [NO AC] Spec: specs/settings/SCREEN_SPEC.md
package com.example.mpa_android.data.ai

import com.example.mpa_android.model.AIConnectionSnapshot
import com.example.mpa_android.model.AIConnectionState
import com.example.mpa_android.model.AIDeviceStateProvider
import com.example.mpa_android.model.AIKeyConnection
import com.example.mpa_android.model.AIUnavailableReason
import com.example.mpa_android.model.engine
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient

/**
 * The one place the AI connection lives (settings 4, "AI 상태는 두 층이다": the connection layer).
 * Settings changes it, everything else reads [state]. Call results never live here,
 * except a rejected key reported through [AIKeyRejections].
 */
@Singleton
class AIConnectionRepository @Inject constructor(
    private val deviceState: AIDeviceStateProvider,
    private val keyStore: AIKeyStore,
    private val onDevice: OnDeviceAIPreferences,
    private val client: OkHttpClient,
    rejections: AIKeyRejections,
) : AIRouteProvider {

    private val restored: StoredAIKey? = keyStore.load()

    /** The connected key itself. Never exposed in [state]. */
    var connectedKey: String? = restored?.key
        private set

    private val _state = MutableStateFlow(
        AIConnectionSnapshot(
            deviceUnavailable = deviceState.current(),
            isOnDeviceEnabled = onDevice.isEnabled,
            keyConnection = restored?.connection,
        ),
    )
    val state: StateFlow<AIConnectionSnapshot> = _state.asStateFlow()

    init {
        // Unconfined: the work is only a thread-safe state update, so it runs right where the rejection is reported.
        CoroutineScope(SupervisorJob() + Dispatchers.Unconfined).launch {
            rejections.events.collect { markKeyRejected() }
        }
    }

    /** Asks the device again. The first launch's default waits here while the model downloads (2). */
    suspend fun refreshDeviceState() {
        val reason = deviceState.refresh()
        _state.update { it.copy(deviceUnavailable = reason) }
        applyOnDeviceDefault()
    }

    /** First launch: on when the on-device AI can run, off when it cannot, and on as soon as a download finishes (2). */
    private fun applyOnDeviceDefault() {
        if (onDevice.isDefaultApplied) return
        val reason = _state.value.deviceUnavailable
        if (reason == AIUnavailableReason.DOWNLOADING) return
        setOnDeviceEnabled(reason == null)
        onDevice.isDefaultApplied = true
    }

    fun setOnDeviceEnabled(enabled: Boolean) {
        onDevice.isEnabled = enabled
        _state.update { it.copy(isOnDeviceEnabled = enabled) }
    }

    /** Saves a tested key and clears a past rejection. A failed save still connects for this launch. */
    fun saveConnection(key: String, connection: AIKeyConnection) {
        try {
            keyStore.save(StoredAIKey(key, connection))
        } catch (e: Exception) {
            // Never log the key.
        }
        connectedKey = key
        _state.update { it.copy(keyConnection = connection, isKeyRejected = false) }
    }

    /** Only a key in use can be rejected. */
    fun markKeyRejected() {
        if (_state.value.aiConnection !is AIConnectionState.Connected) return
        _state.update { it.copy(isKeyRejected = true) }
    }

    fun disconnect() {
        keyStore.delete()
        connectedKey = null
        _state.update { it.copy(keyConnection = null, isKeyRejected = false) }
    }

    /**
     * A key in keyError still routes to the provider, so a card that is opened again can find out the key works now.
     * While the on-device AI is in use, a saved key waits unused (settings 2).
     */
    override fun current(): AIRoute {
        val snapshot = _state.value
        if (snapshot.isDeviceAIActive) return AIRoute.Device
        val connection = snapshot.keyConnection ?: return AIRoute.Device
        val key = connectedKey ?: return AIRoute.Device
        return AIRoute.ApiKey(connection.provider.chatClient(key, client), connection.provider.engine)
    }
}
