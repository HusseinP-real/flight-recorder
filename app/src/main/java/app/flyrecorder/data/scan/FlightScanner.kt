package app.flyrecorder.data.scan

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.util.Base64
import app.flyrecorder.data.online.OnlineConfig
import app.flyrecorder.data.online.OnlineError
import app.flyrecorder.data.online.OnlinePolicy
import app.flyrecorder.data.online.OnlineProtocol
import app.flyrecorder.data.online.OnlineReader
import app.flyrecorder.data.online.OnlineResult
import app.flyrecorder.data.online.displayName
import java.io.ByteArrayOutputStream
import android.net.Uri
import app.flyrecorder.data.Airports
import app.flyrecorder.data.FlightEntity
import app.flyrecorder.data.lookup.FlightLookup
import app.flyrecorder.ui.add.FlightDraft
import app.flyrecorder.ui.scan.ImportSourceKind
import com.google.android.gms.tasks.Task
import com.google.mlkit.nl.entityextraction.Entity
import com.google.mlkit.nl.entityextraction.EntityExtraction
import com.google.mlkit.nl.entityextraction.EntityExtractionParams
import com.google.mlkit.nl.entityextraction.EntityExtractorOptions
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

sealed interface ScanProgress {
    data object ReadingText : ScanProgress
    data class FindingFlights(
        val readUnitCount: Int,
        val hasCjk: Boolean,
        val boxes: List<OcrBox>,
        /** Gemini Nano is reading the text too. */
        val usesModel: Boolean = false,
    ) : ScanProgress

    data class MatchingAirports(
        val readUnitCount: Int,
        val hasCjk: Boolean,
        val flightCount: Int,
        val boxes: List<OcrBox>,
        val usesModel: Boolean = false,
    ) : ScanProgress

    /** The phone is done; the picture (or text) is now with the online model. */
    data class AskingOnline(
        val provider: String,
        /** The phone found something already (then this is "every time" mode or a check). */
        val localFound: Boolean,
        val readUnitCount: Int,
        val boxes: List<OcrBox>,
    ) : ScanProgress

    data class Finished(
        val source: ImportSourceKind,
        val rawText: String,
        val result: ScanParseResult,
        val imageWidth: Int = 0,
        val imageHeight: Int = 0,
        val usedModel: Boolean = false,
        /** Which online model was asked, if any. */
        val online: String? = null,
        /** Set when the online model was asked and failed; the result is then the phone's own. */
        val onlineError: OnlineError? = null,
    ) : ScanProgress

    data object Unreadable : ScanProgress
}

/**
 * On-device ML Kit scanner for boarding pass barcodes (PDF417/Aztec/QR) and booking screenshots.
 * Never triggers online AviationStack requests; uses only [FlightLookup.peekCached].
 */
