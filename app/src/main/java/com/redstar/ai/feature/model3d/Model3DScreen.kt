package com.redstar.ai.feature.model3d

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.redstar.ai.ai.RedStarAiEngine
import com.redstar.ai.core.ui.components.ErrorBanner
import com.redstar.ai.core.ui.components.GlassCard
import com.redstar.ai.core.ui.theme.CardSurface
import com.redstar.ai.core.ui.theme.CrimsonRed
import com.redstar.ai.core.ui.theme.DeepWine
import com.redstar.ai.core.ui.theme.MutedText
import com.redstar.ai.core.ui.theme.PurpleAccent
import com.redstar.ai.core.ui.theme.StarWhite
import com.redstar.ai.core.ui.theme.SuccessGreen
import com.redstar.ai.core.ui.theme.WarningAmber
import com.redstar.ai.core.util.DocumentHelper
import com.redstar.ai.core.util.ErrorMapper
import com.redstar.ai.domain.model.MaterialType
import com.redstar.ai.domain.model.Model3DAsset
import com.redstar.ai.domain.model.Model3DStyle
import com.redstar.ai.domain.model.StudioLightingPreset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private enum class StudioTab(val label: String) {
    TEXT("Text to 3D"),
    IMAGE("Image to 3D"),
    REFINE("Refine & Export")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Model3DScreen(
    aiEngine: RedStarAiEngine,
    initialPrompt: String? = null,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var activeTab by remember { mutableStateOf(StudioTab.TEXT) }
    var prompt by remember(initialPrompt) { mutableStateOf(initialPrompt.orEmpty()) }
    var refinePrompt by remember { mutableStateOf("") }
    var selectedStyle by remember { mutableStateOf(Model3DStyle.REALISTIC) }
    var lightingPreset by remember { mutableStateOf(StudioLightingPreset.NEUTRAL_STUDIO) }
    var referenceBitmap by remember { mutableStateOf<Bitmap?>(null) }

    var asset by remember { mutableStateOf<Model3DAsset?>(null) }
    var editingPartIndex by remember { mutableStateOf<Int?>(null) }
    var isGenerating by remember { mutableStateOf(false) }
    var generationStage by remember { mutableIntStateOf(0) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    // Camera state
    var yawDeg by remember { mutableFloatStateOf(32f) }
    var pitchDeg by remember { mutableFloatStateOf(-16f) }
    var zoom by remember { mutableFloatStateOf(1.0f) }
    var wireframe by remember { mutableStateOf(false) }
    var showGrid by remember { mutableStateOf(true) }
    var autoRotate by remember { mutableStateOf(true) }

    // Cache built meshes & stats cleanly when asset changes
    val builtMeshes = remember(asset) {
        asset?.let { GlbExporter.buildMeshes(it) } ?: emptyList()
    }
    var stats by remember { mutableStateOf<BuiltAssetStats?>(null) }
    LaunchedEffect(asset, builtMeshes) {
        stats = asset?.let { current ->
            withContext(Dispatchers.Default) {
                GlbExporter.computeStats(current, builtMeshes)
            }
        }
    }

    // Visual stage progression while waiting for Firebase AI Logic
    LaunchedEffect(isGenerating) {
        if (!isGenerating) return@LaunchedEffect
        generationStage = 0
        delay(1200)
        if (isGenerating) generationStage = 1
        delay(1800)
        if (isGenerating) generationStage = 2
    }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream)?.let { bmp ->
                        referenceBitmap = DocumentHelper.scaleDown(bmp, 1024)
                    }
                }
            }.onFailure {
                errorMsg = "Gagal memuat gambar referensi."
            }
        }
    }

    val glbSaver = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("model/gltf-binary")
    ) { uri ->
        val current = asset ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            scope.launch {
                runCatching {
                    val bytes = withContext(Dispatchers.Default) { GlbExporter.exportToGlb(current, builtMeshes) }
                    if (bytes.isEmpty()) error("Tidak ada bagian mesh yang terlihat untuk diekspor.")
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(bytes)
                        } ?: error("Tidak dapat membuka file tujuan.")
                    }
                    bytes.size
                }.onSuccess { sizeBytes ->
                    Toast.makeText(
                        context,
                        "Berhasil menyimpan .GLB (${(sizeBytes / 1024).coerceAtLeast(1)} KB)",
                        Toast.LENGTH_LONG
                    ).show()
                }.onFailure { e ->
                    errorMsg = e.message ?: "Gagal mengekspor file .GLB."
                }
            }
        }
    }

    val objSaver = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        val current = asset ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            scope.launch {
                runCatching {
                    val objText = withContext(Dispatchers.Default) { GlbExporter.exportToObj(current) }
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            out.write(objText.toByteArray(Charsets.UTF_8))
                        } ?: error("Tidak dapat membuka file tujuan.")
                    }
                }.onSuccess {
                    Toast.makeText(context, "Berhasil menyimpan model .OBJ", Toast.LENGTH_LONG).show()
                }.onFailure { e ->
                    errorMsg = e.message ?: "Gagal mengekspor file .OBJ."
                }
            }
        }
    }

    fun safeFileName(title: String, ext: String): String {
        val base = title.lowercase()
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
            .ifBlank { "redstar_model" }
            .take(36)
        return "${base}.$ext"
    }

    fun triggerGenerate(isRefine: Boolean) {
        val effectivePrompt = if (isRefine) refinePrompt.trim() else prompt.trim()
        if (effectivePrompt.isBlank() && !(activeTab == StudioTab.IMAGE && referenceBitmap != null)) {
            errorMsg = if (isRefine) {
                "Masukkan instruksi penyempurnaan model terlebih dahulu."
            } else {
                "Tulis deskripsi objek 3D atau lampirkan gambar referensi."
            }
            return
        }
        val finalPrompt = effectivePrompt.ifBlank { "Rekonstruksi objek 3D utama dari gambar referensi ini." }
        scope.launch {
            isGenerating = true
            errorMsg = null
            runCatching {
                aiEngine.generate3DModel(
                    prompt = finalPrompt,
                    style = selectedStyle,
                    referenceBitmap = if (isRefine) null else referenceBitmap,
                    existingAsset = if (isRefine) asset else null
                )
            }.onSuccess { generated ->
                asset = generated
                generationStage = 3
                yawDeg = 35f
                pitchDeg = -18f
                zoom = 1.0f
                autoRotate = true
                if (isRefine) {
                    refinePrompt = ""
                }
            }.onFailure { e ->
                errorMsg = ErrorMapper.toUserMessage(e)
            }
            isGenerating = false
        }
    }

    fun shareGlb() {
        val current = asset ?: return
        scope.launch {
            runCatching {
                val bytes = withContext(Dispatchers.Default) { GlbExporter.exportToGlb(current, builtMeshes) }
                if (bytes.isEmpty()) error("Aktifkan minimal 1 bagian mesh sebelum berbagi.")
                val outFile = withContext(Dispatchers.IO) {
                    val dir = File(context.cacheDir, "models").apply { mkdirs() }
                    File(dir, safeFileName(current.title, "glb")).apply { writeBytes(bytes) }
                }
                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    outFile
                )
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "model/gltf-binary"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, "${current.title}.glb")
                    putExtra(Intent.EXTRA_TEXT, "Model 3D '${current.title}' dibuat dengan RedStar AI 3D Studio.")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(sendIntent, "Bagikan File .GLB"))
            }.onFailure { e ->
                errorMsg = e.message ?: "Gagal membagikan file .GLB."
            }
        }
    }

    val inspirationPrompts = listOf(
        "Pedang ksatria baja dengan gagang emas dan kulit cokelat",
        "Mobil sport merah Ferrari dengan velg silver dan ban hitam",
        "Vas keramik biru putih bermotif klasik",
        "Robot astronaut putih dengan visor biru dan aksen oranye",
        "Kucing oranye duduk dengan mata hijau realistis",
        "Menara mercusuar putih merah di atas batu karang"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Studio Top Bar
        Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 6.dp)
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("model3d_back_button")) {
                    Icon(
                        Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Kembali",
                        tint = StarWhite
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "RedStar 3D Studio",
                        style = MaterialTheme.typography.titleLarge,
                        color = StarWhite,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "AI 3D Mesh • PBR Material • Export glTF 2.0",
                        style = MaterialTheme.typography.labelSmall,
                        color = MutedText
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = DeepWine,
                    border = BorderStroke(1.dp, CrimsonRed.copy(alpha = 0.6f)),
                    modifier = Modifier.padding(end = 10.dp)
                ) {
                    Text(
                        text = "GLB 2.0",
                        style = MaterialTheme.typography.labelSmall,
                        color = CrimsonRed,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }

        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 700.dp)
            ) {
                // Interactive 3D Viewport
                item {
                    Model3DViewport(
                        meshes = builtMeshes,
                        stats = stats,
                        yawDeg = yawDeg,
                        pitchDeg = pitchDeg,
                        zoom = zoom,
                        wireframe = wireframe,
                        showGrid = showGrid,
                        autoRotate = autoRotate,
                        lightingPreset = lightingPreset,
                        isGenerating = isGenerating,
                        onOrbitChange = { dYaw, dPitch, zFactor ->
                            autoRotate = false
                            yawDeg += dYaw
                            pitchDeg = (pitchDeg + dPitch).coerceIn(-82f, 82f)
                            zoom = (zoom * zFactor).coerceIn(0.45f, 3.0f)
                        },
                        onAutoRotateTick = { dYaw -> yawDeg = (yawDeg + dYaw) % 360f },
                        onToggleWireframe = { wireframe = !wireframe },
                        onToggleGrid = { showGrid = !showGrid },
                        onToggleAutoRotate = { autoRotate = !autoRotate },
                        onResetCamera = {
                            yawDeg = 32f
                            pitchDeg = -16f
                            zoom = 1.0f
                            autoRotate = true
                        }
                    )
                }

                // Studio Lighting Presets (inspect accurate real colors!)
                item {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(StudioLightingPreset.entries) { preset ->
                            FilterChip(
                                selected = lightingPreset == preset,
                                onClick = { lightingPreset = preset },
                                label = { Text(preset.label, style = MaterialTheme.typography.labelSmall) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = DeepWine,
                                    selectedLabelColor = StarWhite
                                ),
                                modifier = Modifier.testTag("lighting_preset_${preset.name.lowercase()}")
                            )
                        }
                    }
                }

                // Compact Zoom Slider under Viewport
                item {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Zoom", style = MaterialTheme.typography.labelSmall, color = MutedText)
                        Spacer(modifier = Modifier.width(10.dp))
                        Slider(
                            value = zoom,
                            onValueChange = { zoom = it },
                            valueRange = 0.5f..2.6f,
                            colors = SliderDefaults.colors(
                                thumbColor = CrimsonRed,
                                activeTrackColor = CrimsonRed
                            ),
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${(zoom * 100).toInt()}%",
                            style = MaterialTheme.typography.labelSmall,
                            color = StarWhite
                        )
                    }
                }

                // Mode Tabs (Text to 3D / Image to 3D / Refine & Export)
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = CardSurface,
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f))
                    ) {
                        TabRow(
                            selectedTabIndex = activeTab.ordinal,
                            containerColor = Color.Transparent,
                            contentColor = CrimsonRed
                        ) {
                            StudioTab.entries.forEach { tab ->
                                Tab(
                                    selected = activeTab == tab,
                                    onClick = { activeTab = tab },
                                    text = {
                                        Text(
                                            text = tab.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    },
                                    modifier = Modifier.testTag("studio_tab_${tab.name.lowercase()}")
                                )
                            }
                        }
                    }
                }

                // Tab Content Card
                item {
                    GlassCard {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(16.dp)
                        ) {
                            // Style Selector (common to Text/Image/Refine)
                            Text(
                                text = "Gaya 3D",
                                style = MaterialTheme.typography.titleMedium,
                                color = StarWhite
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(Model3DStyle.entries) { style ->
                                    FilterChip(
                                        selected = selectedStyle == style,
                                        onClick = { selectedStyle = style },
                                        label = { Text(style.label) },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = DeepWine,
                                            selectedLabelColor = CrimsonRed
                                        )
                                    )
                                }
                            }

                            when (activeTab) {
                                StudioTab.TEXT -> {
                                    OutlinedTextField(
                                        value = prompt,
                                        onValueChange = { prompt = it },
                                        label = { Text("Deskripsikan objek 3D") },
                                        placeholder = { Text("Contoh: Pedang kristal merah futuristik dengan gagang emas") },
                                        minLines = 2,
                                        maxLines = 4,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("model3d_prompt_input")
                                    )
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(inspirationPrompts) { sample ->
                                            FilterChip(
                                                selected = false,
                                                onClick = { prompt = sample },
                                                label = { Text(sample, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                            )
                                        }
                                    }
                                    Button(
                                        onClick = { triggerGenerate(isRefine = false) },
                                        enabled = !isGenerating,
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonRed),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(50.dp)
                                            .testTag("model3d_generate_button")
                                    ) {
                                        if (isGenerating) {
                                            CircularProgressIndicator(
                                                strokeWidth = 2.dp,
                                                color = Color.White,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        } else {
                                            Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(if (isGenerating) "Membuat Model 3D…" else "Generate 3D (.GLB)")
                                    }
                                }

                                StudioTab.IMAGE -> {
                                    if (referenceBitmap != null) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Image(
                                                bitmap = referenceBitmap!!.asImageBitmap(),
                                                contentDescription = "Gambar referensi 3D",
                                                contentScale = ContentScale.Crop,
                                                modifier = Modifier
                                                    .size(72.dp)
                                                    .clip(RoundedCornerShape(14.dp))
                                            )
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Text(
                                                text = "Gambar referensi siap dikonversi menjadi blueprint 3D.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MutedText,
                                                modifier = Modifier.weight(1f)
                                            )
                                            IconButton(onClick = { referenceBitmap = null }) {
                                                Icon(
                                                    Icons.Rounded.Close,
                                                    contentDescription = "Hapus gambar referensi",
                                                    tint = CrimsonRed
                                                )
                                            }
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            imagePicker.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("model3d_pick_image_button")
                                    ) {
                                        Icon(Icons.Rounded.Image, contentDescription = null, tint = PurpleAccent)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(if (referenceBitmap == null) "Pilih Gambar Referensi" else "Ganti Gambar Referensi")
                                    }
                                    OutlinedTextField(
                                        value = prompt,
                                        onValueChange = { prompt = it },
                                        label = { Text("Catatan tambahan (opsional)") },
                                        placeholder = { Text("Misal: buat lebih detail di bagian sayap") },
                                        maxLines = 3,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Button(
                                        onClick = { triggerGenerate(isRefine = false) },
                                        enabled = !isGenerating,
                                        shape = RoundedCornerShape(14.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonRed),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(50.dp)
                                            .testTag("model3d_image_generate_button")
                                    ) {
                                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(if (isGenerating) "Menganalisis Gambar…" else "Convert Image to 3D")
                                    }
                                }

                                StudioTab.REFINE -> {
                                    if (asset == null) {
                                        Text(
                                            text = "Buat model 3D dulu dari tab Text to 3D atau Image to 3D untuk menyempurnakan dan mengekspor.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MutedText
                                        )
                                    } else {
                                        OutlinedTextField(
                                            value = refinePrompt,
                                            onValueChange = { refinePrompt = it },
                                            label = { Text("Instruksi penyempurnaan (AI Refine)") },
                                            placeholder = { Text("Misal: tambah sayap kristal, ubah aksen jadi neon ungu") },
                                            minLines = 2,
                                            maxLines = 3,
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("model3d_refine_input")
                                        )
                                        Button(
                                            onClick = { triggerGenerate(isRefine = true) },
                                            enabled = !isGenerating,
                                            shape = RoundedCornerShape(14.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = PurpleAccent),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.dp)
                                                .testTag("model3d_refine_button")
                                        ) {
                                            Icon(Icons.Rounded.Tune, contentDescription = null)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(if (isGenerating) "Menyempurnakan…" else "Refine Model dengan AI")
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                refinePrompt = "Tingkatkan realisme bentuk organik, tambah detail kecil & sambungan yang menyatu rapat, dan perbaiki gradasi warna/kontras PBR (metallic & roughness) agar jauh lebih alami."
                                                triggerGenerate(isRefine = true)
                                            },
                                            enabled = !isGenerating,
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(48.dp)
                                                .testTag("model3d_autorefine_button")
                                        ) {
                                            Icon(Icons.Rounded.Palette, contentDescription = null, tint = CrimsonRed)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Auto-Percantik Warna & Detail PBR")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Staged Progress Stepper while generating
                if (isGenerating) {
                    item {
                        GlassCard {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(14.dp)
                            ) {
                                val stages = listOf(
                                    "1. Analisis Prompt & Proporsi",
                                    "2. Konstruksi Mesh 3D & Topologi",
                                    "3. Aplikasi Material PBR & Emissive",
                                    "4. Siap Export glTF 2.0 (.GLB)"
                                )
                                LinearProgressIndicator(
                                    color = CrimsonRed,
                                    trackColor = DeepWine,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                stages.forEachIndexed { idx, label ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = if (idx <= generationStage) SuccessGreen else MutedText.copy(alpha = 0.35f),
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (idx <= generationStage) StarWhite else MutedText
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (errorMsg != null) {
                    item {
                        ErrorBanner(message = errorMsg!!)
                    }
                }

                // Generated Model Summary & Real Download Actions
                asset?.let { current ->
                    item {
                        GlassCard {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.padding(16.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = current.title,
                                            style = MaterialTheme.typography.titleLarge,
                                            color = StarWhite
                                        )
                                        Text(
                                            text = "Gaya: ${current.style.label} • ${current.parts.count { it.visible }}/${current.parts.size} parts aktif",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = CrimsonRed
                                        )
                                    }
                                }
                                Text(
                                    text = current.summary,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MutedText
                                )
                                if (current.paletteSummary.isNotBlank()) {
                                    Text(
                                        text = "Palet PBR: ${current.paletteSummary}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = StarWhite.copy(alpha = 0.85f)
                                    )
                                }
                                Button(
                                    onClick = { glbSaver.launch(safeFileName(current.title, "glb")) },
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonRed),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                        .testTag("model3d_download_glb_button")
                                ) {
                                    Icon(Icons.Rounded.Download, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Download .GLB (glTF 2.0)")
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    OutlinedButton(
                                        onClick = { shareGlb() },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("model3d_share_glb_button")
                                    ) {
                                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Bagikan .GLB")
                                    }
                                    OutlinedButton(
                                        onClick = { objSaver.launch(safeFileName(current.title, "obj")) },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("model3d_export_obj_button")
                                    ) {
                                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Export .OBJ")
                                    }
                                }
                            }
                        }
                    }

                    // Part Inspector with Tap-to-Edit Material/Color + Visibility Toggles
                    item {
                        Column {
                            Text(
                                text = "Inspektor Bagian Mesh (${current.parts.size})",
                                style = MaterialTheme.typography.titleMedium,
                                color = StarWhite
                            )
                            Text(
                                text = "Ketuk bagian untuk mengubah warna, material PBR, kilap, atau simetri.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MutedText
                            )
                        }
                    }

                    itemsIndexed(current.parts) { index, part ->
                        val rgb = GlbExporter.parseHexRgb(part.colorHex)
                        val swatchColor = Color(rgb[0].toFloat(), rgb[1].toFloat(), rgb[2].toFloat())
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = CardSurface,
                            border = BorderStroke(1.dp, Color.White.copy(alpha = if (part.visible) 0.1f else 0.04f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { editingPartIndex = index }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                        .background(swatchColor)
                                        .border(1.dp, Color.White.copy(alpha = 0.3f), CircleShape)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (part.mirrorX) "${part.name} (L+R)" else part.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (part.visible) StarWhite else MutedText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${part.shape.label} • ${part.materialType.label} • M ${(part.metallic * 100).toInt()}% R ${(part.roughness * 100).toInt()}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MutedText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        val updated = current.parts.toMutableList()
                                        updated[index] = part.copy(visible = !part.visible)
                                        asset = current.copy(parts = updated)
                                    }
                                ) {
                                    Icon(
                                        imageVector = if (part.visible) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                        contentDescription = if (part.visible) "Sembunyikan bagian ${part.name}" else "Tampilkan bagian ${part.name}",
                                        tint = if (part.visible) CrimsonRed else MutedText
                                    )
                                }
                            }
                        }
                    }
                }

                // Honest Engine Transparency Note
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = CardSurface,
                        border = BorderStroke(1.dp, WarningAmber.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.Top,
                            modifier = Modifier.padding(14.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Info,
                                contentDescription = null,
                                tint = WarningAmber,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Model dibuat dengan Firebase AI Logic + compiler glTF 2.0 (.glb) internal tanpa API Key manual. " +
                                    "File .glb asli dapat dibuka di Blender, Unity, Godot, Unreal, dan Three.js. " +
                                    "Integrasi cloud Meshy.ai berbayar tidak disertakan karena memerlukan gateway server eksternal.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MutedText
                            )
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(16.dp)) }
            }
        }
    }

    // Live Part Material & Color Editor Bottom Sheet
    val editIdx = editingPartIndex
    val currentAsset = asset
    if (editIdx != null && currentAsset != null && editIdx in currentAsset.parts.indices) {
        val part = currentAsset.parts[editIdx]
        val paletteSwatches = listOf(
            "#F8FAFC", "#CBD5E1", "#64748B", "#1E293B", "#0F172A",
            "#B91C1C", "#EA580C", "#D4AF37", "#FACC15", "#16A34A",
            "#0EA5E9", "#2563EB", "#7C3AED", "#EC4899", "#8B5A2B",
            "#5C3A21", "#E8B89A", "#A8A29E"
        )
        ModalBottomSheet(
            onDismissRequest = { editingPartIndex = null },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Text(
                    text = "Edit Material: ${part.name}",
                    style = MaterialTheme.typography.titleLarge,
                    color = StarWhite
                )
                Text("Warna Utama", style = MaterialTheme.typography.labelMedium, color = MutedText)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(paletteSwatches) { hex ->
                        val rgb = GlbExporter.parseHexRgb(hex)
                        val sw = Color(rgb[0].toFloat(), rgb[1].toFloat(), rgb[2].toFloat())
                        val isSelected = part.colorHex.equals(hex, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .clickable {
                                    val updated = currentAsset.parts.toMutableList()
                                    updated[editIdx] = part.copy(
                                        colorHex = hex,
                                        secondaryColorHex = shadeHex(hex, 0.72f)
                                    )
                                    asset = currentAsset.copy(parts = updated)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(sw)
                                    .border(
                                        width = if (isSelected) 3.dp else 1.dp,
                                        color = if (isSelected) CrimsonRed else Color.White.copy(alpha = 0.25f),
                                        shape = CircleShape
                                    )
                            )
                        }
                    }
                }
                Text("Tekstur Material PBR", style = MaterialTheme.typography.labelMedium, color = MutedText)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(MaterialType.entries) { mat ->
                        FilterChip(
                            selected = part.materialType == mat,
                            onClick = {
                                val updated = currentAsset.parts.toMutableList()
                                updated[editIdx] = part.copy(
                                    materialType = mat,
                                    metallic = mat.defaultMetallic,
                                    roughness = mat.defaultRoughness
                                )
                                asset = currentAsset.copy(parts = updated)
                            },
                            label = { Text(mat.label) }
                        )
                    }
                }
                Column {
                    Text(
                        text = "Metallic: ${(part.metallic * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = StarWhite
                    )
                    Slider(
                        value = part.metallic,
                        onValueChange = { v ->
                            val updated = currentAsset.parts.toMutableList()
                            updated[editIdx] = part.copy(metallic = v)
                            asset = currentAsset.copy(parts = updated)
                        }
                    )
                }
                Column {
                    Text(
                        text = "Roughness: ${(part.roughness * 100).toInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = StarWhite
                    )
                    Slider(
                        value = part.roughness,
                        onValueChange = { v ->
                            val updated = currentAsset.parts.toMutableList()
                            updated[editIdx] = part.copy(roughness = v)
                            asset = currentAsset.copy(parts = updated)
                        }
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Simetri Kiri-Kanan (mirrorX)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = StarWhite,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = part.mirrorX,
                        onCheckedChange = { checked ->
                            val updated = currentAsset.parts.toMutableList()
                            updated[editIdx] = part.copy(mirrorX = checked)
                            asset = currentAsset.copy(parts = updated)
                        }
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
            }
        }
    }
}

private fun shadeHex(hex: String, factor: Float): String {
    val clean = hex.trim().removePrefix("#")
    val parsed = clean.toLongOrNull(16) ?: return "#475569"
    val r = (((parsed shr 16) and 0xFF) * factor).toInt().coerceIn(0, 255)
    val g = (((parsed shr 8) and 0xFF) * factor).toInt().coerceIn(0, 255)
    val b = ((parsed and 0xFF) * factor).toInt().coerceIn(0, 255)
    return String.format("#%02X%02X%02X", r, g, b)
}
