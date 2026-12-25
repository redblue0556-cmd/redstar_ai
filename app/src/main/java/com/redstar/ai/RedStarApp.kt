package com.redstar.ai

import android.app.Application
import com.redstar.ai.ai.RedStarAiEngine
import com.redstar.ai.data.local.PreferencesManager
import com.redstar.ai.data.local.RedStarDatabase
import com.redstar.ai.data.remote.FirestoreRepository
import com.redstar.ai.data.repository.ChatRepository
import com.redstar.ai.data.repository.StudyRepository
import com.redstar.ai.voice.VoiceAssistantManager

/**
 * Manual Dependency Injection container for RedStar AI.
 * NOTE: Firebase App Check is intentionally NOT initialized here; it runs inside MainActivity.onCreate(intent).
 */
class AppContainer(app: Application) {
    val database: RedStarDatabase by lazy { RedStarDatabase.getInstance(app) }
    val preferences: PreferencesManager by lazy { PreferencesManager(app) }
    val aiEngine: RedStarAiEngine by lazy { RedStarAiEngine() }
    val firestoreRepository: FirestoreRepository by lazy { FirestoreRepository(app) }
    val chatRepository: ChatRepository by lazy {
        ChatRepository(
            conversationDao = database.conversationDao(),
            messageDao = database.messageDao(),
            firestoreRepository = firestoreRepository,
            prefs = preferences
        )
    }
    val studyRepository: StudyRepository by lazy {
        StudyRepository(
            studyDao = database.studyDao(),
            firestoreRepository = firestoreRepository
        )
    }
    val voiceManager: VoiceAssistantManager by lazy { VoiceAssistantManager(app) }
}

class RedStarApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
