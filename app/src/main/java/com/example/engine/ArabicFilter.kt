package com.example.engine

object ArabicFilter {

    private fun isArabicChar(ch: Char): Boolean {
        val code = ch.code
        return (code in 0x0600..0x06FF) ||
            (code in 0x0750..0x077F) ||
            (code in 0x08A0..0x08FF) ||
            (code in 0xFB50..0xFDFF) ||
            (code in 0xFE70..0xFEFF)
    }

    /**
     * Returns true when the text contains meaningful non-Arabic letters that should be translated
     * into Arabic. Pure numbers, punctuation, time strings, or already-Arabic text return false.
     */
    fun needsArabicTranslation(rawText: String): Boolean {
        val trimmed = rawText.trim()
        if (trimmed.length < 2) return false

        var arabicLetters = 0
        var foreignLetters = 0

        for (ch in trimmed) {
            if (isArabicChar(ch)) {
                arabicLetters++
            } else if (Character.isLetter(ch)) {
                foreignLetters++
            }
        }

        if (foreignLetters == 0) return false
        // Skip if already predominantly Arabic (e.g., Arabic sentence with one brand acronym)
        return foreignLetters > arabicLetters || (arabicLetters == 0 && foreignLetters >= 1)
    }

    fun normalizeForCache(text: String): String {
        return text.trim().replace(Regex("\\s+"), " ")
    }
}
