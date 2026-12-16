package com.example.ui

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.EmotionAnalysis
import com.example.ai.GeminiVoiceService
import com.example.audio.AudioExportFormat
import com.example.audio.AudioExportManager
import com.example.audio.AudioPlayerManager
import com.example.audio.ExternalApiTtsClient
import com.example.audio.ExternalRemoteVoice
import com.example.audio.OfflineLocaleStatus
import com.example.audio.OfflineTtsManager
import com.example.audio.OfflineVoiceOption
import com.example.audio.PlaybackState
import com.example.audio.RecordingState
import com.example.audio.VoiceRecorderManager
import com.example.data.ApiKeyVault
import com.example.data.ExternalApiConfigEntity
import com.example.data.FirestoreSyncRepository
import com.example.data.GeneratedClipEntity
import com.example.data.SwaraDatabase
import com.example.data.SwaraRepository
import com.example.data.VoiceModelEntity
import com.example.data.VoiceReviewEntity
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

sealed interface AsyncUiState<out T> {
    data object Idle : AsyncUiState<Nothing>
    data object Loading : AsyncUiState<Nothing>
    data class Success<T>(val data: T, val note: String? = null) : AsyncUiState<T>
    data class Error(val message: String) : AsyncUiState<Nothing>
}

class SwaraViewModel(
    appContext: Context,
    private val firestoreSync: FirestoreSyncRepository,
    private val currentUserId: String,
    private val currentUserDisplayName: String
) : ViewModel() {
    companion object {
        private const val TAG = "SwaraViewModel"
    }

    private val database = SwaraDatabase.getInstance(appContext.applicationContext)
    private val keyVault = ApiKeyVault(appContext.applicationContext)
    private val geminiService = GeminiVoiceService()
    private val offlineTtsManager = OfflineTtsManager(appContext.applicationContext)
    private val externalClient = ExternalApiTtsClient()

    val recorderManager = VoiceRecorderManager(appContext.applicationContext)
    val playerManager = AudioPlayerManager()

    private val repository = SwaraRepository(
        context = appContext.applicationContext,
        dao = database.swaraDao(),
        keyVault = keyVault,
        geminiService = geminiService,
        offlineTtsManager = offlineTtsManager,
        externalClient = externalClient
    )

    val voices: StateFlow<List<VoiceModelEntity>> = repository.voices
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val clips: StateFlow<List<GeneratedClipEntity>> = repository.clips
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val reviews: StateFlow<List<VoiceReviewEntity>> = repository.reviews
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val apiConfigs: StateFlow<List<ExternalApiConfigEntity>> = repository.apiConfigs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recordingState: StateFlow<RecordingState> = recorderManager.state
    val playbackState: StateFlow<PlaybackState> = playerManager.state

    private val _selectedVoiceId = MutableStateFlow<String?>("pack_hindi_aarav")
    val selectedVoiceId: StateFlow<String?> = _selectedVoiceId.asStateFlow()

    private val _scriptText = MutableStateFlow(
        "Aaj ki video mein hum dekhenge kaise ek simple AI script aapke channel ko next level le ja sakti hai!"
    )
    val scriptText: StateFlow<String> = _scriptText.asStateFlow()

    private val _selectedVibe = MutableStateFlow("Creator Hype")
    val selectedVibe: StateFlow<String> = _selectedVibe.asStateFlow()

    private val _selectedEmotion = MutableStateFlow("Auto")
    val selectedEmotion: StateFlow<String> = _selectedEmotion.asStateFlow()

    private val _emotionIntensity = MutableStateFlow("Expressive")
    val emotionIntensity: StateFlow<String> = _emotionIntensity.asStateFlow()

    private val _detectedEmotionCue = MutableStateFlow<String?>(null)
    val detectedEmotionCue: StateFlow<String?> = _detectedEmotionCue.asStateFlow()

    private val _emotionState = MutableStateFlow<AsyncUiState<EmotionAnalysis>>(AsyncUiState.Idle)
    val emotionState: StateFlow<AsyncUiState<EmotionAnalysis>> = _emotionState.asStateFlow()

    private val _pitch = MutableStateFlow(1.0f)
    val pitch: StateFlow<Float> = _pitch.asStateFlow()

    private val _speed = MutableStateFlow(1.02f)
    val speed: StateFlow<Float> = _speed.asStateFlow()

    private val _preferOffline = MutableStateFlow(false)
    val preferOffline: StateFlow<Boolean> = _preferOffline.asStateFlow()

    private val _ttsState = MutableStateFlow<AsyncUiState<GeneratedClipEntity>>(AsyncUiState.Idle)
    val ttsState: StateFlow<AsyncUiState<GeneratedClipEntity>> = _ttsState.asStateFlow()

    private val _polishState = MutableStateFlow<AsyncUiState<String>>(AsyncUiState.Idle)
    val polishState: StateFlow<AsyncUiState<String>> = _polishState.asStateFlow()

    private val _cloneState = MutableStateFlow<AsyncUiState<VoiceModelEntity>>(AsyncUiState.Idle)
    val cloneState: StateFlow<AsyncUiState<VoiceModelEntity>> = _cloneState.asStateFlow()

    private val _pendingSampleFile = MutableStateFlow<File?>(null)
    val pendingSampleFile: StateFlow<File?> = _pendingSampleFile.asStateFlow()

    private val _offlineLocales = MutableStateFlow<List<OfflineLocaleStatus>>(emptyList())
    val offlineLocales: StateFlow<List<OfflineLocaleStatus>> = _offlineLocales.asStateFlow()

    private val _offlineVoices = MutableStateFlow<List<OfflineVoiceOption>>(emptyList())
    val offlineVoices: StateFlow<List<OfflineVoiceOption>> = _offlineVoices.asStateFlow()

    private val _selectedOfflineVoiceId = MutableStateFlow<String?>(null)
    val selectedOfflineVoiceId: StateFlow<String?> = _selectedOfflineVoiceId.asStateFlow()

    private val _apiVoicesResult = MutableStateFlow<AsyncUiState<List<ExternalRemoteVoice>>>(AsyncUiState.Idle)
    val apiVoicesResult: StateFlow<AsyncUiState<List<ExternalRemoteVoice>>> = _apiVoicesResult.asStateFlow()

    private val _bannerMessage = MutableStateFlow<String?>(null)
    val bannerMessage: StateFlow<String?> = _bannerMessage.asStateFlow()

    private val _isExportingClip = MutableStateFlow(false)
    val isExportingClip: StateFlow<Boolean> = _isExportingClip.asStateFlow()

    init {
        viewModelScope.launch {
            repository.ensureSeedData()
            refreshOfflineStatuses()
        }
        startCloudSync()
    }

    private fun startCloudSync() {
        viewModelScope.launch {
            firestoreSync.observeUserVoices(currentUserId)
                .catch { error ->
                    handleCloudSyncError("voice profiles", error)
                }
                .collect { docs ->
                    repository.mergeSyncedVoices(docs)
                }
        }

        viewModelScope.launch {
            firestoreSync.observeUserClips(currentUserId)
                .catch { error ->
                    handleCloudSyncError("clip history", error)
                }
                .collect { docs ->
                    repository.mergeSyncedClips(docs)
                }
        }

        viewModelScope.launch {
            firestoreSync.observePublicPackReviews(currentUserId)
                .catch { error ->
                    handleCloudSyncError("community reviews", error)
                }
                .collect { docs ->
                    repository.mergeSyncedReviews(docs)
                }
        }
    }

    private fun handleCloudSyncError(scopeLabel: String, error: Throwable) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) {
            throw error
        }
        Log.e(TAG, "Cloud sync error for $scopeLabel", firestoreError ?: error)
        _bannerMessage.value = "Cloud sync paused for $scopeLabel (working offline locally)."
    }

    fun refreshOfflineStatuses() {
        viewModelScope.launch {
            _offlineLocales.value = repository.getOfflineLocaleStatuses()
            _offlineVoices.value = repository.getLocalOfflineVoices()
        }
    }

    fun selectOfflineVoice(voiceId: String?) {
        _selectedOfflineVoiceId.value = voiceId
    }

    fun openDeviceTtsInstaller(activityContext: Context) {
        val opened = repository.openDeviceTtsInstaller(activityContext)
        if (!opened) {
            _bannerMessage.value = "Open Android Settings > Accessibility > Text-to-speech output to download Indian HD voice packs."
        }
    }

    fun selectVoice(voice: VoiceModelEntity) {
        _selectedVoiceId.value = voice.id
        _pitch.value = voice.pitch
        _speed.value = voice.speed
    }

    fun updateScriptText(value: String) {
        _scriptText.value = value
        _detectedEmotionCue.value = null
        if (_ttsState.value is AsyncUiState.Error) {
            _ttsState.value = AsyncUiState.Idle
        }
    }

    fun applyQuickPrompt(script: String) {
        _scriptText.value = script
        _detectedEmotionCue.value = null
    }

    fun selectVibe(vibe: String) {
        _selectedVibe.value = vibe
    }

    fun selectEmotion(emotion: String) {
        _selectedEmotion.value = emotion
        _detectedEmotionCue.value = null
    }

    fun selectEmotionIntensity(intensity: String) {
        _emotionIntensity.value = intensity
    }

    fun autoInfuseEmotion(voice: VoiceModelEntity?) {
        val current = _scriptText.value.trim()
        if (current.isEmpty()) {
            _emotionState.value = AsyncUiState.Error("Enter a script first so AI can detect and add emotion.")
            return
        }
        viewModelScope.launch {
            _emotionState.value = AsyncUiState.Loading
            try {
                val analysis = repository.resolveEmotionForScript(
                    script = current,
                    requestedEmotion = _selectedEmotion.value,
                    intensity = _emotionIntensity.value,
                    accentStyle = voice?.accentStyle ?: "Indian Creator",
                    vibe = _selectedVibe.value,
                    allowNetwork = !_preferOffline.value
                )
                _scriptText.value = analysis.expressiveScript
                _detectedEmotionCue.value = "${analysis.emotion}: ${analysis.cueSummary}"
                _emotionState.value = AsyncUiState.Success(analysis)
                _bannerMessage.value = "Auto-Emotion: ${analysis.emotion} (${analysis.cueSummary})"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Auto-emotion analysis failed", e)
                _emotionState.value = AsyncUiState.Error(e.localizedMessage ?: "Unable to analyze emotion.")
            }
        }
    }

    fun updatePitch(value: Float) {
        _pitch.value = value
    }

    fun updateSpeed(value: Float) {
        _speed.value = value
    }

    fun resetToneDefaults() {
        _pitch.value = 1.0f
        _speed.value = 1.0f
    }

    fun setPreferOffline(offline: Boolean) {
        _preferOffline.value = offline
        _ttsState.value = AsyncUiState.Idle
    }

    fun clearBanner() {
        _bannerMessage.value = null
    }

    fun togglePlayClip(clip: GeneratedClipEntity) {
        if (clip.audioFilePath.isBlank() || !File(clip.audioFilePath).exists()) {
            _bannerMessage.value = "This synced clip's audio is on the original device. Tap Generate Voiceover to render it here."
            return
        }
        playerManager.togglePlay(clip.id, clip.audioFilePath)
    }

    fun isClipFileAvailable(clip: GeneratedClipEntity): Boolean {
        return clip.audioFilePath.isNotBlank() && File(clip.audioFilePath).exists()
    }

    fun notifyClipMissingForDownload() {
        _bannerMessage.value = "This synced clip's audio is on another device. Generate it here first to download."
    }

    fun downloadClipToDownloads(
        context: Context,
        clip: GeneratedClipEntity,
        format: AudioExportFormat,
        onComplete: () -> Unit
    ) {
        if (!isClipFileAvailable(clip)) {
            notifyClipMissingForDownload()
            return
        }
        viewModelScope.launch {
            _isExportingClip.value = true
            try {
                val result = AudioExportManager.saveToPublicDownloads(
                    context = context.applicationContext,
                    sourcePath = clip.audioFilePath,
                    voiceName = clip.voiceName,
                    format = format
                )
                _bannerMessage.value =
                    "Downloaded ${result.fileName} (${format.extension.uppercase()}) to ${result.locationLabel}."
                onComplete()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Audio download failed", e)
                _bannerMessage.value = e.localizedMessage
                    ?: "Could not export ${format.extension.uppercase()} audio."
            } finally {
                _isExportingClip.value = false
            }
        }
    }

    fun downloadClipToUri(
        context: Context,
        clip: GeneratedClipEntity,
        format: AudioExportFormat,
        targetUri: Uri,
        fileName: String,
        onComplete: () -> Unit
    ) {
        if (!isClipFileAvailable(clip)) {
            notifyClipMissingForDownload()
            return
        }
        viewModelScope.launch {
            _isExportingClip.value = true
            try {
                val result = AudioExportManager.saveToDocumentUri(
                    context = context.applicationContext,
                    sourcePath = clip.audioFilePath,
                    format = format,
                    targetUri = targetUri,
                    chosenFileName = fileName
                )
                _bannerMessage.value =
                    "Saved ${result.fileName} (${format.extension.uppercase()}) to ${result.locationLabel}."
                onComplete()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Audio folder save failed", e)
                _bannerMessage.value = e.localizedMessage
                    ?: "Could not save ${format.extension.uppercase()} file."
            } finally {
                _isExportingClip.value = false
            }
        }
    }

    fun stopActiveAudio() {
        playerManager.stop()
        if (recorderManager.state.value.isRecording) {
            recorderManager.stopRecording()
        }
    }

    fun polishScript(voice: VoiceModelEntity?) {
        val current = _scriptText.value.trim()
        if (current.isEmpty()) {
            _polishState.value = AsyncUiState.Error("Enter a few lines first before rewriting your script.")
            return
        }
        val targetAccent = voice?.accentStyle ?: "Delhi Urban Hindi"
        val vibe = _selectedVibe.value

        viewModelScope.launch {
            _polishState.value = AsyncUiState.Loading
            try {
                val polished = repository.polishScriptWithGemini(
                    rawText = current,
                    targetAccent = targetAccent,
                    vibe = vibe
                )
                _scriptText.value = polished
                _polishState.value = AsyncUiState.Success(polished)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Script polish failed", e)
                _polishState.value = AsyncUiState.Error(
                    e.localizedMessage ?: "Unable to rewrite script. Check your internet connection."
                )
            }
        }
    }

    fun generateSpeech(voice: VoiceModelEntity?, forceOffline: Boolean = false) {
        val text = _scriptText.value.trim()
        if (text.isEmpty()) {
            _ttsState.value = AsyncUiState.Error("Type or paste your creator script first.")
            return
        }
        if (voice == null) {
            _ttsState.value = AsyncUiState.Error("Select a voice model first.")
            return
        }

        val useOffline = forceOffline || _preferOffline.value
        viewModelScope.launch {
            _ttsState.value = AsyncUiState.Loading
            try {
                val result = repository.generateSpeechClip(
                    voice = voice,
                    script = text,
                    vibe = _selectedVibe.value,
                    selectedEmotion = _selectedEmotion.value,
                    emotionIntensity = _emotionIntensity.value,
                    pitch = _pitch.value,
                    speed = _speed.value,
                    preferOffline = useOffline,
                    preferredOfflineVoiceId = _selectedOfflineVoiceId.value
                )
                _detectedEmotionCue.value = "${result.emotion.emotion}: ${result.emotion.cueSummary}"
                _ttsState.value = AsyncUiState.Success(result.clip, result.fallbackNotice)
                if (!result.fallbackNotice.isNullOrBlank()) {
                    _bannerMessage.value = result.fallbackNotice
                }
                playerManager.playFile(result.clip.id, result.clip.audioFilePath)

                firestoreSync.syncClip(result.clip).onFailure { err ->
                    Log.w(TAG, "Clip cloud sync skipped/failed: ${err.message}")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "TTS generation failed", e)
                _ttsState.value = AsyncUiState.Error(
                    e.localizedMessage ?: "Speech generation failed. Try Offline Device mode or verify your device voice engine."
                )
            }
        }
    }

    fun startVoiceRecording() {
        _cloneState.value = AsyncUiState.Idle
        recorderManager.startRecording()
    }

    fun stopVoiceRecording() {
        val file = recorderManager.stopRecording()
        if (file != null) {
            _pendingSampleFile.value = file
        }
    }

    fun importAudioSample(uri: Uri) {
        viewModelScope.launch {
            try {
                val copied = repository.copyAudioUriToCloneFile(uri)
                _pendingSampleFile.value = copied
                _bannerMessage.value = "Audio sample loaded (${copied.length() / 1024} KB). Ready to clone!"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Audio import failed", e)
                _bannerMessage.value = e.localizedMessage ?: "Could not import audio file."
            }
        }
    }

    fun clearPendingSample() {
        _pendingSampleFile.value = null
        recorderManager.clearRecording()
        _cloneState.value = AsyncUiState.Idle
    }

    fun createVoiceClone(
        name: String,
        regionLabel: String,
        languageTag: String,
        analyzeWithGemini: Boolean
    ) {
        val sample = _pendingSampleFile.value
        if (sample == null || !sample.exists()) {
            _cloneState.value = AsyncUiState.Error("Record or upload a voice sample (at least 2 seconds) first.")
            return
        }
        if (name.isBlank()) {
            _cloneState.value = AsyncUiState.Error("Give your cloned voice a name.")
            return
        }

        viewModelScope.launch {
            _cloneState.value = AsyncUiState.Loading
            try {
                val (voice, warning) = repository.createVoiceClone(
                    name = name,
                    regionLabel = regionLabel,
                    languageTag = languageTag,
                    sampleFile = sample,
                    useGeminiAnalysis = analyzeWithGemini
                )
                _selectedVoiceId.value = voice.id
                _cloneState.value = AsyncUiState.Success(voice, warning)
                _pendingSampleFile.value = null
                recorderManager.clearRecording()

                val syncResult = firestoreSync.syncVoice(voice)
                if (syncResult.isFailure) {
                    _bannerMessage.value = warning
                        ?: "Clone saved locally (cloud sync pending)."
                } else if (warning != null) {
                    _bannerMessage.value = warning
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Voice clone failed", e)
                _cloneState.value = AsyncUiState.Error(e.localizedMessage ?: "Voice cloning failed.")
            }
        }
    }

    fun downloadPack(voice: VoiceModelEntity) {
        viewModelScope.launch {
            try {
                val updated = repository.downloadVoicePack(voice)
                firestoreSync.syncVoice(updated)
                _bannerMessage.value = "${updated.name} downloaded for offline & studio use."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Download pack failed", e)
                _bannerMessage.value = e.localizedMessage ?: "Pack download failed."
            }
        }
    }

    fun previewVoicePack(voice: VoiceModelEntity) {
        val path = voice.sampleFilePath
        if (!path.isNullOrBlank() && File(path).exists()) {
            playerManager.togglePlay(voice.id, path)
            return
        }
        viewModelScope.launch {
            try {
                val downloaded = repository.downloadVoicePack(voice)
                firestoreSync.syncVoice(downloaded)
                downloaded.sampleFilePath?.let { playerManager.playFile(downloaded.id, it) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Preview pack failed", e)
                _bannerMessage.value = e.localizedMessage ?: "Could not generate preview."
            }
        }
    }

    fun removePack(voice: VoiceModelEntity) {
        viewModelScope.launch {
            if (playbackState.value.activeItemId == voice.id) {
                playerManager.stop()
            }
            repository.removeDownloadedPack(voice)
            firestoreSync.deleteVoice(voice.id)
            _bannerMessage.value = "Removed local download for ${voice.name}."
        }
    }

    fun deleteCustomVoice(voice: VoiceModelEntity) {
        viewModelScope.launch {
            if (playbackState.value.activeItemId == voice.id) {
                playerManager.stop()
            }
            repository.deleteCustomVoice(voice)
            firestoreSync.deleteVoice(voice.id)
            if (_selectedVoiceId.value == voice.id) {
                _selectedVoiceId.value = "pack_hindi_aarav"
            }
        }
    }

    fun submitRating(voice: VoiceModelEntity, stars: Int, tag: String, comment: String) {
        viewModelScope.launch {
            val alias = currentUserDisplayName.ifBlank { "Creator" }
            val updatedVoice = repository.submitPackRating(
                voice = voice,
                stars = stars,
                tag = tag,
                comment = comment,
                authorName = "$alias (You)"
            )
            val reviewSync = firestoreSync.publishPackReview(
                voiceId = voice.id,
                authorAlias = alias,
                stars = stars,
                tag = tag,
                comment = comment
            )
            firestoreSync.syncVoice(updatedVoice)
            _bannerMessage.value = if (reviewSync.isSuccess) {
                "Thanks! Your $stars★ rating for ${voice.name} is live."
            } else {
                "Saved your $stars★ rating locally (will sync when online)."
            }
        }
    }

    fun deleteClip(clip: GeneratedClipEntity) {
        viewModelScope.launch {
            if (playbackState.value.activeItemId == clip.id) {
                playerManager.stop()
            }
            repository.deleteClip(clip)
            firestoreSync.deleteClip(clip.id)
        }
    }

    fun fetchElevenLabsVoices(apiKey: String) {
        if (apiKey.isBlank()) {
            _apiVoicesResult.value = AsyncUiState.Error("Enter your ElevenLabs API key first.")
            return
        }
        viewModelScope.launch {
            _apiVoicesResult.value = AsyncUiState.Loading
            try {
                val list = repository.fetchElevenLabsCatalog(apiKey)
                _apiVoicesResult.value = AsyncUiState.Success(list)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "ElevenLabs fetch failed", e)
                _apiVoicesResult.value = AsyncUiState.Error(e.localizedMessage ?: "Failed to fetch voices.")
            }
        }
    }

    fun resetApiFetchState() {
        _apiVoicesResult.value = AsyncUiState.Idle
    }

    fun saveExternalApiVoice(
        provider: String,
        displayName: String,
        apiKey: String,
        baseUrl: String,
        modelId: String,
        voiceId: String,
        voiceName: String,
        regionLabel: String,
        languageTag: String,
        isPaidPlan: Boolean,
        previewUrl: String? = null
    ) {
        viewModelScope.launch {
            try {
                val created = repository.saveExternalApiVoice(
                    provider = provider,
                    displayName = displayName,
                    apiKey = apiKey,
                    baseUrl = baseUrl,
                    modelId = modelId,
                    voiceId = voiceId,
                    voiceName = voiceName,
                    regionLabel = regionLabel,
                    languageTag = languageTag,
                    isPaidPlan = isPaidPlan,
                    previewUrl = previewUrl
                )
                firestoreSync.syncVoice(created)
                _selectedVoiceId.value = created.id
                _bannerMessage.value = "Added ${created.name} ($provider) to your Studio!"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Save external API failed", e)
                _bannerMessage.value = e.localizedMessage ?: "Could not save external API voice."
            }
        }
    }

    fun downloadPackFromUrl(url: String, customName: String, regionLabel: String) {
        viewModelScope.launch {
            _bannerMessage.value = "Downloading voice pack..."
            try {
                val added = repository.downloadCustomPackFromUrl(url, customName, regionLabel)
                firestoreSync.syncVoice(added)
                _selectedVoiceId.value = added.id
                _bannerMessage.value = "Downloaded ${added.name} locally!"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "URL pack download failed", e)
                _bannerMessage.value = e.localizedMessage ?: "Download failed. Verify URL and internet connection."
            }
        }
    }

    fun removeApiConfig(configId: String) {
        viewModelScope.launch {
            val linked = voices.value.filter { it.apiConfigId == configId }
            repository.removeExternalApiConfig(configId, voices.value)
            linked.forEach { firestoreSync.deleteVoice(it.id) }
            _bannerMessage.value = "Disconnected external API configuration."
        }
    }

    override fun onCleared() {
        super.onCleared()
        recorderManager.release()
        playerManager.stop()
        offlineTtsManager.release()
    }
}
