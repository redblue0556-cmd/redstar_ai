package com.redstar.ai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.redstar.ai.core.ui.theme.RedStarTheme
import com.redstar.ai.core.util.configureAppCheck
import com.redstar.ai.data.repository.ChatRepository
import com.redstar.ai.domain.model.UserSettings
import com.redstar.ai.feature.auth.AuthScreen
import com.redstar.ai.navigation.RedStarShell

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: MUST configure Firebase App Check with launch intent before setContent/ViewModels
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        val container = (application as RedStarApp).container

        setContent {
            val settings by container.preferences.settingsFlow
                .collectAsStateWithLifecycle(initialValue = UserSettings())

            var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
            var guestMode by remember { mutableStateOf(false) }

            DisposableEffect(Unit) {
                val listener = FirebaseAuth.AuthStateListener { auth ->
                    currentUser = auth.currentUser
                    if (auth.currentUser != null) guestMode = false
                }
                Firebase.auth.addAuthStateListener(listener)
                onDispose { Firebase.auth.removeAuthStateListener(listener) }
            }

            LaunchedEffect(currentUser?.uid) {
                val u = currentUser ?: return@LaunchedEffect
                container.firestoreRepository.ensureUserProfile(
                    displayName = u.displayName ?: "Pengguna RedStar",
                    email = u.email,
                    photoUrl = u.photoUrl?.toString(),
                    preferredModel = settings.preferredModelId
                )
            }

            RedStarTheme(
                darkTheme = settings.darkTheme,
                fontScale = settings.fontScale
            ) {
                val user = currentUser
                when {
                    user != null -> {
                        key(user.uid) {
                            RedStarShell(
                                ownerId = user.uid,
                                displayName = user.displayName ?: "Pengguna RedStar",
                                email = user.email,
                                photoUrl = user.photoUrl?.toString(),
                                isGuest = false,
                                container = container,
                                settings = settings,
                                onRequestAuthSwitch = {
                                    currentUser = null
                                    guestMode = false
                                }
                            )
                        }
                    }
                    guestMode -> {
                        key(ChatRepository.GUEST_OWNER_ID) {
                            RedStarShell(
                                ownerId = ChatRepository.GUEST_OWNER_ID,
                                displayName = "Tamu RedStar",
                                email = null,
                                photoUrl = null,
                                isGuest = true,
                                container = container,
                                settings = settings,
                                onRequestAuthSwitch = { guestMode = false }
                            )
                        }
                    }
                    else -> {
                        AuthScreen(
                            onGoogleAuthSuccess = {
                                currentUser = Firebase.auth.currentUser
                                guestMode = false
                            },
                            onContinueGuest = { guestMode = true }
                        )
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        if (isFinishing) {
            (application as RedStarApp).container.voiceManager.release()
        }
        super.onDestroy()
    }
}