class FlightScanner(
    private val app: Application,
    private val lookup: FlightLookup,
    private val clock: Clock,
    private val onDevice: OnDeviceModel,
    private val online: OnlineReader,
    /** Online AI settings with the key, or null when it's off or not set up. Read per scan. */
    private val onlineConfig: suspend () -> OnlineConfig?,
) {
    private val barcodeScanner by lazy {
        BarcodeScanning.getClient(
            BarcodeScannerOptions.Builder()
                .setBarcodeFormats(
                    Barcode.FORMAT_PDF417,
                    Barcode.FORMAT_AZTEC,
                    Barcode.FORMAT_QR_CODE,
                    Barcode.FORMAT_DATA_MATRIX,
                )
                .build(),
        )
    }

    private val modelScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val modelDownloads = ConcurrentHashMap<String, Deferred<Boolean>>()

    private val latinRecognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    private val chineseRecognizer by lazy { TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build()) }

    fun scanImage(uri: Uri, existingFlights: List<FlightEntity>): Flow<ScanProgress> = flow {
        emit(ScanProgress.ReadingText)
        val today = LocalDate.now(clock)
        val image = loadInputImage(uri) ?: run {
            emit(ScanProgress.Unreadable)
            return@flow
        }

        // 1. Try boarding pass barcode first on any image (covers e-boarding-pass screenshots).
        val barcodes = runCatching { barcodeScanner.process(image).awaitTask() }.getOrDefault(emptyList())
        for (barcode in barcodes) {
            val raw = barcode.rawValue ?: continue
            val bcbpResult = scanBcbp(raw, existingFlights)
            if (bcbpResult != null) {
                emit(
                    ScanProgress.Finished(
                        source = ImportSourceKind.BoardingPass,
                        rawText = raw,
                        result = bcbpResult,
                        imageWidth = image.width,
                        imageHeight = image.height,
                    ),
                )
                return@flow
            }
        }

        // 2. Bilingual OCR (Latin + Chinese) merged by bounding box overlap.
        val latinText = runCatching { latinRecognizer.process(image).awaitTask() }.getOrNull()
        val chineseText = runCatching { chineseRecognizer.process(image).awaitTask() }.getOrNull()
        val mergedLines = ScreenshotParser.mergeOcrLines(
            latin = latinText?.toOcrLines().orEmpty(),
            chinese = chineseText?.toOcrLines().orEmpty(),
        )
        val boxes = mergedLines.mapNotNull { it.box }
        val rawText = mergedLines.joinToString("\n") { it.text }
        val preCheck = ScreenshotParser.parse(
            lines = mergedLines,
            referenceDate = today,
            airports = { Airports[it] },
        )

        val usesModel = rawText.isNotBlank() && modelReady()
        emit(
            ScanProgress.FindingFlights(
                readUnitCount = preCheck.readUnitCount,
                hasCjk = preCheck.hasCjk,
                boxes = boxes,
                usesModel = usesModel,
            ),
        )

        // 3. Gemini Nano (if ready) alongside ML Kit Entity Extraction; both are best-effort.
        val (entities, nano) = coroutineScope {
            val nano = async { if (usesModel) askModel(rawText, today) else null }
            extractEntities(rawText, includeChinese = preCheck.hasCjk) to nano.await()
        }
        emit(
            ScanProgress.MatchingAirports(
                readUnitCount = preCheck.readUnitCount,
                hasCjk = preCheck.hasCjk,
                flightCount = maxOf(
                    preCheck.flightNumberCount,
                    entities.count { it is ExtractedEntity.Flight },
                    nano?.size ?: 0,
                ),
                boxes = boxes,
                usesModel = usesModel,
            ),
        )

        val local = mergeModel(
            ScreenshotParser.parse(
                lines = mergedLines,
                entities = entities,
                referenceDate = today,
                airports = { Airports[it] },
                existingFlights = existingFlights,
                cachedLookup = lookup::peekCached,
            ),
            nano, today, existingFlights,
        )

        // 4. Online AI with the user's key, when it's on and (in "only when needed") the phone found nothing.
        val config = onlineConfig()
        var result = local
        var onlineError: OnlineError? = null
        if (OnlinePolicy.shouldAsk(config, local)) {
            config!!
            emit(ScanProgress.AskingOnline(config.displayName, local.candidates.isNotEmpty(), preCheck.readUnitCount, boxes))
            val jpeg = encodeForUpload(uri)
            val asked = askOnline(config, today, rawText, jpeg, local, existingFlights)
            result = asked.first
            onlineError = asked.second
        }
        emit(
            ScanProgress.Finished(
                source = ImportSourceKind.Screenshot,
                rawText = rawText,
                result = result,
                imageWidth = image.width,
                imageHeight = image.height,
                usedModel = !nano.isNullOrEmpty(),
                online = config?.takeIf { OnlinePolicy.shouldAsk(it, local) }?.displayName,
                onlineError = onlineError,
            ),
        )
    }.flowOn(Dispatchers.Default)

    /**
     * Sends [ocrText] (and the picture, if any) to the online model and folds its flights into
     * [local] the same way as Gemini Nano's, except that values needn't appear in the phone's OCR text.
     */
    private suspend fun askOnline(
        config: OnlineConfig,
        today: LocalDate,
        ocrText: String,
        jpegBase64: String?,
        local: ScanParseResult,
        existingFlights: List<FlightEntity>,
    ): Pair<ScanParseResult, OnlineError?> {
        val answer = when (val r = online.read(config, today, ocrText.ifBlank { null }, jpegBase64)) {
            is OnlineResult.Ok -> r.value
            is OnlineResult.Failed -> return local to r.error
        }
        val flights = NanoResultValidator.parse(answer, ocrText, today, airports = { Airports[it] }, requireEvidence = false)
            ?: return local to OnlineError.BadAnswer
        val merged = NanoMerge.merge(
            rules = local,
            nano = flights,
            referenceDate = today,
            airports = { Airports[it] },
            existingFlights = existingFlights,
            cachedLookup = lookup::peekCached,
            kind = UncertaintyKind.ReadOnlineCheck,
            idPrefix = "online",
        )
        return merged to null
    }

    /**
     * The picture as a JPEG for upload: at most [OnlineProtocol.MAX_IMAGE_EDGE] on the long edge,
     * turned upright, and re-encoded (which also drops EXIF data such as location).
     */
    private suspend fun encodeForUpload(uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val source = ImageDecoder.createSource(app.contentResolver, uri)
            val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val w = info.size.width
                val h = info.size.height
                val scale = minOf(1f, OnlineProtocol.MAX_IMAGE_EDGE.toFloat() / maxOf(w, h))
                decoder.setTargetSize((w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1))
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
            bitmap.recycle()
            Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
        }.getOrNull()
    }

    /** Checks AICore once and loads Gemini Nano early, so the first picture doesn't wait for it. */
    fun prepareModel() {
        modelScope.launch {
            onDevice.refresh()
            onDevice.warmUp()
        }
    }

    /** Gemini Nano is ready on this phone (asks AICore if nobody has yet). */
    suspend fun modelReady(): Boolean = when (onDevice.status.value) {
        is OnDeviceModelStatus.Ready -> true
        OnDeviceModelStatus.Checking -> onDevice.refresh() is OnDeviceModelStatus.Ready
        else -> false
    }

    /** Nano's flights for [text], already checked against the text, or null if it didn't answer usefully. */
    private suspend fun askModel(text: String, today: LocalDate): List<NanoFlight>? {
        val answer = onDevice.structure(text, today) ?: return null
        return NanoResultValidator.parse(answer, text, today, airports = { Airports[it] })
    }

    private fun mergeModel(
        rules: ScanParseResult,
        nano: List<NanoFlight>?,
        today: LocalDate,
        existingFlights: List<FlightEntity>,
    ): ScanParseResult = if (nano.isNullOrEmpty()) rules else NanoMerge.merge(
        rules = rules,
        nano = nano,
        referenceDate = today,
        airports = { Airports[it] },
        existingFlights = existingFlights,
        cachedLookup = lookup::peekCached,
    )

    fun scanBcbp(raw: String, existingFlights: List<FlightEntity>): ScanParseResult? {
        val today = LocalDate.now(clock)
        val legs = BcbpParser.parse(raw, today)
        if (legs.isEmpty()) return null
        val candidates = legs.mapIndexed { idx, leg ->
            ScreenshotParser.enrichCandidate(
                id = "bcbp-${leg.airlineIata}${leg.flightNumber}-$idx",
                draft = leg.toDraft { Airports[it] },
                referenceDate = today,
                airports = { Airports[it] },
                existingFlights = existingFlights,
                cachedLookup = lookup::peekCached,
            )
        }
        return ScanParseResult(
            candidates = candidates,
            foundBits = emptyList(),
            fallbackDraft = FlightDraft(),
            readUnitCount = raw.length,
            hasCjk = false,
            flightNumberCount = candidates.size,
        )
    }

    suspend fun scanText(
        text: String,
        existingFlights: List<FlightEntity>,
        onAskingOnline: (provider: String) -> Unit = {},
    ): ScanProgress.Finished {
        val bcbp = scanBcbp(text.trim(), existingFlights)
        if (bcbp != null) {
            return ScanProgress.Finished(ImportSourceKind.BoardingPass, text.trim(), bcbp)
        }
        val today = LocalDate.now(clock)
        val lines = text.lines().map { OcrLine(it.trim()) }.filter { it.text.isNotEmpty() }
        val hasCjk = text.codePoints().anyMatch { Character.UnicodeScript.of(it) == Character.UnicodeScript.HAN }
        val usesModel = modelReady()
        val (entities, nano) = coroutineScope {
            val nano = async { if (usesModel) askModel(text, today) else null }
            extractEntities(text, includeChinese = hasCjk) to nano.await()
        }
        val local = mergeModel(
            ScreenshotParser.parse(
                lines = lines,
                entities = entities,
                referenceDate = today,
                airports = { Airports[it] },
                existingFlights = existingFlights,
                cachedLookup = lookup::peekCached,
            ),
            nano, today, existingFlights,
        )
        val config = onlineConfig()
        if (!OnlinePolicy.shouldAsk(config, local)) {
            return ScanProgress.Finished(ImportSourceKind.SelectedText, text, local, usedModel = !nano.isNullOrEmpty())
        }
        config!!
        onAskingOnline(config.displayName)
        val (result, error) = askOnline(config, today, text, null, local, existingFlights)
        return ScanProgress.Finished(
            ImportSourceKind.SelectedText, text, result,
            usedModel = !nano.isNullOrEmpty(), online = config.displayName, onlineError = error,
        )
    }

    private suspend fun loadInputImage(uri: Uri): InputImage? = withContext(Dispatchers.IO) {
        runCatching { InputImage.fromFilePath(app, uri) }.getOrNull() ?: runCatching {
            app.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)?.let { InputImage.fromBitmap(it, 0) }
            }
        }.getOrNull()
    }

    private suspend fun extractEntities(text: String, includeChinese: Boolean): List<ExtractedEntity> {
        if (text.isBlank()) return emptyList()
        val results = mutableListOf<ExtractedEntity>()
        results += runExtractor(EntityExtractorOptions.ENGLISH, text)
        if (includeChinese) {
            results += runExtractor(EntityExtractorOptions.CHINESE, text)
        }
        return results
    }

    /**
     * Starts (or joins) the one-off model download for [language] in [modelScope], so it keeps going
     * when a scan stops waiting for it. A failed download is forgotten and retried on the next scan.
     */
    private fun ensureModel(language: String): Deferred<Boolean> = modelDownloads.getOrPut(language) {
        modelScope.async {
            val client = EntityExtraction.getClient(EntityExtractorOptions.Builder(language).build())
            val ok = try {
                runCatching { client.downloadModelIfNeeded().awaitTask() }.isSuccess
            } finally {
                client.close()
            }
            if (!ok) modelDownloads.remove(language)
            ok
        }
    }

    private suspend fun runExtractor(language: String, text: String): List<ExtractedEntity> {
        // On a fresh install the model isn't there yet: don't hold the scan up; rules still work without it.
        val ready = withTimeoutOrNull(2_500L) { ensureModel(language).await() } ?: false
        if (!ready) return emptyList()
        return withTimeoutOrNull(2_500L) {
            runCatching {
                val extractor = EntityExtraction.getClient(
                    EntityExtractorOptions.Builder(language).build(),
                )
                try {
                    val annotations = extractor.annotate(
                        EntityExtractionParams.Builder(text).build(),
                    ).awaitTask()
                    val zone = clock.zone
                    annotations.flatMap { ann ->
                        ann.entities.mapNotNull { entity ->
                            when (entity.type) {
                                Entity.TYPE_FLIGHT_NUMBER -> {
                                    val fn = entity.asFlightNumberEntity() ?: return@mapNotNull null
                                    val airline = fn.airlineCode.trim().uppercase()
                                    val number = fn.flightNumber.trim().uppercase()
                                    if (airline.isEmpty() || number.isEmpty()) null
                                    else ExtractedEntity.Flight(airline, number, ann.annotatedText)
                                }
                                Entity.TYPE_DATE_TIME -> {
                                    val dt = entity.asDateTimeEntity() ?: return@mapNotNull null
                                    val date = Instant.ofEpochMilli(dt.timestampMillis).atZone(zone).toLocalDate()
                                    ExtractedEntity.Date(date, ann.annotatedText)
                                }
                                else -> null
                            }
                        }
                    }
                } finally {
                    extractor.close()
                }
            }.getOrDefault(emptyList())
        }.orEmpty()
    }

    private fun Text.toOcrLines(): List<OcrLine> = textBlocks.flatMap { block ->
        block.lines.map { line ->
            val box = line.boundingBox?.let { OcrBox(it.left, it.top, it.right, it.bottom) }
            OcrLine(line.text, box)
        }
    }
}

internal suspend fun <T> Task<T>.awaitTask(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { result ->
        if (cont.isActive) cont.resume(result)
    }
    addOnFailureListener { e ->
        if (cont.isActive) cont.resumeWithException(e)
    }
    addOnCanceledListener {
        if (cont.isActive) cont.resumeWithException(CancellationException("ML Kit task cancelled"))
    }
}
