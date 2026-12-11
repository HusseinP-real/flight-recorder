package app.flyrecorder.data.scan

import app.flyrecorder.data.Airlines
import app.flyrecorder.data.Airport
import app.flyrecorder.data.FlightEntity
import app.flyrecorder.data.lookup.LookupLeg
import app.flyrecorder.model.FlightStatus
import app.flyrecorder.ui.add.FlightDraft
import app.flyrecorder.ui.add.parseFlightCode
import java.time.LocalDate
import java.time.LocalTime
import java.time.Year
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Pure OCR line merger and rule-based flight extraction for screenshots and selected text.
 * Never makes network calls: missing or cut-off times are filled only from [cachedLookup]
 * (in-memory AviationStack session cache) or the user's saved [existingFlights].
 */
object ScreenshotParser {
    private val flightCodeRegex = Regex(
        """(?<![A-Z0-9])([A-Z]\d|\d[A-Z]|[A-Z]{2})\s?(\d{1,4}[A-Z]?)(?![A-Z0-9])""",
        RegexOption.IGNORE_CASE,
    )
    private val explicitFlightLineRegex = Regex("""(?i)\bflight\b|航班""")
    private val aircraftCodeRegex = Regex(
        """^(?:A3[0-8]\d|A220|B7[0-8]\d|E1[79]\d|C919|Q400|ARJ21)$""",
        RegexOption.IGNORE_CASE,
    )
    private val aircraftDisplayRegex = Regex(
        """(?i)(?:(?:Boeing|Airbus|Embraer|Bombardier|Comac|波音|空客)\s*)?(?:7[3-8]7(?:-\d{3}[A-Z]*)?|A3[0-8]0(?:-\d{3}[A-Z]*)?|A220(?:-\d{3})?|E1[79][05]|C919|Q400|ATR\s*72)""",
    )
    private val bookingRefRegex = Regex(
        """(?i)(?:booking\s*(?:ref(?:erence)?|code)|record\s*locator|confirmation(?:\s*(?:code|number))?|pnr|订单号|订座编号|预订(?:编号|码)|确认号)[:：\s#-]*([A-Z0-9]{5,8})\b""",
    )
    private val seatRegex = Regex("""(?i)(?:seat|座位)[:：\s#]*(\d{1,3}[A-HJ-Z])\b""")
    private val terminalRegex = Regex("""(?i)(?:\bT(\d+[A-Z]?)\b|\bTerminal\s*(\d+[A-Z]?)\b|(\d+[A-Z]?)\s*航站楼)""")
    private val routeArrowRegex = Regex("""→|->|—|–|\bto\b|至|到""", RegexOption.IGNORE_CASE)

    private val timeRegex = Regex("""(?i)\b([01]?\d|2[0-3]):([0-5]\d)(?:\s*(AM|PM))?\b|\b([01]?\d|2[0-3]):([0-5])(?=$|[^\d:])""")
    private val isoDateRegex = Regex("""\b(20\d{2})[-/.](\d{1,2})[-/.](\d{1,2})\b""")
    private val slashDateRegex = Regex("""\b(\d{1,2})/(\d{1,2})(?:/(\d{2,4}))?\b""")
    private val enDayMonthRegex = Regex(
        """(?i)\b(?:(?:Mon|Tue|Wed|Thu|Fri|Sat|Sun)[a-z]*,?\s+)?(\d{1,2})\s+(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*(?:\s*,?\s*(\d{4}))?\b""",
    )
    private val enMonthDayRegex = Regex(
        """(?i)\b(Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)[a-z]*\s+(\d{1,2})(?:\s*,?\s*(\d{4}))?\b""",
    )
    private val zhDateRegex = Regex("""(?:(20\d{2})\s*年\s*)?(\d{1,2})\s*月\s*(\d{1,2})\s*日""")
    private val iataTokenRegex = Regex("""\b([A-Z]{3})\b""")

    private val monthMap = mapOf(
        "JAN" to 1, "FEB" to 2, "MAR" to 3, "APR" to 4, "MAY" to 5, "JUN" to 6,
        "JUL" to 7, "AUG" to 8, "SEP" to 9, "OCT" to 10, "NOV" to 11, "DEC" to 12,
    )

