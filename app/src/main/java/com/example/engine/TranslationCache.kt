package com.example.engine

import android.util.LruCache
import com.example.data.model.ArabicStyle

class TranslationCache(maxEntries: Int = 1200) {

    private val cache = LruCache<String, String>(maxEntries)

    private fun buildKey(text: String, style: ArabicStyle): String {
        return "${style.name}::${ArabicFilter.normalizeForCache(text)}"
    }

    @Synchronized
    fun get(text: String, style: ArabicStyle): String? {
        return cache.get(buildKey(text, style))
    }

    @Synchronized
    fun put(text: String, style: ArabicStyle, arabicTranslation: String) {
        val cleaned = arabicTranslation.trim()
        if (cleaned.isNotEmpty()) {
            cache.put(buildKey(text, style), cleaned)
        }
    }

    @Synchronized
    fun clear() {
        cache.evictAll()
    }
}
