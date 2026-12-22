package com.example.data

import androidx.annotation.FontRes
import androidx.compose.ui.text.font.FontFamily
import com.example.R
import com.example.ui.theme.AntonFontFamily
import com.example.ui.theme.BebasNeueFontFamily
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.OswaldFontFamily
import com.example.ui.theme.PlayfairDisplayFontFamily
import com.example.ui.theme.PoppinsFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class CaptionLanguage(val label: String, val badge: String, val promptHint: String) {
    HINGLISH(
        label = "Hinglish",
        badge = "HI+EN",
        promptHint = "Write spoken Hindi words naturally in Roman/Latin Hinglish script (e.g., 'Aaj hum baat karenge ek amazing trick ke baare mein'), keeping English words in standard English spelling. Never use Devanagari script."
    ),
    HINDI(
        label = "Hindi",
        badge = "हिन्दी",
        promptHint = "Write spoken Hindi accurately in clean Devanagari script, keeping English brand/tech terms natural."
    ),
    ENGLISH(
        label = "English",
        badge = "EN",
        promptHint = "Write accurate natural English captions. If the speaker speaks Hindi or Hinglish, translate smoothly into concise natural English captions."
    )
}

enum class CaptionPosition(val label: String, val verticalBias: Float, val frameAnchorY: Float) {
    TOP("Top", 0.14f, 0.72f),
    CENTER("Center", 0.50f, 0.0f),
    BOTTOM("Bottom", 0.84f, -0.68f)
}

enum class CaptionAnimation(val label: String) {
    NONE("Static"),
    POP("Pop"),
    SLIDE_UP("Slide Up"),
    FADE("Fade"),
    BOUNCE("Bounce")
}

enum class ExportResolution(val label: String, val detail: String, val shortSidePx: Int) {
    HD_720("720p HD", "Fast • Smaller file", 720),
    FHD_1080("1080p Full HD", "Sharp • Best quality", 1080)
}

enum class CaptionFont(
    val id: String,
    val displayName: String,
    @FontRes val fontResId: Int,
    val composeFontFamily: FontFamily
) {
    ANTON("anton", "Anton", R.font.anton, AntonFontFamily),
    POPPINS("poppins", "Poppins", R.font.poppins, PoppinsFontFamily),
    BEBAS_NEUE("bebas_neue", "Bebas Neue", R.font.bebas_neue, BebasNeueFontFamily),
    OSWALD("oswald", "Oswald", R.font.oswald, OswaldFontFamily),
    SPACE_GROTESK("space_grotesk", "Space Grotesk", R.font.space_grotesk, SpaceGroteskFontFamily),
    PLAYFAIR("playfair", "Playfair", R.font.playfair_display, PlayfairDisplayFontFamily),
    INTER("inter", "Inter", R.font.inter, InterFontFamily);

    companion object {
        fun fromId(id: String): CaptionFont = entries.find { it.id == id } ?: POPPINS
    }
}

data class CaptionWord(
    val text: String,
    val startMs: Long,
    val endMs: Long
)

data class CaptionSegment(
    val id: String = UUID.randomUUID().toString(),
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val words: List<CaptionWord> = emptyList()
) {
    fun resolvedWords(): List<CaptionWord> {
        if (words.isNotEmpty()) return words
        val tokens = text.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return emptyList()
        val duration = (endMs - startMs).coerceAtLeast(tokens.size * 80L)
        val step = duration.toFloat() / tokens.size
        return tokens.mapIndexed { index, token ->
            val wStart = startMs + (index * step).toLong()
            val wEnd = if (index == tokens.lastIndex) endMs else (startMs + ((index + 1) * step).toLong())
            CaptionWord(token, wStart, wEnd.coerceAtLeast(wStart + 50L))
        }
    }

    fun withUpdatedText(newText: String): CaptionSegment {
        val cleaned = newText.replace("\n", " ").trim()
        val tokens = cleaned.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (tokens.isEmpty()) {
            return copy(text = cleaned, words = emptyList())
        }
        val duration = (endMs - startMs).coerceAtLeast(tokens.size * 80L)
        val step = duration.toFloat() / tokens.size
        val recomputed = tokens.mapIndexed { index, token ->
            val wStart = startMs + (index * step).toLong()
            val wEnd = if (index == tokens.lastIndex) endMs else (startMs + ((index + 1) * step).toLong())
            CaptionWord(token, wStart, wEnd.coerceAtLeast(wStart + 50L))
        }
        return copy(text = cleaned, words = recomputed)
    }
}