    /** Common 3-letter words/abbreviations that collide with small airports in `airports.tsv`. */
    private val iataStopwords = setOf(
        "MON", "TUE", "WED", "THU", "FRI", "SAT", "SUN",
        "JAN", "FEB", "MAR", "APR", "MAY", "JUN", "JUL", "AUG", "SEP", "OCT", "NOV", "DEC",
        "AUD", "USD", "CNY", "RMB", "HKD", "NZD", "SGD", "JPY", "GBP", "EUR", "CAD", "CHF", "INR", "THB", "MYR", "IDR", "AED", "KRW", "TWD",
        "THE", "AND", "FOR", "YOU", "ALL", "NEW", "ADD", "YES", "NOT", "NOW", "DAY", "OFF", "OUT", "VIA", "ONE", "TWO", "SIX", "TEN",
        "REF", "PNR", "ETA", "ETD", "STD", "STA", "UTC", "GMT", "HRS", "MIN", "SEC", "PAX", "BAG", "VIP", "APP", "WEB", "PDF", "SMS",
        "PIN", "FLY", "AIR", "JET", "WAY", "CAR", "BUS", "CAB", "BED", "MAP", "KEY", "BOX", "LOG", "ROW", "COL", "TAG", "MAX", "AVG",
        "OLD", "AGE", "MRS", "INC", "LTD", "PTY", "LLC", "QTY", "AMT", "DUE", "NET", "VAT", "GST", "FEE", "TAX", "END", "TOP", "SUM",
        "GET", "SET", "PUT", "RUN", "USE", "SEE", "TRY", "PAY", "BUY", "TRP", "PAS", "EST", "EDT", "PST", "PDT", "CST", "JST", "BST",
        "SGT", "HKT",
    )

    private val zhAirportAliases: List<Pair<String, String>> = listOf(
        "悉尼" to "SYD", "墨尔本" to "MEL", "布里斯班" to "BNE", "珀斯" to "PER",
        "阿德莱德" to "ADL", "堪培拉" to "CBR", "黄金海岸" to "OOL", "凯恩斯" to "CNS",
        "霍巴特" to "HBA", "达尔文" to "DRW", "奥克兰" to "AKL", "惠灵顿" to "WLG", "基督城" to "CHC",
        "皇后镇" to "ZQN", "楠迪" to "NAN", "新加坡" to "SIN", "樟宜" to "SIN",
        "香港" to "HKG", "澳门" to "MFM", "台北桃园" to "TPE", "台北松山" to "TSA", "台北" to "TPE",
        "上海浦东" to "PVG", "浦东" to "PVG", "上海虹桥" to "SHA", "虹桥" to "SHA",
        "北京首都" to "PEK", "北京大兴" to "PKX", "首都机场" to "PEK", "大兴机场" to "PKX",
        "广州白云" to "CAN", "广州" to "CAN", "深圳宝安" to "SZX", "深圳" to "SZX",
        "成都天府" to "TFU", "成都双流" to "CTU", "天府" to "TFU", "双流" to "CTU",
        "重庆江北" to "CKG", "重庆" to "CKG", "杭州萧山" to "HGH", "杭州" to "HGH",
        "南京" to "NKG", "武汉" to "WUH", "西安" to "XIY", "昆明" to "KMG",
        "厦门" to "XMN", "青岛" to "TAO", "长沙" to "CSX", "海口" to "HAK", "三亚" to "SYX",
        "东京羽田" to "HND", "羽田" to "HND", "东京成田" to "NRT", "成田" to "NRT",
        "大阪关西" to "KIX", "关西" to "KIX", "首尔仁川" to "ICN", "仁川" to "ICN", "金浦" to "GMP",
        "曼谷素万那普" to "BKK", "曼谷" to "BKK", "吉隆坡" to "KUL", "巴厘岛" to "DPS",
        "雅加达" to "CGK", "马尼拉" to "MNL", "迪拜" to "DXB", "多哈" to "DOH", "阿布扎比" to "AUH",
        "伦敦希思罗" to "LHR", "伦敦" to "LHR", "巴黎戴高乐" to "CDG", "法兰克福" to "FRA",
        "阿姆斯特丹" to "AMS", "洛杉矶" to "LAX", "旧金山" to "SFO", "温哥华" to "YVR",
    ).sortedByDescending { it.first.length }

    private val enCityAliases: List<Pair<String, String>> = listOf(
        "sydney" to "SYD", "melbourne" to "MEL", "brisbane" to "BNE", "perth" to "PER",
        "adelaide" to "ADL", "canberra" to "CBR", "gold coast" to "OOL", "cairns" to "CNS",
        "hobart" to "HBA", "darwin" to "DRW", "auckland" to "AKL", "singapore" to "SIN",
        "hong kong" to "HKG", "shanghai" to "PVG", "beijing" to "PEK", "guangzhou" to "CAN",
        "haneda" to "HND", "narita" to "NRT", "tokyo" to "HND", "dubai" to "DXB",
        "london" to "LHR", "heathrow" to "LHR", "los angeles" to "LAX", "bali" to "DPS",
    ).sortedByDescending { it.first.length }

