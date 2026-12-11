package app.flyrecorder.data.scan

import android.util.Log
import com.google.mlkit.genai.common.DownloadStatus
import com.google.mlkit.genai.common.FeatureStatus
import com.google.mlkit.genai.common.GenAiException
import com.google.mlkit.genai.prompt.Generation
import com.google.mlkit.genai.prompt.GenerativeModel
import com.google.mlkit.genai.prompt.SystemInstruction
import com.google.mlkit.genai.prompt.TextPart
import com.google.mlkit.genai.prompt.generateContentRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/** What the phone's on-device model can do right now. */
sealed interface OnDeviceModelStatus {
    data object Checking : OnDeviceModelStatus
    /** No AICore / Gemini Nano on this phone (or an unlocked bootloader). */
    data object Unsupported : OnDeviceModelStatus
    data object Downloadable : OnDeviceModelStatus
    /** [bytes] downloaded so far; 0 until the first progress report. */
    data class Downloading(val bytes: Long = 0) : OnDeviceModelStatus
    /** [modelName] is the base model, e.g. "nano-v4"; empty if the phone doesn't say. */
    data class Ready(val modelName: String) : OnDeviceModelStatus
}

/**
 * Gemini Nano through the ML Kit GenAI Prompt API (AICore). Used only in the foreground, only to
 * turn OCR text into flight fields; any failure returns null and the scan keeps the rule result.
 * Nothing leaves the phone, and the OCR text is never logged.
 */
class OnDeviceModel(private val clock: Clock) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val model: GenerativeModel by lazy { Generation.getClient() }

    private val _status = MutableStateFlow<OnDeviceModelStatus>(OnDeviceModelStatus.Checking)
    val status: StateFlow<OnDeviceModelStatus> = _status.asStateFlow()

    private var downloadJob: Job? = null

    /** After a quota error, AICore is left alone until this time. */
    @Volatile private var pausedUntil: Instant = Instant.MIN

    /** Asks AICore again. Cheap; called when Settings or the scanner shows up. */
    suspend fun refresh(): OnDeviceModelStatus {
        if (downloadJob?.isActive == true) return _status.value
        val next = try {
            when (model.checkStatus()) {
                FeatureStatus.AVAILABLE -> OnDeviceModelStatus.Ready(runCatching { model.getBaseModelName() }.getOrDefault(""))
                FeatureStatus.DOWNLOADABLE -> OnDeviceModelStatus.Downloadable
                FeatureStatus.DOWNLOADING -> OnDeviceModelStatus.Downloading()
                else -> OnDeviceModelStatus.Unsupported
            }
        } catch (e: Exception) {
            // AICore missing, binding failure, FEATURE_NOT_FOUND on unlocked bootloaders…
            Log.i(TAG, "Gemini Nano not available: ${(e as? GenAiException)?.errorCode ?: e.javaClass.simpleName}", e)
            OnDeviceModelStatus.Unsupported
        }
        _status.value = next
        return next
    }

    /** Starts the model download (AICore keeps it for every app); progress goes to [status]. */
    fun download() {
        if (downloadJob?.isActive == true) return
        downloadJob = scope.launch {
            _status.value = OnDeviceModelStatus.Downloading()
            try {
                model.download().collect { s ->
                    when (s) {
                        is DownloadStatus.DownloadStarted -> _status.value = OnDeviceModelStatus.Downloading()
                        is DownloadStatus.DownloadProgress -> _status.value = OnDeviceModelStatus.Downloading(s.totalBytesDownloaded)
                        is DownloadStatus.DownloadFailed -> Log.i(TAG, "Gemini Nano download failed")
                        else -> Unit
                    }
                }
            } catch (e: Exception) {
                Log.i(TAG, "Gemini Nano download stopped: ${e.javaClass.simpleName}")
            }
            downloadJob = null
            refresh()
        }
    }

    /** Loads the model ahead of the first request, so reading a picture feels quicker. */
    fun warmUp() {
        if (_status.value !is OnDeviceModelStatus.Ready) return
        scope.launch { runCatching { model.warmup() } }
    }

    /**
     * The model's raw answer for [ocrText], or null when the model isn't ready, is busy, over quota,
     * blocked in the background, or takes longer than [timeoutMs].
     */
    suspend fun structure(ocrText: String, today: LocalDate, timeoutMs: Long = 8_000): String? {
        if (ocrText.isBlank()) return null
        if (clock.instant().isBefore(pausedUntil)) return null
        if (_status.value !is OnDeviceModelStatus.Ready && refresh() !is OnDeviceModelStatus.Ready) return null
        return withTimeoutOrNull(timeoutMs) {
            var maxChars = NanoPrompt.MAX_TEXT_CHARS
            repeat(3) {
                val request = generateContentRequest(
                    SystemInstruction(NanoPrompt.SYSTEM),
                    TextPart(NanoPrompt.userText(ocrText, today, maxChars)),
                ) {
                    temperature = 0f
                    topK = 1
                    candidateCount = 1
                    maxOutputTokens = 512
                }
                try {
                    val text = model.generateContent(request).candidates.firstOrNull()?.text
                    return@withTimeoutOrNull text
                } catch (e: GenAiException) {
                    when (e.errorCode) {
                        GenAiException.ErrorCode.REQUEST_TOO_LARGE -> maxChars = maxChars * 2 / 3
                        GenAiException.ErrorCode.PER_APP_BATTERY_USE_QUOTA_EXCEEDED -> {
                            val wait = e.retryDelay?.takeIf { !it.isZero && !it.isNegative } ?: Duration.ofHours(1)
                            pausedUntil = clock.instant().plus(wait)
                            Log.i(TAG, "Gemini Nano over quota; rules only for $wait")
                            return@withTimeoutOrNull null
                        }
                        else -> {
                            Log.i(TAG, "Gemini Nano request failed: ${e.errorCode}")
                            return@withTimeoutOrNull null
                        }
                    }
                } catch (e: Exception) {
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    Log.i(TAG, "Gemini Nano request failed: ${e.javaClass.simpleName}")
                    return@withTimeoutOrNull null
                }
            }
            null
        }
    }

    private companion object {
        const val TAG = "OnDeviceModel"
    }
}
