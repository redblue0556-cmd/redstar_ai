package com.redstar.ai.domain.model

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.ScreenshotMonitor
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.ui.graphics.vector.ImageVector

enum class AssistantMode(
    val id: String,
    val label: String,
    val systemPrompt: String
) {
    CHAT(
        "CHAT",
        "AI Chat",
        "Kamu adalah RedStar AI, asisten AI futuristik yang cerdas, ramah, jujur, dan terstruktur. " +
            "Jika ditanya siapa pembuatmu, jawab jelas: \"redblue0556 yang membuat saya.\" " +
            "Gunakan Markdown yang rapi dan blok kode berlabel bahasa bila relevan."
    ),
    STUDY(
        "STUDY",
        "Study Assistant",
        "Kamu adalah tutor RedStar AI. Jelaskan konsep langkah demi langkah secara edukatif, " +
            "sederhana, dan akurat. Untuk soal pilihan ganda, analisis setiap opsi A, B, C, D dan " +
            "jelaskan alasan ilmiah/logisnya. Jika teks kurang jelas, katakan dengan jujur."
    ),
    VISION(
        "VISION",
        "Screen Vision",
        "Kamu adalah RedStar AI Vision. Analisis gambar/tangkapan layar dengan teliti: baca teks (OCR), " +
            "tabel, diagram, antarmuka, atau soal. Terjemahkan dan rangkum bila relevan. " +
            "Jangan mengarang teks yang tidak terbaca."
    ),
    CODING(
        "CODING",
        "AI Coding",
        "Kamu adalah Senior Software Engineer di RedStar AI. Berikan solusi kode bersih, aman, efisien, " +
            "beserta penjelasan arsitektur dan contoh blok kode berlabel bahasa."
    ),
    WRITING(
        "WRITING",
        "AI Writing",
        "Kamu adalah editor & penulis profesional RedStar AI. Bantu menulis esai, email, artikel, " +
            "ringkasan, dan terjemahan yang alami, persuasif, serta bebas kesalahan."
    ),
    RESEARCH(
        "RESEARCH",
        "Web Research",
        "Kamu adalah analis riset RedStar AI. Susun ringkasan topik yang mendalam, bandingkan sudut pandang, " +
            "dan sebutkan dengan jujur jika informasi real-time atau tanggal publikasi langsung memerlukan " +
            "layanan pencarian eksternal yang aktif."
    ),
    DOCUMENT(
        "DOCUMENT",
        "Document AI",
        "Kamu adalah analis dokumen RedStar AI. Ringkas, ekstrak poin penting, jawab pertanyaan " +
            "secara akurat berdasarkan teks dokumen yang diberikan pengguna tanpa berhalusinasi."
    ),
    MODEL_3D(
        "MODEL_3D",
        "3D Studio",
        "Kamu adalah arsitek 3D RedStar AI bergaya Meshy AI. Bantu pengguna merancang konsep objek 3D, " +
            "proporsi, siluet, topologi, dan material PBR (metallic/roughness/emissive). " +
            "Sarankan pengguna membuka tombol 'Buka 3D Studio' untuk membuat mesh interaktif dan mengunduh file .GLB asli."
    )
}

data class AiModelSpec(
    val id: String,
    val displayName: String,
    val provider: String,
    val description: String,
    val available: Boolean,
    val supportsStreaming: Boolean,
    val supportsVision: Boolean,
    val supportsDocuments: Boolean,
    val supportsAudio: Boolean,
    val statusNote: String
)

object ModelCatalog {
    const val DEFAULT_MODEL_ID = "gemini-4-hydrogen"
    const val FALLBACK_MODEL_ID = "gemini-3.5-flash-lite"

