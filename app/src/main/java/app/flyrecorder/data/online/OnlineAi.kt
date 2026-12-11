package app.flyrecorder.data.online

import app.flyrecorder.data.scan.NanoPrompt
import app.flyrecorder.data.scan.ScanParseResult
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import java.net.URI

/**
 * "Online AI": the user's own key for Claude, OpenAI, Gemini or any OpenAI-compatible server.
 * Requests go straight from the phone to the provider. Everything in this file is pure (no Android,
 * no network) and tested on the JVM; the network side is in OnlineReaders.kt.
 */
enum class OnlineProvider(
    /** Shown in the app: chips, "Asking Claude…". */
    val label: String,
    /** Who receives the picture, for the privacy notes ("goes straight to Anthropic"). */
    val company: String,
    val defaultModel: String,
) {
    Claude("Claude", "Anthropic", "claude-haiku-5-5"),
    OpenAI("OpenAI", "OpenAI", "gpt-6-luna"),
    Gemini("Gemini", "Google", "gemini-3.5-flash-lite"),
    Custom("Custom", "", ""),
}

enum class OnlineMode {
    /** Try this phone first; send the picture only when nothing was found. */
    WhenNeeded,
    /** Send every picture. */
    EveryTime,
}

/** Online AI settings, without the key (that lives in [KeyVault], encrypted). */
data class OnlineAiPrefs(
    val enabled: Boolean = false,
    val mode: OnlineMode = OnlineMode.WhenNeeded,
    val provider: OnlineProvider = OnlineProvider.Claude,
    /** Model per provider; a missing entry means the provider's default. */
    val models: Map<OnlineProvider, String> = emptyMap(),
    val customBaseUrl: String = "",
) {
    fun model(p: OnlineProvider = provider): String = models[p]?.takeIf { it.isNotBlank() } ?: p.defaultModel
}

/** Everything a request needs, read just before sending. */
data class OnlineConfig(
    val provider: OnlineProvider,
    val model: String,
    val apiKey: String,
    val baseUrl: String = "",
    val mode: OnlineMode = OnlineMode.WhenNeeded,
)

/** "Claude", or the custom server's host name, for "Asking …" and the "Online · …" chip. */
val OnlineConfig.displayName: String
    get() = if (provider == OnlineProvider.Custom) runCatching { URI(baseUrl).host }.getOrNull() ?: "AI" else provider.label

/** Why a request or a connection test failed, in words the settings page can show. */
sealed interface OnlineError {
    data object InvalidKey : OnlineError
    data object NoAccess : OnlineError
    data object ModelNotFound : OnlineError
    data object RateLimited : OnlineError
    data object Network : OnlineError
    data object Refused : OnlineError
    /** The answer came back but wasn't the JSON we asked for. */
    data object BadAnswer : OnlineError
    data class Http(val code: Int) : OnlineError
}

sealed interface OnlineResult<out T> {
    data class Ok<T>(val value: T) : OnlineResult<T>
    data class Failed(val error: OnlineError) : OnlineResult<Nothing>
}

object OnlinePolicy {
    /**
     * Whether to ask online for this scan. [local] is what this phone found (OCR, rules and Gemini
     * Nano). With "only when needed", we ask when nothing was found, or when every flight found is
     * missing its route (the phone saw a flight number but couldn't make sense of the rest).
     */
    fun shouldAsk(config: OnlineConfig?, local: ScanParseResult): Boolean {
        if (config == null) return false
        return when (config.mode) {
            OnlineMode.EveryTime -> true
            OnlineMode.WhenNeeded -> local.candidates.isEmpty() ||
                local.candidates.all { it.draft.from == null || it.draft.to == null }
        }
    }

    /** A config ready to send, or null when online AI is off or not set up (no key, no URL). */
    fun configFor(prefs: OnlineAiPrefs, apiKey: String?): OnlineConfig? {
        if (!prefs.enabled || apiKey.isNullOrBlank()) return null
        val model = prefs.model()
        if (model.isBlank()) return null
        val base = if (prefs.provider == OnlineProvider.Custom) {
            normalizeBaseUrl(prefs.customBaseUrl) ?: return null
        } else ""
        return OnlineConfig(prefs.provider, model, apiKey.trim(), base, prefs.mode)
    }

    /** "https://ai.example.com/v1/" → "https://ai.example.com/v1". Only https, so the key never travels in the clear. */
    fun normalizeBaseUrl(raw: String): String? {
        val t = raw.trim().trimEnd('/')
        if (t.isEmpty()) return null
        val uri = runCatching { URI(t) }.getOrNull() ?: return null
        if (!uri.scheme.equals("https", ignoreCase = true) || uri.host.isNullOrBlank()) return null
        if (uri.rawQuery != null || uri.rawFragment != null || uri.userInfo != null) return null
        return t
    }

