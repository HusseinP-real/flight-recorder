package app.flyrecorder.data.online

import app.flyrecorder.data.Airports
import app.flyrecorder.data.scan.NanoMerge
import app.flyrecorder.data.scan.NanoResultValidator
import app.flyrecorder.data.scan.OcrLine
import app.flyrecorder.data.scan.ScreenshotParser
import app.flyrecorder.data.scan.UncertainField
import app.flyrecorder.data.scan.UncertaintyKind
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class OnlineAiTest {
    private val today = LocalDate.of(2026, 12, 11)
    private val airports: (String) -> app.flyrecorder.data.Airport? = { Airports[it] }
    private fun rules(vararg lines: String) =
        ScreenshotParser.parse(lines = lines.map { OcrLine(it) }, referenceDate = today, airports = airports)

    private val claude = OnlineConfig(OnlineProvider.Claude, "claude-haiku-5-5", "sk-ant-test")

    // region when to ask

    @Test fun neverAsksWhenOffOrWithoutKey() {
        val prefs = OnlineAiPrefs(enabled = false)
        assertNull(OnlinePolicy.configFor(prefs, "sk-ant-x"))
        assertNull(OnlinePolicy.configFor(prefs.copy(enabled = true), null))
        assertNull(OnlinePolicy.configFor(prefs.copy(enabled = true), "  "))
        assertFalse(OnlinePolicy.shouldAsk(null, rules("nothing here")))
    }

    @Test fun onlyWhenNeededAsksWhenThePhoneFoundNothing() {
        val found = rules("QF401 Thu 18 Dec", "SYD 06:00 → MEL 07:35")
        assertEquals(1, found.candidates.size)
        assertFalse(OnlinePolicy.shouldAsk(claude, found))
        assertTrue(OnlinePolicy.shouldAsk(claude, rules("Your trip to Melbourne")))
        // A flight number with no route still needs help.
        assertTrue(OnlinePolicy.shouldAsk(claude, rules("QF401 Thu 18 Dec")))
    }

    @Test fun everyTimeAlwaysAsks() {
        val found = rules("QF401 Thu 18 Dec", "SYD 06:00 → MEL 07:35")
        assertTrue(OnlinePolicy.shouldAsk(claude.copy(mode = OnlineMode.EveryTime), found))
    }

    @Test fun configUsesDefaultOrEditedModel() {
        val prefs = OnlineAiPrefs(enabled = true)
        assertEquals("claude-haiku-5-5", OnlinePolicy.configFor(prefs, "k")!!.model)
        val edited = prefs.copy(models = mapOf(OnlineProvider.Claude to "claude-sonnet-5-5"))
        assertEquals("claude-sonnet-5-5", OnlinePolicy.configFor(edited, "k")!!.model)
        // Custom has no default model: it needs one, and a valid https URL.
        val custom = OnlineAiPrefs(enabled = true, provider = OnlineProvider.Custom, customBaseUrl = "https://ai.example.com/v1/")
        assertNull(OnlinePolicy.configFor(custom, "k"))
        val withModel = custom.copy(models = mapOf(OnlineProvider.Custom to "qwen-vl"))
        assertEquals("https://ai.example.com/v1", OnlinePolicy.configFor(withModel, "k")!!.baseUrl)
        assertNull(OnlinePolicy.configFor(withModel.copy(customBaseUrl = "http://ai.example.com/v1"), "k"))
    }

    // endregion

    @Test fun baseUrlMustBeHttps() {
        assertEquals("https://x.io/v1", OnlinePolicy.normalizeBaseUrl(" https://x.io/v1/ "))
        assertNull(OnlinePolicy.normalizeBaseUrl("http://x.io/v1"))
        assertNull(OnlinePolicy.normalizeBaseUrl("x.io/v1"))
        assertNull(OnlinePolicy.normalizeBaseUrl("https://user:pw@x.io/v1"))
        assertNull(OnlinePolicy.normalizeBaseUrl("https://x.io/v1?key=1"))
        assertNull(OnlinePolicy.normalizeBaseUrl(""))
    }

    @Test fun maskedKeyShowsOnlyPrefixAndLastFour() {
        val masked = OnlinePolicy.maskKey("sk-ant-api03-SECRETSECRETSECRET3kF9")
        assertTrue(masked.startsWith("sk-ant-"))
        assertTrue(masked.endsWith("3kF9"))
        assertFalse(masked.contains("SECRET"))
        assertFalse(OnlinePolicy.maskKey("AIzaSyVERYSECRETabcd").contains("VERYSECRET"))
        assertEquals("••••", OnlinePolicy.maskKey("abc"))
    }

    // region privacy notes

    @Test fun privacyNoteFollowsTheSettings() {
        val prefs = OnlineAiPrefs()
        assertEquals(PrivacyNote.OnPhoneOnly, PrivacyNote.of(prefs, keySaved = true))
        assertEquals(PrivacyNote.OnPhoneOnly, PrivacyNote.of(prefs.copy(enabled = true), keySaved = false))
        assertEquals(PrivacyNote.OnlineIfNeeded("Claude"), PrivacyNote.of(prefs.copy(enabled = true), keySaved = true))
        assertEquals(
            PrivacyNote.OnlineEveryTime("Gemini"),
            PrivacyNote.of(prefs.copy(enabled = true, mode = OnlineMode.EveryTime, provider = OnlineProvider.Gemini), true),
        )
        val custom = prefs.copy(enabled = true, provider = OnlineProvider.Custom, customBaseUrl = "https://ai.example.com/v1")
        assertEquals(PrivacyNote.OnlineIfNeeded("ai.example.com"), PrivacyNote.of(custom, true))
    }

    // endregion

    // region request bodies

    @Test fun openAiBodyHasImageAndStrictSchema() {
        val cfg = OnlineConfig(OnlineProvider.OpenAI, "gpt-6-luna", "sk-x")
        val body = OnlineProtocol.openAiBody(cfg, "Today is 2026-12-11.", "QUJD")
        assertEquals("gpt-6-luna", body["model"]!!.jsonPrimitive.content)
        val content = body["messages"]!!.jsonArray[1].jsonObject["content"]!!.jsonArray
        assertEquals("data:image/jpeg;base64,QUJD", content[1].jsonObject["image_url"]!!.jsonObject["url"]!!.jsonPrimitive.content)
        val format = body["response_format"]!!.jsonObject
        assertEquals("json_schema", format["type"]!!.jsonPrimitive.content)
        assertEquals("true", format["json_schema"]!!.jsonObject["strict"]!!.jsonPrimitive.content)
        assertFalse(body.toString().contains("sk-x"))
        assertEquals("https://api.openai.com/v1/chat/completions", OnlineProtocol.openAiUrl(cfg))
    }

    @Test fun customBodySkipsResponseFormat() {
        val cfg = OnlineConfig(OnlineProvider.Custom, "qwen-vl", "k", baseUrl = "https://ai.example.com/v1")
        val body = OnlineProtocol.openAiBody(cfg, "t", null)
        assertNull(body["response_format"])
        assertEquals(1, body["messages"]!!.jsonArray[1].jsonObject["content"]!!.jsonArray.size)
        assertEquals("https://ai.example.com/v1/chat/completions", OnlineProtocol.openAiUrl(cfg))
        assertEquals("https://ai.example.com/v1/models", OnlineProtocol.openAiModelUrl(cfg))
    }

    @Test fun geminiBodyUsesInlineDataAndJsonSchema() {
        val body = OnlineProtocol.geminiBody("t", "QUJD")
        val parts = body["contents"]!!.jsonArray[0].jsonObject["parts"]!!.jsonArray
        assertEquals("image/jpeg", parts[1].jsonObject["inlineData"]!!.jsonObject["mimeType"]!!.jsonPrimitive.content)
        val gen = body["generationConfig"]!!.jsonObject
        assertEquals("application/json", gen["responseMimeType"]!!.jsonPrimitive.content)
        assertEquals(OnlineProtocol.SCHEMA, gen["responseJsonSchema"])
        // The conversation ends on the user's turn.
        assertEquals("user", body["contents"]!!.jsonArray.last().jsonObject["role"]!!.jsonPrimitive.content)
    }

    @Test fun schemaRequiresEveryFieldAndAllowsNull() {
        val item = OnlineProtocol.SCHEMA["properties"]!!.jsonObject["flights"]!!.jsonObject["items"]!!.jsonObject
        assertEquals(OnlineProtocol.FIELDS, item["required"]!!.jsonArray.map { it.jsonPrimitive.content })
        assertEquals("false", item["additionalProperties"]!!.jsonPrimitive.content)
        assertTrue(item["properties"]!!.jsonObject["seat"].toString().contains("null"))
    }

    // endregion

    // region answers

    @Test fun parsesOpenAiAnswersAndRefusals() {
        val ok = Json.parseToJsonElement("""{"choices":[{"message":{"role":"assistant","content":"{\"flights\":[]}"}}]}""")
        assertEquals(OnlineResult.Ok("{\"flights\":[]}"), OnlineProtocol.parseOpenAi(ok))
        val refused = Json.parseToJsonElement("""{"choices":[{"message":{"content":null,"refusal":"I can't"}}]}""")
        assertEquals(OnlineResult.Failed(OnlineError.Refused), OnlineProtocol.parseOpenAi(refused))
        assertEquals(OnlineResult.Failed(OnlineError.BadAnswer), OnlineProtocol.parseOpenAi(Json.parseToJsonElement("{}")))
    }

    @Test fun parsesGeminiAnswersAndBlocks() {
        val ok = Json.parseToJsonElement(
            """{"candidates":[{"content":{"parts":[{"text":"{\"flights\":"},{"text":"[]}"}]},"finishReason":"STOP"}]}""",
        )
        assertEquals(OnlineResult.Ok("{\"flights\":[]}"), OnlineProtocol.parseGemini(ok))
        val blocked = Json.parseToJsonElement("""{"promptFeedback":{"blockReason":"SAFETY"}}""")
        assertEquals(OnlineResult.Failed(OnlineError.Refused), OnlineProtocol.parseGemini(blocked))
    }

    @Test fun mapsHttpErrors() {
        assertEquals(OnlineError.InvalidKey, OnlineProtocol.errorFor(401))
        assertEquals(OnlineError.ModelNotFound, OnlineProtocol.errorFor(404))
        assertEquals(OnlineError.RateLimited, OnlineProtocol.errorFor(429))
        assertEquals(OnlineError.InvalidKey, OnlineProtocol.geminiErrorFor(400, """{"reason":"API_KEY_INVALID"}"""))
        assertEquals(OnlineError.Http(400), OnlineProtocol.geminiErrorFor(400, "{}"))
    }

    // endregion

    // region validation and merge

    @Test fun onlineAnswersNeedNoOcrEvidenceButStillWellFormed() {
        val answer = """{"flights":[{"flightNumber":"QF401","date":"2026-12-18","from":"SYD","to":"MEL",
            "departTime":"06:00","arriveTime":"25:99","seat":"14A","bookingRef":"bad"}]}"""
        // The phone read almost nothing; the model saw the picture.
        assertEquals(emptyList<Any>(), NanoResultValidator.parse(answer, "blurry", today, airports))
        val f = NanoResultValidator.parse(answer, "blurry", today, airports, requireEvidence = false)!!.single()
        assertEquals("QF401", f.code)
        assertEquals(LocalDate.of(2026, 12, 18), f.date)
        assertEquals("SYD", f.from?.iata)
        assertEquals(LocalTime.of(6, 0), f.departure)
        assertNull(f.arrival)
        assertEquals("14A", f.seat)
        assertNull(f.bookingRef)
        // Dates far out of range are still dropped.
        val old = answer.replace("2026-12-18", "1950-01-01")
        assertNull(NanoResultValidator.parse(old, "", today, airports, requireEvidence = false)!!.single().date)
    }

    @Test fun onlineFlightsAreMarkedForChecking() {
        val local = rules("Your trip to Melbourne")
        val f = NanoResultValidator.parse(
            """{"flights":[{"flightNumber":"QF401","date":"2026-12-18","from":"SYD","to":"MEL","departTime":"06:00","arriveTime":"07:35","seat":null,"bookingRef":null}]}""",
            "", today, airports, requireEvidence = false,
        )!!
        val c = NanoMerge.merge(local, f, today, airports, kind = UncertaintyKind.ReadOnlineCheck, idPrefix = "online")
            .candidates.single()
        assertEquals(UncertaintyKind.ReadOnlineCheck, c.uncertaintyKind)
        assertTrue(c.id.startsWith("online-"))
        assertTrue(UncertainField.Route in c.uncertain)
    }

    // endregion
}
