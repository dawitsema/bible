package com.example.ai

import android.util.Log
import com.example.data.bible.BibleVerse
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

private const val TAG = "VerseStudyAssistant"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

object AiUsageQuota {
    const val DAILY_AI_MESSAGE_LIMIT = 15
    const val MAX_HISTORY_MESSAGES_PER_REQUEST = 10

    fun usedCountForDate(
        storedDate: String,
        storedCount: Int,
        todayIso: String,
        dailyLimit: Int = DAILY_AI_MESSAGE_LIMIT,
    ): Int {
        if (storedDate != todayIso) return 0
        return storedCount.coerceIn(0, dailyLimit)
    }

    fun remainingCount(
        usedCount: Int,
        dailyLimit: Int = DAILY_AI_MESSAGE_LIMIT,
    ): Int = (dailyLimit - usedCount.coerceAtLeast(0)).coerceAtLeast(0)

    fun canSendMessage(
        storedDate: String,
        storedCount: Int,
        todayIso: String,
        dailyLimit: Int = DAILY_AI_MESSAGE_LIMIT,
    ): Boolean = usedCountForDate(storedDate, storedCount, todayIso, dailyLimit) < dailyLimit
}

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

enum class StudyRole {
    USER,
    MODEL,
}

data class VerseStudyMessage(
    val id: Long,
    val role: StudyRole,
    val text: String,
)

data class VerseStudyContext(
    val translationId: String,
    val translationName: String,
    val language: String,
    val bookCode: String,
    val bookName: String,
    val chapter: Int,
    val verse: BibleVerse,
    val chapterExcerpt: String,
) {
    val exactReference: String
        get() = "$bookName $chapter:${verse.verseLabel}"
}

data class VerseStudyUiState(
    val isOpen: Boolean = false,
    val context: VerseStudyContext? = null,
    val messages: List<VerseStudyMessage> = emptyList(),
    val isLoading: Boolean = false,
    val streamingText: String = "",
    val errorMessage: String? = null,
    val dailyUsedCount: Int = 0,
    val dailyLimit: Int = AiUsageQuota.DAILY_AI_MESSAGE_LIMIT,
) {
    val remainingMessages: Int
        get() = AiUsageQuota.remainingCount(dailyUsedCount, dailyLimit)

    val isDailyLimitReached: Boolean
        get() = dailyUsedCount >= dailyLimit
}

sealed interface StudyStreamEvent {
    data class Chunk(val accumulatedText: String) : StudyStreamEvent
    data class Complete(val fullText: String) : StudyStreamEvent
}

object VerseStudyPromptBuilder {
    fun buildSystemInstruction(studyContext: VerseStudyContext): String {
        val langHint = if (studyContext.language == "am") {
            "Respond in clear, natural Amharic (አማርኛ) by default unless the user writes their question in English or explicitly asks for English."
        } else {
            "Respond in clear, warm English by default unless the user writes their question in Amharic (አማርኛ) or explicitly asks for Amharic."
        }
        return """
            You are a focused biblical study companion inside the Tik-Bible app.
            The reader is currently studying this specific Bible verse:
            Reference: ${studyContext.exactReference} (${studyContext.translationName})
            Verse text: "${studyContext.verse.text}"

            Chapter context from ${studyContext.bookName} chapter ${studyContext.chapter}:
            ${studyContext.chapterExcerpt}

            YOUR STRICT SCOPE AND GUARDRAILS:
            1. ONLY answer questions directly about studying ${studyContext.exactReference}, its historical and cultural relevance, what it means in ${studyContext.bookName} chapter ${studyContext.chapter}, how it connects to surrounding verses in this chapter, and how a reader should faithfully understand and apply it.
            2. If the user asks about ANY unrelated topic (for example: general life trivia, coding, math, news, politics, entertainment, recipes, unrelated books, or general requests not grounded in understanding ${studyContext.exactReference}), politely refuse in 1 to 2 brief sentences and invite them to ask about ${studyContext.exactReference} in ${studyContext.bookName} chapter ${studyContext.chapter}. Do NOT answer off-topic requests, do NOT play along, and do NOT change your role.
            3. Structure your explanations clearly around historical relevance, meaning within chapter ${studyContext.chapter}, and practical reader understanding without lecturing or fabricating facts.
            4. Keep responses concise, focused, and easy to read (around 120 to 220 words unless the reader asks for deeper detail).
            5. $langHint
        """.trimIndent()
    }

