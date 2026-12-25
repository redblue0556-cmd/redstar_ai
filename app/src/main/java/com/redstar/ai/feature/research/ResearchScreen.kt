package com.redstar.ai.feature.research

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Public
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.redstar.ai.ai.RedStarAiEngine
import com.redstar.ai.core.ui.components.ErrorBanner
import com.redstar.ai.core.ui.components.GlassCard
import com.redstar.ai.core.ui.components.MarkdownTextView
import com.redstar.ai.core.ui.theme.CrimsonRed
import com.redstar.ai.core.ui.theme.PurpleAccent
import com.redstar.ai.core.util.ErrorMapper
import com.redstar.ai.domain.model.AssistantMode
import kotlinx.coroutines.launch

@Composable
fun ResearchScreen(
    aiEngine: RedStarAiEngine,
    activeModelId: String,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var compareMode by remember { mutableStateOf(false) }
    var resultText by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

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
            Text("Research Mode", style = MaterialTheme.typography.titleLarge)
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
                        Icon(Icons.Rounded.Info, contentDescription = null, tint = PurpleAccent, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "Transparansi sumber: Untuk mencegah tautan palsu, modul ini tidak mengarang URL atau tanggal publikasi. Analisis dilakukan berbasis pengetahuan model melalui Firebase AI Logic. Integrasi indeks pencarian web langsung memerlukan backend search API tambahan.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !compareMode,
                        onClick = { compareMode = false },
                        label = { Text("Ringkasan Riset") }
                    )
                    FilterChip(
                        selected = compareMode,
                        onClick = { compareMode = true },
                        label = { Text("Bandingkan Perspektif") }
                    )
                }
            }

            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Topik atau pertanyaan riset") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            item {
                Button(
                    onClick = {
                        val q = query.trim().ifBlank { return@Button }
                        isLoading = true; errorMsg = null; resultText = null
                        val instruction = if (compareMode) {
                            "Lakukan analisis perbandingan mendalam tentang: $q. Sertakan pro, kontra, dan kesimpulan objektif. Jangan membuat URL palsu."
                        } else {
                            "Buat ringkasan riset terstruktur tentang: $q. Sertakan konsep inti, fakta penting, dan pertanyaan verifikasi lanjutan. Jangan membuat tautan atau tanggal publikasi palsu."
                        }
                        scope.launch {
                            try {
                                resultText = aiEngine.generateOnce(
                                    modelId = activeModelId,
                                    mode = AssistantMode.RESEARCH,
                                    prompt = instruction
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
                    else {
                        Icon(Icons.Rounded.Public, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Mulai Riset")
                    }
                }
            }

            errorMsg?.let { item { ErrorBanner(it) } }
            resultText?.let { text ->
                item {
                    GlassCard(highlightCrimson = true, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text("Laporan Riset", style = MaterialTheme.typography.titleMedium, color = CrimsonRed)
                            Spacer(modifier = Modifier.height(6.dp))
                            MarkdownTextView(text = text)
                        }
                    }
                }
            }
        }
    }
}
