package com.example.domain

import kotlin.math.roundToInt

/**
 * Enforces authentic reading completion: the user must scroll to the end of today's passage
 * AND spend a minimum reading duration proportional to the passage's text length.
 */
object CompletionRuleEngine {

    /**
     * Computes required reading seconds from word/character length.
     * Supports both Latin words and Ethiopic/Ge'ez text (where words are separated by spaces or ፡).
     */
    fun requiredReadingSeconds(texts: List<String>): Int {
        val totalChars = texts.sumOf { it.trim().length }
        if (totalChars <= 0) return 15
        val wordEstimate = texts.sumOf { line ->
            line.trim().split(Regex("[\\s፡።]+")).count { it.isNotEmpty() }
        }.coerceAtLeast(totalChars / 6)
        // Roughly 4.5 words/sec max attentive skimming floor -> ~15s minimum, capped at 180s for long 5-chapter days
        return (wordEstimate / 4.5).roundToInt().coerceIn(15, 180)
    }

    fun canComplete(
        reachedEnd: Boolean,
        elapsedReadingSeconds: Int,
        requiredReadingSeconds: Int,
    ): Boolean = reachedEnd && elapsedReadingSeconds >= requiredReadingSeconds
}
