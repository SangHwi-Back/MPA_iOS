package com.example.mpa_android.model

import com.example.mpa_android.data.ai.AIChatException

/** What the AI cards on 오늘 can do right now (Part A 2, Part B 2). */
sealed interface HomeAIStatus {
    data class Available(override val engine: AIEngine) : HomeAIStatus
    /** API key mode whose key was rejected. Cards show "내 API 키를 확인해 주세요". */
    data class KeyError(override val engine: AIEngine) : HomeAIStatus
    /** No on-device AI and no API key, or the model is still downloading ("일기 앱 모드"). */
    data class Unavailable(val reason: AIUnavailableReason) : HomeAIStatus
    /**
     * The last AI call on 오늘 failed (a call result, 3.12). Not saved. The cards keep working;
     * the warning button shows why. Cleared by the next success or a connection change.
     */
    data class ChatFailed(val reason: AIChatException.Reason, override val engine: AIEngine) : HomeAIStatus

    val isAvailable: Boolean get() = this !is Unavailable

    /**
     * The warning button is for AI the user cannot use, or a failed call (3.12).
     * Turning Gemini Nano off on purpose shows none (settings 2).
     */
    val showsWarning: Boolean
        get() = this is ChatFailed || this is Unavailable && reason != AIUnavailableReason.SWITCHED_OFF

    val engine: AIEngine? get() = null

    companion object {
        fun from(connection: AIConnectionState, deviceEngine: AIEngine = AIEngine.GEMINI_NANO): HomeAIStatus =
            when (connection) {
                is AIConnectionState.NotConnected -> Unavailable(connection.reason)
                is AIConnectionState.DeviceAI -> Available(deviceEngine)
                is AIConnectionState.Connected -> Available(connection.connection.provider.engine)
                is AIConnectionState.KeyError -> KeyError(connection.connection.provider.engine)
            }
    }
}
