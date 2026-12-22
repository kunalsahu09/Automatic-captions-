package com.example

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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.firebase.configureAppCheck
import com.example.ui.screens.EditorScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.state.StudioScreen
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.SubSparkTheme
import com.example.ui.viewmodel.StudioViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Configure Firebase App Check with launch intent before UI or ViewModel creation.
        configureAppCheck(this, intent)

        enableEdgeToEdge()

        setContent {
            SubSparkTheme {
                val viewModel: StudioViewModel = viewModel()
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                val snackbarHostState = remember { SnackbarHostState() }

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

                Scaffold(
                    containerColor = StudioObsidian,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                    modifier = Modifier.fillMaxSize()
                ) { innerPadding ->
                    AnimatedContent(
                        targetState = uiState.screen,
                        transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(150)) },
                        label = "studio_screen_transition",
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) { screen ->
                        when (screen) {
                            StudioScreen.HOME -> HomeScreen(
                                selectedLanguage = uiState.selectedLanguage,
                                selectedTemplateId = uiState.style.templateId,
                                recentProjects = uiState.recentProjects,
                                transcriptionState = uiState.transcriptionState,
                                onSelectLanguage = viewModel::selectLanguage,
                                onSelectTemplate = viewModel::applyTemplate,
                                onImportVideoClick = {
                                    videoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                                    )
                                },
                                onOpenProject = viewModel::openProject,
                                onDeleteProject = viewModel::deleteProject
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
            }
        }
    }
}
