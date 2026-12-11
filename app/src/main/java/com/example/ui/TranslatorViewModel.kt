package com.example.ui

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.ArabicStyle
import com.example.data.model.LiveSessionState
import com.example.data.model.OverlayStyle
import com.example.data.model.TranslationEngineMode
import com.example.data.model.TranslationRegion
import com.example.data.model.TranslatorSettings
import com.example.data.preferences.SettingsRepository
import com.example.engine.ScreenTranslationCoordinator
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class LabUiState(
    val selectedImageUri: Uri? = null,
    val selectedImageWidth: Int = 1,
    val selectedImageHeight: Int = 1,
    val imageRegions: List<TranslationRegion> = emptyList(),
    val imageVisionText: String = "",
    val isImageTranslating: Boolean = false,
    val imageError: String? = null,
    val quickInputText: String = "",
    val quickOutputText: String = "",
    val quickLatencyMs: Long = 0L,
    val isQuickTranslating: Boolean = false,
    val quickError: String? = null
)

class TranslatorViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsRepo = SettingsRepository(application.applicationContext)

    val sessionState: StateFlow<LiveSessionState> = ScreenTranslationCoordinator.sessionState

    val settings: StateFlow<TranslatorSettings> = settingsRepo.settingsFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = TranslatorSettings()
        )

    private val _labState = MutableStateFlow(LabUiState())
    val labState: StateFlow<LabUiState> = _labState.asStateFlow()

    private var imageJob: Job? = null
    private var quickJob: Job? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false

    init {
        ScreenTranslationCoordinator.refreshApiKeyStatus()
        viewModelScope.launch {
            settingsRepo.settingsFlow.collect { latest ->
                ScreenTranslationCoordinator.updateSettings(latest)
            }
        }
        tts = TextToSpeech(application.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val res = tts?.setLanguage(Locale("ar"))
                ttsReady = res != TextToSpeech.LANG_MISSING_DATA &&
                    res != TextToSpeech.LANG_NOT_SUPPORTED
            }
        }
    }

    fun speakArabic(text: String) {
        if (ttsReady && text.isNotBlank()) {
            tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "turjuman_tts")
        }
    }

    fun updateModelId(modelId: String) {
        viewModelScope.launch { settingsRepo.updateModelId(modelId) }
    }

    fun updateEngineMode(mode: TranslationEngineMode) {
        viewModelScope.launch { settingsRepo.updateEngineMode(mode) }
    }

    fun updateOverlayStyle(style: OverlayStyle) {
        viewModelScope.launch { settingsRepo.updateOverlayStyle(style) }
    }

    fun updateArabicStyle(style: ArabicStyle) {
        viewModelScope.launch { settingsRepo.updateArabicStyle(style) }
    }

    fun updateAutoScanEnabled(enabled: Boolean) {
        viewModelScope.launch { settingsRepo.updateAutoScanEnabled(enabled) }
    }

    fun updateScanIntervalMs(intervalMs: Long) {
        viewModelScope.launch { settingsRepo.updateScanIntervalMs(intervalMs) }
    }

    fun updateOverlayOpacity(opacity: Float) {
        viewModelScope.launch { settingsRepo.updateOverlayOpacity(opacity) }
    }

    fun updateDarkTheme(darkTheme: Boolean) {
        viewModelScope.launch { settingsRepo.updateDarkTheme(darkTheme) }
    }

    fun clearLogs() {
        ScreenTranslationCoordinator.clearLogs()
    }

    fun clearCache() {
        ScreenTranslationCoordinator.clearCache()
    }

    fun translatePickedImage(uri: Uri) {
        imageJob?.cancel()
        imageJob = viewModelScope.launch {
            _labState.update {
                it.copy(
                    selectedImageUri = uri,
                    imageRegions = emptyList(),
                    imageVisionText = "",
                    isImageTranslating = true,
                    imageError = null
                )
            }
            try {
                val bitmap = loadBitmapFromUri(uri)
                if (bitmap == null) {
                    _labState.update {
                        it.copy(
                            isImageTranslating = false,
                            imageError = "تعذر قراءة الصورة المختارة"
                        )
                    }
                    return@launch
                }
                _labState.update {
                    it.copy(
                        selectedImageWidth = bitmap.width,
                        selectedImageHeight = bitmap.height
                    )
                }
                ScreenTranslationCoordinator.translateStaticImage(
                    bitmap = bitmap,
                    settings = settings.value
                ) { regions, visionText ->
                    _labState.update {
                        it.copy(
                            imageRegions = regions,
                            imageVisionText = visionText
                        )
                    }
                }
                if (!bitmap.isRecycled) bitmap.recycle()
                _labState.update { it.copy(isImageTranslating = false) }
            } catch (e: Exception) {
                _labState.update {
                    it.copy(
                        isImageTranslating = false,
                        imageError = e.message ?: "فشلت ترجمة الصورة"
                    )
                }
            }
        }
    }

    fun updateQuickInput(text: String) {
        _labState.update { it.copy(quickInputText = text, quickError = null) }
    }

    fun translateQuickText() {
        val input = _labState.value.quickInputText.trim()
        if (input.isEmpty()) return

        quickJob?.cancel()
        quickJob = viewModelScope.launch {
            val start = SystemClock.elapsedRealtime()
            var firstTokenMs = 0L
            _labState.update {
                it.copy(
                    isQuickTranslating = true,
                    quickOutputText = "",
                    quickLatencyMs = 0L,
                    quickError = null
                )
            }
            try {
                ScreenTranslationCoordinator.streamQuickText(input, settings.value)
                    .collect { partial ->
                        if (firstTokenMs == 0L) {
                            firstTokenMs = SystemClock.elapsedRealtime() - start
                        }
                        _labState.update {
                            it.copy(
                                quickOutputText = partial,
                                quickLatencyMs = firstTokenMs
                            )
                        }
                    }
                _labState.update { it.copy(isQuickTranslating = false) }
            } catch (e: Exception) {
                _labState.update {
                    it.copy(
                        isQuickTranslating = false,
                        quickError = e.message ?: "تعذرت الترجمة"
                    )
                }
            }
        }
    }

    private suspend fun loadBitmapFromUri(uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
        val resolver = getApplication<Application>().contentResolver
        runCatching {
            val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val source = ImageDecoder.createSource(resolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    decoder.isMutableRequired = true
                }
            } else {
                resolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                }
            } ?: return@runCatching null

            val maxDim = 1440f
            val scale = minOf(1f, maxDim / maxOf(raw.width, raw.height))
            if (scale < 0.99f) {
                val scaled = Bitmap.createScaledBitmap(
                    raw,
                    (raw.width * scale).toInt().coerceAtLeast(1),
                    (raw.height * scale).toInt().coerceAtLeast(1),
                    true
                )
                raw.recycle()
                scaled
            } else {
                raw
            }
        }.getOrNull()
    }

    override fun onCleared() {
        tts?.stop()
        tts?.shutdown()
        super.onCleared()
    }
}
