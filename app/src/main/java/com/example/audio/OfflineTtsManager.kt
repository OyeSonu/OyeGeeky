package com.example.audio

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class OfflineLocaleStatus(
    val languageTag: String,
    val displayName: String,
    val isAvailableOffline: Boolean,
    val localVoiceCount: Int = 0
)

data class OfflineVoiceOption(
    val voiceId: String,
    val displayName: String,
    val languageTag: String,
    val qualityLabel: String
)

class OfflinePackMissingException(message: String) : IllegalStateException(message)

class OfflineTtsManager(private val context: Context) {
    companion object {
        private const val GOOGLE_TTS_PACKAGE = "com.google.android.tts"
        private val FEMALE_GEMINI_VOICES = setOf("Kore", "Aoede", "Zephyr", "Leda", "Achernar")
    }

    private val initMutex = Mutex()
    private var tts: TextToSpeech? = null
    private var activeEnginePackage: String? = null
    private var initDeferred: CompletableDeferred<Boolean>? = null

    private suspend fun ensureInitialized(): TextToSpeech = initMutex.withLock {
        val existing = tts
        val existingReady = initDeferred
        if (existing != null && existingReady != null && existingReady.isCompleted) {
            if (runCatching { existingReady.await() }.getOrDefault(false)) {
                return existing
            }
        }

        releaseInternal()

        val hasGoogleTts = runCatching {
            context.applicationContext.packageManager
                .getLaunchIntentForPackage(GOOGLE_TTS_PACKAGE) != null ||
                runCatching {
                    @Suppress("DEPRECATION")
                    context.applicationContext.packageManager.getPackageInfo(GOOGLE_TTS_PACKAGE, 0)
                    true
                }.getOrDefault(false)
        }.getOrDefault(false)

        val candidates = if (hasGoogleTts) listOf(GOOGLE_TTS_PACKAGE, null) else listOf(null)
        for (pkg in candidates) {
            val deferred = CompletableDeferred<Boolean>()
            initDeferred = deferred
            val instance = withContext(Dispatchers.Main) {
                if (pkg != null) {
                    TextToSpeech(context.applicationContext, { status ->
                        deferred.complete(status == TextToSpeech.SUCCESS)
                    }, pkg)
                } else {
                    TextToSpeech(context.applicationContext) { status ->
                        deferred.complete(status == TextToSpeech.SUCCESS)
                    }
                }
            }
            tts = instance
            activeEnginePackage = pkg ?: runCatching { instance.defaultEngine }.getOrNull()

            val ok = try {
                withTimeout(8_000L) { deferred.await() }
            } catch (_: Exception) {
                false
            }
            if (ok) {
                return instance
            }
            releaseInternal()
        }

        throw OfflinePackMissingException(
            "No on-device Text-to-Speech engine is available. Install Google Speech Services or download an Offline HD Voice pack."
        )
    }

