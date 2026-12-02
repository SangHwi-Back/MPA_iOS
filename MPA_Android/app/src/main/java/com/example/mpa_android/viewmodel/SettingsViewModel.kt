// [NO AC] Spec: specs/settings/SCREEN_SPEC.md
package com.example.mpa_android.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.mpa_android.data.ai.AIKeyRejections
import com.example.mpa_android.data.ai.AIKeyStore
import com.example.mpa_android.data.ai.InMemoryOnDeviceAIPreferences
import com.example.mpa_android.data.ai.OnDeviceAIPreferences
import com.example.mpa_android.data.ai.StoredAIKey
import com.example.mpa_android.model.AIChangeRequest
import com.example.mpa_android.model.AIChoice
import com.example.mpa_android.model.AIConnectionState
import com.example.mpa_android.model.AIConsentRecord
import com.example.mpa_android.model.AIDeviceStateProvider
import com.example.mpa_android.model.AIKeyConnection
import com.example.mpa_android.model.AIKeyTestFailure
import com.example.mpa_android.model.AIKeyTester
import com.example.mpa_android.model.AIProvider
import com.example.mpa_android.model.AIUnavailableReason
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    /** Null when Gemini Nano can run. */
    val deviceUnavailable: AIUnavailableReason? = AIUnavailableReason.UNSUPPORTED,
    /** The "기기 내장 AI 사용" switch. Kept even while Gemini Nano is unavailable (2). */
    val isOnDeviceEnabled: Boolean = false,
    /** The saved key's connection, used or on standby. */
    val keyConnection: AIKeyConnection? = null,
    /** The provider rejected the saved key (expired or over quota). */
    val isKeyRejected: Boolean = false,
    /** Shown as the "AI를 바꿀까요?" dialog while non-null. */
    val pendingAIChange: AIChangeRequest? = null,
    val isTurnOffDeviceConfirmPresented: Boolean = false,
    val selectedProvider: AIProvider = AIProvider.GEMINI,
    val apiKeyInput: String = "",
    val isEditingKey: Boolean = false,
    val isConsentPresented: Boolean = false,
    val isDisconnectConfirmPresented: Boolean = false,
    val isTesting: Boolean = false,
    val isRetesting: Boolean = false,
    val testFailure: AIKeyTestFailure? = null,
    val consent: AIConsentRecord? = null,
    val biometricLockEnabled: Boolean = true,
    val dailyReminderEnabled: Boolean = true,
    /** 0..23. */
    val dailyReminderHour: Int = 21,
    val dailyReminderMinute: Int = 30,
    val isDailyReminderDialogPresented: Boolean = false,
    val isExportDialogPresented: Boolean = false,
    val appVersion: String = "1.0.0",
) {
    /** "오후 9:30", or "꺼짐" when the reminder is off. */
    val dailyReminderTime: String
        get() = if (dailyReminderEnabled) reminderTimeText(dailyReminderHour, dailyReminderMinute) else "꺼짐"

    val trimmedKey: String get() = apiKeyInput.trim()

    val hasKeyFormatError: Boolean
        get() = trimmedKey.isNotEmpty() && selectedProvider.keyPrefixes.none { trimmedKey.startsWith(it) }

    val canTestConnection: Boolean
        get() = trimmedKey.isNotEmpty() && !hasKeyFormatError && !isTesting && !isKeyInputLocked

    val showsKeyInput: Boolean get() = keyConnection == null || isEditingKey

    val isDeviceAIAvailable: Boolean get() = deviceUnavailable == null

    val isDeviceAIActive: Boolean get() = isDeviceAIAvailable && isOnDeviceEnabled

    /** Gemini Nano on with a saved key: the key is kept but not used (4.1b, 4.4 "대기 중"). */
    val isKeyOnStandby: Boolean get() = isDeviceAIActive && keyConnection != null

    /** Gemini Nano is in use, so a key cannot be entered until the switch is off (4.4). */
    val isKeyInputLocked: Boolean get() = isDeviceAIActive

    /** The AI actually in use, derived from the device, the switch and the saved key (2). */
    val aiConnection: AIConnectionState
        get() = when {
            isDeviceAIActive -> AIConnectionState.DeviceAI(hasStandbyKey = keyConnection != null)
            keyConnection != null ->
                if (isKeyRejected) AIConnectionState.KeyError(keyConnection) else AIConnectionState.Connected(keyConnection)
            else -> AIConnectionState.NotConnected(deviceUnavailable ?: AIUnavailableReason.SWITCHED_OFF)
        }

    val activeChoice: AIChoice?
        get() = when {
            isDeviceAIActive -> AIChoice.Device
            keyConnection != null -> AIChoice.Key(keyConnection.provider)
            else -> null
        }
}

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val keyTester: AIKeyTester,
    private val deviceState: AIDeviceStateProvider,
    private val keyStore: AIKeyStore,
    private val keyRejections: AIKeyRejections = AIKeyRejections(),
    private val onDevice: OnDeviceAIPreferences = InMemoryOnDeviceAIPreferences(),
) : ViewModel() {

    internal var now: () -> Long = System::currentTimeMillis

    private val restored: StoredAIKey? = keyStore.load()

    private val _uiState = MutableStateFlow(
        SettingsUiState(
            deviceUnavailable = deviceState.current(),
            isOnDeviceEnabled = onDevice.isEnabled,
            keyConnection = restored?.connection,
            consent = restored?.let { AIConsentRecord(it.connection.provider, it.connection.consentGrantedAtMillis) },
        ),
    )
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    private var connectedKey: String? = restored?.key

    init {
        viewModelScope.launch {
            keyRejections.events.collect { markKeyRejected() }
        }
        refreshDeviceState()
    }

    /** Gemini Nano answers asynchronously, so the first frame uses the last known state. */
    fun refreshDeviceState() {
        viewModelScope.launch {
            val reason = deviceState.refresh()
            _uiState.update { it.copy(deviceUnavailable = reason) }
            applyOnDeviceDefault()
        }
    }

    /** First launch: on when Gemini Nano can run, off when it cannot, and on as soon as a download finishes (2). */
    private fun applyOnDeviceDefault() {
        if (onDevice.isDefaultApplied) return
        val reason = _uiState.value.deviceUnavailable
        if (reason == AIUnavailableReason.DOWNLOADING) return
        setOnDeviceEnabled(reason == null)
        onDevice.isDefaultApplied = true
    }

    private fun setOnDeviceEnabled(enabled: Boolean) {
        onDevice.isEnabled = enabled
        _uiState.update { it.copy(isOnDeviceEnabled = enabled) }
    }

    // ---- Device AI switch (4.1a, 4.5) ----

    /** The switch asks first whenever the AI in use would change. */
    fun requestOnDeviceEnabled(enabled: Boolean) {
        val state = _uiState.value
        if (!state.isDeviceAIAvailable || enabled == state.isOnDeviceEnabled) return
        val connection = state.keyConnection
        when {
            connection != null -> {
                val key = AIChoice.Key(connection.provider)
                val request = if (enabled) {
                    AIChangeRequest(AIChangeRequest.Change.TurnOnDevice, key, AIChoice.Device)
                } else {
                    AIChangeRequest(AIChangeRequest.Change.TurnOffDevice, AIChoice.Device, key)
                }
                _uiState.update { it.copy(pendingAIChange = request) }
            }
            enabled -> setOnDeviceEnabled(true)
            else -> _uiState.update { it.copy(isTurnOffDeviceConfirmPresented = true) }
        }
    }

    /** "끄기" on "기기 내장 AI를 끌까요?": diary-only mode. */
    fun confirmTurnOffDevice() {
        _uiState.update { it.copy(isTurnOffDeviceConfirmPresented = false) }
        setOnDeviceEnabled(false)
    }

    fun dismissTurnOffDevice() {
        _uiState.update { it.copy(isTurnOffDeviceConfirmPresented = false) }
    }

    /** [바꾸기] on "AI를 바꿀까요?". */
    fun confirmAIChange() {
        val request = _uiState.value.pendingAIChange ?: return
        _uiState.update { it.copy(pendingAIChange = null) }
        when (val change = request.change) {
            AIChangeRequest.Change.TurnOnDevice -> setOnDeviceEnabled(true)
            AIChangeRequest.Change.TurnOffDevice -> setOnDeviceEnabled(false)
            is AIChangeRequest.Change.UseKey -> saveConnection(change.key, change.connection)
        }
    }

    /** [취소], scrim or back: the switch stays and a new key is not saved. */
    fun cancelAIChange() {
        _uiState.update { it.copy(pendingAIChange = null) }
    }

    fun markKeyRejected() {
        if (_uiState.value.aiConnection !is AIConnectionState.Connected) return
        _uiState.update { it.copy(isKeyRejected = true) }
    }

    fun selectProvider(provider: AIProvider) {
        if (_uiState.value.selectedProvider == provider) return
        _uiState.update { it.copy(selectedProvider = provider, apiKeyInput = "", testFailure = null) }
    }

    fun updateApiKey(key: String) {
        _uiState.update { it.copy(apiKeyInput = key, testFailure = null) }
    }

    /** Asks for consent first unless it was already given for the selected provider. */
    fun startConnectionTest() {
        val state = _uiState.value
        if (!state.canTestConnection) return
        if (state.consent?.provider == state.selectedProvider) {
            runKeyTest()
        } else {
            _uiState.update { it.copy(isConsentPresented = true) }
        }
    }

    fun agreeToConsent() {
        _uiState.update {
            it.copy(
                consent = AIConsentRecord(it.selectedProvider, now()),
                isConsentPresented = false,
            )
        }
        runKeyTest()
    }

    fun cancelConsent() {
        _uiState.update { it.copy(isConsentPresented = false) }
    }

    fun beginKeyChange() {
        _uiState.update {
            it.copy(
                selectedProvider = it.keyConnection?.provider ?: it.selectedProvider,
                apiKeyInput = "",
                isEditingKey = true,
                testFailure = null,
            )
        }
    }

    fun cancelKeyChange() {
        _uiState.update { it.copy(apiKeyInput = "", isEditingKey = false, testFailure = null) }
    }

    fun retestConnection() {
        val state = _uiState.value
        val connection = state.keyConnection ?: return
        val key = connectedKey ?: return
        if (state.isRetesting) return

        _uiState.update { it.copy(isRetesting = true, testFailure = null) }
        viewModelScope.launch {
            val failure = keyTester.test(key, connection.provider)
            val tested = connection.copy(lastTestedAtMillis = now())
            if (failure == null) saveKey(StoredAIKey(key, tested))
            _uiState.update {
                when (failure) {
                    null -> it.copy(isRetesting = false, keyConnection = tested, isKeyRejected = false)
                    AIKeyTestFailure.OFFLINE -> it.copy(isRetesting = false, testFailure = failure)
                    AIKeyTestFailure.INVALID_KEY, AIKeyTestFailure.QUOTA_EXCEEDED -> it.copy(
                        isRetesting = false,
                        isKeyRejected = true,
                    )
                }
            }
        }
    }

    fun requestDisconnect() {
        _uiState.update { it.copy(isDisconnectConfirmPresented = true) }
    }

    fun dismissDisconnect() {
        _uiState.update { it.copy(isDisconnectConfirmPresented = false) }
    }

    fun disconnect() {
        keyStore.delete()
        connectedKey = null
        _uiState.update {
            it.copy(
                keyConnection = null,
                isKeyRejected = false,
                consent = null,
                apiKeyInput = "",
                isEditingKey = false,
                isDisconnectConfirmPresented = false,
                testFailure = null,
            )
        }
        refreshDeviceState()
    }

    fun setBiometricLock(enabled: Boolean) {
        _uiState.update { it.copy(biometricLockEnabled = enabled) }
    }

    private fun runKeyTest() {
        val state = _uiState.value
        val key = state.trimmedKey
        val provider = state.selectedProvider
        val grantedAt = state.consent?.grantedAtMillis ?: return

        _uiState.update { it.copy(isTesting = true, testFailure = null) }
        viewModelScope.launch {
            val failure = keyTester.test(key, provider)
            if (failure != null) {
                _uiState.update { it.copy(isTesting = false, testFailure = failure) }
                return@launch
            }
            val connection = AIKeyConnection(provider, maskedKey(key), now(), grantedAt)
            _uiState.update { it.copy(isTesting = false) }
            // Another provider's key changes the AI in use, so it waits for the dialog (4.5).
            val current = _uiState.value.activeChoice
            if (current != null && current != AIChoice.Key(provider)) {
                val request = AIChangeRequest(AIChangeRequest.Change.UseKey(key, connection), current, AIChoice.Key(provider))
                _uiState.update { it.copy(pendingAIChange = request) }
                return@launch
            }
            saveConnection(key, connection)
        }
    }

    private fun saveConnection(key: String, connection: AIKeyConnection) {
        saveKey(StoredAIKey(key, connection))
        connectedKey = key
        _uiState.update {
            it.copy(
                keyConnection = connection,
                isKeyRejected = false,
                consent = AIConsentRecord(connection.provider, connection.consentGrantedAtMillis),
                apiKeyInput = "",
                isEditingKey = false,
            )
        }
    }

    /** A failed save still connects for this launch. */
    private fun saveKey(stored: StoredAIKey) {
        try {
            keyStore.save(stored)
        } catch (e: Exception) {
            // Never log the key.
        }
    }

    companion object {
        fun maskedKey(key: String): String =
            if (key.length <= 7) "••••••" else "${key.take(4)}••••••${key.takeLast(3)}"
    }

    // ---- Daily reminder ----

    fun presentDailyReminder(isPresented: Boolean) {
        _uiState.update { it.copy(isDailyReminderDialogPresented = isPresented) }
    }

    /** Applies the dialog's choice. The screen asks for notification permission when it is turned on. */
    fun updateDailyReminder(enabled: Boolean, hour: Int, minute: Int) {
        _uiState.update {
            it.copy(
                dailyReminderEnabled = enabled,
                dailyReminderHour = hour,
                dailyReminderMinute = minute,
                isDailyReminderDialogPresented = false,
            )
        }
    }

    // ---- Export ----

    fun presentExport(isPresented: Boolean) {
        _uiState.update { it.copy(isExportDialogPresented = isPresented) }
    }
}

fun reminderTimeText(hour: Int, minute: Int): String {
    val period = if (hour < 12) "오전" else "오후"
    val hour12 = if (hour % 12 == 0) 12 else hour % 12
    return "$period $hour12:${"%02d".format(minute)}"
}
