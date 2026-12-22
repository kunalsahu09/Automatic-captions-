package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CallSplit
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Merge
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.CaptionLanguage
import com.example.data.CaptionSegment
import com.example.data.formatTimecode
import com.example.ui.state.TranscriptionState
import com.example.ui.theme.AccentMint
import com.example.ui.theme.AccentRose
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun CaptionsListPanel(
    segments: List<CaptionSegment>,
    selectedSegmentId: String?,
    playbackPositionMs: Long,
    selectedLanguage: CaptionLanguage,
    transcriptionState: TranscriptionState,
    onSelectLanguage: (CaptionLanguage) -> Unit,
    onGenerateCaptions: () -> Unit,
    onSelectAndSeek: (CaptionSegment) -> Unit,
    onUpdateText: (String, String) -> Unit,
    onSplit: (String) -> Unit,
    onMergeNext: (String) -> Unit,
    onDelete: (String) -> Unit,
    onAddAtPlayhead: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        // Language selector + Re-transcribe + Add caption action row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CaptionLanguage.entries.forEach { lang ->
                val active = lang == selectedLanguage
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (active) Brush.linearGradient(listOf(ElectricViolet, ElectricBlue))
                            else Brush.linearGradient(listOf(StudioSurfaceHigh, StudioSurfaceHigh))
                        )
                        .border(
                            1.dp,
                            if (active) Color.Transparent else StudioBorder,
                            RoundedCornerShape(10.dp)
                        )
                        .clickable { onSelectLanguage(lang) }
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                        .testTag("lang_chip_${lang.name.lowercase()}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = lang.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (active) Color.White else TextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            IconButton(
                onClick = onAddAtPlayhead,
                modifier = Modifier.testTag("add_caption_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.cd_add_caption),
                    tint = TextPrimary
                )
            }

            FilledTonalButton(
                onClick = onGenerateCaptions,
                enabled = transcriptionState !is TranscriptionState.Processing,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = ElectricViolet.copy(alpha = 0.22f),
                    contentColor = Color(0xFFDDD6FE)
                ),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier
                    .height(40.dp)
                    .testTag("retranscribe_button")
            ) {
                if (transcriptionState is TranscriptionState.Processing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = ElectricViolet
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                }
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (segments.isEmpty()) "Auto" else "Sync",
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }

        // Inline status banner when processing or error
        when (transcriptionState) {
            is TranscriptionState.Processing -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(ElectricViolet.copy(alpha = 0.14f))
                        .border(1.dp, ElectricViolet.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.5.dp,
                        color = ElectricViolet
                    )
                    Column {
                        Text(
                            text = transcriptionState.statusMessage,
                            style = MaterialTheme.typography.titleSmall,
                            color = TextPrimary
                        )
                        Text(
                            text = "Analyzing speech with Gemini AI",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
            is TranscriptionState.Error -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(AccentRose.copy(alpha = 0.12f))
                        .border(1.dp, AccentRose.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = transcriptionState.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFFFECDD3)
                    )
                    Button(
                        onClick = onGenerateCaptions,
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier.height(38.dp)
                    ) {
                        Text("Retry Transcription", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            is TranscriptionState.Success -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "${transcriptionState.segmentCount} captions • Detected ${transcriptionState.detectedLanguage}",
                        style = MaterialTheme.typography.labelSmall,
                        color = AccentMint
                    )
                }
            }
            TranscriptionState.Idle -> Unit
        }

        if (segments.isEmpty() && transcriptionState !is TranscriptionState.Processing) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = ElectricViolet,
                        modifier = Modifier.size(34.dp)
                    )
                    Text(
                        text = "No captions yet",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "Tap Auto to transcribe spoken words into ${selectedLanguage.label} or tap + to write one manually.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                itemsIndexed(segments, key = { _, seg -> seg.id }) { index, segment ->
                    val isCurrentPlayback = playbackPositionMs in segment.startMs..segment.endMs
                    val isSelected = segment.id == selectedSegmentId
                    CaptionRowCard(
                        segment = segment,
                        isSelected = isSelected,
                        isCurrentPlayback = isCurrentPlayback,
                        canMergeNext = index < segments.lastIndex,
                        onSelect = { onSelectAndSeek(segment) },
                        onTextChange = { onUpdateText(segment.id, it) },
                        onSplit = { onSplit(segment.id) },
                        onMergeNext = { onMergeNext(segment.id) },
                        onDelete = { onDelete(segment.id) }
                    )
                }
            }
        }
    }
}

@Composable
private fun CaptionRowCard(
    segment: CaptionSegment,
    isSelected: Boolean,
    isCurrentPlayback: Boolean,
    canMergeNext: Boolean,
    onSelect: () -> Unit,
    onTextChange: (String) -> Unit,
    onSplit: () -> Unit,
    onMergeNext: () -> Unit,
    onDelete: () -> Unit
) {
    val borderColor = when {
        isCurrentPlayback -> ElectricViolet
        isSelected -> ElectricBlue.copy(alpha = 0.7f)
        else -> StudioBorder
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (isCurrentPlayback) ElectricViolet.copy(alpha = 0.11f) else StudioSurfaceElevated
            )
            .border(if (isCurrentPlayback || isSelected) 1.5.dp else 1.dp, borderColor, RoundedCornerShape(14.dp))
            .clickable(onClick = onSelect)
            .padding(horizontal = 12.dp, vertical = 8.dp)
            .testTag("caption_card_${segment.id}"),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(StudioSurfaceHigh)
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    text = "${formatTimecode(segment.startMs)} → ${formatTimecode(segment.endMs)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isCurrentPlayback) ElectricViolet else TextSecondary
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = onSplit,
                    modifier = Modifier.testTag("split_caption_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CallSplit,
                        contentDescription = stringResource(R.string.cd_split_caption),
                        tint = TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
                if (canMergeNext) {
                    IconButton(
                        onClick = onMergeNext,
                        modifier = Modifier.testTag("merge_caption_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Merge,
                            contentDescription = stringResource(R.string.cd_merge_caption),
                            tint = TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("delete_caption_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = stringResource(R.string.cd_delete_caption),
                        tint = AccentRose.copy(alpha = 0.85f),
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        BasicTextField(
            value = segment.text,
            onValueChange = onTextChange,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = TextPrimary),
            cursorBrush = SolidColor(ElectricViolet),
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 4.dp)
                .testTag("caption_text_input"),
            decorationBox = { innerTextField ->
                if (segment.text.isEmpty()) {
                    Text(
                        text = "Type caption text...",
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextMuted
                    )
                }
                innerTextField()
            }
        )
    }
}
