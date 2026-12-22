package com.example.video

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.example.data.CaptionAnimation
import com.example.data.CaptionSegment
import com.example.data.CaptionStyle
import kotlin.math.ceil
import kotlin.math.sin

class CaptionBitmapRenderer(
    private val context: Context,
    private val style: CaptionStyle,
    private val outputWidth: Int,
    private val outputHeight: Int
) {
    private val transparentPixel: Bitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
    private val typeface: Typeface = loadTypeface()
    private val maxTextWidthPx: Float = outputWidth * 0.86f
    private val scaleFactor: Float = (minOf(outputWidth, outputHeight) / 720f).coerceAtLeast(0.75f)
    private val fontSizePx: Float = style.fontSizeSp * 2.15f * scaleFactor

    private val fillPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        this.typeface = this@CaptionBitmapRenderer.typeface
        textSize = fontSizePx
        color = this@CaptionBitmapRenderer.style.textColorArgb.toInt()
        isSubpixelText = true
    }

    private val strokePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        this.typeface = this@CaptionBitmapRenderer.typeface
        textSize = fontSizePx
        style = Paint.Style.STROKE
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
        strokeWidth = (this@CaptionBitmapRenderer.style.outlineWidthPx * 1.9f * scaleFactor).coerceAtLeast(1f)
        color = this@CaptionBitmapRenderer.style.outlineColorArgb.toInt()
    }

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = this@CaptionBitmapRenderer.style.backgroundColorArgb.toInt()
        this.style = Paint.Style.FILL
    }

    private val wordBoxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = this@CaptionBitmapRenderer.style.highlightBoxColorArgb.toInt()
        this.style = Paint.Style.FILL
    }

    private var lastCacheKey: String = ""
    private var lastCachedBitmap: Bitmap? = null

    init {
        if (style.shadowEnabled) {
            val shadowRadius = 7f * scaleFactor
            val shadowOffset = 3f * scaleFactor
            fillPaint.setShadowLayer(shadowRadius, 0f, shadowOffset, Color.argb(190, 0, 0, 0))
        }
    }

    private fun loadTypeface(): Typeface {
        val base = runCatching {
            ResourcesCompat.getFont(context, style.font.fontResId)
        }.getOrNull() ?: Typeface.DEFAULT

        val styleBits = when {
            style.isBold && style.isItalic -> Typeface.BOLD_ITALIC
            style.isBold -> Typeface.BOLD
            style.isItalic -> Typeface.ITALIC
            else -> Typeface.NORMAL
        }
        return Typeface.create(base, styleBits)
    }

    fun renderForSegment(segment: CaptionSegment?, currentTimeMs: Long): Bitmap {
        if (segment == null || segment.text.isBlank()) {
            return transparentPixel
        }

        val words = segment.resolvedWords()
        if (words.isEmpty()) return transparentPixel

        val activeIndex = if (style.wordByWordHighlight) {
            words.indexOfFirst { currentTimeMs in it.startMs..it.endMs }
                .takeIf { it >= 0 }
                ?: words.indexOfLast { currentTimeMs >= it.startMs }
                    .coerceAtLeast(0)
        } else {
            -1
        }

        val elapsedMs = (currentTimeMs - segment.startMs).coerceAtLeast(0L)
        val animBucket = if (style.animation == CaptionAnimation.NONE || elapsedMs > 260L) {
            10
        } else {
            (elapsedMs / 28L).toInt().coerceIn(0, 9)
        }

        val cacheKey = "${segment.id}|$activeIndex|$animBucket|${segment.text}"
        if (cacheKey == lastCacheKey && lastCachedBitmap != null) {
            return lastCachedBitmap!!
        }

        val rendered = drawCaptionBitmap(words.map { it.text }, activeIndex, animBucket / 10f)
        lastCacheKey = cacheKey
        lastCachedBitmap = rendered
        return rendered
    }

    private fun drawCaptionBitmap(
        rawWords: List<String>,
        activeIndex: Int,
        animProgress: Float
    ): Bitmap {
        val displayWords = rawWords.map { w -> if (style.isUppercase) w.uppercase() else w }
        val spaceWidth = fillPaint.measureText(" ")
        val fm = fillPaint.fontMetrics
        val lineHeight = (fm.descent - fm.ascent) * 1.24f

        data class PlacedWord(val index: Int, val text: String, val width: Float)
        val lines = mutableListOf<List<PlacedWord>>()
        var currentLine = mutableListOf<PlacedWord>()
        var currentLineWidth = 0f

        displayWords.forEachIndexed { index, word ->
            val wordWidth = fillPaint.measureText(word)
            val needed = if (currentLine.isEmpty()) wordWidth else spaceWidth + wordWidth
            if (currentLine.isNotEmpty() && currentLineWidth + needed > maxTextWidthPx) {
                lines.add(currentLine)
                currentLine = mutableListOf(PlacedWord(index, word, wordWidth))
                currentLineWidth = wordWidth
            } else {
                currentLine.add(PlacedWord(index, word, wordWidth))
                currentLineWidth += needed
            }
        }
        if (currentLine.isNotEmpty()) lines.add(currentLine)

        val longestLineWidth = lines.maxOfOrNull { line ->
            line.sumOf { it.width.toDouble() }.toFloat() + spaceWidth * (line.size - 1).coerceAtLeast(0)
        } ?: 1f

        val padH = 26f * scaleFactor
        val padV = 16f * scaleFactor
        val extraMargin = 32f * scaleFactor

        val bitmapWidth = ceil((longestLineWidth + padH * 2f + extraMargin * 2f).toDouble())
            .toInt()
            .coerceIn(64, outputWidth)
        val contentHeight = lines.size * lineHeight
        val bitmapHeight = ceil((contentHeight + padV * 2f + extraMargin * 2f).toDouble())
            .toInt()
            .coerceIn(64, (outputHeight * 0.45f).toInt().coerceAtLeast(64))

        val bitmap = Bitmap.createBitmap(bitmapWidth, bitmapHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val (drawScale, drawAlpha, translateY) = computeAnimationTransform(animProgress)
        canvas.save()
        canvas.translate(bitmapWidth / 2f, bitmapHeight / 2f + translateY)
        canvas.scale(drawScale, drawScale)
        canvas.translate(-bitmapWidth / 2f, -bitmapHeight / 2f)

        val centerX = bitmapWidth / 2f
        val bgRect = RectF(
            (centerX - longestLineWidth / 2f - padH).coerceAtLeast(extraMargin / 2f),
            extraMargin,
            (centerX + longestLineWidth / 2f + padH).coerceAtMost(bitmapWidth - extraMargin / 2f),
            extraMargin + contentHeight + padV * 2f
        )

        if (Color.alpha(style.backgroundColorArgb.toInt()) > 0) {
            bgPaint.alpha = (Color.alpha(style.backgroundColorArgb.toInt()) * drawAlpha).toInt()
            canvas.drawRoundRect(bgRect, 20f * scaleFactor, 20f * scaleFactor, bgPaint)
        }

        val textAlpha = (255 * drawAlpha).toInt().coerceIn(0, 255)
        var lineTop = extraMargin + padV

        lines.forEach { line ->
            val lineWidth = line.sumOf { it.width.toDouble() }.toFloat() +
                spaceWidth * (line.size - 1).coerceAtLeast(0)
            var x = centerX - lineWidth / 2f
            val baseline = lineTop - fm.ascent

            line.forEach { word ->
                val isActive = word.index == activeIndex
                if (isActive && Color.alpha(style.highlightBoxColorArgb.toInt()) > 0) {
                    val boxPadH = 8f * scaleFactor
                    val boxPadV = 4f * scaleFactor
                    val wordRect = RectF(
                        x - boxPadH,
                        baseline + fm.ascent - boxPadV,
                        x + word.width + boxPadH,
                        baseline + fm.descent + boxPadV
                    )
                    wordBoxPaint.alpha = (Color.alpha(style.highlightBoxColorArgb.toInt()) * drawAlpha).toInt()
                    canvas.drawRoundRect(wordRect, 10f * scaleFactor, 10f * scaleFactor, wordBoxPaint)
                }

                if (style.outlineEnabled && style.outlineWidthPx > 0f) {
                    strokePaint.alpha = textAlpha
                    canvas.drawText(word.text, x, baseline, strokePaint)
                }

                fillPaint.color = if (isActive) {
                    style.highlightColorArgb.toInt()
                } else {
                    style.textColorArgb.toInt()
                }
                fillPaint.alpha = textAlpha
                canvas.drawText(word.text, x, baseline, fillPaint)
                x += word.width + spaceWidth
            }
            lineTop += lineHeight
        }

        canvas.restore()
        return bitmap
    }

    private fun computeAnimationTransform(progress: Float): Triple<Float, Float, Float> {
        val t = progress.coerceIn(0f, 1f)
        return when (style.animation) {
            CaptionAnimation.NONE -> Triple(1f, 1f, 0f)
            CaptionAnimation.POP -> {
                val scale = if (t >= 1f) 1f else 0.78f + 0.22f * t + 0.08f * sin(t * Math.PI).toFloat()
                Triple(scale, (0.4f + 0.6f * t).coerceAtMost(1f), 0f)
            }
            CaptionAnimation.SLIDE_UP -> {
                val offset = (1f - t) * 24f * scaleFactor
                Triple(1f, t, offset)
            }
            CaptionAnimation.FADE -> Triple(1f, t, 0f)
            CaptionAnimation.BOUNCE -> {
                val bounce = if (t >= 1f) 0f else -sin(t * Math.PI * 1.35).toFloat() * (1f - t) * 18f * scaleFactor
                val scale = if (t >= 1f) 1f else 0.88f + 0.12f * t
                Triple(scale, (0.5f + 0.5f * t).coerceAtMost(1f), bounce)
            }
        }
    }

    fun release() {
        lastCachedBitmap = null
        lastCacheKey = ""
    }
}
