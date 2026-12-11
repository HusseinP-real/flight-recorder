package app.flyrecorder.data.scan

import app.flyrecorder.data.Airport
import app.flyrecorder.data.FlightEntity
import app.flyrecorder.data.lookup.LookupLeg
import app.flyrecorder.ui.add.FlightDraft
import app.flyrecorder.ui.add.parseFlightCode
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeParseException

/**
 * Pure helpers around the on-device model (Gemini Nano): the prompt, strict checking of what it
 * answers, and merging that into the rule-based result. Nothing here touches Android, so it is
 * tested on the JVM. The model only ever fills gaps: rules keep the last word, and every value the
 * model adds must be backed by the OCR text (flight number, date, times, seat, booking ref) or by
 * the airport table (airports).
 */
object NanoPrompt {
    /** Characters of OCR text sent at most; the model's whole window is about 4k tokens. */
    const val MAX_TEXT_CHARS = 2_400

    const val SYSTEM = """You read text copied from a flight booking, boarding pass or itinerary and list the flights in it.
Answer with JSON only, no other words, in exactly this shape:
{"flights":[{"flightNumber":"QF401","date":"2026-12-18","from":"SYD","to":"MEL","departTime":"06:00","arriveTime":"07:35","seat":"14A","bookingRef":"K7QX2M"}]}
Rules:
- One entry per flight leg. flightNumber is the airline code and number, like QF401 or MU5101.
- from and to are 3-letter IATA airport codes. Turn city or airport names in any language into the code.
- date is the departure date as YYYY-MM-DD. departTime and arriveTime are local 24-hour HH:MM.
- Use null for anything the text does not show. Never guess.
- If there is no flight, answer {"flights":[]}."""

    /** The user turn: the OCR text (trimmed to [maxChars]) and today's date for years left out. */
    fun userText(ocrText: String, today: LocalDate, maxChars: Int = MAX_TEXT_CHARS): String {
        val text = ocrText.trim().let { if (it.length > maxChars) it.take(maxChars) else it }
        return "Today is $today.\nText:\n$text"
    }
}

/** One flight as the model reported it, after checking. Null fields were missing or rejected. */
data class NanoFlight(
    val airline: String,
    val number: String,
    val date: LocalDate? = null,
    val from: Airport? = null,
    val to: Airport? = null,
    val departure: LocalTime? = null,
    val arrival: LocalTime? = null,
    val seat: String? = null,
    val bookingRef: String? = null,
) {
    val code: String get() = airline + number
}

object NanoResultValidator {
    private const val MAX_FLIGHTS = 8
    private val json = Json { isLenient = false }
    private val seatRegex = Regex("^\\d{1,2}[A-K]$")
    private val refRegex = Regex("^[A-Z0-9]{6}$")
    private val iataRegex = Regex("^[A-Z]{3}$")
    private val timeRegex = Regex("^([01]?\\d|2[0-3]):([0-5]\\d)$")
    private val monthNames = listOf("JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC")

    /**
     * The flights in the model's [answer], or null when the answer is not the JSON we asked for
     * (then the whole answer is thrown away). Single fields that fail a check are dropped; a flight
     * whose number isn't in [ocrText] is dropped.
     *
     * With [requireEvidence] off (online models, which saw the picture itself when the phone's OCR
     * may have read little), values only have to be well-formed; everything they add is still shown
     * as uncertain on the review page.
     */
    fun parse(
        answer: String,
        ocrText: String,
        referenceDate: LocalDate,
        airports: (String) -> Airport?,
        requireEvidence: Boolean = true,
    ): List<NanoFlight>? {
        val start = answer.indexOf('{')
        val end = answer.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        val root = runCatching { json.parseToJsonElement(answer.substring(start, end + 1)) }.getOrNull() as? JsonObject
            ?: return null
        val list = root["flights"] as? JsonArray ?: return null
        if (list.any { it !is JsonObject }) return null
        val upper = ocrText.uppercase()
        return list.asSequence()
            .map { it as JsonObject }
            .mapNotNull { checkFlight(it, ocrText, upper, referenceDate, airports, requireEvidence) }
            .distinctBy { it.code to it.date }
            .take(MAX_FLIGHTS)
            .toList()
    }

