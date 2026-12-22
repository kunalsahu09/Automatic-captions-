package com.example.ui.components

import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Forward5
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay5
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.R
import com.example.data.CaptionAnimation
import com.example.data.CaptionPosition
import com.example.data.CaptionSegment
import com.example.data.CaptionStyle
import com.example.data.VideoMetadata
import com.example.data.formatTimecode
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay

@OptIn(UnstableApi::class)
@Composable
fun VideoPreviewPanel(
    metadata: VideoMetadata,
    segments: List<CaptionSegment>,
    style: CaptionStyle,
    playbackPositionMs: Long,
    isPlaying: Boolean,
    seekRequestMs: Long?,
    onSeekHandled: () -> Unit,
    onPositionChanged: (Long) -> Unit,
    onPlayingChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val exoPlayer = remember(metadata.uriString) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.parse(metadata.uriString)))
            repeatMode = Player.REPEAT_MODE_ONE
            prepare()
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                onPlayingChanged(playing)
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.release()
        }
    }

    LaunchedEffect(seekRequestMs) {
        if (seekRequestMs != null) {
            exoPlayer.seekTo(seekRequestMs.coerceIn(0L, metadata.durationMs))
            onPositionChanged(exoPlayer.currentPosition)
            onSeekHandled()
        }
    }

    LaunchedEffect(isPlaying) {
        if (isPlaying && !exoPlayer.isPlaying) {
            exoPlayer.play()
        } else if (!isPlaying && exoPlayer.isPlaying) {
            exoPlayer.pause()
        }
    }

    LaunchedEffect(exoPlayer, isPlaying) {
        while (true) {
            onPositionChanged(exoPlayer.currentPosition)
            delay(if (isPlaying) 40L else 180L)
        }
    }

    val activeSegment = remember(segments, playbackPositionMs) {
        segments.firstOrNull { playbackPositionMs in it.startMs..it.endMs }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Video surface with live animated caption overlay
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .aspectRatio(metadata.aspectRatio.coerceIn(0.65f, 1.78f))
                .clip(RoundedCornerShape(18.dp))
                .background(StudioObsidian)
                .border(1.dp, StudioBorder, RoundedCornerShape(18.dp))
                .clickable {
                    if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                },
            contentAlignment = Alignment.Center
        ) {
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        player = exoPlayer
                        useController = false
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        layoutParams = FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                    }
                },
                update = { it.player = exoPlayer },
                modifier = Modifier.fillMaxSize()
            )

            // Live caption overlay aligned Top / Center / Bottom
            val alignment = when (style.position) {
                CaptionPosition.TOP -> Alignment.TopCenter
                CaptionPosition.CENTER -> Alignment.Center
                CaptionPosition.BOTTOM -> Alignment.BottomCenter
            }
            val verticalPadding = when (style.position) {
                CaptionPosition.TOP -> Modifier.padding(top = 20.dp, start = 16.dp, end = 16.dp)
                CaptionPosition.CENTER -> Modifier.padding(horizontal = 16.dp)
                CaptionPosition.BOTTOM -> Modifier.padding(bottom = 22.dp, start = 16.dp, end = 16.dp)
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(verticalPadding),
                contentAlignment = alignment
            ) {
                AnimatedContent(
                    targetState = activeSegment,
                    transitionSpec = {
                        when (style.animation) {
                            CaptionAnimation.NONE -> fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                            CaptionAnimation.FADE -> fadeIn(tween(180)) togetherWith fadeOut(tween(120))
                            CaptionAnimation.POP -> (scaleIn(
                                initialScale = 0.78f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioMediumBouncy,
                                    stiffness = Spring.StiffnessMedium
                                )
                            ) + fadeIn(tween(120))) togetherWith fadeOut(tween(80))
                            CaptionAnimation.SLIDE_UP -> (slideInVertically(
                                initialOffsetY = { it / 2 },
                                animationSpec = tween(180)
                            ) + fadeIn(tween(140))) togetherWith fadeOut(tween(90))
                            CaptionAnimation.BOUNCE -> (scaleIn(
                                initialScale = 0.65f,
                                animationSpec = spring(
                                    dampingRatio = Spring.DampingRatioLowBouncy,
                                    stiffness = Spring.StiffnessMediumLow
                                )
                            ) + fadeIn(tween(110))) togetherWith fadeOut(tween(80))
                        }
                    },
                    label = "live_caption_transition"
                ) { segment ->
                    if (segment != null) {
                        LiveCaptionBadge(
                            segment = segment,
                            currentTimeMs = playbackPositionMs,
                            style = style
                        )
                    }
                }
            }
        }

        // Compact studio transport bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(StudioSurfaceElevated)
                .border(1.dp, StudioBorder, RoundedCornerShape(14.dp))
                .padding(horizontal = 8.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            IconButton(
                onClick = {
                    val target = (exoPlayer.currentPosition - 5000L).coerceAtLeast(0L)
                    exoPlayer.seekTo(target)
                    onPositionChanged(target)
                },
                modifier = Modifier.testTag("rewind_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Replay5,
                    contentDescription = stringResource(R.string.cd_rewind),
                    tint = TextSecondary,
                    modifier = Modifier.size(22.dp)
                )
            }

            Box(
                modifier = Modifier
                    .size(48.dp)
                    .padding(4.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(listOf(ElectricViolet, ElectricBlue))
                    )
                    .clickable {
                        if (exoPlayer.isPlaying) exoPlayer.pause() else exoPlayer.play()
                    }
                    .testTag("play_pause_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(
                        if (isPlaying) R.string.cd_pause else R.string.cd_play
                    ),
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }

            IconButton(
                onClick = {
                    val target = (exoPlayer.currentPosition + 5000L).coerceAtMost(metadata.durationMs)
                    exoPlayer.seekTo(target)
                    onPositionChanged(target)
                },
                modifier = Modifier.testTag("forward_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Forward5,
                    contentDescription = stringResource(R.string.cd_forward),
                    tint = TextSecondary,
                    modifier = Modifier.size(22.dp)
                )
            }

            Slider(
                value = playbackPositionMs.coerceIn(0L, metadata.durationMs).toFloat(),
                onValueChange = { value ->
                    val ms = value.toLong()
                    exoPlayer.seekTo(ms)
                    onPositionChanged(ms)
                },
                valueRange = 0f..metadata.durationMs.coerceAtLeast(1000L).toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = ElectricViolet,
                    inactiveTrackColor = StudioBorder
                ),
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp)
                    .testTag("video_scrubber")
            )

            Text(
                text = formatTimecode(playbackPositionMs),
                style = MaterialTheme.typography.labelSmall,
                color = TextPrimary,
                modifier = Modifier.padding(end = 6.dp)
            )
        }
    }
}

