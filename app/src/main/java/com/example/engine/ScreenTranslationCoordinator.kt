package com.example.engine

import android.graphics.Bitmap
import android.graphics.Rect
import android.os.SystemClock
import com.example.data.model.LiveSessionState
import com.example.data.model.TranslationEngineMode
import com.example.data.model.TranslationLogEntry
import com.example.data.model.TranslationRegion
import com.example.data.model.TranslatorSettings
import com.example.data.openrouter.OpenRouterClient
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine

object ScreenTranslationCoordinator {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val openRouterClient = OpenRouterClient()
    private val cache = TranslationCache()
    private val textRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    private val _sessionState = MutableStateFlow(
        LiveSessionState(isApiKeyConfigured = openRouterClient.isApiKeyConfigured())
    )
    val sessionState: StateFlow<LiveSessionState> = _sessionState.asStateFlow()

    private val _settings = MutableStateFlow(TranslatorSettings())
    val settings: StateFlow<TranslatorSettings> = _settings.asStateFlow()

    @Volatile
    private var pillExclusionRect: Rect? = null

    @Volatile
    private var lastFrameSignature: IntArray? = null

    @Volatile
    private var lastAnalyzedHash: String = ""

    private var activeTranslationJob: Job? = null

    fun refreshApiKeyStatus() {
        _sessionState.update {
            it.copy(isApiKeyConfigured = openRouterClient.isApiKeyConfigured())
        }
    }

    fun updateSettings(newSettings: TranslatorSettings) {
        _settings.value = newSettings
    }

    fun updatePillExclusionRect(rect: Rect?) {
        pillExclusionRect = rect
    }

    fun onServiceStarted(width: Int, height: Int) {
        lastFrameSignature = null
        lastAnalyzedHash = ""
        _sessionState.update {
            it.copy(
                isRunning = true,
                isPaused = false,
                isTranslating = false,
                isApiKeyConfigured = openRouterClient.isApiKeyConfigured(),
                captureWidth = width,
                captureHeight = height,
                statusMessage = "البث المباشر نشط — بانتظار نصوص أجنبية",
                errorMessage = null
            )
        }
    }

    fun onCaptureResized(width: Int, height: Int) {
        lastFrameSignature = null
        _sessionState.update {
            it.copy(captureWidth = width, captureHeight = height)
        }
    }

    fun onServiceStopped() {
        activeTranslationJob?.cancel()
        lastFrameSignature = null
        lastAnalyzedHash = ""
        _sessionState.update {
            it.copy(
                isRunning = false,
                isPaused = false,
                isTranslating = false,
                activeRegions = emptyList(),
                liveVisionText = "",
                statusMessage = "تم إيقاف مشاركة الشاشة"
            )
        }
    }

    fun setPaused(paused: Boolean) {
        if (paused) {
            activeTranslationJob?.cancel()
        }
        _sessionState.update {
            it.copy(
                isPaused = paused,
                isTranslating = false,
                activeRegions = if (paused) emptyList() else it.activeRegions,
                liveVisionText = if (paused) "" else it.liveVisionText,
                statusMessage = if (paused) "الترجمة متوقفة مؤقتاً" else "البث المباشر نشط"
            )
        }
    }

    fun onServiceError(message: String) {
        _sessionState.update {
            it.copy(
                isTranslating = false,
                errorMessage = message,
                statusMessage = message
            )
        }
    }

    fun clearLogs() {
        _sessionState.update { it.copy(recentLogs = emptyList()) }
    }

    fun clearCache() {
        cache.clear()
        lastAnalyzedHash = ""
        lastFrameSignature = null
    }

    fun requestForceScan() {
        lastFrameSignature = null
        lastAnalyzedHash = ""
    }