data class CaptionStyle(
    val templateId: String = "viral_reels",
    val font: CaptionFont = CaptionFont.ANTON,
    val fontSizeSp: Float = 26f,
    val textColorArgb: Long = 0xFFFFFFFFL,
    val highlightColorArgb: Long = 0xFFFACC15L,
    val highlightBoxColorArgb: Long = 0x00000000L,
    val backgroundColorArgb: Long = 0x99000000L,
    val outlineColorArgb: Long = 0xFF000000L,
    val outlineEnabled: Boolean = true,
    val outlineWidthPx: Float = 5f,
    val shadowEnabled: Boolean = true,
    val isBold: Boolean = true,
    val isItalic: Boolean = false,
    val isUppercase: Boolean = true,
    val position: CaptionPosition = CaptionPosition.BOTTOM,
    val wordByWordHighlight: Boolean = true,
    val animation: CaptionAnimation = CaptionAnimation.POP
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("templateId", templateId)
        put("fontId", font.id)
        put("fontSizeSp", fontSizeSp.toDouble())
        put("textColorArgb", textColorArgb)
        put("highlightColorArgb", highlightColorArgb)
        put("highlightBoxColorArgb", highlightBoxColorArgb)
        put("backgroundColorArgb", backgroundColorArgb)
        put("outlineColorArgb", outlineColorArgb)
        put("outlineEnabled", outlineEnabled)
        put("outlineWidthPx", outlineWidthPx.toDouble())
        put("shadowEnabled", shadowEnabled)
        put("isBold", isBold)
        put("isItalic", isItalic)
        put("isUppercase", isUppercase)
        put("position", position.name)
        put("wordByWordHighlight", wordByWordHighlight)
        put("animation", animation.name)
    }

    companion object {
        fun fromJson(json: JSONObject): CaptionStyle = CaptionStyle(
            templateId = json.optString("templateId", "viral_reels"),
            font = CaptionFont.fromId(json.optString("fontId", CaptionFont.ANTON.id)),
            fontSizeSp = json.optDouble("fontSizeSp", 26.0).toFloat(),
            textColorArgb = json.optLong("textColorArgb", 0xFFFFFFFFL),
            highlightColorArgb = json.optLong("highlightColorArgb", 0xFFFACC15L),
            highlightBoxColorArgb = json.optLong("highlightBoxColorArgb", 0x00000000L),
            backgroundColorArgb = json.optLong("backgroundColorArgb", 0x99000000L),
            outlineColorArgb = json.optLong("outlineColorArgb", 0xFF000000L),
            outlineEnabled = json.optBoolean("outlineEnabled", true),
            outlineWidthPx = json.optDouble("outlineWidthPx", 5.0).toFloat(),
            shadowEnabled = json.optBoolean("shadowEnabled", true),
            isBold = json.optBoolean("isBold", true),
            isItalic = json.optBoolean("isItalic", false),
            isUppercase = json.optBoolean("isUppercase", true),
            position = runCatching {
                CaptionPosition.valueOf(json.optString("position", CaptionPosition.BOTTOM.name))
            }.getOrDefault(CaptionPosition.BOTTOM),
            wordByWordHighlight = json.optBoolean("wordByWordHighlight", true),
            animation = runCatching {
                CaptionAnimation.valueOf(json.optString("animation", CaptionAnimation.POP.name))
            }.getOrDefault(CaptionAnimation.POP)
        )
    }
}

data class CaptionTemplate(
    val id: String,
    val name: String,
    val badge: String,
    val samplePreview: String,
    val style: CaptionStyle
)

data class VideoMetadata(
    val uriString: String,
    val displayName: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val rotationDegrees: Int,
    val fileSizeBytes: Long
) {
    val displayWidth: Int
        get() = if (rotationDegrees == 90 || rotationDegrees == 270) height else width

    val displayHeight: Int
        get() = if (rotationDegrees == 90 || rotationDegrees == 270) width else height

    val isPortrait: Boolean
        get() = displayHeight > displayWidth

    val aspectRatio: Float
        get() {
            val w = displayWidth.coerceAtLeast(1)
            val h = displayHeight.coerceAtLeast(1)
            return (w.toFloat() / h.toFloat()).coerceIn(0.45f, 2.2f)
        }
}

object CaptionJsonCodec {
    fun encodeSegments(segments: List<CaptionSegment>): String {
        val arr = JSONArray()
        segments.forEach { seg ->
            val wordsArr = JSONArray()
            seg.words.forEach { w ->
                wordsArr.put(JSONObject().apply {
                    put("text", w.text)
                    put("startMs", w.startMs)
                    put("endMs", w.endMs)
                })
            }
            arr.put(JSONObject().apply {
                put("id", seg.id)
                put("startMs", seg.startMs)
                put("endMs", seg.endMs)
                put("text", seg.text)
                put("words", wordsArr)
            })
        }
        return arr.toString()
    }

    fun decodeSegments(raw: String): List<CaptionSegment> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val obj = arr.optJSONObject(i) ?: return@mapNotNull null
                val wordsArr = obj.optJSONArray("words")
                val words = if (wordsArr != null) {
                    (0 until wordsArr.length()).mapNotNull { wi ->
                        val wObj = wordsArr.optJSONObject(wi) ?: return@mapNotNull null
                        val wt = wObj.optString("text").trim()
                        if (wt.isEmpty()) return@mapNotNull null
                        CaptionWord(
                            text = wt,
                            startMs = wObj.optLong("startMs", 0L),
                            endMs = wObj.optLong("endMs", 0L)
                        )
                    }
                } else emptyList()
                CaptionSegment(
                    id = obj.optString("id", UUID.randomUUID().toString()),
                    startMs = obj.optLong("startMs", 0L),
                    endMs = obj.optLong("endMs", 1000L),
                    text = obj.optString("text"),
                    words = words
                )
            }
        }.getOrDefault(emptyList())
    }
}

fun formatTimecode(ms: Long): String {
    val safe = ms.coerceAtLeast(0L)
    val totalSeconds = safe / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    val tenths = (safe % 1000L) / 100L
    return "%02d:%02d.%d".format(minutes, seconds, tenths)
}

fun formatDurationShort(ms: Long): String {
    val safe = ms.coerceAtLeast(0L)
    val totalSeconds = safe / 1000L
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "%d:%02d".format(minutes, seconds)
}
