package com.example

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.CloudProjectRepository
import com.example.firebase.configureAppCheck
import com.example.firebase.signOut
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.EditorScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.state.StudioScreen
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.SubSparkTheme
import com.example.ui.viewmodel.StudioViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before UI or ViewModel creation.
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        setContent {
            SubSparkTheme {
                AppContent()
            }
        }
    }
}

@Composable
private fun AppContent() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val snackbarHostState = remember { SnackbarHostState() }

    Scaffold(
        containerColor = StudioObsidian,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        modifier = Modifier.fillMaxSize()
    ) { innerPadding ->
        if (currentUser == null) {
            AuthScreen(
                onAuthSuccess = { currentUser = Firebase.auth.currentUser },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            )
        } else {
            val user = currentUser!!
            val uid = user.uid
            key(uid) {
                AuthenticatedStudioHost(
                    userId = uid,
                    userDisplayName = user.displayName,
                    snackbarHostState = snackbarHostState,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                )
            }
        }
    }
}

@Composable
private fun AuthenticatedStudioHost(
    userId: String,
    userDisplayName: String?,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val application = context.applicationContext as Application
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: StudioViewModel = viewModel(
        key = userId,
        factory = viewModelFactory {
            initializer {
                StudioViewModel(
                    application = application,
                    cloudRepository = CloudProjectRepository(application),
                    userDisplayName = userDisplayName
                )
            }
        }
    )

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.importVideo(uri)
        }
    }

    LaunchedEffect(uiState.userMessage) {
        val message = uiState.userMessage
        if (!message.isNullOrBlank()) {
            snackbarHostState.showSnackbar(message)
            viewModel.consumeMessage()
        }
    }

    AnimatedContent(
        targetState = uiState.screen,
        transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(150)) },
        label = "studio_screen_transition",
        modifier = modifier
    ) { screen ->
        when (screen) {
            StudioScreen.HOME -> HomeScreen(
                selectedLanguage = uiState.selectedLanguage,
                selectedTemplateId = uiState.style.templateId,
                recentProjects = uiState.recentProjects,
                transcriptionState = uiState.transcriptionState,
                userDisplayName = uiState.userDisplayName,
                cloudErrorMessage = uiState.cloudErrorMessage,
                onSelectLanguage = viewModel::selectLanguage,
                onSelectTemplate = viewModel::applyTemplate,
                onImportVideoClick = {
                    videoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                    )
                },
                onOpenProject = viewModel::openProject,
                onDeleteProject = viewModel::deleteProject,
                onSignOutClick = {
                    viewModel.prepareForSignOut()
                    signOut(credentialManager = credentialManager, scope = scope)
                }
            )

            StudioScreen.EDITOR -> EditorScreen(
                uiState = uiState,
                onBack = viewModel::navigateHome,
                onSelectTab = viewModel::selectTab,
                onSelectLanguage = viewModel::selectLanguage,
                onGenerateCaptions = viewModel::generateCaptions,
                onPositionChanged = viewModel::updatePlaybackPosition,
                onPlayingChanged = viewModel::setPlaying,
                onSelectSegment = viewModel::selectSegment,
                onUpdateSegmentText = viewModel::updateSegmentText,
                onUpdateSegmentTiming = viewModel::updateSegmentTiming,
                onSplitSegment = viewModel::splitSegment,
                onMergeNext = viewModel::mergeWithNext,
                onDeleteSegment = viewModel::deleteSegment,
                onAddCaption = viewModel::addCaptionAtPlayhead,
                onApplyTemplate = viewModel::applyTemplate,
                onUpdateStyle = viewModel::updateStyle,
                onOpenExport = viewModel::openExportSheet,
                onCloseExport = viewModel::closeExportSheet,
                onSelectExportResolution = viewModel::setExportResolution,
                onStartExport = viewModel::startExport,
                onCancelExport = viewModel::cancelExport,
                onSaveToGallery = viewModel::saveExportToGallery,
                onResetExport = viewModel::resetExportState
            )
        }
    }
}