    /**
     * Merges Latin and Chinese OCR lines by bounding box overlap. Lines with CJK characters
     * prefer the Chinese recognizer; pure Latin/numeric lines prefer the Latin recognizer.
     */
    fun mergeOcrLines(latin: List<OcrLine>, chinese: List<OcrLine>): List<OcrLine> {
        if (latin.isEmpty()) return sortVisualLines(chinese.filter { it.text.isNotBlank() })
        if (chinese.isEmpty()) return sortVisualLines(latin.filter { it.text.isNotBlank() })

        val usedChinese = BooleanArray(chinese.size)
        val merged = mutableListOf<OcrLine>()

        for (l in latin) {
            val lBox = l.box
            var matchIdx = -1
            if (lBox != null) {
                var bestScore = 0.0
                for (i in chinese.indices) {
                    if (usedChinese[i]) continue
                    val cBox = chinese[i].box ?: continue
                    val score = boxOverlapScore(lBox, cBox)
                    if (score > bestScore) {
                        bestScore = score
                        matchIdx = i
                    }
                }
            } else {
                matchIdx = chinese.indices.firstOrNull { !usedChinese[it] && chinese[it].text.trim() == l.text.trim() } ?: -1
            }

            if (matchIdx >= 0) {
                usedChinese[matchIdx] = true
                val c = chinese[matchIdx]
                merged += if (c.text.containsCjk()) c else l
            } else {
                merged += l
            }
        }
        for (i in chinese.indices) {
            if (!usedChinese[i]) merged += chinese[i]
        }
        return sortVisualLines(merged.filter { it.text.isNotBlank() })
    }

    /** Sorts OCR lines into reading order, keeping lines on the same visual row sorted left-to-right. */
    private fun sortVisualLines(lines: List<OcrLine>): List<OcrLine> {
        val (boxed, unboxed) = lines.partition { it.box != null }
        if (boxed.isEmpty()) return lines
        val sortedByTop = boxed.sortedWith(compareBy({ it.box!!.top }, { it.box!!.left }))
        val rows = mutableListOf<MutableList<OcrLine>>()
        for (line in sortedByTop) {
            val box = line.box!!
            val lastRow = rows.lastOrNull()
            val rowRef = lastRow?.firstOrNull()?.box
            if (rowRef != null) {
                val overlapY = min(rowRef.bottom, box.bottom) - max(rowRef.top, box.top)
                val minH = min(rowRef.bottom - rowRef.top, box.bottom - box.top).coerceAtLeast(1)
                if (overlapY > 0 && overlapY.toDouble() / minH >= 0.5) {
                    lastRow += line
                    continue
                }
            }
            rows += mutableListOf(line)
        }
        return rows.flatMap { row -> row.sortedBy { it.box!!.left } } + unboxed
    }

    private fun boxOverlapScore(a: OcrBox, b: OcrBox): Double {
        val overlapY = min(a.bottom, b.bottom) - max(a.top, b.top)
        val minH = min(a.bottom - a.top, b.bottom - b.top).coerceAtLeast(1)
        if (overlapY <= 0 || overlapY.toDouble() / minH < 0.5) return 0.0
        val overlapX = min(a.right, b.right) - max(a.left, b.left)
        val minW = min(a.right - a.left, b.right - b.left).coerceAtLeast(1)
        if (overlapX <= 0 || overlapX.toDouble() / minW < 0.3) return 0.0
        return (overlapY.toDouble() / minH) + (overlapX.toDouble() / minW)
    }

