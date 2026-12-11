package com.example.data.model

import android.graphics.Rect

enum class TranslationEngineMode(
    val titleAr: String,
    val subtitleAr: String
) {
    HYBRID_OCR_STREAM(
        titleAr = "هجين فائق السرعة (OCR + بث AI)",
        subtitleAr = "يلتقط أماكن النصوص محلياً خلال 30ms ويترجمها مباشرة عبر OpenRouter"
    ),
    VISION_AI_DIRECT(
        titleAr = "الرؤية الذكية المباشرة (Vision AI)",
        subtitleAr = "يقرأ الشاشة كاملة بالذكاء الاصطناعي لكل اللغات والخطوط والألعاب"
    )
}

enum class OverlayStyle(
    val titleAr: String,
    val subtitleAr: String
) {
    IN_PLACE_BADGES(
        titleAr = "فوق النص مباشرة",
        subtitleAr = "يضع الترجمة العربية فوق كل نص أجنبي في مكانه على الشاشة"
    ),
    FLOATING_DOCK(
        titleAr = "شريط الترجمة العائم",
        subtitleAr = "يعرض الترجمة في لوحة قراءة عائمة أنيقة قابلة للسحب"
    )
}

enum class ArabicStyle(
    val titleAr: String,
    val promptInstruction: String
) {
    CLEAR_MODERN(
        titleAr = "فصحى معاصرة واضحة",
        promptInstruction = "Translate naturally into clear, concise Modern Standard Arabic."
    ),
    CONCISE_UI(
        titleAr = "مختصرة للواجهات والألعاب",
        promptInstruction = "Translate into ultra-concise Arabic matching UI button and subtitle length."
    ),
    EXPLANATORY(
        titleAr = "دقيقة ومفصلة للمقالات",
        promptInstruction = "Translate accurately into fluent Arabic preserving technical meaning."
    )
}

data class OpenRouterModelOption(
    val id: String,
    val displayName: String,
    val badgeAr: String,
    val supportsVision: Boolean
) {
    companion object {
        val PRESETS = listOf(
            OpenRouterModelOption(
                id = "google/gemini-2.5-flash",
                displayName = "Gemini 2.5 Flash",
                badgeAr = "الأسرع والأذكى",
                supportsVision = true
            ),
            OpenRouterModelOption(
                id = "google/gemini-2.0-flash-001",
                displayName = "Gemini 2.0 Flash",
                badgeAr = "استجابة فورية",
                supportsVision = true
            ),
            OpenRouterModelOption(
                id = "openai/gpt-4o-mini",
                displayName = "GPT-4o Mini",
                badgeAr = "دعم رؤية متوازن",
                supportsVision = true
            ),
            OpenRouterModelOption(
                id = "anthropic/claude-3.5-haiku",
                displayName = "Claude 3.5 Haiku",
                badgeAr = "صياغة عربية دقيقة",
                supportsVision = true
            ),
            OpenRouterModelOption(
                id = "meta-llama/llama-3.3-70b-instruct",
                displayName = "Llama 3.3 70B",
                badgeAr = "نصوص سريعة جداً",
                supportsVision = false
            )
        )
    }
}

data class TranslatorSettings(
    val modelId: String = OpenRouterModelOption.PRESETS.first().id,
    val engineMode: TranslationEngineMode = TranslationEngineMode.HYBRID_OCR_STREAM,
    val overlayStyle: OverlayStyle = OverlayStyle.IN_PLACE_BADGES,
    val arabicStyle: ArabicStyle = ArabicStyle.CLEAR_MODERN,
    val autoScanEnabled: Boolean = true,
    val scanIntervalMs: Long = 650L,
    val overlayOpacity: Float = 0.88f,
    val darkTheme: Boolean = true
)

data class TranslationRegion(
    val id: Int,
    val originalText: String,
    val translatedText: String,
    val bounds: Rect,
    val fromCache: Boolean = false,
    val isPending: Boolean = false
)

data class TranslationLogEntry(
    val id: String,
    val sourceText: String,
    val arabicText: String,
    val timestampMs: Long,
    val latencyMs: Long,
    val fromCache: Boolean,
    val engineMode: TranslationEngineMode
)

data class LiveSessionState(
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val isTranslating: Boolean = false,
    val isApiKeyConfigured: Boolean = true,
    val lastLatencyMs: Long = 0L,
    val cacheHits: Int = 0,
    val aiTranslations: Int = 0,
    val activeRegions: List<TranslationRegion> = emptyList(),
    val liveVisionText: String = "",
    val recentLogs: List<TranslationLogEntry> = emptyList(),
    val statusMessage: String = "جاهز لمشاركة الشاشة",
    val errorMessage: String? = null,
    val captureWidth: Int = 1080,
    val captureHeight: Int = 2400
)