@kotlin.OptIn(ExperimentalLayoutApi::class)
@Composable
fun LiveCaptionBadge(
    segment: CaptionSegment,
    currentTimeMs: Long,
    style: CaptionStyle,
    modifier: Modifier = Modifier
) {
    val words = remember(segment) { segment.resolvedWords() }
    val activeIdx = if (style.wordByWordHighlight) {
        words.indexOfFirst { currentTimeMs in it.startMs..it.endMs }
            .takeIf { it >= 0 }
            ?: words.indexOfLast { currentTimeMs >= it.startMs }.coerceAtLeast(0)
    } else -1

    val previewFontSize = (style.fontSizeSp * 0.78f).coerceIn(13f, 28f).sp
    val containerColor = Color(style.backgroundColorArgb)
    val baseStyle = MaterialTheme.typography.titleLarge.copy(
        fontFamily = style.font.composeFontFamily,
        fontSize = previewFontSize,
        lineHeight = (previewFontSize.value * 1.24f).sp,
        fontWeight = if (style.isBold) FontWeight.Bold else FontWeight.Normal,
        fontStyle = if (style.isItalic) FontStyle.Italic else FontStyle.Normal,
        shadow = if (style.shadowEnabled) {
            Shadow(
                color = Color.Black.copy(alpha = 0.85f),
                offset = Offset(0f, 3f),
                blurRadius = 6f
            )
        } else null
    )

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(containerColor)
            .padding(
                horizontal = if (containerColor.alpha > 0f) 10.dp else 4.dp,
                vertical = if (containerColor.alpha > 0f) 6.dp else 2.dp
            )
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            words.forEachIndexed { idx, word ->
                val isActive = idx == activeIdx
                val wordText = if (style.isUppercase) word.text.uppercase() else word.text
                val wordBg = if (isActive) Color(style.highlightBoxColorArgb) else Color.Transparent
                val wordColor = if (isActive) Color(style.highlightColorArgb) else Color(style.textColorArgb)

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(wordBg)
                        .padding(horizontal = if (wordBg.alpha > 0f) 5.dp else 0.dp, vertical = 1.dp)
                ) {
                    if (style.outlineEnabled && style.outlineWidthPx > 0f) {
                        Text(
                            text = wordText,
                            style = baseStyle.copy(
                                color = Color(style.outlineColorArgb),
                                drawStyle = Stroke(
                                    width = (style.outlineWidthPx * 1.1f).coerceAtLeast(2f),
                                    join = StrokeJoin.Round
                                ),
                                shadow = null
                            ),
                            textAlign = TextAlign.Center
                        )
                    }
                    Text(
                        text = wordText,
                        style = baseStyle.copy(color = wordColor),
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}
