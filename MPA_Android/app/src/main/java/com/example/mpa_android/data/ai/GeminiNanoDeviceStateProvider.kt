// [NO AC] Spec: specs/settings/SCREEN_SPEC.md
package com.example.mpa_android.data.ai

import com.example.mpa_android.model.AIDeviceStateProvider
import com.example.mpa_android.model.AIUnavailableReason
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.prompt.GenerativeModel
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch

/**
 * Reports whether Gemini Nano can run on this device.
 * When the model can be downloaded but is not yet, starts the download once and reports "downloading".
 */
@Singleton
class GeminiNanoDeviceStateProvider @Inject constructor(
    private val model: GenerativeModel,
) : AIDeviceStateProvider {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Unknown until the first check, so the switch stays disabled rather than flashing on. */
    @Volatile private var last: AIUnavailableReason? = AIUnavailableReason.UNSUPPORTED

    @Volatile private var isDownloading = false

    override fun current(): AIUnavailableReason? = last

    override suspend fun refresh(): AIUnavailableReason? {
        val status = runCatching { model.checkStatus() }.getOrDefault(FeatureStatus.UNAVAILABLE)
        if (status == FeatureStatus.DOWNLOADABLE) startDownload()
        return when (status) {
            FeatureStatus.AVAILABLE -> null
            FeatureStatus.DOWNLOADABLE, FeatureStatus.DOWNLOADING -> AIUnavailableReason.DOWNLOADING
            else -> AIUnavailableReason.UNSUPPORTED
        }.also { last = it }
    }

    private fun startDownload() {
        if (isDownloading) return
        isDownloading = true
        scope.launch {
            model.download().catch { }.collect { }
            isDownloading = false
        }
    }
}
