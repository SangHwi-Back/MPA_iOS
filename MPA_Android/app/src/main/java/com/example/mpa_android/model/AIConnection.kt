package com.example.mpa_android.model

import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

enum class AIProvider(
    val displayName: String,
    val companyName: String,
    /** Accepted key starts. AI Studio issues "AQ." auth keys since mid-2026; older "AIza" keys still work. */
    val keyPrefixes: List<String>,
    val keyIssueUrl: String,
) {
    GEMINI("Gemini", "Google", listOf("AQ.", "AIza"), "https://aistudio.google.com/apikey"),
    OPENAI("OpenAI", "OpenAI", listOf("sk-"), "https://platform.openai.com/api-keys");

    /** Placeholder of the key field, e.g. "AQ. 또는 AIza로 시작하는 키". */
    val keyHint: String get() = keyPrefixes.joinToString(" 또는 ") + "로 시작하는 키"
}

enum class AIUnavailableReason(val message: String) {
    UNSUPPORTED("이 기기는 Gemini Nano를 지원하지 않아요. 내 API 키를 연결하면 조언·요약·원칙을 쓸 수 있어요."),
    TURNED_OFF("Gemini Nano가 꺼져 있어요. 내 API 키를 연결하면 조언·요약·원칙을 쓸 수 있어요."),
    DOWNLOADING("Gemini Nano를 내려받는 중이에요. 내 API 키를 연결하면 바로 조언·요약·원칙을 쓸 수 있어요."),

    /** Gemini Nano works, but the user turned the "기기 내장 AI 사용" switch off and has no key ("일기 앱 모드"). */
    SWITCHED_OFF("기기 내장 AI가 꺼져 있어요. 켜거나 내 API 키를 연결하면 조언·요약·원칙을 쓸 수 있어요."),
}

/** The switch row subtitle while Gemini Nano cannot be turned on (4.1a). Null when the switch works. */
val AIUnavailableReason.switchCaption: String?
    get() = when (this) {
        AIUnavailableReason.UNSUPPORTED -> "이 기기에서는 켤 수 없어요"
        AIUnavailableReason.TURNED_OFF -> "설정에서 Gemini Nano를 켜면 쓸 수 있어요"
        AIUnavailableReason.DOWNLOADING -> "준비되면 켤 수 있어요"
        AIUnavailableReason.SWITCHED_OFF -> null
    }

/** The AI that writes keywords and cards, named in the "AI를 바꿀까요?" dialog (4.5). */
sealed interface AIChoice {
    val displayName: String

    data object Device : AIChoice {
        override val displayName = "Gemini Nano"
    }

    data class Key(val provider: AIProvider) : AIChoice {
        override val displayName get() = "${provider.displayName} (내 API 키)"
    }
}

/** A switch to another AI waiting for the "AI를 바꿀까요?" dialog. */
data class AIChangeRequest(val change: Change, val from: AIChoice, val to: AIChoice) {
    sealed interface Change {
        data object TurnOnDevice : Change
        data object TurnOffDevice : Change

        /** A tested key of another provider. Saved only after [바꾸기]. */
        data class UseKey(val key: String, val connection: AIKeyConnection) : Change
    }

    val message: String
        get() = "${from.displayName}에서 ${to.displayName}로 바꿔요. 앞으로 쓰는 일기는 다른 AI가 키워드를 찾기 때문에 " +
            "지금까지와 다르게 추출될 수 있어요. 이미 쓴 일기의 키워드와 원칙은 바뀌지 않아요."
}

data class AIKeyConnection(
    val provider: AIProvider,
    val maskedKey: String,
    val lastTestedAtMillis: Long,
    val consentGrantedAtMillis: Long,
)

sealed interface AIConnectionState {
    data class NotConnected(val reason: AIUnavailableReason) : AIConnectionState
    data class DeviceAI(val hasStandbyKey: Boolean) : AIConnectionState
    data class Connected(val connection: AIKeyConnection) : AIConnectionState
    data class KeyError(val connection: AIKeyConnection) : AIConnectionState
}

/**
 * Everything the AI in use is decided from (settings 2). Owned by AIConnectionRepository;
 * settings, home, journal detail and the AI routing all read this one value.
 */
data class AIConnectionSnapshot(
    /** Null when the on-device AI can run. */
    val deviceUnavailable: AIUnavailableReason? = AIUnavailableReason.UNSUPPORTED,
    /** The "기기 내장 AI 사용" switch. Kept even while the on-device AI is unavailable. */
    val isOnDeviceEnabled: Boolean = false,
    /** The saved key's connection, used or on standby. */
    val keyConnection: AIKeyConnection? = null,
    /** The provider rejected the saved key. */
    val isKeyRejected: Boolean = false,
) {
    val isDeviceAIAvailable: Boolean get() = deviceUnavailable == null

    val isDeviceAIActive: Boolean get() = isDeviceAIAvailable && isOnDeviceEnabled

    /** The AI actually in use. */
    val aiConnection: AIConnectionState
        get() = when {
            isDeviceAIActive -> AIConnectionState.DeviceAI(hasStandbyKey = keyConnection != null)
            keyConnection != null ->
                if (isKeyRejected) AIConnectionState.KeyError(keyConnection) else AIConnectionState.Connected(keyConnection)
            else -> AIConnectionState.NotConnected(deviceUnavailable ?: AIUnavailableReason.SWITCHED_OFF)
        }

    /** AI text can be asked for: on-device AI in use or a key connected (a rejected key included). */
    val isAIAvailable: Boolean get() = aiConnection !is AIConnectionState.NotConnected
}

/** The key connection shown in the connection info section, if any. */
val AIConnectionState.keyConnection: AIKeyConnection?
    get() = when (this) {
        is AIConnectionState.Connected -> connection
        is AIConnectionState.KeyError -> connection
        is AIConnectionState.NotConnected, is AIConnectionState.DeviceAI -> null
    }

data class AIConsentRecord(
    val provider: AIProvider,
    val grantedAtMillis: Long,
)

enum class AIKeyTestFailure(val message: String) {
    INVALID_KEY("키가 올바르지 않아요"),
    OFFLINE("인터넷 연결을 확인해 주세요"),
    /** Server error. A 429 is not a failure: the key was accepted (settings 4.2). */
    FAILED("연결하지 못했어요. 잠시 후 다시 시도해 주세요"),
}

fun interface AIKeyTester {
    /** Returns null when the key works. */
    suspend fun test(key: String, provider: AIProvider): AIKeyTestFailure?
}

/** Always succeeds after a short delay. Replace with a real provider request. */
class StubAIKeyTester : AIKeyTester {
    override suspend fun test(key: String, provider: AIProvider): AIKeyTestFailure? {
        delay(1_000.milliseconds)
        return null
    }
}

/** Whether Gemini Nano can run. Null means it can; otherwise the reason it cannot. */
fun interface AIDeviceStateProvider {
    /** The last known answer, for the first frame. */
    fun current(): AIUnavailableReason?

    /** Asks the device again. Providers that can only answer asynchronously override this. */
    suspend fun refresh(): AIUnavailableReason? = current()
}
