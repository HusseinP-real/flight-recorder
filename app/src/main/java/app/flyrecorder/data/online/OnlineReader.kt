package app.flyrecorder.data.online

import android.util.Log
import com.anthropic.client.okhttp.AnthropicOkHttpClient
import com.anthropic.core.JsonValue
import com.anthropic.errors.AnthropicIoException
import com.anthropic.errors.AnthropicServiceException
import com.anthropic.errors.NotFoundException
import com.anthropic.errors.PermissionDeniedException
import com.anthropic.errors.RateLimitException
import com.anthropic.errors.UnauthorizedException
import com.anthropic.models.messages.Base64ImageSource
import com.anthropic.models.messages.ContentBlockParam
import com.anthropic.models.messages.JsonOutputFormat
import com.anthropic.models.messages.MessageCreateParams
import com.anthropic.models.messages.OutputConfig
import com.anthropic.models.messages.StopReason
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.time.Duration
import java.time.LocalDate
import java.util.concurrent.TimeUnit

/**
 * Sends one picture (or selected text) to the provider the user chose, with their key, straight
 * from the phone. Returns the model's answer text, which then goes through the same checks as
 * Gemini Nano's. Nothing here logs the key, the picture or the text.
 */
class OnlineReader {
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .callTimeout(75, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true }

    /** Asks for the flights in [jpegBase64] (may be null for selected text) with [ocrText] as a hint. */
    suspend fun read(config: OnlineConfig, today: LocalDate, ocrText: String?, jpegBase64: String?): OnlineResult<String> =
        withContext(Dispatchers.IO) {
            val user = OnlineProtocol.userText(today, ocrText)
            when (config.provider) {
                OnlineProvider.Claude -> readClaude(config, user, jpegBase64)
                OnlineProvider.OpenAI, OnlineProvider.Custom -> post(
                    url = OnlineProtocol.openAiUrl(config),
                    auth = "Authorization" to "Bearer ${config.apiKey}",
                    body = OnlineProtocol.openAiBody(config, user, jpegBase64),
                    errorFor = { code, _ -> OnlineProtocol.errorFor(code) },
                    parse = OnlineProtocol::parseOpenAi,
                )
                OnlineProvider.Gemini -> post(
                    url = OnlineProtocol.geminiUrl(config),
                    auth = "x-goog-api-key" to config.apiKey,
                    body = OnlineProtocol.geminiBody(user, jpegBase64),
                    errorFor = OnlineProtocol::geminiErrorFor,
                    parse = OnlineProtocol::parseGemini,
                )
            }
        }

    /**
     * Checks the key and the model without spending anything: each provider's "get model" endpoint
     * (a Custom server only has to list its models).
     */
    suspend fun test(config: OnlineConfig): OnlineResult<Unit> = withContext(Dispatchers.IO) {
        when (config.provider) {
            OnlineProvider.Claude -> claudeCall(config) { client ->
                client.models().retrieve(config.model)
                OnlineResult.Ok(Unit)
            }
            OnlineProvider.OpenAI, OnlineProvider.Custom -> get(
                OnlineProtocol.openAiModelUrl(config),
                "Authorization" to "Bearer ${config.apiKey}",
            ) { code, _ -> OnlineProtocol.errorFor(code) }
            OnlineProvider.Gemini -> get(
                OnlineProtocol.geminiModelUrl(config),
                "x-goog-api-key" to config.apiKey,
                OnlineProtocol::geminiErrorFor,
            )
        }
    }

    // region Claude (official SDK)

    private fun readClaude(config: OnlineConfig, userText: String, jpegBase64: String?): OnlineResult<String> =
        claudeCall(config) { client ->
            val blocks = buildList {
                if (jpegBase64 != null) add(
                    ContentBlockParam.ofImage(
                        Base64ImageSource.builder()
                            .mediaType(Base64ImageSource.MediaType.IMAGE_JPEG)
                            .data(jpegBase64)
                            .build(),
                    ),
                )
                add(ContentBlockParam.ofText(userText))
            }
            val params = MessageCreateParams.builder()
                .model(config.model)
                .maxTokens(4096L)
                .system(OnlineProtocol.SYSTEM)
                .addUserMessageOfContentBlockParams(blocks)
                .outputConfig(
                    OutputConfig.builder()
                        .effort(OutputConfig.Effort.LOW)
                        .format(
                            JsonOutputFormat.builder()
                                .schema(
                                    JsonOutputFormat.Schema.builder()
                                        .putAllAdditionalProperties(OnlineProtocol.SCHEMA.mapValues { (_, v) -> v.toJsonValue() })
                                        .build(),
                                )
                                .build(),
                        )
                        .build(),
                )
                .build()
            val message = client.messages().create(params)
            when (message.stopReason().orElse(null)) {
                StopReason.REFUSAL -> OnlineResult.Failed(OnlineError.Refused)
                else -> {
                    val text = message.content().mapNotNull { it.text().orElse(null)?.text() }.joinToString("")
                    if (text.isBlank()) OnlineResult.Failed(OnlineError.BadAnswer) else OnlineResult.Ok(text)
                }
            }
        }

