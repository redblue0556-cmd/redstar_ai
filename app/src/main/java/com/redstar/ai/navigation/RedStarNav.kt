package com.redstar.ai.navigation

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.redstar.ai.AppContainer
import com.redstar.ai.core.ui.theme.CrimsonRed
import com.redstar.ai.core.ui.theme.DeepWine
import com.redstar.ai.data.remote.AuthManager
import com.redstar.ai.domain.model.AssistantMode
import com.redstar.ai.domain.model.UserSettings
import com.redstar.ai.feature.chat.ChatScreen
import com.redstar.ai.feature.chat.ChatViewModel
import com.redstar.ai.feature.dashboard.DashboardScreen
import com.redstar.ai.feature.documents.DocumentScreen
import com.redstar.ai.feature.history.HistoryScreen
import com.redstar.ai.feature.model3d.Model3DScreen
import com.redstar.ai.feature.profile.ProfileScreen
import com.redstar.ai.feature.research.ResearchScreen
import com.redstar.ai.feature.settings.SettingsScreen
import com.redstar.ai.feature.study.StudyCenterScreen
import com.redstar.ai.feature.tools.ToolsScreen
import com.redstar.ai.feature.vision.VisionScreen
import com.redstar.ai.feature.voice.VoiceScreen
import com.redstar.ai.floating.FloatingOverlayService
import kotlinx.coroutines.launch

private enum class MainTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
) {
    HOME("Home", Icons.Rounded.Home, Icons.Outlined.Home),
    CHAT("Chat", Icons.Rounded.ChatBubble, Icons.Outlined.ChatBubbleOutline),
    HISTORY("History", Icons.Rounded.History, Icons.Outlined.History),
    TOOLS("Tools", Icons.Rounded.Build, Icons.Outlined.Build),
    PROFILE("Profile", Icons.Rounded.Person, Icons.Outlined.PersonOutline)
}

private enum class OverlayRoute { NONE, STUDY, VISION, DOCUMENT, VOICE, RESEARCH, MODEL3D, SETTINGS }