    fun parse(
        lines: List<OcrLine>,
        entities: List<ExtractedEntity> = emptyList(),
        referenceDate: LocalDate = LocalDate.now(),
        airports: (String) -> Airport?,
        existingFlights: List<FlightEntity> = emptyList(),
        cachedLookup: (String, LocalDate) -> List<LookupLeg> = { _, _ -> emptyList() },
    ): ScanParseResult {
        val cleanLines = lines.map { it.copy(text = it.text.trim()) }.filter { it.text.isNotEmpty() }
        val fullText = cleanLines.joinToString("\n") { it.text }
        val hasCjk = fullText.containsCjk()
        val readUnitCount = countReadUnits(fullText, hasCjk)

        val entityFlights = entities.filterIsInstance<ExtractedEntity.Flight>()
        val entityDates = entities.filterIsInstance<ExtractedEntity.Date>()
        val globalBookingRef = extractBookingRef(fullText)

        data class Anchor(val lineIndex: Int, val code: String, val airline: String, val number: String)

        val anchors = mutableListOf<Anchor>()
        cleanLines.forEachIndexed { idx, line ->
            val codes = extractFlightCodesOnLine(line.text, entityFlights)
            codes.forEach { (airline, number) ->
                anchors += Anchor(idx, airline + number, airline, number)
            }
        }

        // If ML Kit Entity Extraction spotted a flight number that didn't match line regex directly, attach it.
        if (anchors.isEmpty() && entityFlights.isNotEmpty()) {
            entityFlights.forEach { ef ->
                val idx = cleanLines.indexOfFirst { it.text.contains(ef.rawText, ignoreCase = true) }.coerceAtLeast(0)
                val code = parseFlightCode(ef.airline + ef.number) ?: return@forEach
                anchors += Anchor(idx, code.airline + code.number, code.airline, code.number)
            }
        }

        if (anchors.isEmpty()) {
            val bits = extractFoundBits(cleanLines, entityDates, referenceDate, airports, globalBookingRef)
            val fallback = buildFallbackDraft(bits)
            return ScanParseResult(
                candidates = emptyList(),
                foundBits = bits,
                fallbackDraft = fallback,
                readUnitCount = readUnitCount,
                hasCjk = hasCjk,
                flightNumberCount = 0,
            )
        }

        val rawCandidates = mutableListOf<ImportCandidate>()
        var lastDate: LocalDate? = null

        anchors.forEachIndexed { aIdx, anchor ->
            val prevAnchorLine = if (aIdx > 0) anchors[aIdx - 1].lineIndex else -1
            val nextAnchorLine = if (aIdx + 1 < anchors.size) anchors[aIdx + 1].lineIndex else cleanLines.size

            // If multiple anchors sit on the same line, isolate only the anchor line for this pass.
            val sameLineNext = aIdx + 1 < anchors.size && anchors[aIdx + 1].lineIndex == anchor.lineIndex
            val sameLinePrev = aIdx > 0 && anchors[aIdx - 1].lineIndex == anchor.lineIndex

            val segStart = when {
                sameLinePrev -> anchor.lineIndex
                anchor.lineIndex > 0 && anchor.lineIndex - 1 > prevAnchorLine &&
                    lineHasHeaderInfo(cleanLines[anchor.lineIndex - 1].text, airports, referenceDate) -> anchor.lineIndex - 1
                else -> anchor.lineIndex
            }
            val segEnd = when {
                sameLineNext -> anchor.lineIndex
                nextAnchorLine - 1 > anchor.lineIndex && nextAnchorLine < cleanLines.size &&
                    lineHasHeaderInfo(cleanLines[nextAnchorLine - 1].text, airports, referenceDate) -> nextAnchorLine - 2
                else -> nextAnchorLine - 1
            }.coerceAtLeast(segStart)

            val segLines = cleanLines.subList(segStart, segEnd + 1)
            val segText = segLines.joinToString("\n") { it.text }
            val date = extractDate(segText, entityDates, referenceDate) ?: lastDate
            if (date != null) lastDate = date

            val (from, to) = extractRoute(segLines, airports)
            val parsedTimes = extractTimes(segText)
            val seat = extractSeat(segText).orEmpty()
            val (depTerminal, arrTerminal) = extractTerminals(segText)
            val aircraft = extractAircraft(segText).orEmpty()
            val segBookingRef = extractBookingRef(segText) ?: globalBookingRef.orEmpty()

            val draft = FlightDraft(
                flightNumber = anchor.code,
                date = date,
                from = from,
                to = to,
                departure = parsedTimes.dep,
                arrival = parsedTimes.arr,
                seat = seat,
                departureTerminal = depTerminal.orEmpty(),
                arrivalTerminal = arrTerminal.orEmpty(),
                aircraft = aircraft,
                bookingRef = segBookingRef,
            )

            val box = mergeBoxes(segLines.mapNotNull { it.box })
            rawCandidates += enrichCandidate(
                id = "${anchor.code}-$aIdx",
                draft = draft,
                depTruncated = parsedTimes.depTruncated,
                arrTruncated = parsedTimes.arrTruncated,
                highlightBox = box,
                referenceDate = referenceDate,
                airports = airports,
                existingFlights = existingFlights,
                cachedLookup = cachedLookup,
            )
        }

        val deduped = deduplicateCandidates(rawCandidates, existingFlights)
        return ScanParseResult(
            candidates = deduped,
            foundBits = emptyList(),
            fallbackDraft = FlightDraft(),
            readUnitCount = readUnitCount,
            hasCjk = hasCjk,
            flightNumberCount = deduped.size,
        )
    }