    fun onNewScreenFrame(bitmap: Bitmap, force: Boolean = false) {
        val current = _sessionState.value
        val activeSettings = _settings.value
        if (!current.isRunning || (current.isPaused && !force)) {
            bitmap.recycle()
            return
        }
        if (!activeSettings.autoScanEnabled && !force) {
            bitmap.recycle()
            return
        }

        val signature = computeFrameSignature(bitmap)
        val prevSig = lastFrameSignature
        if (!force && prevSig != null && !hasSignificantChange(prevSig, signature)) {
            bitmap.recycle()
            return
        }
        lastFrameSignature = signature

        activeTranslationJob?.cancel()
        activeTranslationJob = scope.launch {
            try {
                when (activeSettings.engineMode) {
                    TranslationEngineMode.HYBRID_OCR_STREAM -> {
                        runHybridOcrStream(bitmap, activeSettings, force)
                    }
                    TranslationEngineMode.VISION_AI_DIRECT -> {
                        runVisionDirectStream(bitmap, activeSettings)
                    }
                }
            } catch (_: CancellationException) {
                // Superseded by newer frame
            } catch (e: Exception) {
                _sessionState.update {
                    it.copy(
                        isTranslating = false,
                        errorMessage = e.message ?: "تعذر تحليل الشاشة"
                    )
                }
            } finally {
                if (!bitmap.isRecycled) {
                    bitmap.recycle()
                }
            }
        }
    }

    private suspend fun runHybridOcrStream(
        bitmap: Bitmap,
        settings: TranslatorSettings,
        force: Boolean
    ) {
        val startMs = SystemClock.elapsedRealtime()
        val ocrResult = recognizeText(bitmap)
        val nonArabicBlocks = extractForeignBlocks(ocrResult, pillExclusionRect)

        if (nonArabicBlocks.isEmpty()) {
            lastAnalyzedHash = ""
            _sessionState.update {
                it.copy(
                    isTranslating = false,
                    activeRegions = emptyList(),
                    statusMessage = "لا توجد نصوص أجنبية على الشاشة"
                )
            }
            return
        }

        val contentSignature = nonArabicBlocks.joinToString("|") { it.text }
        if (!force && contentSignature == lastAnalyzedHash && _sessionState.value.activeRegions.isNotEmpty()) {
            return
        }
        lastAnalyzedHash = contentSignature

        val initialRegions = mutableListOf<TranslationRegion>()
        val missingForAi = mutableListOf<Pair<Int, String>>()
        var cacheHitsAdded = 0

        nonArabicBlocks.forEachIndexed { index, block ->
            val cached = cache.get(block.text, settings.arabicStyle)
            if (cached != null) {
                cacheHitsAdded++
                initialRegions.add(
                    TranslationRegion(
                        id = index,
                        originalText = block.text,
                        translatedText = cached,
                        bounds = block.bounds,
                        fromCache = true,
                        isPending = false
                    )
                )
            } else {
                initialRegions.add(
                    TranslationRegion(
                        id = index,
                        originalText = block.text,
                        translatedText = "...",
                        bounds = block.bounds,
                        fromCache = false,
                        isPending = true
                    )
                )
                missingForAi.add(index to block.text)
            }
        }

        if (missingForAi.isEmpty()) {
            val latency = SystemClock.elapsedRealtime() - startMs
            _sessionState.update {
                it.copy(
                    isTranslating = false,
                    lastLatencyMs = latency,
                    cacheHits = it.cacheHits + cacheHitsAdded,
                    activeRegions = initialRegions,
                    errorMessage = null,
                    statusMessage = "ترجمة فورية من الذاكرة ($latency ms)"
                )
            }
            return
        }

        // Immediately show cached regions + subtle pending state
        _sessionState.update {
            it.copy(
                isTranslating = true,
                cacheHits = it.cacheHits + cacheHitsAdded,
                activeRegions = initialRegions,
                errorMessage = null,
                statusMessage = "جاري الترجمة الفورية لـ ${missingForAi.size} نص..."
            )
        }

        val mutableRegions = initialRegions.toMutableList()
        var firstTokenLatency = 0L

        openRouterClient.streamBatchTextTranslations(
            segments = missingForAi,
            modelId = settings.modelId,
            arabicStyle = settings.arabicStyle
        ).collect { (idx, partialArabic) ->
            if (firstTokenLatency == 0L) {
                firstTokenLatency = SystemClock.elapsedRealtime() - startMs
            }
            if (idx in mutableRegions.indices) {
                val existing = mutableRegions[idx]
                mutableRegions[idx] = existing.copy(
                    translatedText = partialArabic,
                    isPending = false,
                    fromCache = false
                )
                _sessionState.update {
                    it.copy(
                        activeRegions = mutableRegions.toList(),
                        lastLatencyMs = firstTokenLatency
                    )
                }
            }
        }

        val totalLatency = SystemClock.elapsedRealtime() - startMs
        val newLogs = mutableListOf<TranslationLogEntry>()
        mutableRegions.forEach { region ->
            if (!region.fromCache && !region.isPending && region.translatedText != "...") {
                cache.put(region.originalText, settings.arabicStyle, region.translatedText)
                newLogs.add(
                    TranslationLogEntry(
                        id = UUID.randomUUID().toString(),
                        sourceText = region.originalText,
                        arabicText = region.translatedText,
                        timestampMs = System.currentTimeMillis(),
                        latencyMs = totalLatency,
                        fromCache = false,
                        engineMode = TranslationEngineMode.HYBRID_OCR_STREAM
                    )
                )
            }
        }

        _sessionState.update { state ->
            state.copy(
                isTranslating = false,
                lastLatencyMs = if (firstTokenLatency > 0L) firstTokenLatency else totalLatency,
                aiTranslations = state.aiTranslations + newLogs.size,
                activeRegions = mutableRegions.toList(),
                recentLogs = (newLogs + state.recentLogs).take(40),
                errorMessage = null,
                statusMessage = "مترجم مباشرة (${firstTokenLatency.coerceAtLeast(1L)} ms)"
            )
        }
    }