    private fun isVoiceTrulyOffline(voice: Voice): Boolean {
        if (voice.isNetworkConnectionRequired) return false
        val notInstalled = voice.features?.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) == true
        return !notInstalled
    }

    private fun formatVoiceDisplayName(voice: Voice, index: Int): String {
        val langLabel = when (voice.locale.toLanguageTag()) {
            "hi-IN" -> "Hindi"
            "pa-IN" -> "Punjabi"
            "mr-IN" -> "Marathi"
            "bn-IN" -> "Bengali"
            "en-IN" -> "Indian EN"
            else -> voice.locale.displayLanguage.ifBlank { voice.locale.language.uppercase() }
        }
        val tagLower = voice.name.lowercase()
        val qualitySuffix = if (voice.quality >= Voice.QUALITY_HIGH) "HD" else "Std"
        val hintGender = when {
            listOf("female", "-hia-", "-hic-", "-ena-", "-enc-", "-sfg-").any { it in tagLower } -> "Female"
            listOf("male", "-hid-", "-hie-", "-enb-", "-end-", "-x-cfd").any { it in tagLower } -> "Male"
            else -> "#$index"
        }
        return "$langLabel $hintGender ($qualitySuffix)"
    }

    suspend fun getLocalOfflineVoices(): List<OfflineVoiceOption> {
        return runCatching {
            val engine = ensureInitialized()
            val allVoices = runCatching { engine.voices.orEmpty() }.getOrDefault(emptySet())
            val localOnly = allVoices.filter { isVoiceTrulyOffline(it) }
            val prioritized = localOnly.sortedWith(
                compareByDescending<Voice> { it.locale.country.equals("IN", ignoreCase = true) }
                    .thenByDescending { it.quality }
                    .thenBy { it.locale.toLanguageTag() }
                    .thenBy { it.name }
            )
            prioritized.mapIndexed { idx, voice ->
                OfflineVoiceOption(
                    voiceId = voice.name,
                    displayName = formatVoiceDisplayName(voice, idx + 1),
                    languageTag = voice.locale.toLanguageTag(),
                    qualityLabel = if (voice.quality >= Voice.QUALITY_HIGH) "HD Neural" else "Local"
                )
            }
        }.getOrElse { emptyList() }
    }

    suspend fun getIndianLanguageStatuses(): List<OfflineLocaleStatus> {
        return runCatching {
            val engine = ensureInitialized()
            val allVoices = runCatching { engine.voices.orEmpty() }.getOrDefault(emptySet())
            val locales = listOf(
                "hi-IN" to "Hindi (India)",
                "pa-IN" to "Punjabi (India)",
                "mr-IN" to "Marathi (India)",
                "bn-IN" to "Bengali (India)",
                "en-IN" to "English (India)"
            )
            locales.map { (tag, label) ->
                val locale = Locale.forLanguageTag(tag)
                val localCount = allVoices.count { voice ->
                    isVoiceTrulyOffline(voice) &&
                        voice.locale.language.equals(locale.language, ignoreCase = true)
                }
                val availability = runCatching { engine.isLanguageAvailable(locale) }
                    .getOrDefault(TextToSpeech.LANG_NOT_SUPPORTED)
                OfflineLocaleStatus(
                    languageTag = tag,
                    displayName = label,
                    isAvailableOffline = localCount > 0 ||
                        (allVoices.isEmpty() && availability >= TextToSpeech.LANG_AVAILABLE),
                    localVoiceCount = localCount
                )
            }
        }.getOrElse { emptyList() }
    }

    fun openDeviceTtsPackInstaller(activityContext: Context): Boolean {
        val googleTargeted = Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).apply {
            setPackage(GOOGLE_TTS_PACKAGE)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val genericInstall = Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val systemTtsSettings = Intent("com.android.settings.TTS_SETTINGS").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return listOf(googleTargeted, genericInstall, systemTtsSettings).any { intent ->
            runCatching {
                activityContext.startActivity(intent)
                true
            }.getOrDefault(false)
        }
    }

    private fun selectBestLocalVoice(
        engine: TextToSpeech,
        languageTag: String,
        geminiVoiceHint: String,
        preferredOfflineVoiceId: String?
    ): Voice? {
        val allVoices = runCatching { engine.voices.orEmpty() }.getOrDefault(emptySet())
        val offlineVoices = allVoices.filter { isVoiceTrulyOffline(it) }
        if (offlineVoices.isEmpty()) return null

        if (!preferredOfflineVoiceId.isNullOrBlank()) {
            offlineVoices.firstOrNull { it.name == preferredOfflineVoiceId }?.let { return it }
        }

        val mappedTag = if (languageTag == "bho-IN") "hi-IN" else languageTag
        val targetLocale = Locale.forLanguageTag(mappedTag)
        val preferFemale = geminiVoiceHint in FEMALE_GEMINI_VOICES

        return offlineVoices.maxByOrNull { v ->
            val name = v.name.lowercase()
            var score = v.quality * 10
            when {
                v.locale.language.equals(targetLocale.language, ignoreCase = true) &&
                    v.locale.country.equals(targetLocale.country, ignoreCase = true) -> score += 120
                v.locale.language.equals(targetLocale.language, ignoreCase = true) -> score += 90
                v.locale.toLanguageTag().equals("hi-IN", ignoreCase = true) -> score += 60
                v.locale.toLanguageTag().equals("en-IN", ignoreCase = true) -> score += 50
                v.locale.language.equals("en", ignoreCase = true) -> score += 30
            }
            if ("local" in name && "network" !in name) score += 15
            val looksFemale = listOf("female", "-hia-", "-hic-", "-ena-", "-enc-", "-sfg-").any { it in name }
            val looksMale = listOf("male", "-hid-", "-hie-", "-enb-", "-end-", "-x-cfd").any { it in name }
            if (preferFemale && looksFemale) score += 12
            if (!preferFemale && looksMale) score += 12
            score
        }
    }

    private fun selectFallbackLocale(engine: TextToSpeech, languageTag: String): Locale {
        val mappedTag = if (languageTag == "bho-IN") "hi-IN" else languageTag
        val candidates = listOf(
            Locale.forLanguageTag(mappedTag),
            Locale.forLanguageTag("hi-IN"),
            Locale.forLanguageTag("en-IN"),
            Locale.getDefault(),
            Locale.US,
            Locale.ENGLISH
        )
        return candidates.firstOrNull { locale ->
            runCatching { engine.isLanguageAvailable(locale) >= TextToSpeech.LANG_AVAILABLE }
                .getOrDefault(false)
        } ?: Locale.getDefault()
    }

    private fun prepareNaturalOfflineText(raw: String): String {
        return raw
            .replace(Regex("<[^>]+>"), " ")
            .replace(Regex("\\[[^\\]]+]"), " ")
            .replace("...", ". ")
            .replace("—", ", ")
            .replace("–", ", ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .ifBlank { raw.trim() }
    }

    suspend fun synthesizeToWav(
        text: String,
        languageTag: String,
        pitch: Float,
        speed: Float,
        targetFile: File,
        emotionLabel: String = "Calm",
        voiceHint: String = "Puck",
        preferredOfflineVoiceId: String? = null
    ): File = withContext(Dispatchers.IO) {
        val cleanText = prepareNaturalOfflineText(text)
        targetFile.parentFile?.mkdirs()

        var lastError: Throwable? = null
        for (attempt in 0..1) {
            try {
                val engine = ensureInitialized()
                val localVoice = selectBestLocalVoice(
                    engine = engine,
                    languageTag = languageTag,
                    geminiVoiceHint = voiceHint,
                    preferredOfflineVoiceId = preferredOfflineVoiceId
                )

                if (localVoice != null) {
                    engine.setLanguage(localVoice.locale)
                    runCatching { engine.voice = localVoice }
                } else {
                    val chosenLocale = selectFallbackLocale(engine, languageTag)
                    val res = engine.setLanguage(chosenLocale)
                    if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                        throw OfflinePackMissingException(
                            "Offline voice pack is not downloaded yet. Tap 'Download Offline Voice Pack' to install free HD Hindi & Indian voices."
                        )
                    }
                }

                // Keep pitch near natural 1.0f (0.94..1.06) to prevent metallic PSOLA pitch artifacts
                val naturalPitch = pitch.coerceIn(0.94f, 1.06f)
                val emotionSpeedBias = when (emotionLabel.lowercase()) {
                    "stress" -> (speed * 1.04f)
                    "sadness" -> (speed * 0.92f)
                    else -> speed
                }.coerceIn(0.84f, 1.18f)

                engine.setPitch(naturalPitch)
                engine.setSpeechRate(emotionSpeedBias)

                if (targetFile.exists()) targetFile.delete()

                val utteranceId = "aawaz_${System.currentTimeMillis()}_$attempt"
                withTimeout(25_000L) {
                    suspendCancellableCoroutine<Unit> { cont ->
                        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                            override fun onStart(id: String?) {}

                            override fun onDone(id: String?) {
                                if (id == utteranceId && cont.isActive) {
                                    cont.resume(Unit)
                                }
                            }

                            @Deprecated("Deprecated in Java")
                            override fun onError(id: String?) {
                                if (id == utteranceId && cont.isActive) {
                                    cont.resumeWithException(
                                        OfflinePackMissingException(
                                            "Offline voice engine could not render this line. Download HD Indian voice packs in Offline Settings."
                                        )
                                    )
                                }
                            }

                            override fun onError(id: String?, errorCode: Int) {
                                if (id == utteranceId && cont.isActive) {
                                    val msg = when (errorCode) {
                                        TextToSpeech.ERROR_NOT_INSTALLED_YET ->
                                            "Offline voice pack is not downloaded yet. Tap 'Download Offline Voice Pack' to install free HD voices."
                                        TextToSpeech.ERROR_NETWORK, TextToSpeech.ERROR_NETWORK_TIMEOUT ->
                                            "Selected voice needs internet. Download the Offline HD Voice Pack for 100% offline use."
                                        else ->
                                            "Offline TTS error ($errorCode). Download HD Hindi/Indian voice packs in Offline Settings."
                                    }
                                    cont.resumeWithException(OfflinePackMissingException(msg))
                                }
                            }
                        })

                        val params = Bundle()
                        val res = engine.synthesizeToFile(cleanText, params, targetFile, utteranceId)
                        if (res != TextToSpeech.SUCCESS && cont.isActive) {
                            cont.resumeWithException(
                                OfflinePackMissingException("Device TTS could not queue audio synthesis.")
                            )
                        }
                    }
                }

                check(targetFile.exists() && targetFile.length() > 44L) {
                    "Offline TTS produced an empty audio file. Download Hindi/Indian HD voice packs first."
                }

                val isDeepPersona = voiceHint !in FEMALE_GEMINI_VOICES
                OfflineAudioMaster.enhanceWavFile(
                    wavFile = targetFile,
                    warmthBoost = if (isDeepPersona) 0.14f else 0.09f,
                    deHarshAmount = 0.07f
                )
                return@withContext targetFile
            } catch (e: Exception) {
                lastError = e
                releaseInternal()
                if (attempt == 1) throw e
            }
        }
        throw lastError ?: OfflinePackMissingException("Offline TTS synthesis failed.")
    }

    private fun releaseInternal() {
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        activeEnginePackage = null
        initDeferred = null
    }

    fun release() {
        releaseInternal()
    }
}
