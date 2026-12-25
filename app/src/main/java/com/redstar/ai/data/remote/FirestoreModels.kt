package com.redstar.ai.data.remote

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfileDoc(
    val userId: String = "",
    val displayName: String = "Pengguna RedStar",
    val email: String? = null,
    val photoUrl: String? = null,
    val preferredModel: String = "gemini-4-hydrogen",
    val messagesUsed: Long = 0L,
    val studySessions: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ConversationDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "Percakapan Baru",
    val modelId: String = "gemini-4-hydrogen",
    val mode: String = "CHAT",
    val pinned: Boolean = false,
    val messageCount: Long = 0L,
    val lastPreview: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessageDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val conversationId: String = "",
    val role: String = "user",
    val content: String = "",
    val modelId: String? = null,
    val hasAttachment: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class StudyItemDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val itemType: String = "NOTE",
    val subject: String = "Umum",
    val title: String = "",
    val frontText: String = "",
    val backText: String? = null,
    val score: Long? = null,
    val mastered: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
