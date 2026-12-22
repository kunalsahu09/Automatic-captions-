package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AudioExtractor
import com.example.data.CaptionAiRepository
import com.example.data.CaptionLanguage
import com.example.data.CaptionSegment
import com.example.data.CaptionStyle
import com.example.data.CaptionTemplate
import com.example.data.CaptionTemplates
import com.example.data.CloudProjectRepository
import com.example.data.ExportResolution
import com.example.data.SavedProjectSummary
import com.example.ui.state.EditorTab
import com.example.ui.state.ExportState
import com.example.ui.state.StudioScreen
import com.example.ui.state.StudioUiState
import com.example.ui.state.TranscriptionState
import com.example.video.VideoExporter
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

private const val TAG = "StudioViewModel"

class StudioViewModel(
    private val application: Application,
    private val cloudRepository: CloudProjectRepository,
    private val userDisplayName: String?
) : ViewModel() {

    private val aiRepository = CaptionAiRepository()
    private val videoExporter = VideoExporter(application)

    private val _uiState = MutableStateFlow(StudioUiState(userDisplayName = userDisplayName))
    val uiState: StateFlow<StudioUiState> = _uiState.asStateFlow()

    private var saveJob: Job? = null
    private var prefsJob: Job? = null
    private var transcriptionJob: Job? = null
    private var observerJobs: MutableList<Job> = mutableListOf()

    init {
        startCloudObservers()
    }

    private fun startCloudObservers() {
        observerJobs.forEach { it.cancel() }
        observerJobs.clear()

        observerJobs += viewModelScope.launch {
            cloudRepository.observeProjects()
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val rootError = firestoreError ?: error
                    _uiState.update {
                        it.copy(
                            cloudErrorMessage = rootError.message
                                ?: "Failed to sync cloud projects."
                        )
                    }
                }
                .collect { projects ->
                    _uiState.update {
                        it.copy(
                            recentProjects = projects,
                            cloudErrorMessage = null
                        )
                    }
                }
        }

        observerJobs += viewModelScope.launch {
            cloudRepository.observePreferences()
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    Log.w(TAG, "Failed to observe user preferences", firestoreError ?: error)
                }
                .collect { prefs ->
                    if (prefs != null && _uiState.value.screen == StudioScreen.HOME) {
                        val lang = enumValues<CaptionLanguage>()
                            .firstOrNull { it.name == prefs.preferredLanguage }
                            ?: CaptionLanguage.HINGLISH
                        val template = CaptionTemplates.byId(prefs.defaultTemplateId)
                        _uiState.update {
                            it.copy(
                                selectedLanguage = lang,
                                style = template.style
                            )
                        }
                    }
                }
        }
    }

    fun prepareForSignOut() {
        saveJob?.cancel()
        prefsJob?.cancel()
        transcriptionJob?.cancel()
        videoExporter.cancel()
        observerJobs.forEach { it.cancel() }
        observerJobs.clear()
    }

    fun selectLanguage(language: CaptionLanguage) {
        _uiState.update { it.copy(selectedLanguage = language) }
        scheduleSave()
        schedulePreferencesSave()
    }

    fun selectTab(tab: EditorTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun consumeMessage() {
        _uiState.update { it.copy(userMessage = null) }
    }

    fun importVideo(uri: Uri) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    transcriptionState = TranscriptionState.Processing("Importing video..."),
                    userMessage = null
                )
            }
            try {
                val cachedFile = AudioExtractor.copyVideoToCache(application, uri)
                val cachedUri = Uri.fromFile(cachedFile)
                val rawMeta = AudioExtractor.readVideoMetadata(application, cachedUri)
                val originalMeta = AudioExtractor.readVideoMetadata(application, uri)
                val metadata = rawMeta.copy(
                    displayName = originalMeta.displayName.ifBlank { rawMeta.displayName },
                    fileSizeBytes = if (originalMeta.fileSizeBytes > 0) originalMeta.fileSizeBytes else cachedFile.length()
                )
                val waveform = AudioExtractor.sampleWaveform(application, cachedUri)
                val newProjectId = UUID.randomUUID().toString()

                _uiState.update {
                    it.copy(
                        screen = StudioScreen.EDITOR,
                        activeTab = EditorTab.CAPTIONS,
                        projectId = newProjectId,
                        videoMetadata = metadata,
                        segments = emptyList(),
                        selectedSegmentId = null,
                        waveform = waveform,
                        playbackPositionMs = 0L,
                        isPlaying = false,
                        transcriptionState = TranscriptionState.Idle,
                        exportState = ExportState.Idle,
                        showExportSheet = false
                    )
                }
                scheduleSave()
                generateCaptions()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to import video", e)
                _uiState.update {
                    it.copy(
                        transcriptionState = TranscriptionState.Idle,
                        userMessage = e.localizedMessage ?: "Failed to import selected video."
                    )
                }
            }
        }
    }

    fun openProject(summary: SavedProjectSummary) {
        if (summary.videoUri.isBlank()) {
            _uiState.update {
                it.copy(userMessage = "Video file is stored locally on the original device. Import it to edit captions.")
            }
            return
        }
        val uri = Uri.parse(summary.videoUri)
        if (uri.scheme == "file" && !File(uri.path.orEmpty()).exists()) {
            _uiState.update {
                it.copy(userMessage = "Original cached video is no longer available. Please import it again.")
            }
            return
        }
        viewModelScope.launch {
            val waveform = AudioExtractor.sampleWaveform(application, uri)
            _uiState.update {
                it.copy(
                    screen = StudioScreen.EDITOR,
                    activeTab = EditorTab.CAPTIONS,
                    projectId = summary.id,
                    videoMetadata = summary.toMetadata(),
                    selectedLanguage = summary.language,
                    segments = summary.segments,
                    selectedSegmentId = summary.segments.firstOrNull()?.id,
                    style = summary.style,
                    waveform = waveform,
                    playbackPositionMs = 0L,
                    isPlaying = false,
                    transcriptionState = if (summary.segments.isNotEmpty()) {
                        TranscriptionState.Success(summary.language.label, summary.segments.size)
                    } else TranscriptionState.Idle,
                    exportState = ExportState.Idle,
                    showExportSheet = false
                )
            }
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            cloudRepository.deleteProject(projectId)
                .onSuccess {
                    _uiState.update { it.copy(userMessage = "Project deleted from cloud.") }
                }
                .onFailure { e ->
                    _uiState.update {
                        it.copy(userMessage = e.localizedMessage ?: "Could not delete project.")
                    }
                }
        }
    }

    fun navigateHome() {
        transcriptionJob?.cancel()
        videoExporter.cancel()
        _uiState.update {
            it.copy(
                screen = StudioScreen.HOME,
                isPlaying = false,
                showExportSheet = false
            )
        }
    }

    fun generateCaptions() {
        val meta = _uiState.value.videoMetadata ?: return
        val language = _uiState.value.selectedLanguage
        val videoUri = Uri.parse(meta.uriString)

        transcriptionJob?.cancel()
        transcriptionJob = viewModelScope.launch {
            _uiState.update {
                it.copy(transcriptionState = TranscriptionState.Processing("Preparing audio track..."))
            }
            try {
                val result = aiRepository.transcribeVideo(
                    context = application,
                    videoUri = videoUri,
                    durationMs = meta.durationMs,
                    language = language,
                    onStatus = { status ->
                        _uiState.update {
                            it.copy(transcriptionState = TranscriptionState.Processing(status))
                        }
                    }
                )
                _uiState.update {
                    it.copy(
                        segments = result.segments,
                        selectedSegmentId = result.segments.firstOrNull()?.id,
                        transcriptionState = TranscriptionState.Success(
                            detectedLanguage = result.detectedLanguage,
                            segmentCount = result.segments.size
                        ),
                        userMessage = if (result.segments.isEmpty()) {
                            "No clear speech detected. You can add captions manually anytime."
                        } else {
                            "Generated ${result.segments.size} ${language.label} captions."
                        }
                    )
                }
                scheduleSave()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Auto-caption transcription failed", e)
                _uiState.update {
                    it.copy(
                        transcriptionState = TranscriptionState.Error(
                            e.localizedMessage ?: "Failed to generate captions. Please try again."
                        )
                    )
                }
            }
        }
    }

    fun updatePlaybackPosition(positionMs: Long) {
        _uiState.update { it.copy(playbackPositionMs = positionMs.coerceAtLeast(0L)) }
    }

    fun setPlaying(playing: Boolean) {
        _uiState.update { it.copy(isPlaying = playing) }
    }

    fun selectSegment(id: String?) {
        _uiState.update { it.copy(selectedSegmentId = id) }
    }

    fun updateSegmentText(id: String, newText: String) {
        _uiState.update { state ->
            state.copy(
                segments = state.segments.map { seg ->
                    if (seg.id == id) seg.withUpdatedText(newText) else seg
                }
            )
        }
        scheduleSave()
    }

    fun updateSegmentTiming(id: String, newStartMs: Long, newEndMs: Long) {
        val duration = _uiState.value.videoMetadata?.durationMs ?: Long.MAX_VALUE
        val minSpan = 300L
        _uiState.update { state ->
            val updated = state.segments.map { seg ->
                if (seg.id == id) {
                    val s = newStartMs.coerceIn(0L, (duration - minSpan).coerceAtLeast(0L))
                    val e = newEndMs.coerceIn(s + minSpan, duration)
                    seg.copy(startMs = s, endMs = e).withUpdatedText(seg.text)
                } else seg
            }.sortedBy { it.startMs }
            state.copy(segments = updated)
        }
        scheduleSave()
    }

    fun splitSegment(id: String) {
        _uiState.update { state ->
            val index = state.segments.indexOfFirst { it.id == id }
            if (index < 0) return@update state
            val seg = state.segments[index]
            if (seg.endMs - seg.startMs < 600L) return@update state

            val words = seg.text.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
            val splitWordIdx = if (words.size >= 2) words.size / 2 else 1
            val firstText = if (words.size >= 2) words.take(splitWordIdx).joinToString(" ") else seg.text
            val secondText = if (words.size >= 2) words.drop(splitWordIdx).joinToString(" ") else seg.text

            val playhead = state.playbackPositionMs
            val splitTime = if (playhead in (seg.startMs + 280L)..(seg.endMs - 280L)) {
                playhead
            } else {
                seg.startMs + (seg.endMs - seg.startMs) / 2L
            }

            val first = CaptionSegment(
                startMs = seg.startMs,
                endMs = splitTime,
                text = firstText
            ).withUpdatedText(firstText)
            val second = CaptionSegment(
                startMs = splitTime,
                endMs = seg.endMs,
                text = secondText
            ).withUpdatedText(secondText)

            val mutable = state.segments.toMutableList()
            mutable.removeAt(index)
            mutable.add(index, second)
            mutable.add(index, first)

            state.copy(
                segments = mutable,
                selectedSegmentId = first.id,
                userMessage = "Caption split into two clips."
            )
        }
        scheduleSave()
    }

    fun mergeWithNext(id: String) {
        _uiState.update { state ->
            val index = state.segments.indexOfFirst { it.id == id }
            if (index < 0 || index >= state.segments.lastIndex) return@update state
            val current = state.segments[index]
            val next = state.segments[index + 1]
            val combinedText = listOf(current.text.trim(), next.text.trim())
                .filter { it.isNotBlank() }
                .joinToString(" ")
            val merged = CaptionSegment(
                id = current.id,
                startMs = minOf(current.startMs, next.startMs),
                endMs = maxOf(current.endMs, next.endMs),
                text = combinedText
            ).withUpdatedText(combinedText)

            val mutable = state.segments.toMutableList()
            mutable[index] = merged
            mutable.removeAt(index + 1)

            state.copy(
                segments = mutable,
                selectedSegmentId = merged.id,
                userMessage = "Captions merged."
            )
        }
        scheduleSave()
    }

    fun deleteSegment(id: String) {
        _uiState.update { state ->
            val filtered = state.segments.filterNot { it.id == id }
            val nextSelected = if (state.selectedSegmentId == id) {
                filtered.firstOrNull()?.id
            } else state.selectedSegmentId
            state.copy(
                segments = filtered,
                selectedSegmentId = nextSelected,
                userMessage = "Caption deleted."
            )
        }
        scheduleSave()
    }

    fun addCaptionAtPlayhead() {
        val meta = _uiState.value.videoMetadata ?: return
        val start = _uiState.value.playbackPositionMs.coerceIn(0L, (meta.durationMs - 500L).coerceAtLeast(0L))
        val end = (start + 2000L).coerceAtMost(meta.durationMs)
        val newSeg = CaptionSegment(
            startMs = start,
            endMs = end.coerceAtLeast(start + 400L),
            text = "New caption"
        ).withUpdatedText("New caption")

        _uiState.update { state ->
            state.copy(
                segments = (state.segments + newSeg).sortedBy { it.startMs },
                selectedSegmentId = newSeg.id
            )
        }
        scheduleSave()
    }

    fun applyTemplate(template: CaptionTemplate) {
        _uiState.update { it.copy(style = template.style) }
        scheduleSave()
        schedulePreferencesSave()
    }

    fun updateStyle(transform: (CaptionStyle) -> CaptionStyle) {
        _uiState.update { it.copy(style = transform(it.style)) }
        scheduleSave()
    }

    fun openExportSheet() {
        _uiState.update {
            it.copy(
                showExportSheet = true,
                isPlaying = false
            )
        }
    }

    fun closeExportSheet() {
        if (_uiState.value.exportState is ExportState.Exporting) return
        _uiState.update { it.copy(showExportSheet = false) }
    }

    fun setExportResolution(resolution: ExportResolution) {
        _uiState.update { it.copy(exportResolution = resolution) }
    }

    fun startExport() {
        val state = _uiState.value
        val meta = state.videoMetadata ?: return
        val uri = Uri.parse(meta.uriString)
        val resolution = state.exportResolution

        _uiState.update {
            it.copy(exportState = ExportState.Exporting(progress = 0f, resolution = resolution))
        }

        videoExporter.startExport(
            videoUri = uri,
            metadata = meta,
            segments = state.segments,
            style = state.style,
            resolution = resolution,
            onProgress = { progress ->
                _uiState.update { current ->
                    if (current.exportState is ExportState.Exporting) {
                        current.copy(exportState = ExportState.Exporting(progress, resolution))
                    } else current
                }
            },
            onSuccess = { output ->
                _uiState.update {
                    it.copy(
                        exportState = ExportState.Ready(
                            shareUri = output.shareUri,
                            cachePath = output.cacheFile.absolutePath,
                            galleryUri = null,
                            resolution = output.resolution,
                            savedToGallery = false
                        )
                    )
                }
            },
            onError = { message ->
                _uiState.update {
                    it.copy(exportState = ExportState.Error(message))
                }
            }
        )
    }

    fun cancelExport() {
        videoExporter.cancel()
        _uiState.update { it.copy(exportState = ExportState.Idle) }
    }

    fun saveExportToGallery() {
        val ready = _uiState.value.exportState as? ExportState.Ready ?: return
        val meta = _uiState.value.videoMetadata ?: return
        if (ready.savedToGallery) return

        viewModelScope.launch {
            try {
                val galleryUri = VideoExporter.saveVideoToGallery(
                    context = application,
                    sourceFile = File(ready.cachePath),
                    displayTitle = meta.displayName
                )
                _uiState.update {
                    it.copy(
                        exportState = ready.copy(galleryUri = galleryUri, savedToGallery = true),
                        userMessage = "Saved to Movies/SubSpark in Gallery!"
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed saving video to Gallery", e)
                _uiState.update {
                    it.copy(userMessage = e.localizedMessage ?: "Failed to save video to Gallery.")
                }
            }
        }
    }

    fun resetExportState() {
        _uiState.update { it.copy(exportState = ExportState.Idle) }
    }

    private fun scheduleSave() {
        val state = _uiState.value
        val projectId = state.projectId ?: return
        val meta = state.videoMetadata ?: return
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(550L)
            cloudRepository.saveProject(
                id = projectId,
                metadata = meta,
                language = state.selectedLanguage,
                segments = state.segments,
                style = state.style
            ).onFailure { e ->
                _uiState.update {
                    it.copy(userMessage = e.localizedMessage ?: "Failed to sync project changes.")
                }
            }
        }
    }

    private fun schedulePreferencesSave() {
        val state = _uiState.value
        prefsJob?.cancel()
        prefsJob = viewModelScope.launch {
            delay(300L)
            cloudRepository.savePreferences(
                preferredLanguage = state.selectedLanguage,
                defaultTemplateId = state.style.templateId,
                displayName = state.userDisplayName
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        videoExporter.cancel()
    }
}