    /**
     * Enriches a [FlightDraft] (from OCR or BCBP) with missing/cut-off times using only
     * [cachedLookup] (session cache) and [existingFlights], never making network calls.
     */
    fun enrichCandidate(
        id: String,
        draft: FlightDraft,
        depTruncated: String? = null,
        arrTruncated: String? = null,
        highlightBox: OcrBox? = null,
        referenceDate: LocalDate = LocalDate.now(),
        airports: (String) -> Airport?,
        existingFlights: List<FlightEntity> = emptyList(),
        cachedLookup: (String, LocalDate) -> List<LookupLeg> = { _, _ -> emptyList() },
    ): ImportCandidate {
        var updated = draft
        val uncertain = mutableSetOf<UncertainField>()
        var kind: UncertaintyKind? = null

        val code = parseFlightCode(updated.flightNumber)
        val normCode = code?.let { it.airline + it.number } ?: updated.flightNumber.uppercase()
        val lookupDate = updated.date ?: referenceDate

        val usual = findUsualSchedule(
            code = normCode,
            date = lookupDate,
            from = updated.from,
            to = updated.to,
            airports = airports,
            existingFlights = existingFlights,
            cachedLookup = cachedLookup,
        )

        if (updated.from == null && usual?.from != null) updated = updated.copy(from = usual.from)
        if (updated.to == null && usual?.to != null) updated = updated.copy(to = usual.to)
        if (updated.departureTerminal.isBlank() && !usual?.depTerminal.isNullOrBlank()) {
            updated = updated.copy(departureTerminal = usual.depTerminal.orEmpty())
        }
        if (updated.arrivalTerminal.isBlank() && !usual?.arrTerminal.isNullOrBlank()) {
            updated = updated.copy(arrivalTerminal = usual.arrTerminal.orEmpty())
        }
        if (updated.aircraft.isBlank() && !usual?.aircraft.isNullOrBlank()) {
            updated = updated.copy(aircraft = usual.aircraft.orEmpty())
        }

        if (updated.departure == null) {
            if (usual != null) {
                updated = updated.copy(departure = usual.depTime)
                uncertain += UncertainField.DepartureTime
                kind = if (depTruncated != null) UncertaintyKind.DepartureCutOffUsual else UncertaintyKind.DepartureMissingUsual
            } else if (depTruncated != null) {
                val padded = parseTruncatedTime(depTruncated)
                if (padded != null) updated = updated.copy(departure = padded)
                uncertain += UncertainField.DepartureTime
                kind = UncertaintyKind.TimeCutOffCheck
            } else {
                uncertain += UncertainField.DepartureTime
                kind = UncertaintyKind.TimeMissingCheck
            }
        }

        if (updated.arrival == null) {
            if (usual != null) {
                updated = updated.copy(arrival = usual.arrTime)
                uncertain += UncertainField.ArrivalTime
                kind = if (arrTruncated != null) UncertaintyKind.ArrivalCutOffUsual else UncertaintyKind.ArrivalMissingUsual
            } else if (arrTruncated != null) {
                val padded = parseTruncatedTime(arrTruncated)
                if (padded != null) updated = updated.copy(arrival = padded)
                uncertain += UncertainField.ArrivalTime
                if (kind == null) kind = UncertaintyKind.TimeCutOffCheck
            } else {
                uncertain += UncertainField.ArrivalTime
                if (kind == null) kind = UncertaintyKind.TimeMissingCheck
            }
        }

        if (updated.date == null) uncertain += UncertainField.Date
        if (updated.from == null || updated.to == null) {
            uncertain += UncertainField.Route
            if (kind == null) kind = UncertaintyKind.RouteMissingCheck
        }

        return ImportCandidate(
            id = id,
            draft = updated,
            uncertain = uncertain,
            uncertaintyKind = kind,
            alreadyLogged = isAlreadyLogged(updated, existingFlights),
            highlightBox = highlightBox,
        )
    }

    fun isAlreadyLogged(draft: FlightDraft, existingFlights: List<FlightEntity>): Boolean {
        val code = parseFlightCode(draft.flightNumber) ?: return false
        val date = draft.date ?: return false
        return existingFlights.any { f ->
            if (f.status == FlightStatus.Cancelled) return@any false
            if (f.airlineIata != code.airline || f.flightNumber.trimStart('0').ifEmpty { "0" } != code.number) return@any false
            val routeMatches = (draft.from == null || f.fromIata == draft.from.iata) &&
                (draft.to == null || f.toIata == draft.to.iata)
            if (!routeMatches) return@any false
            val zone = draft.from?.zone ?: ZoneId.of("UTC")
            val fDate = f.departureScheduled.atZone(zone).toLocalDate()
            val fUtcDate = f.departureScheduled.atZone(ZoneId.of("UTC")).toLocalDate()
            fDate == date || fUtcDate == date
        }
    }

    private data class UsualSchedule(
        val from: Airport?,
        val to: Airport?,
        val depTime: LocalTime,
        val arrTime: LocalTime,
        val depTerminal: String?,
        val arrTerminal: String?,
        val aircraft: String?,
    )

    private fun findUsualSchedule(
        code: String,
        date: LocalDate,
        from: Airport?,
        to: Airport?,
        airports: (String) -> Airport?,
        existingFlights: List<FlightEntity>,
        cachedLookup: (String, LocalDate) -> List<LookupLeg>,
    ): UsualSchedule? {
        val legs = cachedLookup(code, date)
        val matchedLeg = legs.firstOrNull { leg ->
            (from == null || leg.from == from.iata) && (to == null || leg.to == to.iata)
        } ?: legs.singleOrNull()
        if (matchedLeg != null) {
            return UsualSchedule(
                from = airports(matchedLeg.from),
                to = airports(matchedLeg.to),
                depTime = matchedLeg.departure.toLocalTime(),
                arrTime = matchedLeg.arrival.toLocalTime(),
                depTerminal = matchedLeg.departureTerminal,
                arrTerminal = matchedLeg.arrivalTerminal,
                aircraft = null,
            )
        }

        val parsed = parseFlightCode(code) ?: return null
        val normCode = parsed.airline + parsed.number
        val candidates = existingFlights
            .filter {
                it.status != FlightStatus.Cancelled &&
                    (it.airlineIata + it.flightNumber.trimStart('0').ifEmpty { "0" }) == normCode
            }
            .sortedByDescending { it.departureScheduled }
        val matchedFlight = candidates.firstOrNull { f ->
            (from == null || f.fromIata == from.iata) && (to == null || f.toIata == to.iata)
        } ?: candidates.firstOrNull() ?: return null

        val fFrom = airports(matchedFlight.fromIata) ?: return null
        val fTo = airports(matchedFlight.toIata) ?: return null
        return UsualSchedule(
            from = fFrom,
            to = fTo,
            depTime = matchedFlight.departureScheduled.atZone(fFrom.zone).toLocalTime(),
            arrTime = matchedFlight.arrivalScheduled.atZone(fTo.zone).toLocalTime(),
            depTerminal = matchedFlight.departureTerminal,
            arrTerminal = matchedFlight.arrivalTerminal,
            aircraft = matchedFlight.aircraft,
        )
    }

