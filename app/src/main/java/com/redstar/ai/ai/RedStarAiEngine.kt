package com.redstar.ai.ai

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import com.redstar.ai.domain.model.AssistantMode
import com.redstar.ai.domain.model.FlashcardData
import com.redstar.ai.domain.model.McqAnalysisResult
import com.redstar.ai.domain.model.ModelCatalog
import com.redstar.ai.domain.model.QuizQuestionData
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

/**
 * RedStar AI Inference Engine powered by Firebase AI Logic (zero client-side API keys).
 * Uses gemini-4-hydrogen (ThinkingLevel.LOW) by default with automatic failover to
 * gemini-3.5-flash-lite (ThinkingLevel.MINIMAL) on timeout, 429, or 503/504 errors.
 */
class RedStarAiEngine {

    companion object {
        private const val TAG = "RedStarAiEngine"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L

        private val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_PHRASES = listOf(
            "unavailable", "overloaded", "high demand", "resource exhausted",
            "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
        )
    }

    private fun thinkingLevelFor(modelId: String): ThinkingLevel = when (modelId) {
        "gemini-3.5-flash-lite" -> ThinkingLevel.MINIMAL
        // gemini-4-hydrogen and gemini-3.8-flash reject MINIMAL with HTTP 400.
        else -> ThinkingLevel.LOW
    }

