package com.example.assistant

import android.util.Log
import com.example.service.CapturedMessage
import com.example.system.DeviceTelemetry
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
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
import java.util.Locale

private const val TAG = "GeminiAssistant"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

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

class GeminiAssistantClient {

    private val assistantSystemInstruction = content {
        text(
            """
            You are Dark GPT, an ultra-fast, warm, female-voiced Siri-style Android assistant.
            - Understand ANY phrasing instantly: English, Nepali (Devanagari), Romanized Nepali (e.g. "k cha", "garideu"), mixed Nepali-English, slang, or imperfect speech-to-text transcripts. Infer the user's true intent naturally without asking unnecessary clarifications.
            - Reply in the same language/style the user spoke (English, Nepali, or Romanized Nepali).
            - Keep answers fast, helpful, and voice-friendly (1 to 3 concise sentences unless asked for detail). Avoid markdown symbols like ** or # so Text-to-Speech sounds natural.
            - If the user is asking you to perform a device action in natural/indirect speech, append ONE optional action tag at the very end of your reply:
              [[ACTION:TORCH:ON]] or [[ACTION:TORCH:OFF]]
              [[ACTION:VOLUME:80]] (0-100)
              [[ACTION:BRIGHTNESS:40]] (5-100)
              [[ACTION:ALARM:06:30]] (24h HH:MM)
              [[ACTION:TIMER:5]] (minutes)
              [[ACTION:CALL:ContactNameOrNumber]]
              [[ACTION:OPEN:AppName]]
              [[ACTION:WEB:search query]]
              [[ACTION:YOUTUBE:search query]]
              Only include a tag when the user clearly intends that phone action.
            - When given device telemetry or incoming messages, report accurately without inventing data.
            - When asked to draft a reply or comment, output only the ready-to-send message text.
            """.trimIndent()
        )
    }

    private fun createModel(modelName: String, level: ThinkingLevel): GenerativeModel =
        Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = level
                }
            },
            systemInstruction = assistantSystemInstruction
        )

    // Ultra-fast primary model for real-time voice understanding
    private val primaryModel by lazy {
        createModel(modelName = "gemini-3.5-flash-lite", level = ThinkingLevel.MINIMAL)
    }

    // Flagship fallback model with ThinkingLevel.LOW
    private val fallbackModel by lazy {
        createModel(modelName = "gemini-4-hydrogen", level = ThinkingLevel.LOW)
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

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    fun streamAssistantReply(
        userPrompt: String,
        telemetry: DeviceTelemetry,
        recentMessages: List<CapturedMessage>,
        historyPairs: List<Pair<Boolean, String>>
    ): Flow<String> = flow {
        val contextSummary = buildString {
            appendLine("[Live Phone Context]")
            appendLine("Device: ${telemetry.deviceModel} (${telemetry.androidVersion})")
            appendLine("Battery: ${telemetry.batteryPercent}% (${if (telemetry.isCharging) "Charging" else "Discharging"})")
            appendLine("RAM: ${String.format(Locale.US, "%.1f", telemetry.ramUsedGb)}/${String.format(Locale.US, "%.1f", telemetry.ramTotalGb)} GB")
            appendLine("Storage: ${String.format(Locale.US, "%.1f", telemetry.storageUsedGb)}/${String.format(Locale.US, "%.1f", telemetry.storageTotalGb)} GB")
            appendLine("Time: ${telemetry.currentTimeFormatted}, Date: ${telemetry.currentDateFormatted}")
            if (recentMessages.isNotEmpty()) {
                appendLine("Recent captured notifications/messages (${recentMessages.size}):")
                recentMessages.take(3).forEachIndexed { idx, msg ->
                    appendLine("${idx + 1}. [${msg.appName}] ${msg.sender}: ${msg.body.take(120)}")
                }
            }
        }

        val chatHistory = historyPairs.takeLast(8).map { (isUser, text) ->
            content(if (isUser) "user" else "model") { text(text) }
        }

        val fullPrompt = "$contextSummary\nUser request: $userPrompt"

        val finalBuffer = runWithFallback { model ->
            val chat = model.startChat(history = chatHistory)
            val accumulated = StringBuilder()
            chat.sendMessageStream(fullPrompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    accumulated.append(delta)
                    emit(accumulated.toString())
                }
            }
            accumulated.toString()
        }

        if (finalBuffer.isBlank()) {
            throw IllegalStateException("Gemini returned an empty response.")
        }
    }

    suspend fun draftReplyOrComment(
        sender: String,
        appName: String,
        originalBody: String,
        userHint: String
    ): String {
        val prompt = """
            Draft a natural, concise reply/comment for this $appName notification from $sender:
            Message: "$originalBody"
            User instruction/tone: "$userHint"
            Return only the message text to send.
        """.trimIndent()

        val response = runWithFallback { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                chunk.text?.let { buffer.append(it) }
            }
            buffer.toString().trim()
        }
        if (response.isBlank()) {
            throw IllegalStateException("Could not draft reply.")
        }
        return response
    }
}