    private suspend fun runVisionDirectStream(
        bitmap: Bitmap,
        settings: TranslatorSettings
    ) {
        val startMs = SystemClock.elapsedRealtime()
        var firstTokenMs = 0L
        var latestText = ""

        _sessionState.update {
            it.copy(
                isTranslating = true,
                errorMessage = null,
                statusMessage = "Vision AI يقرأ ويترجم الشاشة..."
            )
        }

        openRouterClient.streamVisionScreenTranslation(
            bitmap = bitmap,
            modelId = settings.modelId,
            arabicStyle = settings.arabicStyle
        ).collect { streamedArabic ->
            if (firstTokenMs == 0L) {
                firstTokenMs = SystemClock.elapsedRealtime() - startMs
            }
            latestText = streamedArabic
            _sessionState.update {
                it.copy(
                    liveVisionText = streamedArabic,
                    lastLatencyMs = firstTokenMs
                )
            }
        }

        val totalMs = SystemClock.elapsedRealtime() - startMs
        val entry = if (latestText.isNotBlank()) {
            TranslationLogEntry(
                id = UUID.randomUUID().toString(),
                sourceText = "[لقطة شاشة Vision AI]",
                arabicText = latestText.trim(),
                timestampMs = System.currentTimeMillis(),
                latencyMs = totalMs,
                fromCache = false,
                engineMode = TranslationEngineMode.VISION_AI_DIRECT
            )
        } else null

        _sessionState.update { state ->
            state.copy(
                isTranslating = false,
                lastLatencyMs = if (firstTokenMs > 0L) firstTokenMs else totalMs,
                aiTranslations = state.aiTranslations + if (entry != null) 1 else 0,
                recentLogs = if (entry != null) (listOf(entry) + state.recentLogs).take(40) else state.recentLogs,
                statusMessage = "ترجمة Vision مكتملة (${firstTokenMs.coerceAtLeast(1L)} ms)"
            )
        }
    }