@Composable
fun RedStarShell(
    ownerId: String,
    displayName: String,
    email: String?,
    photoUrl: String?,
    isGuest: Boolean,
    container: AppContainer,
    settings: UserSettings,
    onRequestAuthSwitch: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    var currentTab by remember { mutableStateOf(MainTab.HOME) }
    var subRoute by remember { mutableStateOf(OverlayRoute.NONE) }
    var initial3DPrompt by remember { mutableStateOf<String?>(null) }

    val chatViewModel: ChatViewModel = viewModel(
        key = "chat_$ownerId",
        factory = viewModelFactory {
            initializer {
                ChatViewModel(
                    ownerId = ownerId,
                    aiEngine = container.aiEngine,
                    chatRepository = container.chatRepository,
                    preferences = container.preferences
                )
            }
        }
    )

    val conversations by remember(ownerId) {
        container.chatRepository.observeConversations(ownerId)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    val studyItems by remember(ownerId) {
        container.studyRepository.observeStudyItems(ownerId)
    }.collectAsStateWithLifecycle(initialValue = emptyList())

    val openFeature: (String) -> Unit = { id ->
        when (id) {
            "chat" -> {
                chatViewModel.startNewConversation(AssistantMode.CHAT)
                subRoute = OverlayRoute.NONE
                currentTab = MainTab.CHAT
            }
            "vision", "image" -> subRoute = OverlayRoute.VISION
            "study" -> subRoute = OverlayRoute.STUDY
            "document" -> subRoute = OverlayRoute.DOCUMENT
            "voice" -> subRoute = OverlayRoute.VOICE
            "research" -> subRoute = OverlayRoute.RESEARCH
            "model3d" -> {
                initial3DPrompt = null
                subRoute = OverlayRoute.MODEL3D
            }
            "coding" -> {
                chatViewModel.startNewConversation(AssistantMode.CODING)
                subRoute = OverlayRoute.NONE
                currentTab = MainTab.CHAT
            }
            "writing" -> {
                chatViewModel.startNewConversation(AssistantMode.WRITING)
                subRoute = OverlayRoute.NONE
                currentTab = MainTab.CHAT
            }
            "floating" -> {
                if (!FloatingOverlayService.start(context)) {
                    Toast.makeText(context, "Izinkan overlay untuk mengaktifkan Floating Assistant.", Toast.LENGTH_LONG).show()
                    context.startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:${context.packageName}")
                        )
                    )
                } else {
                    Toast.makeText(context, "Floating Assistant aktif!", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    if (subRoute != OverlayRoute.NONE) {
        BackHandler { subRoute = OverlayRoute.NONE }
    } else if (currentTab != MainTab.HOME) {
        BackHandler { currentTab = MainTab.HOME }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        bottomBar = {
            if (subRoute == OverlayRoute.NONE) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    MainTab.entries.forEach { tab ->
                        val selected = currentTab == tab
                        NavigationBarItem(
                            selected = selected,
                            onClick = { currentTab = tab },
                            icon = {
                                Icon(
                                    if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.label
                                )
                            },
                            label = { Text(tab.label, maxLines = 1) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = CrimsonRed,
                                selectedTextColor = CrimsonRed,
                                indicatorColor = DeepWine
                            ),
                            modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (subRoute) {
                OverlayRoute.STUDY -> StudyCenterScreen(
                    ownerId = ownerId,
                    aiEngine = container.aiEngine,
                    studyRepository = container.studyRepository,
                    onBack = { subRoute = OverlayRoute.NONE }
                )
                OverlayRoute.VISION -> VisionScreen(
                    aiEngine = container.aiEngine,
                    activeModelId = settings.preferredModelId,
                    onBack = { subRoute = OverlayRoute.NONE }
                )
                OverlayRoute.DOCUMENT -> DocumentScreen(
                    aiEngine = container.aiEngine,
                    activeModelId = settings.preferredModelId,
                    onBack = { subRoute = OverlayRoute.NONE }
                )
                OverlayRoute.VOICE -> VoiceScreen(
                    voiceManager = container.voiceManager,
                    aiEngine = container.aiEngine,
                    activeModelId = settings.preferredModelId,
                    initialLangTag = settings.voiceLanguage,
                    onLanguageSelected = { tag -> scope.launch { container.preferences.setVoiceLanguage(tag) } },
                    onBack = { subRoute = OverlayRoute.NONE }
                )
                OverlayRoute.RESEARCH -> ResearchScreen(
                    aiEngine = container.aiEngine,
                    activeModelId = settings.preferredModelId,
                    onBack = { subRoute = OverlayRoute.NONE }
                )
                OverlayRoute.MODEL3D -> Model3DScreen(
                    aiEngine = container.aiEngine,
                    initialPrompt = initial3DPrompt,
                    onBack = { subRoute = OverlayRoute.NONE }
                )
                OverlayRoute.SETTINGS -> SettingsScreen(
                    settings = settings,
                    preferences = container.preferences,
                    onBack = { subRoute = OverlayRoute.NONE }
                )
                OverlayRoute.NONE -> when (currentTab) {
                    MainTab.HOME -> DashboardScreen(
                        userName = displayName,
                        photoUrl = photoUrl,
                        isGuest = isGuest,
                        activeModelId = settings.preferredModelId,
                        onOpenChat = { mode, prompt ->
                            chatViewModel.startNewConversation(mode)
                            currentTab = MainTab.CHAT
                            if (!prompt.isNullOrBlank()) chatViewModel.sendMessage(prompt)
                        },
                        onOpenFeature = openFeature,
                        onOpenProfile = { currentTab = MainTab.PROFILE }
                    )
                    MainTab.CHAT -> ChatScreen(
                        viewModel = chatViewModel,
                        voiceManager = container.voiceManager,
                        voiceLanguage = settings.voiceLanguage,
                        onOpen3DStudio = { seed ->
                            initial3DPrompt = seed
                            subRoute = OverlayRoute.MODEL3D
                        }
                    )
                    MainTab.HISTORY -> HistoryScreen(
                        ownerId = ownerId,
                        chatRepository = container.chatRepository,
                        onContinueConversation = { conv ->
                            val mode = AssistantMode.entries.firstOrNull { it.id == conv.mode } ?: AssistantMode.CHAT
                            chatViewModel.openConversation(conv.id, conv.title, mode, conv.modelId)
                            currentTab = MainTab.CHAT
                        }
                    )
                    MainTab.TOOLS -> ToolsScreen(onOpenFeature = openFeature)
                    MainTab.PROFILE -> ProfileScreen(
                        displayName = displayName,
                        email = email,
                        photoUrl = photoUrl,
                        isGuest = isGuest,
                        conversationCount = conversations.size,
                        studyItemCount = studyItems.size,
                        guestMessagesToday = settings.guestMessagesToday,
                        onOpenSettings = { subRoute = OverlayRoute.SETTINGS },
                        onSignOutOrSwitch = {
                            if (isGuest) {
                                onRequestAuthSwitch()
                            } else {
                                AuthManager.signOut(credentialManager, scope) {
                                    onRequestAuthSwitch()
                                }
                            }
                        }
                    )
                }
            }
        }
    }
}