    /** "sk-ant-api03-abcdef…3kF9" → "sk-ant-••••••••3kF9": the start and the last four, nothing else. */
    fun maskKey(key: String): String {
        val k = key.trim()
        if (k.length <= 8) return "•".repeat(k.length.coerceAtLeast(4))
        val prefix = Regex("^(sk-ant-|sk-proj-|sk-|AIza)").find(k)?.value.orEmpty()
        return prefix + "•".repeat(14) + k.takeLast(4)
    }
}

/** Which privacy note to show next to the picture entries and in Settings. */
sealed interface PrivacyNote {
    /** Nothing leaves the phone. */
    data object OnPhoneOnly : PrivacyNote
    data class OnlineIfNeeded(val provider: String) : PrivacyNote
    data class OnlineEveryTime(val provider: String) : PrivacyNote

    companion object {
        /** [keySaved]: a note that says pictures may be sent is only true once there's a key to send them with. */
        fun of(prefs: OnlineAiPrefs, keySaved: Boolean): PrivacyNote {
            if (!prefs.enabled || !keySaved) return OnPhoneOnly
            val name = providerName(prefs)
            return when (prefs.mode) {
                OnlineMode.WhenNeeded -> OnlineIfNeeded(name)
                OnlineMode.EveryTime -> OnlineEveryTime(name)
            }
        }

        /** "Claude", or the custom server's host name. */
        fun providerName(prefs: OnlineAiPrefs): String = when (prefs.provider) {
            OnlineProvider.Custom -> OnlinePolicy.normalizeBaseUrl(prefs.customBaseUrl)
                ?.let { runCatching { URI(it).host }.getOrNull() } ?: "your server"
            else -> prefs.provider.label
        }
    }
}

/**
 * Request bodies and answer parsing for the providers reached over plain HTTP (OpenAI, Custom,
 * Gemini). Claude goes through the official SDK, with the same prompt and schema.
 */
object OnlineProtocol {
    const val MAX_IMAGE_EDGE = 1568

    val SYSTEM: String = NanoPrompt.SYSTEM +
        "\nThe picture may be a screenshot, a photo of a paper ticket or a boarding pass." +
        "\nText read on the phone is given too; it may have mistakes, so trust the picture."

    /** The user turn: today's date and, when there is one, the text the phone already read. */
    fun userText(today: java.time.LocalDate, ocrText: String?): String = buildString {
        append("Today is ").append(today).append('.')
        if (!ocrText.isNullOrBlank()) {
            append("\nText read on the phone:\n").append(ocrText.trim().take(6_000))
        } else {
            append("\nList the flights in the picture.")
        }
    }

    private val nullableString = buildJsonObject {
        putJsonArray("anyOf") {
            add(buildJsonObject { put("type", "string") })
            add(buildJsonObject { put("type", "null") })
        }
    }

    val FIELDS = listOf("flightNumber", "date", "from", "to", "departTime", "arriveTime", "seat", "bookingRef")

    /** JSON Schema of the answer, the same shape the validator reads (NanoResultValidator). */
    val SCHEMA: JsonObject = buildJsonObject {
        put("type", "object")
        put("additionalProperties", false)
        putJsonArray("required") { add(JsonPrimitive("flights")) }
        putJsonObject("properties") {
            putJsonObject("flights") {
                put("type", "array")
                putJsonObject("items") {
                    put("type", "object")
                    put("additionalProperties", false)
                    putJsonArray("required") { FIELDS.forEach { add(JsonPrimitive(it)) } }
                    putJsonObject("properties") {
                        put("flightNumber", buildJsonObject { put("type", "string") })
                        FIELDS.drop(1).forEach { put(it, nullableString) }
                    }
                }
            }
        }
    }

    // region OpenAI and OpenAI-compatible (Custom)

    fun openAiUrl(config: OnlineConfig): String =
        (if (config.provider == OnlineProvider.Custom) config.baseUrl else "https://api.openai.com/v1") + "/chat/completions"

    fun openAiModelUrl(config: OnlineConfig): String =
        if (config.provider == OnlineProvider.Custom) config.baseUrl + "/models"
        else "https://api.openai.com/v1/models/" + config.model

