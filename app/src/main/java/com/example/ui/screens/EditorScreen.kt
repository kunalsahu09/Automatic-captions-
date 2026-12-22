package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material.icons.rounded.Subtitles
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.CaptionLanguage
import com.example.data.CaptionStyle
import com.example.data.CaptionTemplate
import com.example.data.ExportResolution
import com.example.ui.components.CaptionTimelinePanel
import com.example.ui.components.CaptionsListPanel
import com.example.ui.components.ExportSheet
import com.example.ui.components.StyleCustomizerPanel
import com.example.ui.components.TemplatesPanel
import com.example.ui.components.VideoPreviewPanel
import com.example.ui.state.EditorTab
import com.example.ui.state.StudioUiState
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioSurface
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun EditorScreen(
    uiState: StudioUiState,
    onBack: () -> Unit,
    onSelectTab: (EditorTab) -> Unit,
    onSelectLanguage: (CaptionLanguage) -> Unit,
    onGenerateCaptions: () -> Unit,
    onPositionChanged: (Long) -> Unit,
    onPlayingChanged: (Boolean) -> Unit,
    onSelectSegment: (String?) -> Unit,
    onUpdateSegmentText: (String, String) -> Unit,
    onUpdateSegmentTiming: (String, Long, Long) -> Unit,
    onSplitSegment: (String) -> Unit,
    onMergeNext: (String) -> Unit,
    onDeleteSegment: (String) -> Unit,
    onAddCaption: () -> Unit,
    onApplyTemplate: (CaptionTemplate) -> Unit,
    onUpdateStyle: ((CaptionStyle) -> CaptionStyle) -> Unit,
    onOpenExport: () -> Unit,
    onCloseExport: () -> Unit,
    onSelectExportResolution: (ExportResolution) -> Unit,
    onStartExport: () -> Unit,
    onCancelExport: () -> Unit,
    onSaveToGallery: () -> Unit,
    onResetExport: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val metadata = uiState.videoMetadata ?: return
    var seekRequestMs by remember { mutableStateOf<Long?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(StudioObsidian)
    ) {
        // Studio top bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(StudioSurface)
                .border(width = 1.dp, color = StudioBorder.copy(alpha = 0.5f))
                .padding(horizontal = 6.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("editor_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = TextPrimary
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = metadata.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${metadata.displayWidth}×${metadata.displayHeight} • ${uiState.selectedLanguage.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }

            Box(
                modifier = Modifier
                    .height(42.dp)
                    .padding(end = 6.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Brush.linearGradient(listOf(ElectricViolet, ElectricBlue)))
                    .clickable(onClick = onOpenExport)
                    .padding(horizontal = 14.dp)
                    .testTag("open_export_button"),
                contentAlignment = Alignment.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = stringResource(R.string.cd_export_video),
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Export",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White
                    )
                }
            }
        }

        // Responsive workspace: side-by-side on tablets/landscape, stacked on compact phones
        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val isWide = maxWidth >= 700.dp

            if (isWide) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    VideoPreviewPanel(
                        metadata = metadata,
                        segments = uiState.segments,
                        style = uiState.style,
                        playbackPositionMs = uiState.playbackPositionMs,
                        isPlaying = uiState.isPlaying,
                        seekRequestMs = seekRequestMs,
                        onSeekHandled = { seekRequestMs = null },
                        onPositionChanged = onPositionChanged,
                        onPlayingChanged = onPlayingChanged,
                        modifier = Modifier
                            .weight(0.48f)
                            .fillMaxHeight()
                    )

                    EditorToolDock(
                        uiState = uiState,
                        onSelectTab = onSelectTab,
                        onSelectLanguage = onSelectLanguage,
                        onGenerateCaptions = onGenerateCaptions,
                        onSelectAndSeek = { id, startMs ->
                            onSelectSegment(id)
                            seekRequestMs = startMs
                        },
                        onSeek = { seekRequestMs = it },
                        onUpdateSegmentText = onUpdateSegmentText,
                        onUpdateSegmentTiming = onUpdateSegmentTiming,
                        onSplitSegment = onSplitSegment,
                        onMergeNext = onMergeNext,
                        onDeleteSegment = onDeleteSegment,
                        onAddCaption = onAddCaption,
                        onApplyTemplate = onApplyTemplate,
                        onUpdateStyle = onUpdateStyle,
                        modifier = Modifier
                            .weight(0.52f)
                            .fillMaxHeight()
                    )
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    VideoPreviewPanel(
                        metadata = metadata,
                        segments = uiState.segments,
                        style = uiState.style,
                        playbackPositionMs = uiState.playbackPositionMs,
                        isPlaying = uiState.isPlaying,
                        seekRequestMs = seekRequestMs,
                        onSeekHandled = { seekRequestMs = null },
                        onPositionChanged = onPositionChanged,
                        onPlayingChanged = onPlayingChanged,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(0.46f)
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                    )

                    EditorToolDock(
                        uiState = uiState,
                        onSelectTab = onSelectTab,
                        onSelectLanguage = onSelectLanguage,
                        onGenerateCaptions = onGenerateCaptions,
                        onSelectAndSeek = { id, startMs ->
                            onSelectSegment(id)
                            seekRequestMs = startMs
                        },
                        onSeek = { seekRequestMs = it },
                        onUpdateSegmentText = onUpdateSegmentText,
                        onUpdateSegmentTiming = onUpdateSegmentTiming,
                        onSplitSegment = onSplitSegment,
                        onMergeNext = onMergeNext,
                        onDeleteSegment = onDeleteSegment,
                        onAddCaption = onAddCaption,
                        onApplyTemplate = onApplyTemplate,
                        onUpdateStyle = onUpdateStyle,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(0.54f)
                    )
                }
            }
        }
    }

    if (uiState.showExportSheet) {
        ExportSheet(
            resolution = uiState.exportResolution,
            captionCount = uiState.segments.size,
            exportState = uiState.exportState,
            onSelectResolution = onSelectExportResolution,
            onStartExport = onStartExport,
            onCancelExport = onCancelExport,
            onSaveToGallery = onSaveToGallery,
            onResetAndClose = {
                onResetExport()
                onCloseExport()
            },
            onDismiss = onCloseExport
        )
    }
}

