package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.CaptionTemplate
import com.example.data.CaptionTemplates
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.StudioBorder
import com.example.ui.theme.StudioObsidian
import com.example.ui.theme.StudioSurfaceElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun TemplatesPanel(
    selectedTemplateId: String,
    onSelectTemplate: (CaptionTemplate) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        items(CaptionTemplates.all, key = { it.id }) { template ->
            val isSelected = template.id == selectedTemplateId
            TemplateCard(
                template = template,
                isSelected = isSelected,
                onClick = { onSelectTemplate(template) }
            )
        }
    }
}

@Composable
private fun TemplateCard(
    template: CaptionTemplate,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val style = template.style
    val borderBrush = if (isSelected) {
        Brush.linearGradient(listOf(ElectricViolet, ElectricBlue))
    } else {
        Brush.linearGradient(listOf(StudioBorder, StudioBorder))
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(StudioSurfaceElevated)
            .border(if (isSelected) 2.dp else 1.dp, borderBrush, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(10.dp)
            .testTag("template_${template.id}"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Stylized mini video preview stage
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(74.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF17182B), StudioObsidian)
                    )
                )
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            val sampleStyle = MaterialTheme.typography.titleMedium.copy(
                fontFamily = style.font.composeFontFamily,
                fontSize = 16.sp,
                fontWeight = if (style.isBold) FontWeight.Bold else FontWeight.Normal,
                fontStyle = if (style.isItalic) FontStyle.Italic else FontStyle.Normal,
                shadow = if (style.shadowEnabled) {
                    Shadow(Color.Black, Offset(0f, 2f), 5f)
                } else null
            )

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(7.dp))
                    .background(Color(style.backgroundColorArgb))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                val displayText = if (style.isUppercase) template.samplePreview.uppercase() else template.samplePreview
                if (style.outlineEnabled && style.outlineWidthPx > 0f) {
                    Text(
                        text = displayText,
                        maxLines = 1,
                        style = sampleStyle.copy(
                            color = Color(style.outlineColorArgb),
                            drawStyle = Stroke(width = 4f, join = StrokeJoin.Round),
                            shadow = null
                        ),
                        textAlign = TextAlign.Center
                    )
                }
                Text(
                    text = displayText,
                    maxLines = 1,
                    style = sampleStyle.copy(
                        color = if (style.wordByWordHighlight) Color(style.highlightColorArgb)
                        else Color(style.textColorArgb)
                    ),
                    textAlign = TextAlign.Center
                )
            }

            if (isSelected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(Brush.linearGradient(listOf(ElectricViolet, ElectricBlue))),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Selected template",
                        tint = Color.White,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = template.name,
                style = MaterialTheme.typography.titleSmall,
                color = TextPrimary,
                maxLines = 1
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(ElectricViolet.copy(alpha = 0.16f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = template.badge,
                    style = MaterialTheme.typography.labelSmall,
                    color = ElectricViolet
                )
            }
        }
    }
}
