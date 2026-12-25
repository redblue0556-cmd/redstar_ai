package com.redstar.ai.feature.vision

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.projection.MediaProjectionManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.ScreenshotMonitor
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.redstar.ai.ai.RedStarAiEngine
import com.redstar.ai.core.ui.components.ErrorBanner
import com.redstar.ai.core.ui.components.GlassCard
import com.redstar.ai.core.ui.components.MarkdownTextView
import com.redstar.ai.core.ui.theme.CrimsonRed
import com.redstar.ai.core.util.DocumentHelper
import com.redstar.ai.core.util.ErrorMapper
import com.redstar.ai.domain.model.AssistantMode
import com.redstar.ai.domain.model.ModelCatalog
import com.redstar.ai.screenshot.ScreenCaptureService
import com.redstar.ai.screenshot.ScreenCaptureStore
import kotlinx.coroutines.launch

@Composable
fun VisionScreen(
    aiEngine: RedStarAiEngine,
    activeModelId: String,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val capturedBitmap by ScreenCaptureStore.capturedBitmap.collectAsStateWithLifecycle()
    val captureStatus by ScreenCaptureStore.statusMessage.collectAsStateWithLifecycle()

    var cropFraction by remember { mutableFloatStateOf(1f) }
    var prompt by remember { mutableStateOf("Jelaskan isi gambar/layar ini secara lengkap dan terstruktur.") }
    var resultText by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val quickTasks = listOf(
        "OCR Teks" to "Ekstrak seluruh teks yang terbaca dari gambar ini dengan rapi.",
        "Baca Soal" to "Baca soal di gambar ini, analisis setiap opsi, dan jelaskan langkah penyelesaiannya.",
        "Tabel" to "Ubah tabel dalam gambar menjadi format Markdown yang rapi.",
        "Diagram" to "Jelaskan alur dan hubungan pada diagram di gambar ini.",
        "Antarmuka" to "Jelaskan elemen antarmuka dan fungsi tombol yang terlihat pada layar.",
        "Terjemahkan" to "Terjemahkan seluruh teks pada gambar ke Bahasa Indonesia."
    )

    val photoPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)?.let {
                        ScreenCaptureStore.setBitmap(DocumentHelper.scaleDown(it, 1280))
                        cropFraction = 1f
                    }
                }
            }
        }
    }

    val projectionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK && res.data != null) {
            ScreenCaptureService.startCapture(context, res.resultCode, res.data!!)
        } else {
            ScreenCaptureStore.setStatus("Izin tangkapan layar dibatalkan oleh pengguna.")
        }
    }

    val displayBitmap = remember(capturedBitmap, cropFraction) {
        val bmp = capturedBitmap ?: return@remember null
        if (cropFraction >= 0.99f) bmp
        else {
            val newH = (bmp.height * cropFraction).toInt().coerceAtLeast(60)
            val top = ((bmp.height - newH) / 2).coerceAtLeast(0)
            Bitmap.createBitmap(bmp, 0, top, bmp.width, newH)
        }
    }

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
            Text("Screen Vision & Image AI", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            if (capturedBitmap != null) {
                IconButton(onClick = {
                    ScreenCaptureStore.clear()
                    resultText = null
                    cropFraction = 1f
                }) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Hapus gambar", tint = CrimsonRed)
                }
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            val mpm = context.getSystemService(MediaProjectionManager::class.java)
                            projectionLauncher.launch(mpm.createScreenCaptureIntent())
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonRed),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("vision_screenshot_button")
                    ) {
                        Icon(Icons.Rounded.ScreenshotMonitor, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Screenshot")
                    }
                    OutlinedButton(
                        onClick = {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("vision_pick_photo_button")
                    ) {
                        Icon(Icons.Rounded.Image, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Pilih Gambar")
                    }
                }
            }

            captureStatus?.let { status ->
                item {
                    Text(status, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            displayBitmap?.let { bmp ->
                item {
                    GlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Pratinjau gambar",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(240.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Crop, contentDescription = null, modifier = Modifier.size(16.dp), tint = CrimsonRed)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Crop vertikal: ${(cropFraction * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                            }
                            Slider(
                                value = cropFraction,
                                onValueChange = { cropFraction = it },
                                valueRange = 0.3f..1f
                            )
                        }
                    }
                }
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(quickTasks) { (label, taskPrompt) ->
                        FilterChip(
                            selected = prompt == taskPrompt,
                            onClick = { prompt = taskPrompt },
                            label = { Text(label) }
                        )
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    label = { Text("Pertanyaan tentang gambar") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item {
                Button(
                    onClick = {
                        val bmp = displayBitmap ?: run {
                            errorMsg = "Pilih gambar atau ambil screenshot terlebih dahulu."
                            return@Button
                        }
                        isLoading = true; errorMsg = null; resultText = null
                        scope.launch {
                            try {
                                resultText = aiEngine.generateOnce(
                                    modelId = ModelCatalog.findById(activeModelId).id,
                                    mode = AssistantMode.VISION,
                                    prompt = prompt,
                                    imageBitmap = bmp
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
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                ) {
                    if (isLoading) CircularProgressIndicator(Modifier.size(20.dp), Color.White, strokeWidth = 2.dp)
                    else Text("Analisis dengan Vision AI")
                }
            }

            errorMsg?.let { item { ErrorBanner(it) } }
            resultText?.let { text ->
                item {
                    GlassCard(highlightCrimson = true, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text("Hasil Analisis Visual", style = MaterialTheme.typography.titleMedium, color = CrimsonRed)
                            Spacer(modifier = Modifier.height(6.dp))
                            MarkdownTextView(text = text)
                        }
                    }
                }
            }
        }
    }
}