    private fun checkFlight(
        o: JsonObject,
        text: String,
        upper: String,
        referenceDate: LocalDate,
        airports: (String) -> Airport?,
        requireEvidence: Boolean,
    ): NanoFlight? {
        val code = o.str("flightNumber")?.let(::parseFlightCode) ?: return null
        if (requireEvidence && !Regex("(?<![A-Z0-9])${code.airline}\\s?0*${code.number}(?![0-9])").containsMatchIn(upper)) return null
        val from = o.str("from")?.uppercase()?.takeIf { iataRegex.matches(it) }?.let(airports)
        val to = o.str("to")?.uppercase()?.takeIf { iataRegex.matches(it) }?.let(airports)
        val (f, t) = if (from != null && to != null && from.iata == to.iata) null to null else from to to
        return NanoFlight(
            airline = code.airline,
            number = code.number,
            date = o.str("date")?.let { checkDate(it, text, referenceDate, requireEvidence) },
            from = f,
            to = t,
            departure = o.str("departTime")?.let { checkTime(it, text, requireEvidence) },
            arrival = o.str("arriveTime")?.let { checkTime(it, text, requireEvidence) },
            seat = o.str("seat")?.uppercase()?.takeIf { seatRegex.matches(it) && (!requireEvidence || upper.hasToken(it)) },
            bookingRef = o.str("bookingRef")?.uppercase()?.takeIf { refRegex.matches(it) && (!requireEvidence || upper.hasToken(it)) },
        )
    }

    /** A date is kept only if the text writes that day and month together, in any common form. */
    internal fun checkDate(value: String, text: String, referenceDate: LocalDate, requireEvidence: Boolean = true): LocalDate? {
        val date = try { LocalDate.parse(value.trim()) } catch (_: DateTimeParseException) { return null }
        if (date.isBefore(referenceDate.minusYears(30)) || date.isAfter(referenceDate.plusYears(2))) return null
        if (!requireEvidence) return date
        val upper = text.uppercase()
        val d = "0?${date.dayOfMonth}"
        val m = "0?${date.monthValue}"
        val name = monthNames[date.monthValue - 1] + "[A-Z]*\\.?"
        val forms = listOf(
            "(?<![\\d:：.])$d(?:ST|ND|RD|TH)?\\s*$name", // 18 Dec, 18th December
            "$name\\s*$d(?![\\d:：])", // Dec 18
            "(?<!\\d)$m\\s*月\\s*$d\\s*日", // 12月18日
            "(?<![\\d:：])$d\\s*[./-]\\s*$m(?![\\d:：])", // 18/12, 18.12.2026
            "(?<![\\d:：])$m\\s*[./-]\\s*$d(?![\\d:：])", // 12-18, 2026-12-18
        )
        return if (forms.any { Regex(it).containsMatchIn(upper) }) date else null
    }

    /** A time is kept only if the text shows it, as 06:00, 6:00, 0600 or 6:00 PM. */
    internal fun checkTime(value: String, text: String, requireEvidence: Boolean = true): LocalTime? {
        val m = timeRegex.matchEntire(value.trim()) ?: return null
        val h = m.groupValues[1].toInt()
        val min = m.groupValues[2]
        if (!requireEvidence) return LocalTime.of(h, min.toInt())
        val hours = buildSet {
            add("%02d".format(h)); add(h.toString())
            val h12 = if (h % 12 == 0) 12 else h % 12
            if (h >= 12 || h == 0) add(h12.toString())
        }
        val shown = hours.any { hh ->
            Regex("(?<!\\d)$hh\\s*[:：.]\\s*$min(?!\\d)").containsMatchIn(text) ||
                (hh.length == 2 && Regex("(?<!\\d)$hh$min(?!\\d)").containsMatchIn(text))
        }
        return if (shown) LocalTime.of(h, min.toInt()) else null
    }

    /** [token] stands on its own in the text (not inside a longer code). */
    private fun String.hasToken(token: String): Boolean =
        Regex("(?<![A-Z0-9])${Regex.escape(token)}(?![A-Z0-9])").containsMatchIn(this)

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content?.trim()?.takeIf { it.isNotEmpty() }
}

