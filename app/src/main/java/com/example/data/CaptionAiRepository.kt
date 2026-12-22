package com.example.data

import android.content.Context
import android.net.Uri
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "CaptionAiRepository"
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

data class TranscriptionResult(
    val detectedLanguage: String,
    val segments: List<CaptionSegment>
)

class CaptionAiRepository {

    private val wordSchema = Schema.obj(
        properties = mapOf(
            "text" to Schema.string(description = "Single spoken word"),
            "startMs" to Schema.integer(description = "Word start timestamp in milliseconds"),
            "endMs" to Schema.integer(description = "Word end timestamp in milliseconds")
        )
    )

    private val segmentSchema = Schema.obj(
        properties = mapOf(
            "startMs" to Schema.integer(description = "Caption start timestamp in milliseconds"),
            "endMs" to Schema.integer(description = "Caption end timestamp in milliseconds"),
            "text" to Schema.string(description = "Short punchy subtitle phrase (3 to 7 words max)"),
            "words" to Schema.array(
                items = wordSchema,
                description = "Word-level timestamps strictly inside segment startMs..endMs"
            )
        )
    )

    private val transcriptionSchema = Schema.obj(
        properties = mapOf(
            "detectedLanguage" to Schema.string(
                description = "Detected spoken language, e.g., Hinglish, Hindi, English"
            ),
            "segments" to Schema.array(
                items = segmentSchema,
                description = "Chronological subtitle segments synced to the speech"
            )
        )
    )

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = transcriptionSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW),
            systemInstruction = content {
                text(
                    "You are an expert short-form video subtitle transcriber specializing in Indian creators, " +
                        "Hindi, English, and Hinglish. Always produce accurate, punchy, tightly synchronized captions " +
                        "with natural word-level millisecond timestamps that never exceed the video duration."
                )
            }
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL),
            systemInstruction = content {
                text(
                    "You are an expert short-form video subtitle transcriber specializing in Indian creators, " +
                        "Hindi, English, and Hinglish. Always produce accurate, punchy, tightly synchronized captions " +
                        "with natural word-level millisecond timestamps that never exceed the video duration."
                )
            }
        )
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
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun transcribeVideo(
        context: Context,
        videoUri: Uri,
        durationMs: Long,
        language: CaptionLanguage,
        onStatus: (String) -> Unit
    ): TranscriptionResult {
        onStatus("Extracting audio track...")
        val extracted = AudioExtractor.extractAudioForTranscription(context, videoUri, durationMs)

        try {
            val audioBytes = withContext(Dispatchers.IO) { extracted.file.readBytes() }
            if (audioBytes.isEmpty()) {
                throw IllegalStateException("Extracted audio track is empty.")
            }

            onStatus("Detecting speech & syncing ${language.label} captions...")
            val promptText = buildString {
                appendLine("Transcribe all spoken words from this audio track into synchronized video captions.")
                appendLine("Total video duration: ${durationMs} ms.")
                appendLine("Output language mode: ${language.label}.")
                appendLine("Style rule: ${language.promptHint}")
                appendLine("Rules:")
                appendLine("- Split captions into readable short-form phrases of 2 to 6 words per segment.")
                appendLine("- Keep startMs and endMs strictly in milliseconds between 0 and $durationMs.")
                appendLine("- Segments must be chronological and non-overlapping.")
                appendLine("- Provide accurate word-level timestamps in the words array matching the exact words in text.")
                appendLine("- If there is only silence/music with no clear speech, return an empty segments array.")
            }

            val inputContent = content {
                inlineData(audioBytes, extracted.mimeType)
                text(promptText)
            }

            val jsonString = runWithFallback { model ->
                val buffer = StringBuilder()
                model.generateContentStream(inputContent).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                    }
                }
                buffer.toString()
            }

            if (jsonString.isBlank()) {
                throw IllegalStateException("AI returned an empty transcription response.")
            }

            return parseTranscriptionJson(jsonString, durationMs)
        } finally {
            withContext(Dispatchers.IO) {
                runCatching { extracted.file.delete() }
            }
        }
    }

    private fun parseTranscriptionJson(rawJson: String, durationMs: Long): TranscriptionResult {
        val root = JSONObject(rawJson)
        val detectedLanguage = root.optString("detectedLanguage", "Hinglish").ifBlank { "Hinglish" }
        val segArray = root.optJSONArray("segments")
        val segments = mutableListOf<CaptionSegment>()

        if (segArray != null) {
            for (i in 0 until segArray.length()) {
                val obj = segArray.optJSONObject(i) ?: continue
                val text = obj.optString("text").replace("\n", " ").trim()
                if (text.isEmpty()) continue

                val startMs = obj.optLong("startMs", 0L).coerceIn(0L, durationMs)
                val endMs = obj.optLong("endMs", startMs + 1500L)
                    .coerceIn((startMs + 250L).coerceAtMost(durationMs), durationMs)
                if (endMs <= startMs) continue

                val wordsArr = obj.optJSONArray("words")
                val parsedWords = mutableListOf<CaptionWord>()
                if (wordsArr != null) {
                    for (wi in 0 until wordsArr.length()) {
                        val wObj = wordsArr.optJSONObject(wi) ?: continue
                        val wt = wObj.optString("text").trim()
                        if (wt.isEmpty()) continue
                        val ws = wObj.optLong("startMs", startMs).coerceIn(startMs, endMs)
                        val we = wObj.optLong("endMs", ws + 120L).coerceIn(ws, endMs)
                        parsedWords.add(CaptionWord(wt, ws, we.coerceAtLeast(ws + 40L)))
                    }
                }

                val segment = CaptionSegment(
                    startMs = startMs,
                    endMs = endMs,
                    text = text,
                    words = parsedWords
                )
                segments.add(
                    if (segment.words.isEmpty()) segment.withUpdatedText(text) else segment
                )
            }
        }

        val sorted = segments.sortedBy { it.startMs }
        return TranscriptionResult(
            detectedLanguage = detectedLanguage,
            segments = sorted
        )
    }
}