    private fun deduplicateCandidates(
        raw: List<ImportCandidate>,
        existingFlights: List<FlightEntity>,
    ): List<ImportCandidate> {
        val byKey = LinkedHashMap<String, ImportCandidate>()
        for (c in raw) {
            val code = parseFlightCode(c.draft.flightNumber)?.let { it.airline + it.number } ?: c.draft.flightNumber
            val key = listOf(code, c.draft.date?.toString().orEmpty(), c.draft.from?.iata.orEmpty(), c.draft.to?.iata.orEmpty()).joinToString("|")
            val prev = byKey[key]
            if (prev == null) {
                byKey[key] = c
            } else {
                val mergedDraft = prev.draft.copy(
                    from = prev.draft.from ?: c.draft.from,
                    to = prev.draft.to ?: c.draft.to,
                    departure = prev.draft.departure ?: c.draft.departure,
                    arrival = prev.draft.arrival ?: c.draft.arrival,
                    seat = prev.draft.seat.ifBlank { c.draft.seat },
                    departureTerminal = prev.draft.departureTerminal.ifBlank { c.draft.departureTerminal },
                    arrivalTerminal = prev.draft.arrivalTerminal.ifBlank { c.draft.arrivalTerminal },
                    aircraft = prev.draft.aircraft.ifBlank { c.draft.aircraft },
                    bookingRef = prev.draft.bookingRef.ifBlank { c.draft.bookingRef },
                )
                val mergedUncertain = prev.uncertain.intersect(c.uncertain)
                byKey[key] = prev.copy(
                    draft = mergedDraft,
                    uncertain = mergedUncertain,
                    uncertaintyKind = if (mergedUncertain.isEmpty()) null else prev.uncertaintyKind,
                    alreadyLogged = isAlreadyLogged(mergedDraft, existingFlights),
                )
            }
        }
        return byKey.values.toList()
    }

    private fun extractFlightCodesOnLine(line: String, entityFlights: List<ExtractedEntity.Flight>): List<Pair<String, String>> {
        val result = mutableListOf<Pair<String, String>>()
        val explicitFlight = explicitFlightLineRegex.containsMatchIn(line)
        for (m in flightCodeRegex.findAll(line)) {
            val rawMatch = m.value
            val prefix = line.substring(0, m.range.first).trimEnd()
            if (prefix.endsWith("Boeing", ignoreCase = true) ||
                prefix.endsWith("Airbus", ignoreCase = true) ||
                prefix.endsWith("波音") ||
                prefix.endsWith("空客") ||
                prefix.endsWith("Seat", ignoreCase = true) ||
                prefix.endsWith("Gate", ignoreCase = true) ||
                prefix.endsWith("Terminal", ignoreCase = true) ||
                prefix.endsWith("座位") ||
                prefix.endsWith("登机口")
            ) continue
            if (aircraftCodeRegex.matches(rawMatch.replace(" ", ""))) continue
            // Reject lowercase tokens unless explicitly tagged as flight on the line.
            if (!explicitFlight && rawMatch != rawMatch.uppercase()) continue

            val code = parseFlightCode(rawMatch) ?: continue
            val isEntityMatch = entityFlights.any {
                it.airline.equals(code.airline, ignoreCase = true) &&
                    it.number.trimStart('0').ifEmpty { "0" } == code.number
            }
            if (Airlines.isKnown(code.airline) || isEntityMatch || explicitFlight) {
                val pair = code.airline to code.number
                if (pair !in result) result += pair
            }
        }
        return result
    }

    private fun lineHasHeaderInfo(line: String, airports: (String) -> Airport?, referenceDate: LocalDate): Boolean {
        val times = extractTimes(line)
        if (times.dep != null || times.depTruncated != null) return false
        return extractDate(line, emptyList(), referenceDate) != null
    }

