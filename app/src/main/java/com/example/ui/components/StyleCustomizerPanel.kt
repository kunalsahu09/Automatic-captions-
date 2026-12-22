package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatItalic
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.CaptionAnimation
import com.example.data.CaptionFont
import com.example.data.CaptionPosition
import com.example.data.CaptionStyle
import com.example.data.CaptionTemplates
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.StudioSurfaceHigh
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun StyleCustomizerPanel(
    style: CaptionStyle,
    onUpdateStyle: ((CaptionStyle) -> CaptionStyle) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        // Font family strip
        item {
            StyleSection("Font Family") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CaptionFont.entries.forEach { font ->
                        val selected = style.font == font
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (selected) Brush.linearGradient(listOf(ElectricViolet, ElectricBlue))
                                    else Brush.linearGradient(listOf(StudioSurfaceHigh, StudioSurfaceHigh))
                                )
                                .border(
                                    1.dp,
                                    if (selected) Color.Transparent else StudioBorder,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { onUpdateStyle { it.copy(font = font) } }
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                .testTag("font_${font.id}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = font.displayName,
                                fontFamily = font.composeFontFamily,
                                color = if (selected) Color.White else TextPrimary,
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                    }
                }
            }
        }

        // Font size slider & bold / italic / uppercase toggles
        item {
            StyleSection("Size & Format") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "${style.fontSizeSp.toInt()} sp",
                        style = MaterialTheme.typography.labelMedium,
                        color = ElectricViolet
                    )
                    Slider(
                        value = style.fontSizeSp,
                        onValueChange = { size -> onUpdateStyle { it.copy(fontSizeSp = size) } },
                        valueRange = 16f..40f,
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = ElectricViolet,
                            inactiveTrackColor = StudioBorder
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("font_size_slider")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FormatToggleChip(
                        label = "Bold",
                        icon = Icons.Rounded.FormatBold,
                        checked = style.isBold,
                        onToggle = { onUpdateStyle { it.copy(isBold = !it.isBold) } },
                        modifier = Modifier.weight(1f).testTag("toggle_bold")
                    )
                    FormatToggleChip(
                        label = "Italic",
                        icon = Icons.Rounded.FormatItalic,
                        checked = style.isItalic,
                        onToggle = { onUpdateStyle { it.copy(isItalic = !it.isItalic) } },
                        modifier = Modifier.weight(1f).testTag("toggle_italic")
                    )
                    FormatToggleChip(
                        label = "CAPS",
                        icon = Icons.Rounded.TextFields,
                        checked = style.isUppercase,
                        onToggle = { onUpdateStyle { it.copy(isUppercase = !it.isUppercase) } },
                        modifier = Modifier.weight(1f).testTag("toggle_caps")
                    )
                }
            }
        }

        // Position (Top / Center / Bottom)
        item {
            StyleSection("Caption Position") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CaptionPosition.entries.forEach { pos ->
                        val active = style.position == pos
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (active) Brush.linearGradient(listOf(ElectricViolet, ElectricBlue))
                                    else Brush.linearGradient(listOf(StudioSurfaceHigh, StudioSurfaceHigh))
                                )
                                .border(
                                    1.dp,
                                    if (active) Color.Transparent else StudioBorder,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { onUpdateStyle { it.copy(position = pos) } }
                                .testTag("position_${pos.name.lowercase()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = pos.label,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (active) Color.White else TextSecondary
                            )
                        }
                    }
                }
            }
        }

        // Text Color & Word Highlight Color
        item {
            StyleSection("Text Color") {
                ColorSwatchRow(
                    swatches = CaptionTemplates.textColorSwatches,
                    selectedArgb = style.textColorArgb,
                    onSelect = { color -> onUpdateStyle { it.copy(textColorArgb = color) } }
                )
            }
        }

        item {
            StyleSection("Active Word Highlight Color") {
                ColorSwatchRow(
                    swatches = CaptionTemplates.highlightColorSwatches,
                    selectedArgb = style.highlightColorArgb,
                    onSelect = { color -> onUpdateStyle { it.copy(highlightColorArgb = color) } }
                )
            }
        }

        item {
            StyleSection("Background Box") {
                ColorSwatchRow(
                    swatches = CaptionTemplates.bgColorSwatches,
                    selectedArgb = style.backgroundColorArgb,
                    onSelect = { color -> onUpdateStyle { it.copy(backgroundColorArgb = color) } }
                )
            }
        }

        // Outline & Shadow
        item {
            StyleSection("Outline & Shadow") {
                StyleSwitchRow(
                    label = "Word-by-Word Highlight",
                    checked = style.wordByWordHighlight,
                    onCheckedChange = { on -> onUpdateStyle { it.copy(wordByWordHighlight = on) } }
                )
                StyleSwitchRow(
                    label = "Text Outline",
                    checked = style.outlineEnabled,
                    onCheckedChange = { on -> onUpdateStyle { it.copy(outlineEnabled = on) } }
                )
                if (style.outlineEnabled) {
                    ColorSwatchRow(
                        swatches = CaptionTemplates.outlineColorSwatches,
                        selectedArgb = style.outlineColorArgb,
                        onSelect = { color -> onUpdateStyle { it.copy(outlineColorArgb = color) } }
                    )
                    Slider(
                        value = style.outlineWidthPx,
                        onValueChange = { w -> onUpdateStyle { it.copy(outlineWidthPx = w) } },
                        valueRange = 1f..10f,
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = ElectricBlue,
                            inactiveTrackColor = StudioBorder
                        )
                    )
                }
                StyleSwitchRow(
                    label = "Drop Shadow",
                    checked = style.shadowEnabled,
                    onCheckedChange = { on -> onUpdateStyle { it.copy(shadowEnabled = on) } }
                )
            }
        }

        // Caption Animation
        item {
            StyleSection("Entry Animation") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CaptionAnimation.entries.forEach { anim ->
                        val active = style.animation == anim
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    if (active) Brush.linearGradient(listOf(ElectricViolet, ElectricBlue))
                                    else Brush.linearGradient(listOf(StudioSurfaceHigh, StudioSurfaceHigh))
                                )
                                .border(
                                    1.dp,
                                    if (active) Color.Transparent else StudioBorder,
                                    RoundedCornerShape(12.dp)
                                )
                                .clickable { onUpdateStyle { it.copy(animation = anim) } }
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                .testTag("anim_${anim.name.lowercase()}"),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = anim.label,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (active) Color.White else TextSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StyleSection(
    title: String,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(StudioSurfaceElevated)
            .border(1.dp, StudioBorder, RoundedCornerShape(16.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
            color = TextPrimary
        )
        content()
    }
}

@Composable
private fun FormatToggleChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    checked: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (checked) ElectricViolet.copy(alpha = 0.24f) else StudioSurfaceHigh)
            .border(1.dp, if (checked) ElectricViolet else StudioBorder, RoundedCornerShape(12.dp))
            .clickable(onClick = onToggle),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (checked) Color.White else TextSecondary,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (checked) Color.White else TextSecondary
        )
    }
}

@Composable
private fun ColorSwatchRow(
    swatches: List<Long>,
    selectedArgb: Long,
    onSelect: (Long) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        swatches.forEach { argb ->
            val color = Color(argb)
            val isTransparent = color.alpha == 0f
            val selected = argb == selectedArgb

            Box(
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(if (isTransparent) StudioSurfaceHigh else color)
                    .border(
                        width = if (selected) 2.5.dp else 1.dp,
                        color = if (selected) ElectricViolet else StudioBorder,
                        shape = CircleShape
                    )
                    .clickable { onSelect(argb) },
                contentAlignment = Alignment.Center
            ) {
                if (isTransparent) {
                    Icon(
                        imageVector = Icons.Rounded.Block,
                        contentDescription = "No background",
                        tint = TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                } else if (selected) {
                    val darkCheck = (0.299f * color.red + 0.587f * color.green + 0.114f * color.blue) > 0.6f
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Selected color",
                        tint = if (darkCheck) Color.Black else Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun StyleSwitchRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = TextPrimary
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = ElectricViolet,
                uncheckedThumbColor = TextSecondary,
                uncheckedTrackColor = StudioSurfaceHigh
            )
        )
    }
}