object NanoMerge {
    /**
     * Folds the model's [nano] flights into the rule-based [rules] result. Rule values are never
     * replaced, except times the rules had to guess (marked uncertain). New values from the model are
     * left marked uncertain so the review page asks for a check. Flights only the model found become
     * new candidates, going through the same enrichment as rule candidates.
     */
    fun merge(
        rules: ScanParseResult,
        nano: List<NanoFlight>,
        referenceDate: LocalDate,
        airports: (String) -> Airport?,
        existingFlights: List<FlightEntity> = emptyList(),
        cachedLookup: (String, LocalDate) -> List<LookupLeg> = { _, _ -> emptyList() },
        /** How the review page explains the values: Gemini Nano, or the online model. */
        kind: UncertaintyKind = UncertaintyKind.ReadByModelCheck,
        idPrefix: String = "nano",
    ): ScanParseResult {
        if (nano.isEmpty()) return rules
        val used = mutableSetOf<NanoFlight>()

        val updated = rules.candidates.map { c ->
            val code = parseFlightCode(c.draft.flightNumber)?.let { it.airline + it.number }
            // Same flight number and a date that agrees; failing that, the only rule leg with that number.
            val match = nano.firstOrNull { n ->
                n !in used && n.code == code && (c.draft.date == null || n.date == null || n.date == c.draft.date)
            } ?: nano.firstOrNull { n ->
                n !in used && n.code == code && rules.candidates.count { sameCode(it.draft, n) } == 1
            } ?: return@map c
            used += match
            fill(c, match, existingFlights, kind)
        }

        val added = nano.filter { it !in used }
            .filter { n -> updated.none { sameFlight(it.draft, n) } }
            .mapIndexed { i, n ->
                val base = ScreenshotParser.enrichCandidate(
                    id = "$idPrefix-${n.code}-$i",
                    draft = FlightDraft(
                        flightNumber = n.code,
                        date = n.date,
                        from = n.from,
                        to = n.to,
                        departure = n.departure,
                        arrival = n.arrival,
                        seat = n.seat.orEmpty(),
                        bookingRef = n.bookingRef.orEmpty(),
                    ),
                    referenceDate = referenceDate,
                    airports = airports,
                    existingFlights = existingFlights,
                    cachedLookup = cachedLookup,
                )
                val fromModel = buildSet {
                    if (n.date != null) add(UncertainField.Date)
                    if (n.from != null || n.to != null) add(UncertainField.Route)
                    if (n.departure != null) add(UncertainField.DepartureTime)
                    if (n.arrival != null) add(UncertainField.ArrivalTime)
                }
                base.copy(
                    uncertain = base.uncertain + fromModel,
                    uncertaintyKind = base.uncertaintyKind ?: kind,
                )
            }

        val candidates = updated + added
        if (candidates.isEmpty()) return rules
        return rules.copy(
            candidates = candidates,
            foundBits = if (rules.candidates.isEmpty()) emptyList() else rules.foundBits,
            fallbackDraft = if (rules.candidates.isEmpty()) FlightDraft() else rules.fallbackDraft,
            flightNumberCount = candidates.size,
        )
    }

    private fun fill(c: ImportCandidate, n: NanoFlight, existingFlights: List<FlightEntity>, kind: UncertaintyKind): ImportCandidate {
        val d = c.draft
        var changed = false
        fun <T> pick(current: T?, model: T?, replace: Boolean = false): T? =
            if ((current == null || replace) && model != null && model != current) { changed = true; model } else current

        val next = d.copy(
            date = pick(d.date, n.date),
            from = pick(d.from, n.from),
            to = pick(d.to, n.to),
            departure = pick(d.departure, n.departure, replace = UncertainField.DepartureTime in c.uncertain),
            arrival = pick(d.arrival, n.arrival, replace = UncertainField.ArrivalTime in c.uncertain),
            seat = d.seat.ifBlank { n.seat?.also { changed = true }.orEmpty() },
            bookingRef = d.bookingRef.ifBlank { n.bookingRef?.also { changed = true }.orEmpty() },
        )
        if (!changed) return c
        // What was uncertain stays uncertain: the model's value still wants a look.
        val modelTouchedUncertain = (UncertainField.Date in c.uncertain && next.date != d.date) ||
            (UncertainField.Route in c.uncertain && (next.from != d.from || next.to != d.to)) ||
            (UncertainField.DepartureTime in c.uncertain && next.departure != d.departure) ||
            (UncertainField.ArrivalTime in c.uncertain && next.arrival != d.arrival)
        return c.copy(
            draft = next,
            uncertaintyKind = if (modelTouchedUncertain) kind else c.uncertaintyKind,
            alreadyLogged = ScreenshotParser.isAlreadyLogged(next, existingFlights),
        )
    }

    private fun sameCode(d: FlightDraft, n: NanoFlight): Boolean =
        parseFlightCode(d.flightNumber)?.let { it.airline + it.number } == n.code

    private fun sameFlight(d: FlightDraft, n: NanoFlight): Boolean {
        val code = parseFlightCode(d.flightNumber) ?: return false
        return code.airline + code.number == n.code && (d.date == null || n.date == null || d.date == n.date)
    }
}
