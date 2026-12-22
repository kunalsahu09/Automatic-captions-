package com.example.data

object CaptionTemplates {
    val all: List<CaptionTemplate> = listOf(
        CaptionTemplate(
            id = "viral_reels",
            name = "Viral Reels",
            badge = "HOT",
            samplePreview = "YE TRICK OP HAI",
            style = CaptionStyle(
                templateId = "viral_reels",
                font = CaptionFont.ANTON,
                fontSizeSp = 28f,
                textColorArgb = 0xFFFFFFFFL,
                highlightColorArgb = 0xFFFACC15L,
                highlightBoxColorArgb = 0x00000000L,
                backgroundColorArgb = 0x00000000L,
                outlineColorArgb = 0xFF000000L,
                outlineEnabled = true,
                outlineWidthPx = 7f,
                shadowEnabled = true,
                isBold = true,
                isItalic = false,
                isUppercase = true,
                position = CaptionPosition.CENTER,
                wordByWordHighlight = true,
                animation = CaptionAnimation.POP
            )
        ),
        CaptionTemplate(
            id = "podcast",
            name = "Podcast Pro",
            badge = "CLEAN",
            samplePreview = "Asli baat yeh hai",
            style = CaptionStyle(
                templateId = "podcast",
                font = CaptionFont.POPPINS,
                fontSizeSp = 22f,
                textColorArgb = 0xFFF8FAFCL,
                highlightColorArgb = 0xFFFFFFFFL,
                highlightBoxColorArgb = 0xFF7C3AEDL,
                backgroundColorArgb = 0xCC0D0E18L,
                outlineColorArgb = 0xFF000000L,
                outlineEnabled = false,
                outlineWidthPx = 0f,
                shadowEnabled = true,
                isBold = true,
                isItalic = false,
                isUppercase = false,
                position = CaptionPosition.BOTTOM,
                wordByWordHighlight = true,
                animation = CaptionAnimation.SLIDE_UP
            )
        ),
        CaptionTemplate(
            id = "gaming",
            name = "Gaming Neon",
            badge = "RGB",
            samplePreview = "CLUTCH MOMENT",
            style = CaptionStyle(
                templateId = "gaming",
                font = CaptionFont.BEBAS_NEUE,
                fontSizeSp = 30f,
                textColorArgb = 0xFFE2E8F0L,
                highlightColorArgb = 0xFF22D3EEL,
                highlightBoxColorArgb = 0xDD1E1B4BL,
                backgroundColorArgb = 0x80020617L,
                outlineColorArgb = 0xFF3B82F6L,
                outlineEnabled = true,
                outlineWidthPx = 5f,
                shadowEnabled = true,
                isBold = true,
                isItalic = true,
                isUppercase = true,
                position = CaptionPosition.BOTTOM,
                wordByWordHighlight = true,
                animation = CaptionAnimation.BOUNCE
            )
        ),
        CaptionTemplate(
            id = "cinematic",
            name = "Cinematic",
            badge = "FILM",
            samplePreview = "Ek nayi shuruat",
            style = CaptionStyle(
                templateId = "cinematic",
                font = CaptionFont.PLAYFAIR,
                fontSizeSp = 23f,
                textColorArgb = 0xFFFDE68AL,
                highlightColorArgb = 0xFFFFFFFFL,
                highlightBoxColorArgb = 0x00000000L,
                backgroundColorArgb = 0x00000000L,
                outlineColorArgb = 0xFF000000L,
                outlineEnabled = false,
                outlineWidthPx = 2f,
                shadowEnabled = true,
                isBold = false,
                isItalic = true,
                isUppercase = false,
                position = CaptionPosition.BOTTOM,
                wordByWordHighlight = false,
                animation = CaptionAnimation.FADE
            )
        ),
        CaptionTemplate(
            id = "minimal",
            name = "Minimal",
            badge = "STUDIO",
            samplePreview = "Simple & crisp",
            style = CaptionStyle(
                templateId = "minimal",
                font = CaptionFont.INTER,
                fontSizeSp = 20f,
                textColorArgb = 0xFFFFFFFFL,
                highlightColorArgb = 0xFF93C5FDL,
                highlightBoxColorArgb = 0x00000000L,
                backgroundColorArgb = 0xB309090FL,
                outlineColorArgb = 0xFF000000L,
                outlineEnabled = false,
                outlineWidthPx = 0f,
                shadowEnabled = false,
                isBold = false,
                isItalic = false,
                isUppercase = false,
                position = CaptionPosition.BOTTOM,
                wordByWordHighlight = true,
                animation = CaptionAnimation.FADE
            )
        ),
        CaptionTemplate(
            id = "trending",
            name = "Trending Pop",
            badge = "SHORTS",
            samplePreview = "WAIT FOR IT",
            style = CaptionStyle(
                templateId = "trending",
                font = CaptionFont.OSWALD,
                fontSizeSp = 27f,
                textColorArgb = 0xFFFFFFFFL,
                highlightColorArgb = 0xFF34D399L,
                highlightBoxColorArgb = 0xE6064E3BL,
                backgroundColorArgb = 0x00000000L,
                outlineColorArgb = 0xFF09090FL,
                outlineEnabled = true,
                outlineWidthPx = 6f,
                shadowEnabled = true,
                isBold = true,
                isItalic = false,
                isUppercase = true,
                position = CaptionPosition.CENTER,
                wordByWordHighlight = true,
                animation = CaptionAnimation.POP
            )
        )
    )

    val defaultTemplate: CaptionTemplate = all.first()

    fun byId(id: String): CaptionTemplate = all.find { it.id == id } ?: defaultTemplate

    val textColorSwatches: List<Long> = listOf(
        0xFFFFFFFFL, 0xFFFACC15L, 0xFF38BDF8L, 0xFFA78BFAL,
        0xFF34D399L, 0xFFFB7185L, 0xFFFDE68AL, 0xFF000000L
    )

    val highlightColorSwatches: List<Long> = listOf(
        0xFFFACC15L, 0xFF8B5CF6L, 0xFF3B82F6L, 0xFF22D3EEL,
        0xFF34D399L, 0xFFFB7185L, 0xFFF97316L, 0xFFFFFFFFL
    )

    val bgColorSwatches: List<Long> = listOf(
        0x00000000L, 0x99000000L, 0xCC0D0E18L, 0xB31E1B4BL,
        0xB31E3A8AL, 0xCC7C3AEDL, 0xCCFFFFFFL
    )

    val outlineColorSwatches: List<Long> = listOf(
        0xFF000000L, 0xFF3B82F6L, 0xFF8B5CF6L, 0xFFEC4899L,
        0xFFFFFFFFL
    )
}
