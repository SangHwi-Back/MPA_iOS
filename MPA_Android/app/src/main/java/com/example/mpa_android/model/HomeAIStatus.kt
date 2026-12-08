package com.example.mpa_android.model

/**
 * The connection layer on 오늘: what AI the cards can use (Part A 2, Part B 2). Comes from settings only.
 * Call results live in [com.example.mpa_android.viewmodel.HomeUiState.chatFailure].
 */
sealed interface HomeAIStatus {
    /** Settings have not reported the connection yet. Saved texts are shown, but nothing is asked for. */
    data object Unknown : HomeAIStatus
    data class Available(override val engine: AIEngine) : HomeAIStatus
    /** API key mode whose key was rejected. Cards show "내 API 키를 확인해 주세요". */
    data class KeyError(override val engine: AIEngine) : HomeAIStatus
    /** No on-device AI and no API key, or the model is still downloading ("일기 앱 모드"). */
    data class Unavailable(val reason: AIUnavailableReason) : HomeAIStatus

    val isAvailable: Boolean get() = this !is Unavailable

    /** No AI to use (3.12). Turning Gemini Nano off on purpose shows no warning (settings 2). */
    val showsUnavailableWarning: Boolean
        get() = this is Unavailable && reason != AIUnavailableReason.SWITCHED_OFF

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
