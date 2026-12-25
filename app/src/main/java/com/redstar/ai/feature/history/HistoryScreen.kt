package com.redstar.ai.feature.history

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.redstar.ai.core.ui.components.GlassCard
import com.redstar.ai.core.ui.theme.CrimsonRed
import com.redstar.ai.core.ui.theme.PurpleAccent
import com.redstar.ai.core.util.formatRelativeDateGroup
import com.redstar.ai.core.util.formatTimeShort
import com.redstar.ai.data.local.ConversationEntity
import com.redstar.ai.data.repository.ChatRepository
import kotlinx.coroutines.launch

@Composable
fun HistoryScreen(
    ownerId: String,
    chatRepository: ChatRepository,
    onContinueConversation: (ConversationEntity) -> Unit
) {
    val scope = rememberCoroutineScope()
    val conversations by remember(ownerId) {
        chatRepository.observeConversations(ownerId)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    var query by remember { mutableStateOf("") }
    var renameTarget by remember { mutableStateOf<ConversationEntity?>(null) }
    var renameText by remember { mutableStateOf("") }
    var confirmClearAll by remember { mutableStateOf(false) }

    val filtered = remember(conversations, query) {
        if (query.isBlank()) conversations
        else conversations.filter {
            it.title.contains(query, ignoreCase = true) || it.lastPreview.contains(query, ignoreCase = true)
        }
    }
    val grouped = remember(filtered) {
        filtered.groupBy { if (it.pinned) "Disematkan" else formatRelativeDateGroup(it.updatedAtMillis) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "Riwayat Chat",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f)
            )
            if (conversations.isNotEmpty()) {
                IconButton(
                    onClick = { confirmClearAll = true },
                    modifier = Modifier.testTag("history_clear_all_button")
                ) {
                    Icon(Icons.Rounded.DeleteSweep, contentDescription = "Hapus semua", tint = CrimsonRed)
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            placeholder = { Text("Cari percakapan…") },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("history_search_field")
        )
        Spacer(modifier = Modifier.height(12.dp))

        if (filtered.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 64.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    Icons.Rounded.History,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(56.dp)
                )
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = if (query.isBlank()) "Belum ada percakapan tersimpan." else "Tidak ditemukan hasil cocok.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 18.dp)
            ) {
                grouped.forEach { (group, items) ->
                    item(key = "header_$group") {
                        Text(
                            text = group,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (group == "Disematkan") CrimsonRed else PurpleAccent,
                            modifier = Modifier.padding(top = 8.dp, bottom = 2.dp)
                        )
                    }
                    items(items, key = { it.id }) { conv ->
                        GlassCard(
                            highlightCrimson = conv.pinned,
                            onClick = { onContinueConversation(conv) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = conv.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = conv.lastPreview,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "${conv.mode} • ${conv.messageCount} pesan • ${formatTimeShort(conv.updatedAtMillis)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = PurpleAccent
                                    )
                                }
                                IconButton(onClick = {
                                    scope.launch { chatRepository.togglePinned(ownerId, conv.id, !conv.pinned) }
                                }) {
                                    Icon(
                                        Icons.Rounded.PushPin,
                                        contentDescription = if (conv.pinned) "Lepas sematan" else "Sematkan",
                                        tint = if (conv.pinned) CrimsonRed else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = {
                                    renameTarget = conv
                                    renameText = conv.title
                                }) {
                                    Icon(Icons.Rounded.Edit, contentDescription = "Ubah nama", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(onClick = {
                                    scope.launch { chatRepository.deleteConversation(ownerId, conv.id) }
                                }) {
                                    Icon(Icons.Rounded.DeleteOutline, contentDescription = "Hapus", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    renameTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Ubah Nama Percakapan") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { chatRepository.renameConversation(ownerId, target.id, renameText) }
                    renameTarget = null
                }) { Text("Simpan", color = CrimsonRed) }
            },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text("Batal") } }
        )
    }

    if (confirmClearAll) {
        AlertDialog(
            onDismissRequest = { confirmClearAll = false },
            title = { Text("Hapus Semua Riwayat?") },
            text = { Text("Seluruh percakapan tersimpan untuk akun ini akan dihapus permanen.") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { chatRepository.clearAllHistory(ownerId, conversations) }
                    confirmClearAll = false
                }) { Text("Hapus Semua", color = CrimsonRed) }
            },
            dismissButton = { TextButton(onClick = { confirmClearAll = false }) { Text("Batal") } }
        )
    }
}
