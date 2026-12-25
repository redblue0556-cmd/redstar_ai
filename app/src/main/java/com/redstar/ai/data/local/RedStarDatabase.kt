package com.redstar.ai.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey val id: String,
    val ownerId: String,
    val title: String,
    val modelId: String,
    val mode: String,
    val pinned: Boolean,
    val messageCount: Int,
    val lastPreview: String,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
)

@Entity(tableName = "messages")
data class MessageEntity(
    @PrimaryKey val id: String,
    val conversationId: String,
    val ownerId: String,
    val role: String,
    val content: String,
    val modelId: String,
    val hasAttachment: Boolean,
    val createdAtMillis: Long
)

@Entity(tableName = "study_items")
data class StudyItemEntity(
    @PrimaryKey val id: String,
    val ownerId: String,
    val itemType: String, // FLASHCARD, NOTE, QUIZ_RESULT
    val subject: String,
    val title: String,
    val frontText: String,
    val backText: String,
    val score: Int,
    val mastered: Boolean,
    val createdAtMillis: Long,
    val updatedAtMillis: Long
)

@Dao
interface ConversationDao {
    @Query("SELECT * FROM conversations WHERE ownerId = :ownerId ORDER BY pinned DESC, updatedAtMillis DESC")
    fun observeConversations(ownerId: String): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversations WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ConversationEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(conversation: ConversationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(conversations: List<ConversationEntity>)

    @Query("UPDATE conversations SET title = :title, updatedAtMillis = :updatedAt WHERE id = :id")
    suspend fun rename(id: String, title: String, updatedAt: Long)

    @Query("UPDATE conversations SET pinned = :pinned, updatedAtMillis = :updatedAt WHERE id = :id")
    suspend fun setPinned(id: String, pinned: Boolean, updatedAt: Long)

    @Query("DELETE FROM conversations WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM conversations WHERE ownerId = :ownerId")
    suspend fun deleteAllForOwner(ownerId: String)
}

@Dao
interface MessageDao {
    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY createdAtMillis ASC")
    fun observeMessages(conversationId: String): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE conversationId = :conversationId ORDER BY createdAtMillis ASC")
    suspend fun getMessagesOnce(conversationId: String): List<MessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(message: MessageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(messages: List<MessageEntity>)

    @Query("UPDATE messages SET content = :content WHERE id = :id")
    suspend fun updateContent(id: String, content: String)

    @Query("DELETE FROM messages WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM messages WHERE conversationId = :conversationId")
    suspend fun deleteForConversation(conversationId: String)

    @Query("DELETE FROM messages WHERE ownerId = :ownerId")
    suspend fun deleteAllForOwner(ownerId: String)
}

@Dao
interface StudyDao {
    @Query("SELECT * FROM study_items WHERE ownerId = :ownerId ORDER BY updatedAtMillis DESC")
    fun observeStudyItems(ownerId: String): Flow<List<StudyItemEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: StudyItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<StudyItemEntity>)

    @Query("UPDATE study_items SET mastered = :mastered, updatedAtMillis = :updatedAt WHERE id = :id")
    suspend fun setMastered(id: String, mastered: Boolean, updatedAt: Long)

    @Query("DELETE FROM study_items WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Database(
    entities = [ConversationEntity::class, MessageEntity::class, StudyItemEntity::class],
    version = 1,
    exportSchema = false
)
abstract class RedStarDatabase : RoomDatabase() {
    abstract fun conversationDao(): ConversationDao
    abstract fun messageDao(): MessageDao
    abstract fun studyDao(): StudyDao

    companion object {
        @Volatile
        private var instance: RedStarDatabase? = null

        fun getInstance(context: Context): RedStarDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    RedStarDatabase::class.java,
                    "redstar_ai.db"
                ).fallbackToDestructiveMigration(true).build().also { instance = it }
            }
    }
}
