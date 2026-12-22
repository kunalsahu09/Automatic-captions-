package com.example.data

import android.content.Context
import androidx.annotation.Keep
import com.example.R
import com.example.firebase.OperationType
import com.example.firebase.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

@Keep
@IgnoreExtraProperties
data class FirestoreUserPreferences(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String? = null,
    val preferredLanguage: String = CaptionLanguage.HINGLISH.name,
    val defaultTemplateId: String = CaptionTemplates.defaultTemplate.id,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FirestoreCaptionProject(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val durationMs: Long = 0L,
    val width: Long = 1080L,
    val height: Long = 1920L,
    val rotationDegrees: Long = 0L,
    val language: String = CaptionLanguage.HINGLISH.name,
    val segmentCount: Long = 0L,
    val captions: List<Map<String, Any>> = emptyList(),
    val style: Map<String, Any> = emptyMap(),
    val localVideoUri: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

class CloudProjectRepository(private val db: FirebaseFirestore) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun observeProjects(): Flow<List<SavedProjectSummary>> = flow {
        val uid = requireUserId()
        val path = "users/$uid/projects"
        emitAll(
            db.collection("users")
                .document(uid)
                .collection("projects")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FirestoreCaptionProject::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).map { it.toSummary() }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observePreferences(): Flow<FirestoreUserPreferences?> = flow {
        val uid = requireUserId()
        val path = "users/$uid"
        emitAll(
            db.collection("users")
                .document(uid)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(
                        FirestoreUserPreferences::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun savePreferences(
        preferredLanguage: CaptionLanguage,
        defaultTemplateId: String,
        displayName: String?
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            docPath = docRef.path
            val safeTemplate = defaultTemplateId.trim().take(64).ifBlank { CaptionTemplates.defaultTemplate.id }
            val safeDisplayName = displayName?.trim()?.take(120)?.takeIf { it.isNotEmpty() }

            val existingSnap = docRef.get().await()
            if (existingSnap.exists()) {
                val updates = buildMap<String, Any> {
                    put("preferredLanguage", preferredLanguage.name)
                    put("defaultTemplateId", safeTemplate)
                    if (safeDisplayName != null) put("displayName", safeDisplayName)
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.update(updates).await()
            } else {
                val payload = buildMap<String, Any?> {
                    put("userId", uid)
                    put("displayName", safeDisplayName)
                    put("preferredLanguage", preferredLanguage.name)
                    put("defaultTemplateId", safeTemplate)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }.filterValues { it != null }
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveProject(
        id: String,
        metadata: VideoMetadata,
        language: CaptionLanguage,
        segments: List<CaptionSegment>,
        style: CaptionStyle
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$id"
        return try {
            val uid = requireUserId()
            require(id.isNotBlank()) { "Project ID must not be blank" }
            val docRef = db.collection("users").document(uid).collection("projects").document(id)
            docPath = docRef.path

            val safeTitle = metadata.displayName.trim().take(200).ifBlank { "Untitled Video" }
            val safeDuration = metadata.durationMs.coerceIn(0L, 86_400_000L)
            val safeWidth = metadata.width.coerceIn(1, 10_000).toLong()
            val safeHeight = metadata.height.coerceIn(1, 10_000).toLong()
            val safeRotation = ((metadata.rotationDegrees % 360) + 360) % 360
            val boundedSegments = segments.take(400)
            val captionMaps = boundedSegments.map { it.toFirestoreMap() }
            val styleMap = style.toFirestoreMap()
            val safeUri = metadata.uriString.take(1000).takeIf { it.isNotBlank() }

            val existingSnap = docRef.get().await()
            if (existingSnap.exists()) {
                val updates = buildMap<String, Any> {
                    put("title", safeTitle)
                    put("durationMs", safeDuration)
                    put("width", safeWidth)
                    put("height", safeHeight)
                    put("rotationDegrees", safeRotation.toLong())
                    put("language", language.name)
                    put("segmentCount", boundedSegments.size.toLong())
                    put("captions", captionMaps)
                    put("style", styleMap)
                    if (safeUri != null) put("localVideoUri", safeUri)
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.update(updates).await()
            } else {
                val payload = buildMap<String, Any?> {
                    put("userId", uid)
                    put("title", safeTitle)
                    put("durationMs", safeDuration)
                    put("width", safeWidth)
                    put("height", safeHeight)
                    put("rotationDegrees", safeRotation.toLong())
                    put("language", language.name)
                    put("segmentCount", boundedSegments.size.toLong())
                    put("captions", captionMaps)
                    put("style", styleMap)
                    put("localVideoUri", safeUri)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }.filterValues { it != null }
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteProject(projectId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/projects/$projectId"
        return try {
            val uid = requireUserId()
            require(projectId.isNotBlank()) { "Project ID must not be blank" }
            val docRef = db.collection("users").document(uid).collection("projects").document(projectId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    private fun CaptionSegment.toFirestoreMap(): Map<String, Any> = mapOf(
        "startMs" to startMs,
        "endMs" to endMs,
        "text" to text,
        "words" to words.take(60).map { w ->
            mapOf(
                "text" to w.text,
                "startMs" to w.startMs,
                "endMs" to w.endMs
            )
        }
    )

    private fun CaptionStyle.toFirestoreMap(): Map<String, Any> = mapOf(
        "templateId" to templateId.take(64),
        "fontId" to font.id.take(64),
        "fontSizeSp" to fontSizeSp.toDouble().coerceIn(8.0, 80.0),
        "textColorArgb" to textColorArgb,
        "highlightColorArgb" to highlightColorArgb,
        "highlightBoxColorArgb" to highlightBoxColorArgb,
        "backgroundColorArgb" to backgroundColorArgb,
        "outlineColorArgb" to outlineColorArgb,
        "outlineEnabled" to outlineEnabled,
        "outlineWidthPx" to outlineWidthPx.toDouble().coerceIn(0.0, 24.0),
        "shadowEnabled" to shadowEnabled,
        "bold" to isBold,
        "italic" to isItalic,
        "uppercase" to isUppercase,
        "position" to position.name,
        "wordByWordHighlight" to wordByWordHighlight,
        "animation" to animation.name
    )

    private fun FirestoreCaptionProject.toSummary(): SavedProjectSummary {
        val lang = enumValues<CaptionLanguage>().firstOrNull { it.name == language }
            ?: CaptionLanguage.HINGLISH

        val decodedSegments = captions.mapNotNull { segMap ->
            val text = (segMap["text"] as? String).orEmpty()
            val startMs = (segMap["startMs"] as? Number)?.toLong() ?: 0L
            val endMs = (segMap["endMs"] as? Number)?.toLong() ?: (startMs + 1000L)
            val rawWords = segMap["words"] as? List<*>
            val words = rawWords?.mapNotNull { entry ->
                val wMap = entry as? Map<*, *> ?: return@mapNotNull null
                val wt = (wMap["text"] as? String)?.trim().orEmpty()
                if (wt.isEmpty()) return@mapNotNull null
                CaptionWord(
                    text = wt,
                    startMs = (wMap["startMs"] as? Number)?.toLong() ?: startMs,
                    endMs = (wMap["endMs"] as? Number)?.toLong() ?: endMs
                )
            } ?: emptyList()

            if (text.isBlank() && words.isEmpty()) null
            else CaptionSegment(
                id = UUID.randomUUID().toString(),
                startMs = startMs,
                endMs = endMs,
                text = text,
                words = words
            )
        }

        val decodedStyle = CaptionStyle(
            templateId = (style["templateId"] as? String) ?: "viral_reels",
            font = CaptionFont.fromId((style["fontId"] as? String) ?: CaptionFont.ANTON.id),
            fontSizeSp = (style["fontSizeSp"] as? Number)?.toFloat() ?: 26f,
            textColorArgb = (style["textColorArgb"] as? Number)?.toLong() ?: 0xFFFFFFFFL,
            highlightColorArgb = (style["highlightColorArgb"] as? Number)?.toLong() ?: 0xFFFACC15L,
            highlightBoxColorArgb = (style["highlightBoxColorArgb"] as? Number)?.toLong() ?: 0x00000000L,
            backgroundColorArgb = (style["backgroundColorArgb"] as? Number)?.toLong() ?: 0x99000000L,
            outlineColorArgb = (style["outlineColorArgb"] as? Number)?.toLong() ?: 0xFF000000L,
            outlineEnabled = (style["outlineEnabled"] as? Boolean) ?: true,
            outlineWidthPx = (style["outlineWidthPx"] as? Number)?.toFloat() ?: 5f,
            shadowEnabled = (style["shadowEnabled"] as? Boolean) ?: true,
            isBold = (style["bold"] as? Boolean) ?: true,
            isItalic = (style["italic"] as? Boolean) ?: false,
            isUppercase = (style["uppercase"] as? Boolean) ?: true,
            position = enumValues<CaptionPosition>()
                .firstOrNull { it.name == (style["position"] as? String) }
                ?: CaptionPosition.BOTTOM,
            wordByWordHighlight = (style["wordByWordHighlight"] as? Boolean) ?: true,
            animation = enumValues<CaptionAnimation>()
                .firstOrNull { it.name == (style["animation"] as? String) }
                ?: CaptionAnimation.POP
        )

        return SavedProjectSummary(
            id = id,
            title = title,
            videoUri = localVideoUri.orEmpty(),
            durationMs = durationMs,
            width = width.toInt(),
            height = height.toInt(),
            rotationDegrees = rotationDegrees.toInt(),
            fileSizeBytes = 0L,
            language = lang,
            segmentCount = decodedSegments.size,
            segments = decodedSegments,
            style = decodedStyle,
            updatedAtMs = updatedAt?.toDate()?.time ?: System.currentTimeMillis()
        )
    }
}
