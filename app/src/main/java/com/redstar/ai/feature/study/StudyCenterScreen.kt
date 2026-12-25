package com.redstar.ai.feature.study

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.redstar.ai.ai.RedStarAiEngine
import com.redstar.ai.core.ui.components.ErrorBanner
import com.redstar.ai.core.ui.components.GlassCard
import com.redstar.ai.core.ui.components.MarkdownTextView
import com.redstar.ai.core.ui.theme.CrimsonRed
import com.redstar.ai.core.ui.theme.DeepWine
import com.redstar.ai.core.ui.theme.PurpleAccent
import com.redstar.ai.core.ui.theme.SuccessGreen
import com.redstar.ai.core.util.DocumentHelper
import com.redstar.ai.core.util.ErrorMapper
import com.redstar.ai.data.repository.StudyRepository
import com.redstar.ai.domain.model.McqAnalysisResult
import com.redstar.ai.domain.model.QuizQuestionData
import kotlinx.coroutines.launch

@Composable
fun StudyCenterScreen(
    ownerId: String,
    aiEngine: RedStarAiEngine,
    studyRepository: StudyRepository,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val savedItems by remember(ownerId) {
        studyRepository.observeStudyItems(ownerId)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    var selectedTab by remember { mutableIntStateOf(0) }
    var practiceMode by remember { mutableStateOf(false) }
    var selectedSubject by remember { mutableStateOf("Matematika") }
    val subjects = listOf("Matematika", "Bahasa", "Sains", "Sejarah")

    var topicOrQuestion by remember { mutableStateOf("") }
    var questionBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    var mcqResult by remember { mutableStateOf<McqAnalysisResult?>(null) }
    var quizQuestions by remember { mutableStateOf<List<QuizQuestionData>>(emptyList()) }
    var quizAnswers by remember { mutableStateOf<Map<Int, Int>>(emptyMap()) }
    var quizSubmitted by remember { mutableStateOf(false) }
    var flippedIds by remember { mutableStateOf<Set<String>>(emptySet()) }

    val imagePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)?.let {
                        questionBitmap = DocumentHelper.scaleDown(it, 1280)
                    }
                }
            }
        }
    }

    val flashcards = savedItems.filter { it.itemType == "FLASHCARD" }
    val notes = savedItems.filter { it.itemType == "NOTE" }
    val quizzes = savedItems.filter { it.itemType == "QUIZ_RESULT" }
    val masteredCount = flashcards.count { it.mastered }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Kembali")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Smart Study Center", style = MaterialTheme.typography.titleLarge)
                Text(
                    if (practiceMode) "Mode Latihan • Evaluasi Mandiri" else "Mode Belajar • Konsep & Pembahasan",
                    style = MaterialTheme.typography.labelSmall,
                    color = CrimsonRed
                )
            }
            FilterChip(
                selected = practiceMode,
                onClick = { practiceMode = !practiceMode },
                label = { Text(if (practiceMode) "Latihan" else "Belajar") }
            )
        }

        TabRow(selectedTabIndex = selectedTab) {
            listOf("Soal / MCQ", "Flashcards", "Kuis", "Catatan").forEachIndexed { idx, title ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx; errorMsg = null },
                    text = { Text(title, maxLines = 1) }
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Compact study stats bar
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    StatMiniCard("Flashcards", "${flashcards.size}", Modifier.weight(1f))
                    StatMiniCard("Dikuasai", "$masteredCount", Modifier.weight(1f))
                    StatMiniCard("Kuis", "${quizzes.size}", Modifier.weight(1f))
                }
            }

            // Subject selector
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(subjects) { subj ->
                        FilterChip(
                            selected = selectedSubject == subj,
                            onClick = { selectedSubject = subj },
                            label = { Text(subj) }
                        )
                    }
                }
            }

            if (errorMsg != null) item { ErrorBanner(errorMsg!!) }

            when (selectedTab) {
                0 -> {
                    item {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Analisis Soal Pilihan Ganda", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Tempel teks atau foto soal untuk memahami alasan di balik opsi A, B, C, D. Tidak mengisi ujian otomatis.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                questionBitmap?.let { bmp ->
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = "Foto soal",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(160.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                    )
                                }
                                OutlinedTextField(
                                    value = topicOrQuestion,
                                    onValueChange = { topicOrQuestion = it },
                                    label = { Text("Teks soal / opsi A-D") },
                                    minLines = 3,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                        }
                                    ) {
                                        Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Scan Foto")
                                    }
                                    Button(
                                        onClick = {
                                            if (topicOrQuestion.isBlank() && questionBitmap == null) return@Button
                                            isLoading = true; errorMsg = null; mcqResult = null
                                            scope.launch {
                                                try {
                                                    mcqResult = aiEngine.analyzeMultipleChoice(topicOrQuestion, questionBitmap)
                                                } catch (e: Exception) {
                                                    errorMsg = ErrorMapper.toUserMessage(e)
                                                } finally {
                                                    isLoading = false
                                                }
                                            }
                                        },
                                        enabled = !isLoading,
                                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonRed),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        if (isLoading) CircularProgressIndicator(Modifier.size(18.dp), Color.White, strokeWidth = 2.dp)
                                        else Text("Analisis Soal")
                                    }
                                }
                            }
                        }
                    }

                    mcqResult?.let { res ->
                        item {
                            GlassCard(highlightCrimson = true, modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Hasil Analisis", style = MaterialTheme.typography.titleMedium, color = CrimsonRed)
                                    if (res.unreadableWarning.isNotBlank()) {
                                        ErrorBanner("Peringatan keterbacaan: ${res.unreadableWarning}")
                                    }
                                    Text(res.detectedQuestion, style = MaterialTheme.typography.bodyLarge)
                                    res.options.forEach { opt ->
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = Color.White.copy(alpha = 0.05f),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(opt, modifier = Modifier.padding(10.dp), style = MaterialTheme.typography.bodyMedium)
                                        }
                                    }
                                    if (!practiceMode || res.enoughInfo) {
                                        Text(
                                            "Saran Jawaban: ${res.recommendedOption}",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = SuccessGreen
                                        )
                                    }
                                    MarkdownTextView(text = res.stepByStepExplanation)
                                }
                            }
                        }
                    }
                }

                1 -> {
                    item {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Buat Flashcards Otomatis", style = MaterialTheme.typography.titleMedium)
                                OutlinedTextField(
                                    value = topicOrQuestion,
                                    onValueChange = { topicOrQuestion = it },
                                    label = { Text("Topik ($selectedSubject)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Button(
                                    onClick = {
                                        val topic = topicOrQuestion.ifBlank { selectedSubject }
                                        isLoading = true; errorMsg = null
                                        scope.launch {
                                            try {
                                                val cards = aiEngine.generateFlashcards(selectedSubject, topic, 5)
                                                cards.forEach { c ->
                                                    studyRepository.saveStudyItem(
                                                        ownerId, "FLASHCARD", c.subject, c.question.take(60), c.question, c.answer
                                                    )
                                                }
                                            } catch (e: Exception) {
                                                errorMsg = ErrorMapper.toUserMessage(e)
                                            } finally {
                                                isLoading = false
                                            }
                                        }
                                    },
                                    enabled = !isLoading,
                                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonRed),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    if (isLoading) CircularProgressIndicator(Modifier.size(18.dp), Color.White, strokeWidth = 2.dp)
                                    else {
                                        Icon(Icons.Rounded.Style, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Generate 5 Flashcards")
                                    }
                                }
                            }
                        }
                    }

                    items(flashcards, key = { it.id }) { card ->
                        val flipped = card.id in flippedIds
                        GlassCard(
                            highlightCrimson = card.mastered,
                            onClick = {
                                flippedIds = if (flipped) flippedIds - card.id else flippedIds + card.id
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(card.subject, style = MaterialTheme.typography.labelSmall, color = PurpleAccent, modifier = Modifier.weight(1f))
                                    IconButton(onClick = {
                                        scope.launch { studyRepository.toggleMastered(ownerId, card.id, !card.mastered) }
                                    }) {
                                        Icon(
                                            Icons.Rounded.CheckCircle,
                                            contentDescription = "Tandai dikuasai",
                                            tint = if (card.mastered) SuccessGreen else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = {
                                        scope.launch { studyRepository.deleteItem(ownerId, card.id) }
                                    }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Hapus")
                                    }
                                }
                                Text(
                                    text = if (flipped) "Jawaban:" else "Pertanyaan (ketuk untuk balik):",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CrimsonRed
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = if (flipped) card.backText else card.frontText,
                                    style = MaterialTheme.typography.bodyLarge
                                )
                            }
                        }
                    }
                }

                2 -> {
                    item {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("Kuis Interaktif AI", style = MaterialTheme.typography.titleMedium)
                                OutlinedTextField(
                                    value = topicOrQuestion,
                                    onValueChange = { topicOrQuestion = it },
                                    label = { Text("Topik Kuis ($selectedSubject)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Button(
                                    onClick = {
                                        val topic = topicOrQuestion.ifBlank { selectedSubject }
                                        isLoading = true; errorMsg = null; quizSubmitted = false; quizAnswers = emptyMap()
                                        scope.launch {
                                            try {
                                                quizQuestions = aiEngine.generateQuiz(selectedSubject, topic, 4)
                                            } catch (e: Exception) {
                                                errorMsg = ErrorMapper.toUserMessage(e)
                                            } finally {
                                                isLoading = false
                                            }
                                        }
                                    },
                                    enabled = !isLoading,
                                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonRed),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    if (isLoading) CircularProgressIndicator(Modifier.size(18.dp), Color.White, strokeWidth = 2.dp)
                                    else {
                                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Buat Kuis Baru")
                                    }
                                }
                            }
                        }
                    }

                    items(quizQuestions.indices.toList()) { idx ->
                        val q = quizQuestions[idx]
                        val chosen = quizAnswers[idx]
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("${idx + 1}. ${q.question}", style = MaterialTheme.typography.titleMedium)
                                q.options.forEachIndexed { oIdx, opt ->
                                    val isSelected = chosen == oIdx
                                    val isRight = quizSubmitted && oIdx == q.correctIndex
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = when {
                                            isRight -> SuccessGreen.copy(alpha = 0.22f)
                                            quizSubmitted && isSelected && !isRight -> DeepWine
                                            isSelected -> PurpleAccent.copy(alpha = 0.25f)
                                            else -> Color.White.copy(alpha = 0.04f)
                                        },
                                        border = BorderStroke(
                                            1.dp,
                                            if (isSelected) CrimsonRed else Color.White.copy(alpha = 0.1f)
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable(enabled = !quizSubmitted) {
                                                quizAnswers = quizAnswers + (idx to oIdx)
                                            }
                                    ) {
                                        Text(opt, modifier = Modifier.padding(10.dp), style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                                if (quizSubmitted) {
                                    Text(q.explanation, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }

                    if (quizQuestions.isNotEmpty() && !quizSubmitted) {
                        item {
                            Button(
                                onClick = {
                                    quizSubmitted = true
                                    val correct = quizQuestions.indices.count { quizAnswers[it] == quizQuestions[it].correctIndex }
                                    val pct = (correct * 100) / quizQuestions.size
                                    scope.launch {
                                        studyRepository.saveStudyItem(
                                            ownerId, "QUIZ_RESULT", selectedSubject,
                                            "Kuis $selectedSubject ($pct%)",
                                            "Skor $correct dari ${quizQuestions.size} soal",
                                            score = pct,
                                            mastered = pct >= 75
                                        )
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = CrimsonRed),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Periksa Jawaban")
                            }
                        }
                    }
                }

                else -> {
                    item {
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Simpan Catatan Belajar", style = MaterialTheme.typography.titleMedium)
                                OutlinedTextField(
                                    value = topicOrQuestion,
                                    onValueChange = { topicOrQuestion = it },
                                    label = { Text("Isi catatan ($selectedSubject)") },
                                    minLines = 3,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Button(
                                    onClick = {
                                        val txt = topicOrQuestion.trim().ifBlank { return@Button }
                                        topicOrQuestion = ""
                                        scope.launch {
                                            studyRepository.saveStudyItem(
                                                ownerId, "NOTE", selectedSubject, txt.take(40), txt
                                            )
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonRed),
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("Simpan Catatan") }
                            }
                        }
                    }
                    items(notes, key = { it.id }) { n ->
                        GlassCard(modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.Top) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(n.subject, style = MaterialTheme.typography.labelSmall, color = PurpleAccent)
                                    Text(n.frontText, style = MaterialTheme.typography.bodyMedium)
                                }
                                IconButton(onClick = { scope.launch { studyRepository.deleteItem(ownerId, n.id) } }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Hapus")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatMiniCard(label: String, value: String, modifier: Modifier = Modifier) {
    GlassCard(modifier = modifier) {
        Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.headlineMedium, color = CrimsonRed)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
