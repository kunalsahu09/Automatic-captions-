package com.example.ui.state

import android.net.Uri
import com.example.data.CaptionLanguage
import com.example.data.CaptionSegment
import com.example.data.CaptionStyle
import com.example.data.CaptionTemplates
import com.example.data.ExportResolution
import com.example.data.SavedProjectSummary
import com.example.data.VideoMetadata

enum class StudioScreen {
    HOME,
    EDITOR
}

enum class EditorTab(val label: String) {
    CAPTIONS("Captions"),
    TEMPLATES("Templates"),
    STYLE("Style"),
    TIMELINE("Timeline")
}

sealed interface TranscriptionState {
    data object Idle : TranscriptionState
    data class Processing(val statusMessage: String) : TranscriptionState
    data class Success(val detectedLanguage: String, val segmentCount: Int) : TranscriptionState
    data class Error(val message: String) : TranscriptionState
}

sealed interface ExportState {
    data object Idle : ExportState
    data class Exporting(val progress: Float, val resolution: ExportResolution) : ExportState
    data class Ready(
        val shareUri: Uri,
        val cachePath: String,
        val galleryUri: Uri?,
        val resolution: ExportResolution,
        val savedToGallery: Boolean
    ) : ExportState
    data class Error(val message: String) : ExportState
}

data class StudioUiState(
    val screen: StudioScreen = StudioScreen.HOME,
    val activeTab: EditorTab = EditorTab.CAPTIONS,
    val projectId: String? = null,
    val videoMetadata: VideoMetadata? = null,
    val selectedLanguage: CaptionLanguage = CaptionLanguage.HINGLISH,
    val segments: List<CaptionSegment> = emptyList(),
    val selectedSegmentId: String? = null,
    val style: CaptionStyle = CaptionTemplates.defaultTemplate.style,
    val waveform: List<Float> = emptyList(),
    val playbackPositionMs: Long = 0L,
    val isPlaying: Boolean = false,
    val transcriptionState: TranscriptionState = TranscriptionState.Idle,
    val exportResolution: ExportResolution = ExportResolution.FHD_1080,
    val exportState: ExportState = ExportState.Idle,
    val showExportSheet: Boolean = false,
    val recentProjects: List<SavedProjectSummary> = emptyList(),
    val userDisplayName: String? = null,
    val cloudErrorMessage: String? = null,
    val userMessage: String? = null
)
