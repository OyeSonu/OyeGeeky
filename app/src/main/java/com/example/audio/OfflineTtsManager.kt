package com.example.audio

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.File
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class OfflineLocaleStatus(
    val languageTag: String,
    val displayName: String,
    val isAvailableOffline: Boolean
)

class OfflineTtsManager(private val context: Context) {
    private var tts: TextToSpeech? = null
    private var initDeferred: CompletableDeferred<Boolean>? = null

    private suspend fun ensureInitialized(): TextToSpeech {
        val existing = tts
        val existingReady = initDeferred
        if (existing != null && existingReady != null && existingReady.isCompleted) {
            if (existingReady.await()) return existing
        }

        val deferred = CompletableDeferred<Boolean>()
        initDeferred = deferred

        val instance = withContext(Dispatchers.Main) {
            TextToSpeech(context.applicationContext) { status ->
                deferred.complete(status == TextToSpeech.SUCCESS)
            }
        }
        tts = instance

        val ok = withTimeout(10_000L) { deferred.await() }
        check(ok) { "Device Text-to-Speech engine failed to initialize." }
        return instance
    }

    suspend fun getIndianLanguageStatuses(): List<OfflineLocaleStatus> {
        return runCatching {
            val engine = ensureInitialized()
            val locales = listOf(
                "hi-IN" to "Hindi (India)",
                "pa-IN" to "Punjabi (India)",
                "mr-IN" to "Marathi (India)",
                "bn-IN" to "Bengali (India)",
                "en-IN" to "English (India)"
            )
            locales.map { (tag, label) ->
                val availability = engine.isLanguageAvailable(Locale.forLanguageTag(tag))
                OfflineLocaleStatus(
                    languageTag = tag,
                    displayName = label,
                    isAvailableOffline = availability >= TextToSpeech.LANG_AVAILABLE
                )
            }
        }.getOrElse { emptyList() }
    }

    fun openDeviceTtsPackInstaller(activityContext: Context): Boolean {
        return runCatching {
            val intent = Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            activityContext.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    suspend fun synthesizeToWav(
        text: String,
        languageTag: String,
        pitch: Float,
        speed: Float,
        targetFile: File
    ): File = withContext(Dispatchers.IO) {
        val engine = ensureInitialized()
        val mappedTag = when (languageTag) {
            "bho-IN" -> "hi-IN"
            else -> languageTag
        }
        val primaryLocale = Locale.forLanguageTag(mappedTag)
        val fallbackLocale = Locale.forLanguageTag("hi-IN")
        val chosenLocale = if (engine.isLanguageAvailable(primaryLocale) >= TextToSpeech.LANG_AVAILABLE) {
            primaryLocale
        } else if (engine.isLanguageAvailable(fallbackLocale) >= TextToSpeech.LANG_AVAILABLE) {
            fallbackLocale
        } else {
            Locale.ENGLISH
        }

        engine.language = chosenLocale
        engine.setPitch(pitch.coerceIn(0.6f, 1.5f))
        engine.setSpeechRate(speed.coerceIn(0.6f, 1.6f))

        targetFile.parentFile?.mkdirs()
        if (targetFile.exists()) targetFile.delete()

        val utteranceId = "swara_${System.currentTimeMillis()}"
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
                            cont.resumeWithException(IllegalStateException("Offline TTS synthesis failed."))
                        }
                    }

                    override fun onError(id: String?, errorCode: Int) {
                        if (id == utteranceId && cont.isActive) {
                            cont.resumeWithException(
                                IllegalStateException("Offline TTS error ($errorCode). Check installed device voice data.")
                            )
                        }
                    }
                })

                val params = Bundle()
                val res = engine.synthesizeToFile(text, params, targetFile, utteranceId)
                if (res != TextToSpeech.SUCCESS && cont.isActive) {
                    cont.resumeWithException(IllegalStateException("Device TTS could not queue audio synthesis."))
                }
            }
        }

        check(targetFile.exists() && targetFile.length() > 44L) {
            "Offline TTS produced an empty file. Install Hindi/Indian voice data in Device TTS Settings."
        }
        targetFile
    }

    fun release() {
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        initDeferred = null
    }
}
