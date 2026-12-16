package com.example.data

import android.content.Context
import android.net.Uri
import com.example.ai.EmotionAnalysis
import com.example.ai.EmotionPresets
import com.example.ai.GeminiVoiceService
import com.example.audio.ExternalApiTtsClient
import com.example.audio.ExternalRemoteVoice
import com.example.audio.OfflineLocaleStatus
import com.example.audio.OfflinePackMissingException
import com.example.audio.OfflineTtsManager
import com.example.audio.OfflineVoiceOption
import com.example.audio.WavUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class SwaraRepository(
    private val context: Context,
    private val dao: SwaraDao,
    private val keyVault: ApiKeyVault,
    private val geminiService: GeminiVoiceService,
    private val offlineTtsManager: OfflineTtsManager,
    private val externalClient: ExternalApiTtsClient
) {
    val voices: Flow<List<VoiceModelEntity>> = dao.observeAllVoices()
    val clips: Flow<List<GeneratedClipEntity>> = dao.observeAllClips()
    val reviews: Flow<List<VoiceReviewEntity>> = dao.observeAllReviews()
    val apiConfigs: Flow<List<ExternalApiConfigEntity>> = dao.observeApiConfigs()

    suspend fun ensureSeedData() = withContext(Dispatchers.IO) {
        if (dao.getVoiceCount() == 0) {
            dao.insertVoicesIgnore(SeedCatalog.starterVoicePacks())
            dao.insertReviewsIgnore(SeedCatalog.starterReviews())
        }
    }

    suspend fun getOfflineLocaleStatuses(): List<OfflineLocaleStatus> {
        return offlineTtsManager.getIndianLanguageStatuses()
    }

    suspend fun getLocalOfflineVoices(): List<OfflineVoiceOption> {
        return offlineTtsManager.getLocalOfflineVoices()
    }

    fun openDeviceTtsInstaller(activityContext: Context): Boolean {
        return offlineTtsManager.openDeviceTtsPackInstaller(activityContext)
    }

    suspend fun copyAudioUriToCloneFile(uri: Uri): File = withContext(Dispatchers.IO) {
        val clonesDir = File(context.filesDir, "voice_clones").apply { mkdirs() }
        val target = File(clonesDir, "imported_${System.currentTimeMillis()}.wav")
        context.contentResolver.openInputStream(uri)?.use { input ->
            target.outputStream().use { output ->
                input.copyTo(output)
            }
        } ?: throw IllegalStateException("Could not read the selected audio file.")
        check(target.length() > 128L) { "Selected audio file is empty." }
        target
    }

    suspend fun createVoiceClone(
        name: String,
        regionLabel: String,
        languageTag: String,
        sampleFile: File,
        useGeminiAnalysis: Boolean
    ): Pair<VoiceModelEntity, String?> = withContext(Dispatchers.IO) {
        val bytes = sampleFile.readBytes()
        val metrics = WavUtils.analyzeAudioFile(sampleFile)
        val ext = sampleFile.extension.lowercase()
        val mime = when (ext) {
            "mp3" -> "audio/mp3"
            "m4a", "aac" -> "audio/aac"
            "ogg" -> "audio/ogg"
            else -> "audio/wav"
        }

        var warningNote: String? = null
        val analyzed = if (useGeminiAnalysis) {
            runCatching {
                geminiService.analyzeVoiceClone(
                    audioBytes = bytes,
                    mimeType = mime,
                    hintRegion = regionLabel,
                    voiceName = name
                )
            }.onFailure { err ->
                warningNote = "Saved local acoustic clone profile (Gemini sync note: ${err.localizedMessage ?: "offline"})"
            }.getOrNull()
        } else {
            null
        }

        val voice = VoiceModelEntity(
            id = "clone_${UUID.randomUUID().toString().take(8)}",
            name = name.trim(),
            regionLabel = regionLabel,
            languageTag = analyzed?.detectedLanguageTag ?: languageTag,
            accentStyle = analyzed?.detectedAccent ?: "$regionLabel Personal Clone",
            description = analyzed?.vocalSummary
                ?: "Custom creator voice clone analyzed locally (${metrics.durationMs / 1000}s sample).",
            category = VoiceCategory.CLONED,
            engineType = VoiceEngine.GEMINI_HYBRID,
            geminiVoiceName = analyzed?.baseGeminiVoice ?: "Puck",
            stylePrompt = analyzed?.stylePrompt
                ?: "Mirror the creator's $regionLabel accent, warmth, and natural short-form delivery.",
            pitch = analyzed?.recommendedPitch ?: metrics.estimatedPitchMultiplier,
            speed = analyzed?.recommendedSpeed ?: 1.0f,
            sampleFilePath = sampleFile.absolutePath,
            previewSampleText = "Namaste creators! Yeh meri cloned AI voice hai—ready for Reels and YouTube Shorts.",
            packSizeLabel = "${(bytes.size / 1024).coerceAtLeast(1)} KB",
            downloadState = DownloadState.DOWNLOADED,
            isFree = true,
            averageRating = 5.0f,
            ratingCount = 1,
            userRating = 5,
            topTags = analyzed?.topTags ?: "Personal Clone,Creator Voice"
        )
        dao.upsertVoice(voice)
        voice to warningNote
    }

    suspend fun downloadVoicePack(voice: VoiceModelEntity): VoiceModelEntity = withContext(Dispatchers.IO) {
        dao.upsertVoice(voice.copy(downloadState = DownloadState.DOWNLOADING))
        val packsDir = File(context.filesDir, "voice_packs").apply { mkdirs() }
        val sampleOut = File(packsDir, "${voice.id}_preview.wav")

        try {
            // Generate & cache real playable offline sample audio for the pack
            val generatedFile = runCatching {
                val res = geminiService.generateSpeechAudio(
                    script = voice.previewSampleText,
                    baseVoiceName = voice.geminiVoiceName,
                    languageTag = voice.languageTag,
                    stylePrompt = voice.stylePrompt,
                    vibe = "Natural",
                    speed = voice.speed
                )
                WavUtils.ensurePlayableAudioFile(res.bytes, res.mimeType, sampleOut)
            }.getOrElse {
                // Fall back to offline device TTS pack synthesis so pack downloads even offline!
                offlineTtsManager.synthesizeToWav(
                    text = voice.previewSampleText,
                    languageTag = voice.languageTag,
                    pitch = voice.pitch,
                    speed = voice.speed,
                    targetFile = sampleOut,
                    voiceHint = voice.geminiVoiceName
                )
            }

            val updated = voice.copy(
                downloadState = DownloadState.DOWNLOADED,
                sampleFilePath = generatedFile.absolutePath
            )
            dao.upsertVoice(updated)
            updated
        } catch (e: Exception) {
            dao.upsertVoice(voice.copy(downloadState = DownloadState.NOT_DOWNLOADED))
            throw e
        }
    }

    suspend fun removeDownloadedPack(voice: VoiceModelEntity) = withContext(Dispatchers.IO) {
        voice.sampleFilePath?.let { path ->
            runCatching { File(path).delete() }
        }
        dao.upsertVoice(
            voice.copy(
                downloadState = DownloadState.NOT_DOWNLOADED,
                sampleFilePath = null
            )
        )
    }

    suspend fun deleteCustomVoice(voice: VoiceModelEntity) = withContext(Dispatchers.IO) {
        voice.sampleFilePath?.let { runCatching { File(it).delete() } }
        dao.deleteVoiceById(voice.id)
    }

    suspend fun submitPackRating(
        voice: VoiceModelEntity,
        stars: Int,
        tag: String,
        comment: String,
        authorName: String = "You (Creator)"
    ): VoiceModelEntity = withContext(Dispatchers.IO) {
        val clampedStars = stars.coerceIn(1, 5)
        val prevTotal = voice.averageRating * voice.ratingCount
        val newCount: Int
        val newAvg: Float
        if (voice.userRating > 0 && voice.ratingCount > 0) {
            newCount = voice.ratingCount
            newAvg = ((prevTotal - voice.userRating + clampedStars) / newCount).coerceIn(1f, 5f)
        } else {
            newCount = voice.ratingCount + 1
            newAvg = ((prevTotal + clampedStars) / newCount).coerceIn(1f, 5f)
        }

        val updatedTags = if (tag.isNotBlank() && !voice.topTags.contains(tag, ignoreCase = true)) {
            val parts = voice.topTags.split(",").map { it.trim() }.filter { it.isNotEmpty() }.take(2)
            (listOf(tag.trim()) + parts).joinToString(",")
        } else {
            voice.topTags
        }

        val updatedVoice = voice.copy(
            averageRating = (Math.round(newAvg * 10f) / 10f),
            ratingCount = newCount,
            userRating = clampedStars,
            topTags = updatedTags
        )
        dao.upsertVoice(updatedVoice)

        dao.insertReview(
            VoiceReviewEntity(
                id = "rev_${UUID.randomUUID().toString().take(8)}",
                voiceId = voice.id,
                authorName = authorName.ifBlank { "Creator" },
                stars = clampedStars,
                tag = tag.ifBlank { "Creator Rating" },
                comment = comment.trim().ifBlank { "Rated $clampedStars/5 stars for ${voice.regionLabel}." }
            )
        )
        updatedVoice
    }

    suspend fun mergeSyncedVoices(docs: List<VoiceProfileDoc>) = withContext(Dispatchers.IO) {
        for (doc in docs) {
            if (doc.id.isBlank()) continue
            val existing = dao.getVoiceById(doc.id)
            if (existing != null) {
                dao.upsertVoice(
                    existing.copy(
                        name = doc.name.ifBlank { existing.name },
                        regionLabel = doc.regionLabel.ifBlank { existing.regionLabel },
                        languageTag = doc.languageTag.ifBlank { existing.languageTag },
                        accentStyle = doc.accentStyle.ifBlank { existing.accentStyle },
                        description = doc.description.ifBlank { existing.description },
                        geminiVoiceName = doc.geminiVoiceName.ifBlank { existing.geminiVoiceName },
                        stylePrompt = doc.stylePrompt.ifBlank { existing.stylePrompt },
                        pitch = doc.pitch.toFloat().coerceIn(0.5f, 2.0f),
                        speed = doc.speed.toFloat().coerceIn(0.5f, 2.0f),
                        userRating = doc.userRating.toInt().coerceIn(0, 5),
                        topTags = doc.topTags.ifBlank { existing.topTags }
                    )
                )
            } else {
                dao.upsertVoice(
                    VoiceModelEntity(
                        id = doc.id,
                        name = doc.name.ifBlank { "Synced Voice" },
                        regionLabel = doc.regionLabel.ifBlank { "Hindi" },
                        languageTag = doc.languageTag.ifBlank { "hi-IN" },
                        accentStyle = doc.accentStyle.ifBlank { "${doc.regionLabel} Studio Voice" },
                        description = doc.description.ifBlank { "Synced from your AawazLab cloud studio." },
                        category = doc.category.ifBlank { VoiceCategory.CLONED },
                        engineType = doc.engineType.ifBlank { VoiceEngine.GEMINI_HYBRID },
                        geminiVoiceName = doc.geminiVoiceName.ifBlank { "Puck" },
                        stylePrompt = doc.stylePrompt,
                        pitch = doc.pitch.toFloat().coerceIn(0.5f, 2.0f),
                        speed = doc.speed.toFloat().coerceIn(0.5f, 2.0f),
                        sampleFilePath = null,
                        previewSampleText = "Namaste creators! Synced voice model from your AawazLab cloud studio.",
                        packSizeLabel = "Cloud Synced",
                        downloadState = if (doc.category == VoiceCategory.PACK) DownloadState.NOT_DOWNLOADED else DownloadState.DOWNLOADED,
                        isFree = true,
                        averageRating = 4.9f,
                        ratingCount = 1,
                        userRating = doc.userRating.toInt().coerceIn(0, 5),
                        topTags = doc.topTags.ifBlank { "Cloud Synced" },
                        externalModelId = doc.externalModelId,
                        externalVoiceId = doc.externalVoiceId,
                        externalEndpoint = doc.externalEndpoint,
                        apiConfigId = doc.apiConfigId,
                        createdAt = doc.createdAt?.toDate()?.time ?: System.currentTimeMillis()
                    )
                )
            }
        }
    }

    suspend fun mergeSyncedClips(docs: List<GeneratedClipDoc>) = withContext(Dispatchers.IO) {
        val entities = docs.filter { it.id.isNotBlank() }.map { doc ->
            GeneratedClipEntity(
                id = doc.id,
                voiceId = doc.voiceId,
                voiceName = doc.voiceName,
                languageTag = doc.languageTag.ifBlank { "hi-IN" },
                scriptText = doc.scriptText,
                vibe = doc.vibe,
                engineLabel = doc.engineLabel,
                audioFilePath = "",
                durationMs = doc.durationMs,
                createdAt = doc.createdAt?.toDate()?.time ?: System.currentTimeMillis()
            )
        }
        if (entities.isNotEmpty()) {
            dao.insertClipsIgnore(entities)
        }
    }

    suspend fun mergeSyncedReviews(docs: List<PackReviewDoc>) = withContext(Dispatchers.IO) {
        val entities = docs.filter { it.id.isNotBlank() }.map { doc ->
            VoiceReviewEntity(
                id = doc.id,
                voiceId = doc.voiceId,
                authorName = doc.authorAlias.ifBlank { "Creator" },
                stars = doc.stars.toInt().coerceIn(1, 5),
                tag = doc.tag.ifBlank { "Community" },
                comment = doc.comment,
                createdAt = doc.createdAt?.toDate()?.time ?: System.currentTimeMillis()
            )
        }
        if (entities.isNotEmpty()) {
            dao.insertReviewsIgnore(entities)
        }
    }

    suspend fun polishScriptWithGemini(
        rawText: String,
        targetAccent: String,
        vibe: String
    ): String {
        return geminiService.polishCreatorScript(
            rawScript = rawText,
            targetAccent = targetAccent,
            vibe = vibe
        )
    }

    suspend fun resolveEmotionForScript(
        script: String,
        requestedEmotion: String,
        intensity: String,
        accentStyle: String,
        vibe: String,
        allowNetwork: Boolean
    ): EmotionAnalysis = withContext(Dispatchers.IO) {
        if (!allowNetwork) {
            return@withContext EmotionPresets.detectLocally(script, requestedEmotion, intensity)
        }
        runCatching {
            geminiService.analyzeAndInfuseEmotion(
                script = script,
                requestedEmotion = requestedEmotion,
                intensity = intensity,
                accentStyle = accentStyle,
                vibe = vibe
            )
        }.getOrElse {
            EmotionPresets.detectLocally(script, requestedEmotion, intensity)
        }
    }

    data class SpeechGenerationResult(
        val clip: GeneratedClipEntity,
        val emotion: EmotionAnalysis,
        val fallbackNotice: String? = null
    )

    suspend fun generateSpeechClip(
        voice: VoiceModelEntity,
        script: String,
        vibe: String,
        selectedEmotion: String,
        emotionIntensity: String,
        pitch: Float,
        speed: Float,
        preferOffline: Boolean,
        preferredOfflineVoiceId: String? = null
    ): SpeechGenerationResult = withContext(Dispatchers.IO) {
        val emotionAnalysis = resolveEmotionForScript(
            script = script,
            requestedEmotion = selectedEmotion,
            intensity = emotionIntensity,
            accentStyle = voice.accentStyle,
            vibe = vibe,
            allowNetwork = !preferOffline
        )

        val effectiveScript = emotionAnalysis.expressiveScript.ifBlank { script }
        val effectivePitch = (pitch * emotionAnalysis.pitchMultiplier).coerceIn(0.65f, 1.45f)
        val effectiveSpeed = (speed * emotionAnalysis.speedMultiplier).coerceIn(0.68f, 1.45f)

        val clipsDir = File(context.filesDir, "generated_clips").apply { mkdirs() }
        val baseOut = File(clipsDir, "clip_${System.currentTimeMillis()}.wav")

        var fallbackNotice: String? = null
        val (finalFile, engineLabel) = when {
            preferOffline || voice.engineType == VoiceEngine.OFFLINE_SYSTEM -> {
                val wav = offlineTtsManager.synthesizeToWav(
                    text = effectiveScript,
                    languageTag = voice.languageTag,
                    pitch = effectivePitch,
                    speed = effectiveSpeed,
                    targetFile = baseOut,
                    emotionLabel = emotionAnalysis.emotion,
                    voiceHint = voice.geminiVoiceName,
                    preferredOfflineVoiceId = preferredOfflineVoiceId
                )
                wav to "Offline HD Voice"
            }

            voice.engineType in listOf(
                VoiceEngine.ELEVENLABS,
                VoiceEngine.SARVAM,
                VoiceEngine.OPENAI,
                VoiceEngine.CUSTOM_API
            ) -> {
                val apiKey = keyVault.getKey(voice.apiConfigId)
                val (bytes, mime) = externalClient.synthesizeExternal(
                    engineType = voice.engineType,
                    apiKey = apiKey,
                    baseUrl = voice.externalEndpoint,
                    modelId = voice.externalModelId,
                    voiceId = voice.externalVoiceId,
                    languageTag = voice.languageTag,
                    text = effectiveScript,
                    speed = effectiveSpeed,
                    emotionLabel = emotionAnalysis.emotion,
                    emotionDirection = emotionAnalysis.performanceDirection
                )
                val out = WavUtils.ensurePlayableAudioFile(bytes, mime, baseOut)
                val label = when (voice.engineType) {
                    VoiceEngine.ELEVENLABS -> "ElevenLabs API"
                    VoiceEngine.SARVAM -> "Sarvam AI API"
                    VoiceEngine.OPENAI -> "OpenAI TTS API"
                    else -> "Custom Voice API"
                }
                out to label
            }

            else -> {
                try {
                    val result = geminiService.generateSpeechAudio(
                        script = effectiveScript,
                        baseVoiceName = voice.geminiVoiceName,
                        languageTag = voice.languageTag,
                        stylePrompt = voice.stylePrompt,
                        vibe = vibe,
                        speed = effectiveSpeed,
                        emotionLabel = emotionAnalysis.emotion,
                        emotionDirection = emotionAnalysis.performanceDirection,
                        emotionIntensity = emotionIntensity
                    )
                    val out = WavUtils.ensurePlayableAudioFile(result.bytes, result.mimeType, baseOut)
                    out to "Gemini AI Voice"
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (cloudErr: Exception) {
                    android.util.Log.w("SwaraRepository", "Gemini TTS failed, trying Offline HD Voice fallback", cloudErr)
                    fallbackNotice = if (geminiService.isSafetyStopError(cloudErr)) {
                        "Gemini safety filter paused this script, so Offline HD Voice generated it instead."
                    } else {
                        val shortReason = cloudErr.localizedMessage?.take(70)?.takeIf { it.isNotBlank() } ?: "cloud unavailable"
                        "Played using Offline HD Voice ($shortReason)."
                    }
                    try {
                        val offlineOut = offlineTtsManager.synthesizeToWav(
                            text = effectiveScript,
                            languageTag = voice.languageTag,
                            pitch = effectivePitch,
                            speed = effectiveSpeed,
                            targetFile = baseOut,
                            emotionLabel = emotionAnalysis.emotion,
                            voiceHint = voice.geminiVoiceName,
                            preferredOfflineVoiceId = preferredOfflineVoiceId
                        )
                        offlineOut to "Offline HD Voice"
                    } catch (offlineErr: Exception) {
                        val cloudMsg = cloudErr.localizedMessage ?: "Gemini error"
                        val offMsg = offlineErr.localizedMessage ?: "Offline voice pack not installed"
                        if (offlineErr is OfflinePackMissingException) {
                            throw OfflinePackMissingException("Cloud: $cloudMsg. $offMsg")
                        }
                        throw IllegalStateException("Cloud: $cloudMsg. Offline: $offMsg", offlineErr)
                    }
                }
            }
        }

        val metrics = WavUtils.analyzeAudioFile(finalFile)
        val combinedVibe = "${emotionAnalysis.emotion} • $emotionIntensity".take(60)
        val clip = GeneratedClipEntity(
            id = "clip_${UUID.randomUUID().toString().take(8)}",
            voiceId = voice.id,
            voiceName = voice.name,
            languageTag = voice.languageTag,
            scriptText = script,
            vibe = combinedVibe,
            engineLabel = engineLabel,
            audioFilePath = finalFile.absolutePath,
            durationMs = metrics.durationMs.coerceAtLeast(1000L)
        )
        dao.insertClip(clip)
        SpeechGenerationResult(
            clip = clip,
            emotion = emotionAnalysis,
            fallbackNotice = fallbackNotice
        )
    }

    suspend fun deleteClip(clip: GeneratedClipEntity) = withContext(Dispatchers.IO) {
        runCatching { File(clip.audioFilePath).delete() }
        dao.deleteClipById(clip.id)
    }

    suspend fun fetchElevenLabsCatalog(apiKey: String): List<ExternalRemoteVoice> {
        return externalClient.fetchElevenLabsVoices(apiKey)
    }

    suspend fun saveExternalApiVoice(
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
    ): VoiceModelEntity = withContext(Dispatchers.IO) {
        val configId = "api_${UUID.randomUUID().toString().take(8)}"
        keyVault.saveKey(configId, apiKey)

        val config = ExternalApiConfigEntity(
            id = configId,
            provider = provider,
            displayName = displayName.ifBlank { provider },
            baseUrl = baseUrl.trim(),
            modelId = modelId.trim(),
            isPaidPlan = isPaidPlan
        )
        dao.upsertApiConfig(config)

        var localPreviewPath: String? = null
        if (!previewUrl.isNullOrBlank()) {
            runCatching {
                val bytes = externalClient.downloadBytes(previewUrl)
                val packsDir = File(context.filesDir, "voice_packs").apply { mkdirs() }
                val out = WavUtils.ensurePlayableAudioFile(
                    bytes,
                    "audio/mpeg",
                    File(packsDir, "ext_${configId}.mp3")
                )
                localPreviewPath = out.absolutePath
            }
        }

        val voice = VoiceModelEntity(
            id = "ext_${UUID.randomUUID().toString().take(8)}",
            name = voiceName.ifBlank { displayName },
            regionLabel = regionLabel,
            languageTag = languageTag,
            accentStyle = "${if (isPaidPlan) "Paid" else "Free"} API • $provider",
            description = "Connected external $provider voice ($modelId). Ready for instant creator TTS generation.",
            category = VoiceCategory.EXTERNAL_API,
            engineType = provider,
            geminiVoiceName = "Puck",
            stylePrompt = "Connected external API voice.",
            sampleFilePath = localPreviewPath,
            previewSampleText = "Namaste! Testing my connected external AI voice model inside AawazLab.",
            packSizeLabel = if (isPaidPlan) "Active Plan" else "Free API",
            downloadState = DownloadState.DOWNLOADED,
            isFree = !isPaidPlan,
            averageRating = 5.0f,
            ratingCount = 1,
            userRating = 5,
            topTags = "$provider,BYO Key",
            externalModelId = modelId.trim(),
            externalVoiceId = voiceId.trim(),
            externalEndpoint = baseUrl.trim(),
            apiConfigId = configId
        )
        dao.upsertVoice(voice)
        voice
    }

    suspend fun downloadCustomPackFromUrl(url: String, customName: String, regionLabel: String): VoiceModelEntity =
        withContext(Dispatchers.IO) {
            val trimmed = url.trim()
            val packsDir = File(context.filesDir, "voice_packs").apply { mkdirs() }
            val packId = "urlpack_${UUID.randomUUID().toString().take(8)}"

            val isJson = trimmed.endsWith(".json", ignoreCase = true)
            if (isJson) {
                val manifest = externalClient.fetchVoicePackManifest(trimmed)
                var samplePath: String? = null
                if (!manifest.sampleAudioUrl.isNullOrBlank()) {
                    runCatching {
                        val audioBytes = externalClient.downloadBytes(manifest.sampleAudioUrl)
                        samplePath = WavUtils.ensurePlayableAudioFile(
                            audioBytes,
                            "audio/wav",
                            File(packsDir, "${packId}_preview.wav")
                        ).absolutePath
                    }
                }
                val voice = VoiceModelEntity(
                    id = packId,
                    name = customName.ifBlank { manifest.name },
                    regionLabel = regionLabel.ifBlank { manifest.regionLabel },
                    languageTag = manifest.languageTag,
                    accentStyle = manifest.accentStyle,
                    description = manifest.description,
                    category = VoiceCategory.PACK,
                    engineType = VoiceEngine.GEMINI_HYBRID,
                    geminiVoiceName = manifest.geminiVoiceName,
                    stylePrompt = manifest.stylePrompt,
                    sampleFilePath = samplePath,
                    previewSampleText = "Namaste creators! Downloaded custom regional voice pack.",
                    packSizeLabel = "Downloaded",
                    downloadState = DownloadState.DOWNLOADED,
                    isFree = true,
                    averageRating = 4.9f,
                    ratingCount = 1,
                    topTags = "Custom Pack,Downloaded"
                )
                dao.upsertVoice(voice)
                voice
            } else {
                val bytes = externalClient.downloadBytes(trimmed)
                val outFile = WavUtils.ensurePlayableAudioFile(
                    bytes,
                    "audio/wav",
                    File(packsDir, "${packId}_sample.wav")
                )
                val analyzed = runCatching {
                    geminiService.analyzeVoiceClone(
                        audioBytes = bytes,
                        mimeType = if (outFile.extension == "mp3") "audio/mp3" else "audio/wav",
                        hintRegion = regionLabel,
                        voiceName = customName.ifBlank { "Downloaded Voice" }
                    )
                }.getOrNull()

                val voice = VoiceModelEntity(
                    id = packId,
                    name = customName.ifBlank { "Downloaded Voice Pack" },
                    regionLabel = regionLabel,
                    languageTag = analyzed?.detectedLanguageTag ?: "hi-IN",
                    accentStyle = analyzed?.detectedAccent ?: "$regionLabel Downloaded Pack",
                    description = analyzed?.vocalSummary ?: "Downloaded audio voice pack ready for creator voiceovers.",
                    category = VoiceCategory.PACK,
                    engineType = VoiceEngine.GEMINI_HYBRID,
                    geminiVoiceName = analyzed?.baseGeminiVoice ?: "Puck",
                    stylePrompt = analyzed?.stylePrompt ?: "Speak naturally in $regionLabel accent.",
                    pitch = analyzed?.recommendedPitch ?: 1.0f,
                    speed = analyzed?.recommendedSpeed ?: 1.0f,
                    sampleFilePath = outFile.absolutePath,
                    previewSampleText = "Namaste! Testing my downloaded voice pack in AawazLab.",
                    packSizeLabel = "${(bytes.size / 1024).coerceAtLeast(1)} KB",
                    downloadState = DownloadState.DOWNLOADED,
                    isFree = true,
                    averageRating = 4.9f,
                    ratingCount = 1,
                    topTags = analyzed?.topTags ?: "Downloaded Pack"
                )
                dao.upsertVoice(voice)
                voice
            }
        }

    suspend fun removeExternalApiConfig(configId: String, linkedVoices: List<VoiceModelEntity>) =
        withContext(Dispatchers.IO) {
            keyVault.deleteKey(configId)
            dao.deleteApiConfigById(configId)
            linkedVoices.filter { it.apiConfigId == configId }.forEach { v ->
                dao.deleteVoiceById(v.id)
            }
        }
}
