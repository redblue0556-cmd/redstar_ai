package com.redstar.ai.feature.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.redstar.ai.BuildConfig
import com.redstar.ai.core.ui.components.GlassCard
import com.redstar.ai.core.ui.theme.CrimsonRed
import com.redstar.ai.core.ui.theme.PurpleAccent
import com.redstar.ai.data.local.PreferencesManager
import com.redstar.ai.domain.model.UserSettings
import com.redstar.ai.floating.FloatingOverlayService
import kotlinx.coroutines.launch

/**
 * RedStar AI Settings screen — intentionally contains NO manual API Key configuration.
 */
@Composable
fun SettingsScreen(
    settings: UserSettings,
    preferences: PreferencesManager,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var overlayActive by remember { mutableStateOf(FloatingOverlayService.isRunning) }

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
            Text("Pengaturan", style = MaterialTheme.typography.titleLarge)
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Tampilan", style = MaterialTheme.typography.titleMedium, color = CrimsonRed)
                        SwitchRow("Mode Gelap Obsidian", settings.darkTheme) {
                            scope.launch { preferences.setDarkTheme(it) }
                        }
                        Text("Ukuran Teks: ${(settings.fontScale * 100).toInt()}%", style = MaterialTheme.typography.bodySmall)
                        Slider(
                            value = settings.fontScale,
                            onValueChange = { scope.launch { preferences.setFontScale(it) } },
                            valueRange = 0.85f..1.25f
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Indonesia", "English").forEach { lang ->
                                FilterChip(
                                    selected = settings.language == lang,
                                    onClick = { scope.launch { preferences.setLanguage(lang) } },
                                    label = { Text(lang) }
                                )
                            }
                        }
                    }
                }
            }

            item {
                GlassCard(highlightCrimson = true, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Layers, contentDescription = null, tint = CrimsonRed)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Floating AI Assistant", style = MaterialTheme.typography.titleMedium)
                        }
                        Text(
                            "Gunakan bubble merah mengambang di atas aplikasi lain. Memerlukan izin resmi 'Tampilkan di atas aplikasi lain'.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    context.startActivity(
                                        Intent(
                                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                            Uri.parse("package:${context.packageName}")
                                        )
                                    )
                                },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Izin Overlay")
                            }
                            Button(
                                onClick = {
                                    if (overlayActive) {
                                        FloatingOverlayService.stop(context)
                                        overlayActive = false
                                    } else {
                                        val started = FloatingOverlayService.start(context)
                                        overlayActive = started
                                        if (!started) {
                                            Toast.makeText(context, "Berikan izin overlay terlebih dahulu.", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = CrimsonRed),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(if (overlayActive) "Matikan" else "Aktifkan")
                            }
                        }
                    }
                }
            }

            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Suara & Notifikasi", style = MaterialTheme.typography.titleMedium, color = PurpleAccent)
                        SwitchRow("Bacakan balasan AI otomatis (TTS)", settings.voiceAutoSpeak) {
                            scope.launch { preferences.setVoiceAutoSpeak(it) }
                        }
                        SwitchRow("Notifikasi layanan aktif", settings.notificationsEnabled) {
                            scope.launch { preferences.setNotificationsEnabled(it) }
                        }
                    }
                }
            }

            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Privasi & Memori", style = MaterialTheme.typography.titleMedium, color = CrimsonRed)
                        SwitchRow("Simpan konteks percakapan", settings.memoryEnabled) {
                            scope.launch { preferences.setMemoryEnabled(it) }
                        }
                        SwitchRow("Sembunyikan pratinjau di riwayat", settings.privacyRedactHistory) {
                            scope.launch { preferences.setPrivacyRedact(it) }
                        }
                    }
                }
            }

            item {
                GlassCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text("Informasi Aplikasi", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            "RedStar AI v${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\n" +
                                "Package: ${BuildConfig.APPLICATION_ID}\n" +
                                "Arsitektur: Kotlin • Jetpack Compose • Material 3 • Room • Firestore • Firebase AI Logic",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
