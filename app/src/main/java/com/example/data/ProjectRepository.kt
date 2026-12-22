package com.example.data

import android.content.Context
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONObject

data class SavedProjectSummary(
    val id: String,
    val title: String,
    val videoUri: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val rotationDegrees: Int,
    val fileSizeBytes: Long,
    val language: CaptionLanguage,
    val segmentCount: Int,
    val segments: List<CaptionSegment>,
    val style: CaptionStyle,
    val updatedAtMs: Long
) {
    fun toMetadata(): VideoMetadata = VideoMetadata(
        uriString = videoUri,
        displayName = title,
        durationMs = durationMs,
        width = width,
        height = height,
        rotationDegrees = rotationDegrees,
        fileSizeBytes = fileSizeBytes
    )
}

class ProjectRepository(context: Context) {
    private val dao = ProjectDatabase.getInstance(context).projectDao()

    val recentProjects: Flow<List<SavedProjectSummary>> = dao.observeAll().map { entities ->
        entities.map { entity -> entity.toSummary() }
    }

    suspend fun saveProject(
        id: String,
        metadata: VideoMetadata,
        language: CaptionLanguage,
        segments: List<CaptionSegment>,
        style: CaptionStyle
    ) {
        val entity = CaptionProjectEntity(
            id = id,
            title = metadata.displayName,
            videoUri = metadata.uriString,
            durationMs = metadata.durationMs,
            width = metadata.width,
            height = metadata.height,
            rotationDegrees = metadata.rotationDegrees,
            fileSizeBytes = metadata.fileSizeBytes,
            language = language.name,
            captionsJson = CaptionJsonCodec.encodeSegments(segments),
            styleJson = style.toJson().toString(),
            updatedAtMs = System.currentTimeMillis()
        )
        dao.upsert(entity)
    }

    suspend fun deleteProject(id: String) {
        dao.deleteById(id)
    }

    private fun CaptionProjectEntity.toSummary(): SavedProjectSummary {
        val decodedSegments = CaptionJsonCodec.decodeSegments(captionsJson)
        val decodedStyle = runCatching {
            CaptionStyle.fromJson(JSONObject(styleJson))
        }.getOrDefault(CaptionTemplates.defaultTemplate.style)
        val lang = runCatching {
            CaptionLanguage.valueOf(language)
        }.getOrDefault(CaptionLanguage.HINGLISH)

        return SavedProjectSummary(
            id = id,
            title = title,
            videoUri = videoUri,
            durationMs = durationMs,
            width = width,
            height = height,
            rotationDegrees = rotationDegrees,
            fileSizeBytes = fileSizeBytes,
            language = lang,
            segmentCount = decodedSegments.size,
            segments = decodedSegments,
            style = decodedStyle,
            updatedAtMs = updatedAtMs
        )
    }
}
