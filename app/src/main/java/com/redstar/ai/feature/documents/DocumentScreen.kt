package com.redstar.ai.feature.documents

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.redstar.ai.ai.RedStarAiEngine
import com.redstar.ai.core.ui.components.ErrorBanner
import com.redstar.ai.core.ui.components.GlassCard
import com.redstar.ai.core.ui.components.MarkdownTextView
import com.redstar.ai.core.ui.theme.CrimsonRed
import com.redstar.ai.core.ui.theme.PurpleAccent
import com.redstar.ai.core.util.DocumentHelper
import com.redstar.ai.core.util.ErrorMapper
import com.redstar.ai.core.util.LoadedDocument
import com.redstar.ai.core.util.shareText
import com.redstar.ai.domain.model.AssistantMode
import kotlinx.coroutines.launch

@Composable
fun DocumentScreen(
    aiEngine: RedStarAiEngine,
    activeModelId: String,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var loadedDoc by remember { mutableStateOf<LoadedDocument?>(null) }
    var prompt by remember { mutableStateOf("Ringkas poin-poin penting dari dokumen ini.") }
    var resultText by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val safLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                loadedDoc = DocumentHelper.loadFromUri(context, uri)
                resultText = null
                errorMsg = null
            }.onFailure {
                errorMsg = "Gagal membaca dokumen: ${it.localizedMessage}"
            }
        }
    }

    val actions = listOf(
        "Ringkas" to "Ringkas dokumen ini secara terstruktur menjadi poin-poin utama.",
        "Ekstrak Teks" to "Ekstrak isi teks penting yang terbaca dari dokumen ini.",
        "Jelaskan" to "Jelaskan isi dokumen ini dengan bahasa sederhana dan mudah dipahami.",
        "Tanya Jawab" to "Buat 5 pertanyaan dan jawaban penting berdasarkan dokumen ini."
    )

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
            Text("Document Intelligence", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            if (!resultText.isNullOrBlank()) {
                IconButton(onClick = { context.shareText("Hasil Document AI", resultText!!) }) {
                    Icon(Icons.Rounded.Share, contentDescription = "Ekspor hasil", tint = CrimsonRed)
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Button(
                    onClick = {
                        safLauncher.launch(arrayOf("application/pdf", "text/*", "image/*"))
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonRed),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Pilih Dokumen (PDF, TXT, Gambar)")
                }
            }

            loadedDoc?.let { doc ->
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Description, contentDescription = null, tint = PurpleAccent)
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(doc.name, style = MaterialTheme.typography.titleMedium)
                                    Text("${doc.mimeType} • ${doc.pageCount} hal", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            doc.previewBitmap?.let { bmp ->
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Pratinjau dokumen",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(190.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                )
                            }
                            if (doc.textContent.isNotBlank()) {
                                Text(
                                    text = doc.textContent.take(600),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(actions) { (label, p) ->
                        FilterChip(
                            selected = prompt == p,
                            onClick = { prompt = p },
                            label = { Text(label) }
                        )
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    label = { Text("Instruksi / Pertanyaan dokumen") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item {
                Button(
                    onClick = {
                        val doc = loadedDoc ?: run {
                            errorMsg = "Pilih dokumen terlebih dahulu menggunakan tombol di atas."
                            return@Button
                        }
                        isLoading = true; errorMsg = null; resultText = null
                        scope.launch {
                            try {
                                val combined = if (doc.textContent.isNotBlank()) {
                                    "$prompt\n\nIsi Dokumen (${doc.name}):\n${doc.textContent}"
                                } else {
                                    "$prompt\n\nNama Dokumen: ${doc.name} (lihat pratinjau terlampir)."
                                }
                                resultText = aiEngine.generateOnce(
                                    modelId = activeModelId,
                                    mode = AssistantMode.DOCUMENT,
                                    prompt = combined,
                                    imageBitmap = doc.previewBitmap
                                )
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
                    else Text("Proses Dokumen")
                }
            }

            errorMsg?.let { item { ErrorBanner(it) } }
            resultText?.let { text ->
                item {
                    GlassCard(highlightCrimson = true, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text("Hasil Analisis Dokumen", style = MaterialTheme.typography.titleMedium, color = CrimsonRed)
                            Spacer(modifier = Modifier.height(6.dp))
                            MarkdownTextView(text = text)
                        }
                    }
                }
            }
        }
    }
}