    private fun buildModel(
        modelId: String,
        systemInstructionText: String? = null,
        responseSchema: Schema? = null,
        maxTokens: Int? = null
    ): GenerativeModel {
        val safeModel = if (modelId == "gemini-3.8-flash" || modelId == "gemini-3.5-flash-lite") {
            modelId
        } else {
            ModelCatalog.DEFAULT_MODEL_ID
        }
        return Firebase.ai.generativeModel(
            modelName = safeModel,
            generationConfig = generationConfig {
                thinkingConfig = thinkingConfig {
                    thinkingLevel = thinkingLevelFor(safeModel)
                }
                if (responseSchema != null) {
                    responseMimeType = "application/json"
                    this.responseSchema = responseSchema
                    maxOutputTokens = maxTokens ?: 4096
                }
            },
            systemInstruction = systemInstructionText?.let { text ->
                content { text(text) }
            }
        )
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) return false
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) || TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primaryModelId: String,
        systemInstructionText: String? = null,
        responseSchema: Schema? = null,
        maxTokens: Int? = null,
        block: suspend (GenerativeModel) -> T
    ): T {
        val primary = buildModel(primaryModelId, systemInstructionText, responseSchema, maxTokens)
        if (primaryModelId == ModelCatalog.FALLBACK_MODEL_ID) {
            return withTimeout(FALLBACK_TIMEOUT_MS) { block(primary) }
        }
        val fallback = buildModel(ModelCatalog.FALLBACK_MODEL_ID, systemInstructionText, responseSchema, maxTokens)
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model $primaryModelId timed out; failing over to ${ModelCatalog.FALLBACK_MODEL_ID}", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary model $primaryModelId hit transient error; failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    fun streamChat(
        modelId: String,
        mode: AssistantMode,
        historyPairs: List<Pair<String, String>>,
        userMessage: String,
        imageBitmap: Bitmap? = null,
        language: String = "Indonesia"
    ): Flow<String> = flow {
        val sysPrompt = "${mode.systemPrompt}\nJawablah dalam bahasa $language kecuali pengguna meminta bahasa lain."
        val accumulated = StringBuilder()

        val historyContents: List<Content> = historyPairs.map { (role, text) ->
            content(role = role) { text(text) }
        }

        val userContent = content(role = "user") {
            if (imageBitmap != null) image(imageBitmap)
            text(userMessage)
        }

        val result = runWithFallback(
            primaryModelId = modelId,
            systemInstructionText = sysPrompt
        ) { model ->
            val buf = StringBuilder()
            val stream = if (historyContents.isNotEmpty() && imageBitmap == null) {
                model.startChat(history = historyContents).sendMessageStream(userMessage)
            } else {
                model.generateContentStream(userContent)
            }
            stream.collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buf.append(delta)
                    emit(buf.toString())
                }
            }
            buf.toString()
        }
        accumulated.append(result)
        if (accumulated.isBlank()) {
            throw IllegalStateException("Model AI mengembalikan respons kosong.")
        }
    }

    suspend fun generateOnce(
        modelId: String,
        mode: AssistantMode,
        prompt: String,
        imageBitmap: Bitmap? = null,
        language: String = "Indonesia"
    ): String {
        val sysPrompt = "${mode.systemPrompt}\nJawablah dalam bahasa $language."
        val input = content(role = "user") {
            if (imageBitmap != null) image(imageBitmap)
            text(prompt)
        }
        val text = runWithFallback(primaryModelId = modelId, systemInstructionText = sysPrompt) { model ->
            val buf = StringBuilder()
            model.generateContentStream(input).collect { chunk ->
                chunk.text?.let { buf.append(it) }
            }
            buf.toString()
        }
        return text.ifBlank { throw IllegalStateException("Model AI mengembalikan respons kosong.") }
    }

    suspend fun generateFlashcards(subject: String, topic: String, count: Int = 5): List<FlashcardData> {
        val schema = Schema.obj(
            properties = mapOf(
                "cards" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "question" to Schema.string("Pertanyaan singkat yang jelas"),
                            "answer" to Schema.string("Jawaban ringkas dan akurat")
                        )
                    )
                )
            )
        )
        val raw = runWithFallback(
            primaryModelId = ModelCatalog.FALLBACK_MODEL_ID,
            systemInstructionText = "Buat flashcards belajar dalam Bahasa Indonesia.",
            responseSchema = schema,
            maxTokens = 4096
        ) { model ->
            val buf = StringBuilder()
            model.generateContentStream(
                "Buat $count flashcard berkualitas tentang '$topic' untuk mata pelajaran $subject."
            ).collect { chunk -> chunk.text?.let { buf.append(it) } }
            buf.toString()
        }
        val json = JSONObject(raw)
        val arr = json.getJSONArray("cards")
        return (0 until arr.length()).map { i ->
            val obj = arr.getJSONObject(i)
            FlashcardData(
                question = obj.getString("question"),
                answer = obj.getString("answer"),
                subject = subject
            )
        }
    }

    suspend fun generateQuiz(subject: String, topic: String, count: Int = 4): List<QuizQuestionData> {
        val schema = Schema.obj(
            properties = mapOf(
                "questions" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "question" to Schema.string("Teks soal pilihan ganda"),
                            "options" to Schema.array(items = Schema.string("Teks pilihan jawaban")),
                            "correctIndex" to Schema.integer("Indeks jawaban benar mulai dari 0 sampai 3"),
                            "explanation" to Schema.string("Penjelasan alasan jawaban benar")
                        )
                    )
                )
            )
        )
        val raw = runWithFallback(
            primaryModelId = ModelCatalog.DEFAULT_MODEL_ID,
            systemInstructionText = "Buat soal kuis pilihan ganda edukatif (4 opsi per soal) dalam Bahasa Indonesia.",
            responseSchema = schema,
            maxTokens = 4096
        ) { model ->
            val buf = StringBuilder()
            model.generateContentStream(
                "Buat $count soal pilihan ganda tentang '$topic' untuk mata pelajaran $subject."
            ).collect { chunk -> chunk.text?.let { buf.append(it) } }
            buf.toString()
        }
        val arr = JSONObject(raw).getJSONArray("questions")
        return (0 until arr.length()).map { i ->
            val obj = arr.getJSONObject(i)
            val optsArr = obj.getJSONArray("options")
            val opts = (0 until optsArr.length()).map { optsArr.getString(it) }
            QuizQuestionData(
                question = obj.getString("question"),
                options = opts,
                correctIndex = obj.getInt("correctIndex").coerceIn(0, (opts.size - 1).coerceAtLeast(0)),
                explanation = obj.getString("explanation")
            )
        }
    }

    suspend fun analyzeMultipleChoice(questionText: String, bitmap: Bitmap? = null): McqAnalysisResult {
        val schema = Schema.obj(
            properties = mapOf(
                "detectedQuestion" to Schema.string("Teks soal yang terdeteksi"),
                "options" to Schema.array(items = Schema.string("Daftar opsi A, B, C, D")),
                "unreadableWarning" to Schema.string("Peringatan bila ada teks buram atau tidak terbaca, kosong jika jelas"),
                "recommendedOption" to Schema.string("Opsi jawaban terbaik bila informasi cukup, atau '-' jika kurang jelas"),
                "stepByStepExplanation" to Schema.string("Pembahasan edukatif langkah demi langkah"),
                "enoughInfo" to Schema.boolean("Apakah informasi cukup untuk menjawab")
            )
        )
        val input = content(role = "user") {
            if (bitmap != null) image(bitmap)
            text(
                "Analisis soal pilihan ganda berikut untuk tujuan belajar dan pemahaman konsep. " +
                    "Deteksi opsi A, B, C, D, identifikasi bagian yang tidak terbaca, lalu jelaskan alasan jawaban. " +
                    "Input pengguna: $questionText"
            )
        }
        val raw = runWithFallback(
            primaryModelId = ModelCatalog.DEFAULT_MODEL_ID,
            systemInstructionText = "Kamu adalah asisten belajar RedStar AI. Bantu memahami konsep soal secara jujur.",
            responseSchema = schema,
            maxTokens = 4096
        ) { model ->
            val buf = StringBuilder()
            model.generateContentStream(input).collect { chunk -> chunk.text?.let { buf.append(it) } }
            buf.toString()
        }
        val json = JSONObject(raw)
        val optsArr = json.getJSONArray("options")
        return McqAnalysisResult(
            detectedQuestion = json.getString("detectedQuestion"),
            options = (0 until optsArr.length()).map { optsArr.getString(it) },
            unreadableWarning = json.getString("unreadableWarning"),
            recommendedOption = json.getString("recommendedOption"),
            stepByStepExplanation = json.getString("stepByStepExplanation"),
            enoughInfo = json.getBoolean("enoughInfo")
        )
    }

    suspend fun generateFollowUps(lastQuestion: String, lastAnswer: String): List<String> {
        val schema = Schema.obj(
            properties = mapOf(
                "suggestions" to Schema.array(items = Schema.string("Pertanyaan lanjutan singkat max 8 kata"))
            )
        )
        return runCatching {
            val raw = runWithFallback(
                primaryModelId = ModelCatalog.FALLBACK_MODEL_ID,
                systemInstructionText = "Berikan tepat 3 pertanyaan lanjutan singkat dalam Bahasa Indonesia.",
                responseSchema = schema,
                maxTokens = 1024
            ) { model ->
                val buf = StringBuilder()
                model.generateContentStream(
                    "Pertanyaan: ${lastQuestion.take(300)}\nJawaban: ${lastAnswer.take(500)}"
                ).collect { chunk -> chunk.text?.let { buf.append(it) } }
                buf.toString()
            }
            val arr = JSONObject(raw).getJSONArray("suggestions")
            (0 until minOf(arr.length(), 3)).map { arr.getString(it) }
        }.getOrDefault(emptyList())
    }
}