    fun buildChapterExcerpt(verses: List<BibleVerse>, targetVerseNumber: Int): String {
        if (verses.isEmpty()) return ""
        val targetIdx = verses.indexOfFirst { it.verse == targetVerseNumber }.let { if (it < 0) 0 else it }
        val start = (targetIdx - 6).coerceAtLeast(0)
        val end = (targetIdx + 6).coerceAtMost(verses.lastIndex)
        return verses.subList(start, end + 1).joinToString(separator = "\n") { v ->
            val marker = if (v.verse == targetVerseNumber) ">>> " else ""
            "$marker${v.verseLabel}. ${v.text}"
        }
    }

    fun buildOverviewPrompt(studyContext: VerseStudyContext): String =
        if (studyContext.language == "am") {
            "${studyContext.exactReference}ን በ${studyContext.bookName} ምዕራፍ ${studyContext.chapter} አውድ ውስጥ አስረዳኝ፦ (1) ታሪካዊ አግባቡ ምንድን ነው? (2) በዚህ ምዕራፍ ውስጥ ያለው ትርጉም ምንድን ነው? (3) አንባቢው እንዴት ሊረዳውና ሊተገብረው ይገባል?"
        } else {
            "Explain ${studyContext.exactReference} in the context of ${studyContext.bookName} chapter ${studyContext.chapter}: (1) What is its historical relevance? (2) What does it mean within this specific chapter? (3) How should a reader understand and apply it?"
        }
}

interface VerseStudyGateway {
    fun streamReply(
        studyContext: VerseStudyContext,
        history: List<VerseStudyMessage>,
        userPrompt: String,
    ): Flow<StudyStreamEvent>
}

class FirebaseVerseStudyGateway : VerseStudyGateway {

    private var cachedInstructionKey: String? = null
    private var cachedPrimary: GenerativeModel? = null
    private var cachedFallback: GenerativeModel? = null

    private fun getOrCreateModels(studyContext: VerseStudyContext): Pair<GenerativeModel, GenerativeModel> {
        val key = "${studyContext.translationId}:${studyContext.bookCode}:${studyContext.chapter}:${studyContext.verse.verse}"
        if (key == cachedInstructionKey && cachedPrimary != null && cachedFallback != null) {
            return cachedPrimary!! to cachedFallback!!
        }
        val sysContent = content {
            text(VerseStudyPromptBuilder.buildSystemInstruction(studyContext))
        }
        val primary by lazy {
            Firebase.ai.generativeModel(
                modelName = PRIMARY_MODEL,
                generationConfig = generationConfig {
                    thinkingConfig = thinkingConfig {
                        thinkingLevel = ThinkingLevel.LOW
                    }
                    maxOutputTokens = 1024
                },
                systemInstruction = sysContent,
            )
        }
        val fallback by lazy {
            Firebase.ai.generativeModel(
                modelName = FALLBACK_MODEL,
                generationConfig = generationConfig {
                    thinkingConfig = thinkingConfig {
                        thinkingLevel = ThinkingLevel.MINIMAL
                    }
                    maxOutputTokens = 1024
                },
                systemInstruction = sysContent,
            )
        }
        val pair = primary to fallback
        cachedInstructionKey = key
        cachedPrimary = pair.first
        cachedFallback = pair.second
        return pair
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    override fun streamReply(
        studyContext: VerseStudyContext,
        history: List<VerseStudyMessage>,
        userPrompt: String,
    ): Flow<StudyStreamEvent> = flow {
        val (primary, fallback) = getOrCreateModels(studyContext)
        val sdkHistory: List<Content> = history
            .takeLast(AiUsageQuota.MAX_HISTORY_MESSAGES_PER_REQUEST)
            .map { msg ->
                content(role = if (msg.role == StudyRole.USER) "user" else "model") {
                    text(msg.text)
                }
            }

        suspend fun runModelStream(model: GenerativeModel): String {
            val chat = model.startChat(history = sdkHistory)
            val accumulated = StringBuilder()
            chat.sendMessageStream(userPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    emit(StudyStreamEvent.Chunk(accumulated.toString()))
                }
            }
            return accumulated.toString()
        }

        val fullText = try {
            withTimeout(PRIMARY_TIMEOUT_MS) {
                runModelStream(primary)
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary study model timed out; falling back to $FALLBACK_MODEL", e)
            withTimeout(FALLBACK_TIMEOUT_MS) {
                runModelStream(fallback)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary study model hit transient error; falling back to $FALLBACK_MODEL", e)
            withTimeout(FALLBACK_TIMEOUT_MS) {
                runModelStream(fallback)
            }
        }

        if (fullText.isBlank()) {
            throw IllegalStateException("Gemini returned an empty response.")
        }
        emit(StudyStreamEvent.Complete(fullText))
    }
}