    internal fun extractDate(text: String, entityDates: List<ExtractedEntity.Date>, referenceDate: LocalDate): LocalDate? {
        zhDateRegex.find(text)?.let { m ->
            val y = m.groupValues[1].toIntOrNull()
            val month = m.groupValues[2].toIntOrNull() ?: return@let null
            val day = m.groupValues[3].toIntOrNull() ?: return@let null
            resolveDate(y, month, day, referenceDate)?.let { return it }
        }
        isoDateRegex.find(text)?.let { m ->
            val y = m.groupValues[1].toIntOrNull()
            val month = m.groupValues[2].toIntOrNull() ?: return@let null
            val day = m.groupValues[3].toIntOrNull() ?: return@let null
            resolveDate(y, month, day, referenceDate)?.let { return it }
        }
        enDayMonthRegex.find(text)?.let { m ->
            val day = m.groupValues[1].toIntOrNull() ?: return@let null
            val month = monthMap[m.groupValues[2].uppercase()] ?: return@let null
            val y = m.groupValues[3].toIntOrNull()
            resolveDate(y, month, day, referenceDate)?.let { return it }
        }
        enMonthDayRegex.find(text)?.let { m ->
            val month = monthMap[m.groupValues[1].uppercase()] ?: return@let null
            val day = m.groupValues[2].toIntOrNull() ?: return@let null
            val y = m.groupValues[3].toIntOrNull()
            resolveDate(y, month, day, referenceDate)?.let { return it }
        }
        slashDateRegex.find(text)?.let { m ->
            val a = m.groupValues[1].toIntOrNull() ?: return@let null
            val b = m.groupValues[2].toIntOrNull() ?: return@let null
            val rawY = m.groupValues[3].toIntOrNull()
            val y = rawY?.let { if (it < 100) 2000 + it else it }
            val (day, month) = if (b > 12) b to a else a to b
            resolveDate(y, month, day, referenceDate)?.let { return it }
        }
        entityDates.firstOrNull { text.contains(it.rawText, ignoreCase = true) }?.let { return it.date }
        return null
    }

    private fun resolveDate(year: Int?, month: Int, day: Int, referenceDate: LocalDate): LocalDate? {
        if (month !in 1..12 || day !in 1..31) return null
        if (year != null) return runCatching { LocalDate.of(year, month, day) }.getOrNull()
        val y = referenceDate.year
        return listOf(y - 1, y, y + 1)
            .mapNotNull { yr ->
                if (month == 2 && day == 29 && !Year.isLeap(yr.toLong())) null
                else runCatching { LocalDate.of(yr, month, day) }.getOrNull()
            }
            .minByOrNull { abs(ChronoUnit.DAYS.between(referenceDate, it)) }
    }

    private fun extractRoute(lines: List<OcrLine>, airports: (String) -> Airport?): Pair<Airport?, Airport?> {
        // Prefer lines that visibly look like a route with an arrow or separator.
        val prioritized = lines.sortedByDescending { if (routeArrowRegex.containsMatchIn(it.text)) 1 else 0 }
        for (line in prioritized) {
            val found = extractAirportsInText(line.text, airports)
            if (found.size >= 2) return found[0] to found[1]
        }
        val all = mutableListOf<Airport>()
        for (line in lines) {
            for (a in extractAirportsInText(line.text, airports)) {
                if (all.lastOrNull()?.iata != a.iata) all += a
            }
        }
        return all.getOrNull(0) to all.getOrNull(1)
    }

    internal fun extractAirportsInText(text: String, airports: (String) -> Airport?): List<Airport> {
        data class Hit(val start: Int, val airport: Airport)
        val hits = mutableListOf<Hit>()

        for (m in iataTokenRegex.findAll(text)) {
            val code = m.groupValues[1]
            if (code in iataStopwords) continue
            // Avoid matching parts of flight numbers or PNR tokens when glued.
            val airport = airports(code) ?: continue
            hits += Hit(m.range.first, airport)
        }

        val usedRanges = mutableListOf<IntRange>()
        for ((alias, iata) in zhAirportAliases) {
            var idx = text.indexOf(alias)
            while (idx >= 0) {
                val range = idx until (idx + alias.length)
                if (usedRanges.none { it.first <= range.last && range.first <= it.last }) {
                    val airport = airports(iata)
                    if (airport != null) {
                        hits += Hit(idx, airport)
                        usedRanges += range
                    }
                }
                idx = text.indexOf(alias, idx + alias.length)
            }
        }

        val lower = text.lowercase()
        for ((alias, iata) in enCityAliases) {
            val regex = Regex("""\b${Regex.escape(alias)}\b""")
            for (m in regex.findAll(lower)) {
                if (usedRanges.none { it.first <= m.range.last && m.range.first <= it.last }) {
                    val airport = airports(iata)
                    if (airport != null) {
                        hits += Hit(m.range.first, airport)
                        usedRanges += m.range
                    }
                }
            }
        }

        val ordered = hits.sortedBy { it.start }.map { it.airport }
        val deduped = mutableListOf<Airport>()
        for (a in ordered) {
            if (deduped.lastOrNull()?.iata != a.iata) deduped += a
        }
        return deduped
    }

    private data class ParsedTimes(
        val dep: LocalTime? = null,
        val arr: LocalTime? = null,
        val depTruncated: String? = null,
        val arrTruncated: String? = null,
    )

