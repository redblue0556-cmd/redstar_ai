package com.redstar.ai.data.repository

import android.util.Log
import com.redstar.ai.data.local.ConversationDao
import com.redstar.ai.data.local.ConversationEntity
import com.redstar.ai.data.local.MessageDao
import com.redstar.ai.data.local.MessageEntity
import com.redstar.ai.data.local.PreferencesManager
import com.redstar.ai.data.local.StudyDao
import com.redstar.ai.data.local.StudyItemEntity
import com.redstar.ai.data.remote.FirestoreRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import java.util.UUID

/**
 * Dual-mode repository:
 * - Room provides immediate reactive offline/local persistence for both Guest and signed-in users.
 * - Firestore syncs durably under users/{uid}/... ONLY when authenticated with Google.
 */
class ChatRepository(
    private val conversationDao: ConversationDao,
    private val messageDao: MessageDao,
    private val firestoreRepository: FirestoreRepository,
    private val prefs: PreferencesManager
) {
    companion object {
        const val GUEST_OWNER_ID = "guest_local"
        private const val TAG = "ChatRepository"
    }

    fun observeConversations(ownerId: String): Flow<List<ConversationEntity>> =
        conversationDao.observeConversations(ownerId)

    fun observeMessages(conversationId: String): Flow<List<MessageEntity>> =
        messageDao.observeMessages(conversationId)

    suspend fun getMessagesOnce(conversationId: String): List<MessageEntity> =
        messageDao.getMessagesOnce(conversationId)

    suspend fun syncFromCloudIfSignedIn() {
        val uid = firestoreRepository.currentUidOrNull() ?: return
        try {
            // Pulls latest remote profile silently handled via observers
            Log.d(TAG, "Cloud sync enabled for authenticated user")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Sync skipped: ${e.message}")
        }
    }

    suspend fun createOrUpdateConversation(
        existingId: String?,
        ownerId: String,
        title: String,
        modelId: String,
        mode: String,
        pinned: Boolean = false,
        messageCount: Int,
        lastPreview: String
    ): ConversationEntity {
        val now = System.currentTimeMillis()
        val id = existingId ?: "conv_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val existing = existingId?.let { conversationDao.getById(it) }
        val entity = ConversationEntity(
            id = id,
            ownerId = ownerId,
            title = title.take(120).ifBlank { "Percakapan Baru" },
            modelId = modelId,
            mode = mode,
            pinned = existing?.pinned ?: pinned,
            messageCount = messageCount,
            lastPreview = lastPreview.take(240),
            createdAtMillis = existing?.createdAtMillis ?: now,
            updatedAtMillis = now
        )
        conversationDao.upsert(entity)
        if (ownerId != GUEST_OWNER_ID && firestoreRepository.currentUidOrNull() == ownerId) {
            firestoreRepository.upsertConversation(
                conversationId = id,
                title = entity.title,
                modelId = entity.modelId,
                mode = entity.mode,
                pinned = entity.pinned,
                messageCount = entity.messageCount.toLong(),
                lastPreview = entity.lastPreview,
                isNew = existing == null
            )
        }
        return entity
    }

    suspend fun saveMessage(
        ownerId: String,
        conversationId: String,
        role: String,
        content: String,
        modelId: String,
        hasAttachment: Boolean = false
    ): MessageEntity {
        val id = "msg_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val entity = MessageEntity(
            id = id,
            conversationId = conversationId,
            ownerId = ownerId,
            role = role,
            content = content,
            modelId = modelId,
            hasAttachment = hasAttachment,
            createdAtMillis = System.currentTimeMillis()
        )
        messageDao.upsert(entity)
        if (ownerId != GUEST_OWNER_ID && firestoreRepository.currentUidOrNull() == ownerId) {
            firestoreRepository.addMessage(
                conversationId = conversationId,
                messageId = id,
                role = role,
                content = content,
                modelId = modelId,
                hasAttachment = hasAttachment
            )
            if (role == "user") firestoreRepository.incrementUsage(messagesDelta = 1L)
        }
        return entity
    }

    suspend fun editMessage(ownerId: String, conversationId: String, messageId: String, newContent: String) {
        messageDao.updateContent(messageId, newContent)
        if (ownerId != GUEST_OWNER_ID && firestoreRepository.currentUidOrNull() == ownerId) {
            firestoreRepository.updateMessageContent(conversationId, messageId, newContent)
        }
    }

    suspend fun deleteMessage(ownerId: String, conversationId: String, messageId: String) {
        messageDao.deleteById(messageId)
        if (ownerId != GUEST_OWNER_ID && firestoreRepository.currentUidOrNull() == ownerId) {
            firestoreRepository.deleteMessage(conversationId, messageId)
        }
    }

    suspend fun renameConversation(ownerId: String, id: String, newTitle: String) {
        val trimmed = newTitle.trim().take(120).ifBlank { return }
        val existing = conversationDao.getById(id) ?: return
        val now = System.currentTimeMillis()
        conversationDao.rename(id, trimmed, now)
        if (ownerId != GUEST_OWNER_ID && firestoreRepository.currentUidOrNull() == ownerId) {
            firestoreRepository.upsertConversation(
                id, trimmed, existing.modelId, existing.mode, existing.pinned,
                existing.messageCount.toLong(), existing.lastPreview, isNew = false
            )
        }
    }

    suspend fun togglePinned(ownerId: String, id: String, pinned: Boolean) {
        val existing = conversationDao.getById(id) ?: return
        val now = System.currentTimeMillis()
        conversationDao.setPinned(id, pinned, now)
        if (ownerId != GUEST_OWNER_ID && firestoreRepository.currentUidOrNull() == ownerId) {
            firestoreRepository.upsertConversation(
                id, existing.title, existing.modelId, existing.mode, pinned,
                existing.messageCount.toLong(), existing.lastPreview, isNew = false
            )
        }
    }

    suspend fun deleteConversation(ownerId: String, id: String) {
        messageDao.deleteForConversation(id)
        conversationDao.deleteById(id)
        if (ownerId != GUEST_OWNER_ID && firestoreRepository.currentUidOrNull() == ownerId) {
            firestoreRepository.deleteConversation(id)
        }
    }

    suspend fun clearAllHistory(ownerId: String, list: List<ConversationEntity>) {
        messageDao.deleteAllForOwner(ownerId)
        conversationDao.deleteAllForOwner(ownerId)
        if (ownerId != GUEST_OWNER_ID && firestoreRepository.currentUidOrNull() == ownerId) {
            list.forEach { firestoreRepository.deleteConversation(it.id) }
        }
    }

    suspend fun checkAndConsumeGuestQuota(ownerId: String): Boolean {
        if (ownerId != GUEST_OWNER_ID) return true
        return prefs.consumeGuestMessage()
    }
}

