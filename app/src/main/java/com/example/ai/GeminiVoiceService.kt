package com.example.ai

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.Voice
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

data class VoiceCloneAnalysis(
    val detectedAccent: String,
    val detectedLanguageTag: String,
    val baseGeminiVoice: String,
    val recommendedPitch: Float,
    val recommendedSpeed: Float,
    val vocalSummary: String,
    val stylePrompt: String,
    val topTags: String
)

data class GeneratedAudioResult(
    val bytes: ByteArray,
    val mimeType: String
)

class GeminiVoiceService {
    companion object {
        private const val TAG = "GeminiVoiceService"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private const val TTS_TIMEOUT_MS = 45_000L

        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
        )

        val SUPPORTED_VOICES = listOf(
            "Zephyr", "Puck", "Charon", "Kore", "Fenrir",
            "Leda", "Orus", "Aoede", "Achernar", "Gacrux", "Schedar", "Sulafat"
        )
    }

    private val cloneAnalysisSchema = Schema.obj(
        properties = mapOf(
            "detectedAccent" to Schema.string(
                description = "Detected Indian or global regional accent, e.g. Delhi Urban Hindi, Malwa Punjabi, Purvanchal Bhojpuri, Puneri Marathi, Mumbaiya Hinglish"
            ),
            "detectedLanguageTag" to Schema.enumeration(
                values = listOf("hi-IN", "pa-IN", "bho-IN", "mr-IN", "bn-IN", "en-IN"),
                description = "Best matching BCP-47 language tag"
            ),
            "baseGeminiVoice" to Schema.enumeration(
                values = SUPPORTED_VOICES,
                description = "Closest prebuilt Gemini speaker voice timbre matching the sample's gender, depth, and warmth"
            ),
            "recommendedPitch" to Schema.double(
                description = "Pitch multiplier between 0.80 and 1.25 matching speaker pitch"
            ),
            "recommendedSpeed" to Schema.double(
                description = "Speaking rate multiplier between 0.85 and 1.25 matching speaker cadence"
            ),
            "vocalSummary" to Schema.string(
                description = "Concise 1-sentence creator description of tone, energy, and timbre"
            ),
            "stylePrompt" to Schema.string(
                description = "Expressive TTS style prompt capturing accent, cadence, pauses, and emotion"
            ),
            "topTags" to Schema.string(
                description = "Comma-separated 2-3 short tags like Warm Bass,Fast Reels,Desi Swag"
            )
        )
    )

    private fun cloneConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = cloneAnalysisSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryCloneModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = cloneConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackCloneModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = cloneConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun textConfig(level: ThinkingLevel) = generationConfig {
        maxOutputTokens = 2048
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryTextModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = textConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackTextModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = textConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun analyzeVoiceClone(
        audioBytes: ByteArray,
        mimeType: String,
        hintRegion: String,
        voiceName: String
    ): VoiceCloneAnalysis {
        require(audioBytes.size <= 18 * 1024 * 1024) {
            "Audio sample exceeds 18 MB limit. Please trim to under 60 seconds."
        }

        val prompt = content {
            inlineData(audioBytes, mimeType)
            text(
                """
                Analyze this creator's voice recording named "$voiceName" (user region hint: "$hintRegion").
                Identify the speaker's vocal timbre, pitch level, cadence, Indian regional accent nuances (Hindi, Punjabi, Bhojpuri, Marathi, Hinglish, Bengali, or Indian English), and emotional warmth.
                Map it to the closest baseGeminiVoice from the allowed enum and craft a crisp stylePrompt so downstream TTS reproduces their vibe.
                """.trimIndent()
            )
        }

        val jsonString = runWithFallback(
            primary = primaryCloneModel,
            fallback = fallbackCloneModel
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        check(jsonString.isNotBlank()) { "Gemini returned an empty vocal profile." }

        val json = JSONObject(jsonString)
        val pitch = json.optDouble("recommendedPitch", 1.0).toFloat().coerceIn(0.8f, 1.25f)
        val speed = json.optDouble("recommendedSpeed", 1.0).toFloat().coerceIn(0.85f, 1.25f)
        val selectedVoice = json.optString("baseGeminiVoice", "Puck")
            .takeIf { it in SUPPORTED_VOICES } ?: "Puck"

        return VoiceCloneAnalysis(
            detectedAccent = json.optString("detectedAccent", hintRegion).ifBlank { hintRegion },
            detectedLanguageTag = json.optString("detectedLanguageTag", "hi-IN"),
            baseGeminiVoice = selectedVoice,
            recommendedPitch = pitch,
            recommendedSpeed = speed,
            vocalSummary = json.optString(
                "vocalSummary",
                "Balanced creator vocal signature tailored for short-form video."
            ),
            stylePrompt = json.optString(
                "stylePrompt",
                "Speak naturally in $hintRegion accent with crisp creator pacing."
            ),
            topTags = json.optString("topTags", "Custom Clone,Creator Ready")
        )
    }

    suspend fun polishCreatorScript(
        rawScript: String,
        targetAccent: String,
        vibe: String
    ): String {
        val prompt = """
            You are an expert Indian short-form video scriptwriter for Reels and YouTube Shorts.
            Rewrite or polish the creator's voiceover script below so it sounds super natural, punchy, and authentic when spoken in "$targetAccent" with a "$vibe" delivery vibe.
            Keep the exact meaning, keep it concise for spoken audio, use natural Hinglish/regional phrasing where appropriate (in readable Latin or Devanagari matching the input script's script style), and return ONLY the ready-to-read script text with natural comma/ellipsis pauses—no headings or explanations.

            Script:
            $rawScript
        """.trimIndent()

        val result = runWithFallback(
            primary = primaryTextModel,
            fallback = fallbackTextModel
        ) { model ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) {
                    buffer.append(delta)
                }
            }
            buffer.toString().trim()
        }

        check(result.isNotBlank()) { "Gemini returned an empty script." }
        return result
    }

    @OptIn(PublicPreviewAPI::class)
    suspend fun generateSpeechAudio(
        script: String,
        baseVoiceName: String,
        languageTag: String,
        stylePrompt: String,
        vibe: String,
        speed: Float
    ): GeneratedAudioResult {
        val safeVoice = baseVoiceName.takeIf { it in SUPPORTED_VOICES } ?: "Puck"
        val bcp47 = when (languageTag) {
            "bho-IN" -> "hi-IN"
            "pa-IN", "hi-IN", "mr-IN", "bn-IN", "en-IN" -> languageTag
            else -> "hi-IN"
        }

        val ttsModel = Firebase.ai.generativeModel(
            modelName = "gemini-3.1-flash-tts-preview",
            generationConfig = generationConfig {
                responseModalities = listOf(ResponseModality.AUDIO)
                speechConfig = SpeechConfig(
                    voice = Voice(safeVoice),
                    languageCode = bcp47
                )
            }
        )

        val paceHint = when {
            speed >= 1.15f -> "fast, energetic creator pace"
            speed <= 0.9f -> "slow, deliberate storytelling pace"
            else -> "natural conversational pace"
        }

        val ttsPrompt = """
            Voice direction: $stylePrompt. Delivery vibe: $vibe. Pacing: $paceHint.
            Read the following text aloud naturally without adding extra commentary:

            $script
        """.trimIndent()

        val response = withTimeout(TTS_TIMEOUT_MS) {
            ttsModel.generateContent(ttsPrompt)
        }

        val audioPart = response.inlineDataParts.firstOrNull {
            it.mimeType.startsWith("audio/", ignoreCase = true)
        } ?: response.inlineDataParts.firstOrNull()

        check(audioPart != null && audioPart.inlineData.isNotEmpty()) {
            "Gemini TTS did not return audio data. Try again or switch to Offline Device TTS."
        }

        return GeneratedAudioResult(
            bytes = audioPart.inlineData,
            mimeType = audioPart.mimeType
        )
    }
}
