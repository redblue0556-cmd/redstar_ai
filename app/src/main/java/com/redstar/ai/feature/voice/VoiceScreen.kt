package com.redstar.ai.feature.voice

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.redstar.ai.ai.RedStarAiEngine
import com.redstar.ai.core.ui.components.ErrorBanner
import com.redstar.ai.core.ui.components.GlassCard
import com.redstar.ai.core.ui.components.MarkdownTextView
import com.redstar.ai.core.ui.theme.CrimsonRed
import com.redstar.ai.core.ui.theme.DeepWine
import com.redstar.ai.core.util.ErrorMapper
import com.redstar.ai.domain.model.AssistantMode
import com.redstar.ai.voice.VoiceAssistantManager
import kotlinx.coroutines.launch

@Composable
fun VoiceScreen(
    voiceManager: VoiceAssistantManager,
    aiEngine: RedStarAiEngine,
    activeModelId: String,
    initialLangTag: String,
    onLanguageSelected: (String) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isListening by voiceManager.isListening.collectAsStateWithLifecycle()
    val isSpeaking by voiceManager.isSpeaking.collectAsStateWithLifecycle()
    val partialText by voiceManager.partialText.collectAsStateWithLifecycle()
    val voiceError by voiceManager.voiceError.collectAsStateWithLifecycle()

    var selectedLang by remember { mutableStateOf(initialLangTag) }
    var aiReply by remember { mutableStateOf("") }
    var isThinking by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val startVoice = {
        voiceManager.startListening(selectedLang) { recognized ->
            isThinking = true
            errorMsg = null
            scope.launch {
                try {
                    val reply = aiEngine.generateOnce(
                        modelId = activeModelId,
                        mode = AssistantMode.CHAT,
                        prompt = recognized,
                        language = if (selectedLang.startsWith("en")) "English" else "Indonesia"
                    )
                    aiReply = reply
                    voiceManager.speak(reply, selectedLang)
                } catch (e: Exception) {
                    errorMsg = ErrorMapper.toUserMessage(e)
                } finally {
                    isThinking = false
                }
            }
        }
    }

    val micPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) startVoice()
        else errorMsg = "Izin mikrofon diperlukan hanya saat menggunakan fitur suara."
    }

    val infinite = rememberInfiniteTransition(label = "micPulse")
    val pulse by infinite.animateFloat(
        initialValue = 1f,
        targetValue = if (isListening) 1.22f else 1f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "pulse"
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
            IconButton(onClick = { voiceManager.stopListening(); voiceManager.stopSpeaking(); onBack() }) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Kembali")
            }
            Text("Voice Assistant", style = MaterialTheme.typography.titleLarge)
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = selectedLang == "id-ID",
                    onClick = { selectedLang = "id-ID"; onLanguageSelected("id-ID") },
                    label = { Text("Bahasa Indonesia") }
                )
                FilterChip(
                    selected = selectedLang == "en-US",
                    onClick = { selectedLang = "en-US"; onLanguageSelected("en-US") },
                    label = { Text("English") }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(148.dp)
                        .scale(pulse)
                        .clip(CircleShape)
                        .background(CrimsonRed.copy(alpha = if (isListening) 0.25f else 0.08f))
                )
                Surface(
                    shape = CircleShape,
                    color = if (isListening) CrimsonRed else DeepWine,
                    border = BorderStroke(2.dp, CrimsonRed),
                    modifier = Modifier
                        .size(104.dp)
                        .clip(CircleShape)
                        .clickable {
                            if (isListening) {
                                voiceManager.stopListening()
                            } else {
                                val granted = ContextCompat.checkSelfPermission(
                                    context, Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) startVoice()
                                else micPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            if (isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                            contentDescription = "Rekam suara",
                            tint = Color.White,
                            modifier = Modifier.size(44.dp)
                        )
                    }
                }
            }

            Text(
                text = when {
                    isListening -> "Mendengarkan suara kamu…"
                    isThinking -> "RedStar AI sedang berpikir…"
                    isSpeaking -> "Membacakan jawaban…"
                    else -> "Ketuk mikrofon untuk mulai berbicara"
                },
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center
            )

            if (partialText.isNotBlank()) {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("Transkrip", style = MaterialTheme.typography.labelSmall, color = CrimsonRed)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(partialText, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }

            (errorMsg ?: voiceError)?.let { ErrorBanner(it) }

            if (aiReply.isNotBlank()) {
                GlassCard(highlightCrimson = true, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Jawaban AI", style = MaterialTheme.typography.titleMedium, color = CrimsonRed, modifier = Modifier.weight(1f))
                            OutlinedButton(
                                onClick = {
                                    if (isSpeaking) voiceManager.stopSpeaking()
                                    else voiceManager.speak(aiReply, selectedLang)
                                }
                            ) {
                                Icon(
                                    if (isSpeaking) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isSpeaking) "Stop" else "Baca")
                            }
                        }
                        MarkdownTextView(text = aiReply)
                    }
                }
            }
        }
    }
}