class StudyRepository(
    private val studyDao: StudyDao,
    private val firestoreRepository: FirestoreRepository
) {
    fun observeStudyItems(ownerId: String): Flow<List<StudyItemEntity>> =
        studyDao.observeStudyItems(ownerId)

    suspend fun saveStudyItem(
        ownerId: String,
        itemType: String,
        subject: String,
        title: String,
        frontText: String,
        backText: String = "",
        score: Int = 0,
        mastered: Boolean = false
    ): StudyItemEntity {
        val now = System.currentTimeMillis()
        val id = "st_${UUID.randomUUID().toString().replace("-", "").take(20)}"
        val entity = StudyItemEntity(
            id = id,
            ownerId = ownerId,
            itemType = itemType,
            subject = subject.take(50).ifBlank { "Umum" },
            title = title.take(140).ifBlank { "Catatan" },
            frontText = frontText.take(4000).ifBlank { "-" },
            backText = backText.take(8000),
            score = score.coerceIn(0, 100),
            mastered = mastered,
            createdAtMillis = now,
            updatedAtMillis = now
        )
        studyDao.upsert(entity)
        if (ownerId != ChatRepository.GUEST_OWNER_ID && firestoreRepository.currentUidOrNull() == ownerId) {
            firestoreRepository.addStudyItem(
                itemId = id,
                itemType = entity.itemType,
                subject = entity.subject,
                title = entity.title,
                frontText = entity.frontText,
                backText = entity.backText.takeIf { it.isNotBlank() },
                score = if (itemType == "QUIZ_RESULT") entity.score.toLong() else null,
                mastered = mastered
            )
            firestoreRepository.incrementUsage(studyDelta = 1L)
        }
        return entity
    }

    suspend fun toggleMastered(ownerId: String, id: String, mastered: Boolean) {
        studyDao.setMastered(id, mastered, System.currentTimeMillis())
        if (ownerId != ChatRepository.GUEST_OWNER_ID && firestoreRepository.currentUidOrNull() == ownerId) {
            firestoreRepository.updateStudyMastered(id, mastered)
        }
    }

    suspend fun deleteItem(ownerId: String, id: String) {
        studyDao.deleteById(id)
        if (ownerId != ChatRepository.GUEST_OWNER_ID && firestoreRepository.currentUidOrNull() == ownerId) {
            firestoreRepository.deleteStudyItem(id)
        }
    }
}