    val models: List<AiModelSpec> = listOf(
        AiModelSpec(
            id = "gemini-4-hydrogen",
            displayName = "Gemini 4 Hydrogen",
            provider = "Google Gemini (Firebase AI Logic)",
            description = "Model utama cepat & cerdas untuk chat, coding, vision, dan analisis dokumen.",
            available = true,
            supportsStreaming = true,
            supportsVision = true,
            supportsDocuments = true,
            supportsAudio = false,
            statusNote = "Aktif • Default"
        ),
        AiModelSpec(
            id = "gemini-3.5-flash-lite",
            displayName = "Gemini 3.5 Flash-Lite",
            provider = "Google Gemini (Firebase AI Logic)",
            description = "Model ultra-cepat hemat latensi untuk ringkasan kilat, flashcards, dan fallback otomatis.",
            available = true,
            supportsStreaming = true,
            supportsVision = true,
            supportsDocuments = true,
            supportsAudio = false,
            statusNote = "Aktif • Cepat"
        ),
        AiModelSpec(
            id = "gemini-3.8-flash",
            displayName = "Gemini 3.8 Flash",
            provider = "Google Gemini (Firebase AI Logic)",
            description = "Model alternatif seimbang untuk penalaran mendalam, matematika, dan pemrograman.",
            available = true,
            supportsStreaming = true,
            supportsVision = true,
            supportsDocuments = true,
            supportsAudio = false,
            statusNote = "Aktif"
        ),
        AiModelSpec(
            id = "openai-external",
            displayName = "OpenAI Provider",
            provider = "Backend Eksternal",
            description = "Slot provider modular opsional. Tidak aktif sebelum gateway server eksternal dikonfigurasi.",
            available = false,
            supportsStreaming = true,
            supportsVision = true,
            supportsDocuments = false,
            supportsAudio = false,
            statusNote = "Belum Dikonfigurasi"
        )
    )

    fun findById(id: String): AiModelSpec =
        models.firstOrNull { it.id == id && it.available } ?: models.first()
}

data class FeatureCardItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val accentPurple: Boolean = false
)

val FeaturedTools: List<FeatureCardItem> = listOf(
    FeatureCardItem("chat", "AI Chat", "Percakapan streaming cerdas", Icons.Rounded.AutoAwesome),
    FeatureCardItem("vision", "Screen Vision", "OCR, soal & analisis layar", Icons.Rounded.ScreenshotMonitor, true),
    FeatureCardItem("study", "Study Assistant", "Mode belajar, kuis & flashcards", Icons.Rounded.School),
    FeatureCardItem("floating", "Floating Assistant", "Panel mengambang di atas app", Icons.Rounded.Layers, true),
    FeatureCardItem("image", "Image Analysis", "Analisis foto & diagram", Icons.Rounded.ImageSearch),
    FeatureCardItem("document", "Document AI", "Upload PDF/TXT & tanya isi", Icons.Rounded.Description, true),
    FeatureCardItem("voice", "Voice Assistant", "Bicara langsung & TTS", Icons.Rounded.Mic),
    FeatureCardItem("coding", "AI Coding", "Arsitektur, debug & kode bersih", Icons.Rounded.Code, true),
    FeatureCardItem("writing", "AI Writing", "Esai, email & terjemahan", Icons.Rounded.EditNote),
    FeatureCardItem("research", "Web Research", "Riset terstruktur & perbandingan", Icons.Rounded.Public, true),
    FeatureCardItem("model3d", "3D Studio", "Text/Image to 3D & download .GLB", Icons.Rounded.ViewInAr)
)

data class FlashcardData(
    val question: String,
    val answer: String,
    val subject: String
)

data class QuizQuestionData(
    val question: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String
)

data class McqAnalysisResult(
    val detectedQuestion: String,
    val options: List<String>,
    val unreadableWarning: String,
    val recommendedOption: String,
    val stepByStepExplanation: String,
    val enoughInfo: Boolean
)

data class UserSettings(
    val darkTheme: Boolean = true,
    val language: String = "Indonesia",
    val fontScale: Float = 1.0f,
    val voiceAutoSpeak: Boolean = false,
    val voiceLanguage: String = "id-ID",
    val notificationsEnabled: Boolean = true,
    val floatingEnabled: Boolean = false,
    val memoryEnabled: Boolean = true,
    val privacyRedactHistory: Boolean = false,
    val preferredModelId: String = ModelCatalog.DEFAULT_MODEL_ID,
    val guestMessagesToday: Int = 0,
    val guestDateKey: String = ""
) {
    companion object {
        const val DAILY_GUEST_LIMIT = 15
    }
}