    private fun extractTimes(text: String): ParsedTimes {
        val entries = mutableListOf<Pair<LocalTime?, String?>>()
        for (m in timeRegex.findAll(text)) {
            if (m.groupValues[1].isNotEmpty()) {
                var h = m.groupValues[1].toIntOrNull() ?: continue
                val min = m.groupValues[2].toIntOrNull() ?: continue
                val ampm = m.groupValues[3].uppercase()
                if (ampm == "PM" && h in 1..11) h += 12
                if (ampm == "AM" && h == 12) h = 0
                if (h in 0..23 && min in 0..59) {
                    entries += LocalTime.of(h, min) to null
                }
            } else if (m.groupValues[4].isNotEmpty()) {
                entries += null to m.value
            }
        }
        val dep = entries.getOrNull(0)
        val arr = entries.getOrNull(1)
        return ParsedTimes(
            dep = dep?.first,
            arr = arr?.first,
            depTruncated = dep?.second,
            arrTruncated = arr?.second,
        )
    }

    private fun parseTruncatedTime(raw: String): LocalTime? {
        val parts = raw.split(':')
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val tens = parts[1].toIntOrNull() ?: return null
        if (h !in 0..23 || tens !in 0..5) return null
        return LocalTime.of(h, tens * 10)
    }

    private fun extractSeat(text: String): String? =
        seatRegex.find(text)?.groupValues?.get(1)?.uppercase()

    private fun extractBookingRef(text: String): String? =
        bookingRefRegex.find(text)?.groupValues?.get(1)?.uppercase()?.takeIf { ref ->
            ref.any { it.isLetter() } && ref !in iataStopwords
        }

    private fun extractTerminals(text: String): Pair<String?, String?> {
        val found = terminalRegex.findAll(text).mapNotNull { m ->
            val raw = m.groupValues[1].ifEmpty { m.groupValues[2] }.ifEmpty { m.groupValues[3] }.uppercase()
            if (raw.isEmpty()) null else "T$raw"
        }.toList()
        return found.getOrNull(0) to found.getOrNull(1)
    }

    private fun extractAircraft(text: String): String? =
        aircraftDisplayRegex.find(text)?.value?.trim()?.replace(Regex("\\s+"), " ")

    private fun extractFoundBits(
        lines: List<OcrLine>,
        entityDates: List<ExtractedEntity.Date>,
        referenceDate: LocalDate,
        airports: (String) -> Airport?,
        globalBookingRef: String?,
    ): List<FoundBit> {
        val text = lines.joinToString("\n") { it.text }
        val bits = mutableListOf<FoundBit>()
        extractDate(text, entityDates, referenceDate)?.let { bits += FoundBit.DateBit(it) }
        val seenAirports = HashSet<String>()
        for (line in lines) {
            for (a in extractAirportsInText(line.text, airports)) {
                if (seenAirports.add(a.iata) && seenAirports.size <= 2) {
                    bits += FoundBit.AirportBit(a)
                }
            }
        }
        val times = extractTimes(text)
        times.dep?.let { bits += FoundBit.TimeBit(it) }
        times.arr?.let { bits += FoundBit.TimeBit(it) }
        extractSeat(text)?.let { bits += FoundBit.SeatBit(it) }
        globalBookingRef?.let { bits += FoundBit.BookingRefBit(it) }
        return bits
    }

    private fun buildFallbackDraft(bits: List<FoundBit>): FlightDraft {
        val airports = bits.filterIsInstance<FoundBit.AirportBit>().map { it.airport }
        val times = bits.filterIsInstance<FoundBit.TimeBit>().map { it.time }
        return FlightDraft(
            date = bits.filterIsInstance<FoundBit.DateBit>().firstOrNull()?.date,
            from = airports.getOrNull(0),
            to = airports.getOrNull(1),
            departure = times.getOrNull(0),
            arrival = times.getOrNull(1),
            seat = bits.filterIsInstance<FoundBit.SeatBit>().firstOrNull()?.seat.orEmpty(),
            bookingRef = bits.filterIsInstance<FoundBit.BookingRefBit>().firstOrNull()?.ref.orEmpty(),
        )
    }

    private fun mergeBoxes(boxes: List<OcrBox>): OcrBox? {
        if (boxes.isEmpty()) return null
        return OcrBox(
            left = boxes.minOf { it.left },
            top = boxes.minOf { it.top },
            right = boxes.maxOf { it.right },
            bottom = boxes.maxOf { it.bottom },
        )
    }

    private fun countReadUnits(text: String, hasCjk: Boolean): Int {
        if (!hasCjk) return text.split(Regex("\\s+")).count { it.isNotBlank() }
        var count = 0
        var inAsciiWord = false
        for (cp in text.codePoints().toArray()) {
            if (Character.UnicodeScript.of(cp) == Character.UnicodeScript.HAN) {
                count++
                inAsciiWord = false
            } else if (Character.isLetterOrDigit(cp)) {
                if (!inAsciiWord) {
                    count++
                    inAsciiWord = true
                }
            } else {
                inAsciiWord = false
            }
        }
        return count
    }

    private fun String.containsCjk(): Boolean = codePoints().anyMatch {
        Character.UnicodeScript.of(it) == Character.UnicodeScript.HAN
    }
}