    /**
     * Used by the in-app Screenshot/Photo Translator tab so users can translate any image immediately.
     */
    suspend fun translateStaticImage(
        bitmap: Bitmap,
        settings: TranslatorSettings,
        onProgress: (List<TranslationRegion>, String) -> Unit
    ) {
        if (settings.engineMode == TranslationEngineMode.VISION_AI_DIRECT) {
            openRouterClient.streamVisionScreenTranslation(bitmap, settings.modelId, settings.arabicStyle)
                .collect { visionText ->
                    onProgress(emptyList(), visionText)
                }
            return
        }

        val ocr = recognizeText(bitmap)
        val blocks = extractForeignBlocks(ocr, null)
        if (blocks.isEmpty()) {
            // Fallback to Vision AI if OCR didn't find Latin script (e.g. Japanese/Chinese/Cyrillic)
            openRouterClient.streamVisionScreenTranslation(bitmap, settings.modelId, settings.arabicStyle)
                .collect { visionText ->
                    onProgress(emptyList(), visionText)
                }
            return
        }

        val regions = blocks.mapIndexed { idx, block ->
            val cached = cache.get(block.text, settings.arabicStyle)
            TranslationRegion(
                id = idx,
                originalText = block.text,
                translatedText = cached ?: "...",
                bounds = block.bounds,
                fromCache = cached != null,
                isPending = cached == null
            )
        }.toMutableList()

        onProgress(regions.toList(), "")

        val missing = regions.filter { it.isPending }.map { it.id to it.originalText }
        if (missing.isNotEmpty()) {
            openRouterClient.streamBatchTextTranslations(
                segments = missing,
                modelId = settings.modelId,
                arabicStyle = settings.arabicStyle
            ).collect { (idx, translated) ->
                if (idx in regions.indices) {
                    regions[idx] = regions[idx].copy(
                        translatedText = translated,
                        isPending = false
                    )
                    onProgress(regions.toList(), "")
                }
            }
            regions.forEach {
                if (!it.isPending && it.translatedText != "...") {
                    cache.put(it.originalText, settings.arabicStyle, it.translatedText)
                }
            }
        }
    }

    fun streamQuickText(
        sourceText: String,
        settings: TranslatorSettings
    ) = openRouterClient.streamQuickTextTranslation(
        sourceText = sourceText,
        modelId = settings.modelId,
        arabicStyle = settings.arabicStyle
    )

    private suspend fun recognizeText(bitmap: Bitmap): Text = suspendCancellableCoroutine { cont ->
        val inputImage = InputImage.fromBitmap(bitmap, 0)
        textRecognizer.process(inputImage)
            .addOnSuccessListener { result ->
                if (cont.isActive) cont.resume(result)
            }
            .addOnFailureListener { e ->
                if (cont.isActive) cont.resumeWithException(e)
            }
    }

    private data class DetectedBlock(val text: String, val bounds: Rect)

    private fun extractForeignBlocks(ocr: Text, exclusionRect: Rect?): List<DetectedBlock> {
        val results = mutableListOf<DetectedBlock>()
        for (block in ocr.textBlocks) {
            val rect = block.boundingBox ?: continue
            if (exclusionRect != null && Rect.intersects(rect, exclusionRect)) {
                continue
            }
            val cleaned = block.text.replace('\n', ' ').trim()
            if (ArabicFilter.needsArabicTranslation(cleaned)) {
                results.add(DetectedBlock(cleaned, rect))
            }
        }
        return results.take(24)
    }

    private fun computeFrameSignature(bitmap: Bitmap): IntArray {
        val grid = 16
        val sig = IntArray(grid * grid)
        val stepX = (bitmap.width / grid).coerceAtLeast(1)
        val stepY = (bitmap.height / grid).coerceAtLeast(1)
        val pill = pillExclusionRect
        var idx = 0
        for (gy in 0 until grid) {
            val y = (gy * stepY + stepY / 2).coerceAtMost(bitmap.height - 1)
            for (gx in 0 until grid) {
                val x = (gx * stepX + stepX / 2).coerceAtMost(bitmap.width - 1)
                if (pill != null && pill.contains(x, y)) {
                    sig[idx++] = -1
                    continue
                }
                val pixel = bitmap.getPixel(x, y)
                val r = (pixel shr 16) and 0xFF
                val g = (pixel shr 8) and 0xFF
                val b = pixel and 0xFF
                sig[idx++] = (r * 30 + g * 59 + b * 11) / 100
            }
        }
        return sig
    }

    private fun hasSignificantChange(prev: IntArray, next: IntArray): Boolean {
        if (prev.size != next.size) return true
        var diffSum = 0
        var compared = 0
        for (i in prev.indices) {
            if (prev[i] < 0 || next[i] < 0) continue
            diffSum += abs(prev[i] - next[i])
            compared++
        }
        if (compared == 0) return false
        val avgDiff = diffSum.toFloat() / compared
        return avgDiff > 6.5f
    }
}