    private fun <T> claudeCall(config: OnlineConfig, block: (com.anthropic.client.AnthropicClient) -> OnlineResult<T>): OnlineResult<T> {
        val client = AnthropicOkHttpClient.builder()
            .apiKey(config.apiKey)
            .timeout(Duration.ofSeconds(60))
            .maxRetries(1)
            .build()
        return try {
            block(client)
        } catch (e: UnauthorizedException) {
            OnlineResult.Failed(OnlineError.InvalidKey)
        } catch (e: PermissionDeniedException) {
            OnlineResult.Failed(OnlineError.NoAccess)
        } catch (e: NotFoundException) {
            OnlineResult.Failed(OnlineError.ModelNotFound)
        } catch (e: RateLimitException) {
            OnlineResult.Failed(OnlineError.RateLimited)
        } catch (e: AnthropicServiceException) {
            OnlineResult.Failed(OnlineProtocol.errorFor(e.statusCode()))
        } catch (e: AnthropicIoException) {
            OnlineResult.Failed(OnlineError.Network)
        } catch (e: Exception) {
            Log.i(TAG, "Claude request failed: ${e.javaClass.simpleName}")
            OnlineResult.Failed(OnlineError.BadAnswer)
        } finally {
            client.close()
        }
    }

    /** kotlinx JSON → the SDK's JsonValue (plain maps, lists and primitives). */
    private fun JsonElement.toJsonValue(): JsonValue = JsonValue.from(toPlain())

    private fun JsonElement.toPlain(): Any? = when (this) {
        is JsonObject -> mapValues { (_, v) -> v.toPlain() }
        is JsonArray -> map { it.toPlain() }
        is JsonPrimitive -> when {
            this is kotlinx.serialization.json.JsonNull -> null
            isString -> content
            content == "true" || content == "false" -> content.toBoolean()
            else -> content.toLongOrNull() ?: content.toDouble()
        }
    }

    // endregion

    // region Plain HTTP (OpenAI, Custom, Gemini)

    private fun post(
        url: String,
        auth: Pair<String, String>,
        body: JsonObject,
        errorFor: (Int, String?) -> OnlineError,
        parse: (JsonElement) -> OnlineResult<String>,
    ): OnlineResult<String> {
        val request = Request.Builder()
            .url(url)
            .header(auth.first, auth.second)
            .post(body.toString().toRequestBody(JSON_TYPE))
            .build()
        return try {
            http.newCall(request).execute().use { response ->
                val text = response.body?.string()
                if (!response.isSuccessful) return OnlineResult.Failed(errorFor(response.code, text))
                val element = runCatching { json.parseToJsonElement(text.orEmpty()) }.getOrNull()
                    ?: return OnlineResult.Failed(OnlineError.BadAnswer)
                parse(element)
            }
        } catch (e: IOException) {
            OnlineResult.Failed(OnlineError.Network)
        } catch (e: IllegalArgumentException) {
            OnlineResult.Failed(OnlineError.Http(0)) // malformed URL
        }
    }

    private fun get(url: String, auth: Pair<String, String>, errorFor: (Int, String?) -> OnlineError): OnlineResult<Unit> {
        val request = Request.Builder().url(url).header(auth.first, auth.second).get().build()
        return try {
            http.newCall(request).execute().use { response ->
                if (response.isSuccessful) OnlineResult.Ok(Unit)
                else OnlineResult.Failed(errorFor(response.code, response.body?.string()))
            }
        } catch (e: IOException) {
            OnlineResult.Failed(OnlineError.Network)
        } catch (e: IllegalArgumentException) {
            OnlineResult.Failed(OnlineError.Http(0))
        }
    }

    // endregion

    private companion object {
        const val TAG = "OnlineReader"
        val JSON_TYPE = "application/json".toMediaType()
    }
}
