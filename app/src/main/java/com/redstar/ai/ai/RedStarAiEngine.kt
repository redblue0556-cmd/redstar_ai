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
import com.redstar.ai.domain.model.MaterialType
import com.redstar.ai.domain.model.McqAnalysisResult
import com.redstar.ai.domain.model.MeshPart3D
import com.redstar.ai.domain.model.MeshShapeType
import com.redstar.ai.domain.model.Model3DAsset
import com.redstar.ai.domain.model.Model3DStyle
import com.redstar.ai.domain.model.ModelCatalog
import com.redstar.ai.domain.model.QuizQuestionData
import com.redstar.ai.domain.model.Vec3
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
        primaryTimeoutMs: Long = PRIMARY_TIMEOUT_MS,
        fallbackTimeoutMs: Long = FALLBACK_TIMEOUT_MS,
        block: suspend (GenerativeModel) -> T
    ): T {
        val primary = buildModel(primaryModelId, systemInstructionText, responseSchema, maxTokens)
        if (primaryModelId == ModelCatalog.FALLBACK_MODEL_ID) {
            return withTimeout(fallbackTimeoutMs) { block(primary) }
        }
        val fallback = buildModel(ModelCatalog.FALLBACK_MODEL_ID, systemInstructionText, responseSchema, maxTokens)
        try {
            return withTimeout(primaryTimeoutMs) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model $primaryModelId timed out; failing over to ${ModelCatalog.FALLBACK_MODEL_ID}", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary model $primaryModelId hit transient error; failing over", e)
        }
        return withTimeout(fallbackTimeoutMs) { block(fallback) }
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

    suspend fun generate3DModel(
        prompt: String,
        style: Model3DStyle,
        referenceBitmap: Bitmap? = null,
        existingAsset: Model3DAsset? = null
    ): Model3DAsset {
        val schema = Schema.obj(
            properties = mapOf(
                "title" to Schema.string("Nama singkat model 3D, maksimal 5 kata"),
                "summary" to Schema.string("Penjelasan singkat siluet, proporsi, dan material model 3D dalam Bahasa Indonesia"),
                "paletteSummary" to Schema.string("Palet warna 60-30-10 yang digunakan (primer, sekunder, aksen) dalam Bahasa Indonesia"),
                "parts" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "name" to Schema.string("Nama bagian spesifik, misal Hull_Body, Wing_Blade, Eye_Iris, Exhaust_Nozzle"),
                            "shape" to Schema.enumeration(
                                values = MeshShapeType.entries.map { it.id },
                                description = "Gunakan shape halus/organik yang sesuai siluet: rounded_box, hemisphere, tapered_cylinder, diamond_blade, wedge_wing, lathe, arch, capsule, torus, sphere, cone, pyramid, cylinder, box"
                            ),
                            "materialType" to Schema.enumeration(
                                values = MaterialType.entries.map { it.id },
                                description = "Preset tekstur PBR prosedural untuk bagian ini"
                            ),
                            "x" to Schema.double("Posisi X dalam meter (untuk bagian simetris mirrorX=true gunakan nilai positif x > 0)"),
                            "y" to Schema.double("Posisi Y dalam meter (Y-up, alas bawah model di sekitar 0.0)"),
                            "z" to Schema.double("Posisi Z dalam meter (muka depan menghadap +Z)"),
                            "rx" to Schema.double("Rotasi X dalam derajat"),
                            "ry" to Schema.double("Rotasi Y dalam derajat"),
                            "rz" to Schema.double("Rotasi Z dalam derajat"),
                            "sx" to Schema.double("Skala X positif (0.04 sampai 4.0)"),
                            "sy" to Schema.double("Skala Y positif (0.04 sampai 4.0)"),
                            "sz" to Schema.double("Skala Z positif (0.04 sampai 4.0)"),
                            "mirrorX" to Schema.boolean("true jika bagian memiliki pasangan simetris kiri-kanan terhadap X=0 (otomatis menduplikasi bagian)"),
                            "taper" to Schema.double("Rasio penyempitan atas/ujung (0.15 sampai 1.5, default 1.0)"),
                            "arcDeg" to Schema.double("Sudut lengkung untuk shape=arch dalam derajat (40 sampai 280)"),
                            "colorHex" to Schema.string("Warna utama PBR baseColor format #RRGGBB yang akurat sesuai objek nyata"),
                            "secondaryColorHex" to Schema.string("Warna sekunder tekstur/gradasi/urat/pola format #RRGGBB (sedikit lebih gelap atau aksen serasi)"),
                            "metallic" to Schema.double("Nilai metallic PBR 0.0 (non-logam: kayu/kulit/plastik/kain/batu) sampai 1.0 (logam murni)"),
                            "roughness" to Schema.double("Nilai roughness PBR 0.10 (kilap/kaca/poles) sampai 0.92 (matte/kain/batu)"),
                            "emissiveHex" to Schema.string("Warna cahaya emissive #RRGGBB HANYA untuk mata/lampu/inti energi/neon, selain itu #000000"),
                            "profile" to Schema.array(
                                items = Schema.obj(
                                    properties = mapOf(
                                        "r" to Schema.double("Radius profil 0.02 sampai 0.65"),
                                        "y" to Schema.double("Tinggi profil -0.50 (bawah) sampai 0.50 (atas)")
                                    )
                                ),
                                description = "Isi 5-8 titik profil HANYA jika shape=lathe (botol, vas, helm, roket, cawan, mahkota, jamur, bidak catur, nozel)"
                            )
                        )
                    )
                )
            )
        )

        val systemPrompt = """
            Kamu adalah Principal 3D Character/Asset Artist profesional setara tim studio AAA & Meshy AI.
            Rancang blueprint model 3D yang SANGAT proporsional, kohesif, kaya detail, dan memiliki WARNA PBR REALISTIS.

            ATURAN GEOMETRI (WAJIB):
            - Hasilkan 14 sampai 26 bagian blueprint unik. Manfaatkan `mirrorX: true` untuk SEMUA bagian simetris (kaki, tangan, bahu, sayap, telinga, tanduk, mata, roda, knalpot, lampu, fender, sirip, pelindung) sehingga total otomatis menjadi 26–44 bagian simetris rapi!
            - HINDARI memakai `box` polos! Gunakan:
              • `rounded_box` (badan kendaraan, torso armor, furnitur, helm, bodi robot, shield)
              • `lathe` + array `profile` 5–8 titik (vas, botol, cangkir, roket, lampu, bidak catur, topi, nozel mesin, tubuh organik mulus, gagang berukir)
              • `diamond_blade` (bilah pedang tajam, belati, tombak, kristal besar, sirip energi)
              • `wedge_wing` (sayap pesawat/naga, spoiler, jubah, sirip, pelindung bahu tajam)
              • `arch` + `arcDeg` (tanduk melengkung, gagang, bumper, visor melengkung, busur, kerah, alis, lengkungan)
              • `tapered_cylinder` + `taper` (lengan, kaki, batang pohon, laras senjata, menara, leher, knalpot)
              • `hemisphere` (kubah, helm, mata, bahu, jamur, mangkuk)
              • `capsule`, `torus`, `sphere`, `cone`, `pyramid` untuk sambungan sendi, ban, cincin, mata, detail kecil.
            - Semua bagian WAJIB saling MENEMPEL / sedikit masuk ke bagian induknya (overlap 10–25%) supaya tidak pernah ada bagian melayang!
            - Bagian depan menghadap +Z. Alas paling bawah tepat di y ≈ 0.0. Ukuran total proporsional dalam volume ~2.4 × 2.4 × 2.4.

            ATURAN WARNA & MATERIAL PBR (SANGAT PENTING!):
            - Gunakan aturan palet harmonis 60% warna dominan / 30% warna sekunder / 10% aksen.
            - JANGAN memaksa warna merah/ungu/neon pada objek yang tidak memintanya! Gunakan warna asli yang sesuai prompt pengguna:
              • Contoh mobil sport merah: bodi `#B91C1C`/`#7F1D1D` (painted_metal, metal=0.65, rough=0.22), ban `#18181B`/`#27272A` (rubber, metal=0.0, rough=0.84), velg `#D1D5DB`/`#6B7280` (brushed_steel, metal=0.95, rough=0.25), kaca `#1E293B`/`#38BDF8` (crystal, metal=0.2, rough=0.10), aksen karbon `#1F242B`/`#374151` (carbon_fiber).
              • Contoh pedang fantasi/kuno: bilah baja `#E2E8F0`/`#94A3B8` (brushed_steel, metal=0.95, rough=0.22), gagang kulit `#5C3A21`/`#3B2314` (leather, metal=0.0, rough=0.62), pelindung emas `#D4AF37`/`#8A6D1F` (gold_ornate, metal=0.96, rough=0.24), permata `#0EA5E9`/`#E0F2FE` (crystal).
              • Contoh hewan/karakter (kucing/naga/robot): kombinasikan warna bulu/kulit hangat realistis, bagian perut/moncong lebih terang, pupil gelap kontras, highlight kilap kecil di mata (`#FFFFFF`).
            - Isi `secondaryColorHex` berbeda tipis/serasi dengan `colorHex` agar tekstur PNG prosedural memiliki kedalaman serat/urat/baja sikat/panel yang hidup!
            - Gunakan `emissiveHex` (selain `#000000`) HANYA untuk elemen yang memang bercahaya (lampu, mata robot, inti energi, kristal sihir). Untuk benda biasa WAJIB `#000000`.
            - Atur `metallic` dan `roughness` akurat: logam (0.85–0.98 / 0.16–0.36), kayu/batu/kain/karet (0.0 / 0.68–0.90), keramik/kaca (0.05–0.25 / 0.08–0.18).
        """.trimIndent()

        val userText = buildString {
            if (existingAsset != null) {
                appendLine("TUGAS: SEMPURNAKAN / REFINE model 3D yang sudah ada agar jauh lebih realistis, kaya detail, dan harmonis warnanya.")
                appendLine("Model sebelumnya: ${existingAsset.title} — ${existingAsset.summary}")
                appendLine("Palet sebelumnya: ${existingAsset.paletteSummary}")
                appendLine("Daftar bagian saat ini (${existingAsset.parts.size} blueprint):")
                existingAsset.parts.take(28).forEach { p ->
                    appendLine(
                        "- ${p.name}: ${p.shape.id} mat=${p.materialType.id} mirrorX=${p.mirrorX} " +
                            "pos(${p.position.x},${p.position.y},${p.position.z}) " +
                            "rot(${p.rotationDeg.x},${p.rotationDeg.y},${p.rotationDeg.z}) " +
                            "scale(${p.scale.x},${p.scale.y},${p.scale.z}) c1=${p.colorHex} c2=${p.secondaryColorHex} " +
                            "M=${p.metallic} R=${p.roughness} E=${p.emissiveHex}"
                    )
                }
                appendLine("Instruksi penyempurnaan: $prompt")
            } else {
                appendLine("Buat blueprint model 3D realistis & detail tinggi untuk: $prompt")
            }
            if (referenceBitmap != null) {
                appendLine("PENTING: Tiru siluet, proporsi, posisi komponen, dan warna asli secara akurat dari gambar referensi terlampir!")
            }
            appendLine("Gaya artistik: ${style.label} — ${style.promptHint}")
            appendLine("Pastikan siluet sangat mudah dikenali dari sudut depan (+Z), samping, atas, dan 3/4.")
        }

        val input = content(role = "user") {
            if (referenceBitmap != null) image(referenceBitmap)
            text(userText)
        }

        val raw = runWithFallback(
            primaryModelId = ModelCatalog.DEFAULT_MODEL_ID,
            systemInstructionText = systemPrompt,
            responseSchema = schema,
            maxTokens = 12288,
            primaryTimeoutMs = 45_000L,
            fallbackTimeoutMs = 45_000L
        ) { model ->
            val buf = StringBuilder()
            model.generateContentStream(input).collect { chunk -> chunk.text?.let { buf.append(it) } }
            buf.toString()
        }

        val json = JSONObject(raw)
        val arr = json.getJSONArray("parts")
        val parts = (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val matType = MaterialType.fromId(o.optString("materialType", "painted_metal"))
            val primaryHex = normalizeHex(o.optString("colorHex", "#CBD5E1"), "#CBD5E1")
            val secondaryHex = normalizeHex(
                o.optString("secondaryColorHex", primaryHex),
                darkenHex(primaryHex, 0.72f)
            )
            val profPts = buildList {
                val pArr = o.optJSONArray("profile")
                if (pArr != null) {
                    for (j in 0 until pArr.length()) {
                        val pt = pArr.optJSONObject(j) ?: continue
                        val r = pt.optDouble("r", 0.3).toFloat().coerceIn(0.015f, 0.8f)
                        val y = pt.optDouble("y", 0.0).toFloat().coerceIn(-0.55f, 0.55f)
                        add(Pair(r, y))
                    }
                }
            }
            MeshPart3D(
                name = o.optString("name", "Part_${i + 1}").ifBlank { "Part_${i + 1}" },
                shape = MeshShapeType.fromId(o.optString("shape", "rounded_box")),
                position = Vec3(
                    x = o.optDouble("x", 0.0).toFloat().coerceIn(-3f, 3f),
                    y = o.optDouble("y", 0.5).toFloat().coerceIn(-1.5f, 4f),
                    z = o.optDouble("z", 0.0).toFloat().coerceIn(-3f, 3f)
                ),
                rotationDeg = Vec3(
                    x = o.optDouble("rx", 0.0).toFloat(),
                    y = o.optDouble("ry", 0.0).toFloat(),
                    z = o.optDouble("rz", 0.0).toFloat()
                ),
                scale = Vec3(
                    x = o.optDouble("sx", 0.5).toFloat().coerceIn(0.04f, 5f),
                    y = o.optDouble("sy", 0.5).toFloat().coerceIn(0.04f, 5f),
                    z = o.optDouble("sz", 0.5).toFloat().coerceIn(0.04f, 5f)
                ),
                colorHex = primaryHex,
                secondaryColorHex = secondaryHex,
                materialType = matType,
                metallic = o.optDouble("metallic", matType.defaultMetallic.toDouble()).toFloat().coerceIn(0f, 1f),
                roughness = o.optDouble("roughness", matType.defaultRoughness.toDouble()).toFloat().coerceIn(0.08f, 1f),
                emissiveHex = normalizeHex(o.optString("emissiveHex", "#000000"), "#000000"),
                mirrorX = o.optBoolean("mirrorX", false),
                taper = o.optDouble("taper", 1.0).toFloat().coerceIn(0.1f, 2.0f),
                arcDeg = o.optDouble("arcDeg", 180.0).toFloat().coerceIn(25f, 340f),
                profile = profPts,
                visible = true
            )
        }
        if (parts.isEmpty()) {
            throw IllegalStateException("AI tidak menghasilkan bagian mesh 3D yang valid.")
        }
        return Model3DAsset(
            title = json.optString("title", "RedStar 3D Model").ifBlank { "RedStar 3D Model" },
            prompt = prompt,
            style = style,
            summary = json.optString("summary", "Model 3D PBR bertekstur siap diunduh sebagai glTF 2.0 (.glb)."),
            paletteSummary = json.optString("paletteSummary", ""),
            parts = parts
        )
    }

    private fun normalizeHex(raw: String, fallback: String): String {
        val clean = raw.trim().removePrefix("#")
        return if (clean.length == 6 && clean.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) {
            "#${clean.uppercase()}"
        } else {
            fallback
        }
    }

    private fun darkenHex(hex: String, factor: Float): String {
        val clean = hex.trim().removePrefix("#")
        val parsed = clean.toLongOrNull(16) ?: return "#475569"
        val r = (((parsed shr 16) and 0xFF) * factor).toInt().coerceIn(0, 255)
        val g = (((parsed shr 8) and 0xFF) * factor).toInt().coerceIn(0, 255)
        val b = ((parsed and 0xFF) * factor).toInt().coerceIn(0, 255)
        return String.format("#%02X%02X%02X", r, g, b)
    }
}