@Composable
private fun EditorToolDock(
    uiState: StudioUiState,
    onSelectTab: (EditorTab) -> Unit,
    onSelectLanguage: (CaptionLanguage) -> Unit,
    onGenerateCaptions: () -> Unit,
    onSelectAndSeek: (String, Long) -> Unit,
    onSeek: (Long) -> Unit,
    onUpdateSegmentText: (String, String) -> Unit,
    onUpdateSegmentTiming: (String, Long, Long) -> Unit,
    onSplitSegment: (String) -> Unit,
    onMergeNext: (String) -> Unit,
    onDeleteSegment: (String) -> Unit,
    onAddCaption: () -> Unit,
    onApplyTemplate: (CaptionTemplate) -> Unit,
    onUpdateStyle: ((CaptionStyle) -> CaptionStyle) -> Unit,
    modifier: Modifier = Modifier
) {
    val metadata = uiState.videoMetadata ?: return

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
            .background(StudioSurface)
            .border(1.dp, StudioBorder, RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
    ) {
        // Editor tab bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            EditorTab.entries.forEach { tab ->
                val active = uiState.activeTab == tab
                val icon = when (tab) {
                    EditorTab.CAPTIONS -> Icons.Rounded.Subtitles
                    EditorTab.TEMPLATES -> Icons.Rounded.Style
                    EditorTab.STYLE -> Icons.Rounded.Tune
                    EditorTab.TIMELINE -> Icons.Rounded.Timeline
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (active) Brush.linearGradient(
                                listOf(ElectricViolet.copy(alpha = 0.28f), ElectricBlue.copy(alpha = 0.24f))
                            )
                            else Brush.linearGradient(listOf(StudioSurfaceElevated, StudioSurfaceElevated))
                        )
                        .border(
                            1.dp,
                            if (active) ElectricViolet else Color.Transparent,
                            RoundedCornerShape(12.dp)
                        )
                        .clickable { onSelectTab(tab) }
                        .testTag("editor_tab_${tab.name.lowercase()}"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (active) Color.White else TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (active) Color.White else TextSecondary,
                        maxLines = 1
                    )
                }
            }
        }

        // Active panel content
        AnimatedContent(
            targetState = uiState.activeTab,
            transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(100)) },
            label = "editor_panel_switch",
            modifier = Modifier.weight(1f).fillMaxWidth()
        ) { tab ->
            when (tab) {
                EditorTab.CAPTIONS -> CaptionsListPanel(
                    segments = uiState.segments,
                    selectedSegmentId = uiState.selectedSegmentId,
                    playbackPositionMs = uiState.playbackPositionMs,
                    selectedLanguage = uiState.selectedLanguage,
                    transcriptionState = uiState.transcriptionState,
                    onSelectLanguage = onSelectLanguage,
                    onGenerateCaptions = onGenerateCaptions,
                    onSelectAndSeek = { seg -> onSelectAndSeek(seg.id, seg.startMs) },
                    onUpdateText = onUpdateSegmentText,
                    onSplit = onSplitSegment,
                    onMergeNext = onMergeNext,
                    onDelete = onDeleteSegment,
                    onAddAtPlayhead = onAddCaption
                )

                EditorTab.TEMPLATES -> TemplatesPanel(
                    selectedTemplateId = uiState.style.templateId,
                    onSelectTemplate = onApplyTemplate
                )

                EditorTab.STYLE -> StyleCustomizerPanel(
                    style = uiState.style,
                    onUpdateStyle = onUpdateStyle
                )

                EditorTab.TIMELINE -> CaptionTimelinePanel(
                    durationMs = metadata.durationMs,
                    segments = uiState.segments,
                    selectedSegmentId = uiState.selectedSegmentId,
                    waveform = uiState.waveform,
                    playbackPositionMs = uiState.playbackPositionMs,
                    onSelectSegment = { id ->
                        val seg = uiState.segments.firstOrNull { it.id == id }
                        if (seg != null) onSelectAndSeek(id, seg.startMs)
                    },
                    onSeek = onSeek,
                    onUpdateTiming = onUpdateSegmentTiming,
                    onSplit = onSplitSegment,
                    onMergeNext = onMergeNext,
                    onDelete = onDeleteSegment,
                    onAddAtPlayhead = onAddCaption
                )
            }
        }
    }
}