    fun openAiBody(config: OnlineConfig, userText: String, jpegBase64: String?): JsonObject = buildJsonObject {
        put("model", config.model)
        putJsonArray("messages") {
            add(buildJsonObject { put("role", "system"); put("content", SYSTEM) })
            add(buildJsonObject {
                put("role", "user")
                putJsonArray("content") {
                    add(buildJsonObject { put("type", "text"); put("text", userText) })
                    if (jpegBase64 != null) add(buildJsonObject {
                        put("type", "image_url")
                        putJsonObject("image_url") { put("url", "data:image/jpeg;base64,$jpegBase64") }
                    })
                }
            })
        }
        // Custom servers vary in what they support: there we rely on the prompt and the validator.
        if (config.provider == OnlineProvider.OpenAI) {
            putJsonObject("response_format") {
                put("type", "json_schema")
                putJsonObject("json_schema") {
                    put("name", "flights")
                    put("strict", true)
                    put("schema", SCHEMA)
                }
            }
            put("max_completion_tokens", 4096)
            // Reading a ticket needs little reasoning; reasoning tokens are billed as output.
            put("reasoning_effort", "low")
        } else {
            put("max_tokens", 1024)
            put("temperature", 0)
        }
    }

    /** The answer text, or the reason there isn't one. */
    fun parseOpenAi(body: JsonElement): OnlineResult<String> {
        val message = runCatching {
            body.jsonObject["choices"]!!.jsonArray[0].jsonObject["message"]!!.jsonObject
        }.getOrNull() ?: return OnlineResult.Failed(OnlineError.BadAnswer)
        if (message["refusal"].stringOrNull() != null) return OnlineResult.Failed(OnlineError.Refused)
        val content = message["content"]
        val text = when (content) {
            is JsonPrimitive -> content.contentOrNull
            is JsonArray -> content.mapNotNull { (it as? JsonObject)?.get("text").stringOrNull() }.joinToString("")
            else -> null
        }
        return if (text.isNullOrBlank()) OnlineResult.Failed(OnlineError.BadAnswer) else OnlineResult.Ok(text)
    }

    // endregion

    // region Gemini

    fun geminiUrl(config: OnlineConfig): String =
        "https://generativelanguage.googleapis.com/v1beta/models/${config.model}:generateContent"

    fun geminiModelUrl(config: OnlineConfig): String =
        "https://generativelanguage.googleapis.com/v1beta/models/${config.model}"

    fun geminiBody(userText: String, jpegBase64: String?): JsonObject = buildJsonObject {
        putJsonObject("systemInstruction") {
            putJsonArray("parts") { add(buildJsonObject { put("text", SYSTEM) }) }
        }
        putJsonArray("contents") {
            add(buildJsonObject {
                put("role", "user")
                putJsonArray("parts") {
                    add(buildJsonObject { put("text", userText) })
                    if (jpegBase64 != null) add(buildJsonObject {
                        putJsonObject("inlineData") {
                            put("mimeType", "image/jpeg")
                            put("data", jpegBase64)
                        }
                    })
                }
            })
        }
        putJsonObject("generationConfig") {
            put("responseMimeType", "application/json")
            put("responseJsonSchema", SCHEMA)
        }
    }

    fun parseGemini(body: JsonElement): OnlineResult<String> {
        val root = body as? JsonObject ?: return OnlineResult.Failed(OnlineError.BadAnswer)
        if (root["promptFeedback"]?.jsonObjectOrNull()?.get("blockReason").stringOrNull() != null) {
            return OnlineResult.Failed(OnlineError.Refused)
        }
        val candidate = (root["candidates"] as? JsonArray)?.firstOrNull()?.jsonObjectOrNull()
            ?: return OnlineResult.Failed(OnlineError.BadAnswer)
        if (candidate["finishReason"].stringOrNull() in setOf("SAFETY", "PROHIBITED_CONTENT", "BLOCKLIST")) {
            return OnlineResult.Failed(OnlineError.Refused)
        }
        val text = (candidate["content"]?.jsonObjectOrNull()?.get("parts") as? JsonArray)
            ?.mapNotNull { it.jsonObjectOrNull()?.get("text").stringOrNull() }
            ?.joinToString("")
        return if (text.isNullOrBlank()) OnlineResult.Failed(OnlineError.BadAnswer) else OnlineResult.Ok(text)
    }

    // endregion

    /** HTTP status → what to tell the user. */
    fun errorFor(status: Int): OnlineError = when (status) {
        400 -> OnlineError.Http(400)
        401 -> OnlineError.InvalidKey
        403 -> OnlineError.NoAccess
        404 -> OnlineError.ModelNotFound
        429 -> OnlineError.RateLimited
        else -> OnlineError.Http(status)
    }

    /** Gemini answers a bad key with 400 API_KEY_INVALID rather than 401. */
    fun geminiErrorFor(status: Int, body: String?): OnlineError =
        if (status == 400 && body?.contains("API_KEY_INVALID") == true) OnlineError.InvalidKey else errorFor(status)

    private fun JsonElement?.stringOrNull(): String? =
        (this as? JsonPrimitive)?.takeIf { it !is JsonNull && it.isString }?.content?.takeIf { it.isNotBlank() }

    private fun JsonElement.jsonObjectOrNull(): JsonObject? = this as? JsonObject
}
