package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CallSplit
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Merge
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.CaptionSegment
import com.example.data.formatDurationShort
import com.example.data.formatTimecode
import com.example.ui.theme.AccentRose
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.roundToInt

private const val DP_PER_SECOND = 92f

@Composable
fun CaptionTimelinePanel(
    durationMs: Long,
    segments: List<CaptionSegment>,
    selectedSegmentId: String?,
    waveform: List<Float>,
    playbackPositionMs: Long,
    onSelectSegment: (String) -> Unit,
    onSeek: (Long) -> Unit,
    onUpdateTiming: (String, Long, Long) -> Unit,
    onSplit: (String) -> Unit,
    onMergeNext: (String) -> Unit,
    onDelete: (String) -> Unit,
    onAddAtPlayhead: () -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val safeDurationMs = durationMs.coerceAtLeast(3000L)
    val trackWidthDp = ((safeDurationMs / 1000f) * DP_PER_SECOND).coerceAtLeast(340f).dp
    val pxPerMs = with(density) { (DP_PER_SECOND.dp.toPx()) / 1000f }
    val scrollState = rememberScrollState()

    val selectedIndex = segments.indexOfFirst { it.id == selectedSegmentId }
    val selectedSegment = segments.getOrNull(selectedIndex)
    val canMergeNext = selectedIndex >= 0 && selectedIndex < segments.lastIndex

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Timeline action toolbar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(StudioSurfaceElevated)
                .border(1.dp, StudioBorder, RoundedCornerShape(12.dp))
                .padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = formatTimecode(playbackPositionMs),
                style = MaterialTheme.typography.labelMedium,
                color = NeonCyan,
                modifier = Modifier.padding(start = 6.dp)
            )

            Spacer(modifier = Modifier.weight(1f))

            IconButton(
                onClick = onAddAtPlayhead,
                modifier = Modifier.testTag("timeline_add_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.cd_add_caption),
                    tint = TextPrimary
                )
            }
            IconButton(
                onClick = { selectedSegment?.let { onSplit(it.id) } },
                enabled = selectedSegment != null,
                modifier = Modifier.testTag("timeline_split_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.CallSplit,
                    contentDescription = stringResource(R.string.cd_split_caption),
                    tint = if (selectedSegment != null) TextPrimary else TextMuted
                )
            }
            IconButton(
                onClick = { selectedSegment?.let { onMergeNext(it.id) } },
                enabled = canMergeNext,
                modifier = Modifier.testTag("timeline_merge_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Merge,
                    contentDescription = stringResource(R.string.cd_merge_caption),
                    tint = if (canMergeNext) TextPrimary else TextMuted
                )
            }
            IconButton(
                onClick = { selectedSegment?.let { onDelete(it.id) } },
                enabled = selectedSegment != null,
                modifier = Modifier.testTag("timeline_delete_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = stringResource(R.string.cd_delete_caption),
                    tint = if (selectedSegment != null) AccentRose else TextMuted
                )
            }
        }

        // Scrollable multi-track timeline (ruler + captions track + audio waveform track)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(148.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(StudioObsidian)
                .border(1.dp, StudioBorder, RoundedCornerShape(14.dp))
                .horizontalScroll(scrollState)
        ) {
            Box(
                modifier = Modifier
                    .width(trackWidthDp)
                    .fillMaxHeight()
                    .pointerInput(safeDurationMs, pxPerMs) {
                        detectTapGestures { offset ->
                            val tappedMs = (offset.x / pxPerMs).toLong().coerceIn(0L, safeDurationMs)
                            onSeek(tappedMs)
                        }
                    }
            ) {
                // Ruler strip
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(24.dp)
                        .background(StudioSurfaceElevated)
                ) {
                    val totalSeconds = (safeDurationMs / 1000L).toInt().coerceAtLeast(1)
                    for (sec in 0..totalSeconds) {
                        Box(
                            modifier = Modifier
                                .width(DP_PER_SECOND.dp)
                                .fillMaxHeight()
                        ) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .width(1.dp)
                                    .height(8.dp)
                                    .background(StudioBorder)
                            )
                            Text(
                                text = formatDurationShort(sec * 1000L),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(start = 4.dp, top = 3.dp)
                            )
                        }
                    }
                }

                // Caption blocks track
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 34.dp)
                        .height(54.dp)
                ) {
                    segments.forEach { seg ->
                        val latestSeg by rememberUpdatedState(seg)
                        var dragStartOffsetPx by remember(seg.id, seg.startMs) { mutableStateOf(0f) }
                        var dragEndOffsetPx by remember(seg.id, seg.endMs) { mutableStateOf(0f) }

                        val visualStartPx = seg.startMs * pxPerMs + dragStartOffsetPx
                        val visualEndPx = (seg.endMs * pxPerMs + dragEndOffsetPx)
                            .coerceAtLeast(visualStartPx + 38f)
                        val widthDp = with(density) { (visualEndPx - visualStartPx).toDp() }
                        val isSelected = seg.id == selectedSegmentId

                        Box(
                            modifier = Modifier
                                .offset { IntOffset(visualStartPx.roundToInt().coerceAtLeast(0), 0) }
                                .width(widthDp)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (isSelected) Brush.linearGradient(listOf(ElectricViolet, ElectricBlue))
                                    else Brush.linearGradient(
                                        listOf(
                                            ElectricViolet.copy(alpha = 0.42f),
                                            ElectricBlue.copy(alpha = 0.35f)
                                        )
                                    )
                                )
                                .border(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) Color.White else ElectricViolet.copy(alpha = 0.65f),
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable {
                                    onSelectSegment(seg.id)
                                    onSeek(seg.startMs)
                                }
                        ) {
                            Text(
                                text = seg.text,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .align(Alignment.Center)
                                    .padding(horizontal = 14.dp)
                            )

                            // Left trim handle
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterStart)
                                    .width(18.dp)
                                    .fillMaxHeight()
                                    .pointerInput(seg.id) {
                                        detectHorizontalDragGestures(
                                            onDragEnd = {
                                                val deltaMs = (dragStartOffsetPx / pxPerMs).toLong()
                                                onUpdateTiming(
                                                    latestSeg.id,
                                                    latestSeg.startMs + deltaMs,
                                                    latestSeg.endMs
                                                )
                                                dragStartOffsetPx = 0f
                                            },
                                            onDragCancel = { dragStartOffsetPx = 0f },
                                            onHorizontalDrag = { _, dragAmount ->
                                                dragStartOffsetPx += dragAmount
                                            }
                                        )
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .height(22.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(Color.White.copy(alpha = if (isSelected) 1f else 0.55f))
                                )
                            }

                            // Right trim handle
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .width(18.dp)
                                    .fillMaxHeight()
                                    .pointerInput(seg.id) {
                                        detectHorizontalDragGestures(
                                            onDragEnd = {
                                                val deltaMs = (dragEndOffsetPx / pxPerMs).toLong()
                                                onUpdateTiming(
                                                    latestSeg.id,
                                                    latestSeg.startMs,
                                                    latestSeg.endMs + deltaMs
                                                )
                                                dragEndOffsetPx = 0f
                                            },
                                            onDragCancel = { dragEndOffsetPx = 0f },
                                            onHorizontalDrag = { _, dragAmount ->
                                                dragEndOffsetPx += dragAmount
                                            }
                                        )
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(3.dp)
                                        .height(22.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(Color.White.copy(alpha = if (isSelected) 1f else 0.55f))
                                )
                            }
                        }
                    }
                }

                // Real audio waveform track
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 98.dp, bottom = 10.dp)
                        .height(40.dp)
                ) {
                    val bars = if (waveform.isNotEmpty()) waveform else List(64) { 0.14f }
                    val step = size.width / bars.size
                    val barW = (step * 0.55f).coerceAtLeast(2f)
                    bars.forEachIndexed { idx, amp ->
                        val h = (amp * size.height).coerceAtLeast(4f)
                        val x = idx * step + (step - barW) / 2f
                        val y = (size.height - h) / 2f
                        drawRoundRect(
                            color = ElectricBlue.copy(alpha = 0.45f + amp * 0.45f),
                            topLeft = Offset(x, y),
                            size = Size(barW, h),
                            cornerRadius = CornerRadius(barW / 2f, barW / 2f)
                        )
                    }
                }

                // Live playhead indicator line
                val playheadX = (playbackPositionMs * pxPerMs).roundToInt()
                Box(
                    modifier = Modifier
                        .offset { IntOffset(playheadX, 0) }
                        .width(2.dp)
                        .fillMaxHeight()
                        .background(NeonCyan)
                )
            }
        }

        // Precision timing nudge controls for selected caption
        if (selectedSegment != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(StudioSurfaceElevated)
                    .border(1.dp, StudioBorder, RoundedCornerShape(12.dp))
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TimingNudgeControl(
                    label = "Start",
                    timeMs = selectedSegment.startMs,
                    onMinus = {
                        onUpdateTiming(
                            selectedSegment.id,
                            selectedSegment.startMs - 200L,
                            selectedSegment.endMs
                        )
                    },
                    onPlus = {
                        onUpdateTiming(
                            selectedSegment.id,
                            selectedSegment.startMs + 200L,
                            selectedSegment.endMs
                        )
                    }
                )
                TimingNudgeControl(
                    label = "End",
                    timeMs = selectedSegment.endMs,
                    onMinus = {
                        onUpdateTiming(
                            selectedSegment.id,
                            selectedSegment.startMs,
                            selectedSegment.endMs - 200L
                        )
                    },
                    onPlus = {
                        onUpdateTiming(
                            selectedSegment.id,
                            selectedSegment.startMs,
                            selectedSegment.endMs + 200L
                        )
                    }
                )
            }
        } else {
            Text(
                text = "Tap any caption block on the timeline to drag its trim handles or nudge timing.",
                style = MaterialTheme.typography.bodySmall,
                color = TextMuted
            )
        }
    }
}

@Composable
private fun TimingNudgeControl(
    label: String,
    timeMs: Long,
    onMinus: () -> Unit,
    onPlus: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .padding(6.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(StudioSurfaceHigh)
                .border(1.dp, StudioBorder, RoundedCornerShape(10.dp))
                .clickable(onClick = onMinus),
            contentAlignment = Alignment.Center
        ) {
            Text("-0.2", style = MaterialTheme.typography.labelSmall, color = TextPrimary)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
            Text(formatTimecode(timeMs), style = MaterialTheme.typography.labelMedium, color = TextSecondary)
        }
        Box(
            modifier = Modifier
                .size(48.dp)
                .padding(6.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(StudioSurfaceHigh)
                .border(1.dp, StudioBorder, RoundedCornerShape(10.dp))
                .clickable(onClick = onPlus),
            contentAlignment = Alignment.Center
        ) {
            Text("+0.2", style = MaterialTheme.typography.labelSmall, color = TextPrimary)
        }
    }
}
