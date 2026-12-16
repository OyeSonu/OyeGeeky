package com.example.ai

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.PublicPreviewAPI
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.ResponseStoppedException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.SpeechConfig
import com.google.firebase.ai.type.SpeechMetadata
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

data class EmotionAnalysis(
    val emotion: String,
    val intensity: String,
    val cueSummary: String,
    val performanceDirection: String,
    val expressiveScript: String,
    val pitchMultiplier: Float,
    val speedMultiplier: Float
)

object EmotionPresets {
    val ALL_OPTIONS = listOf(
        "Auto",
        "Fear",
        "Anger",
        "Stress",
        "Sadness",
        "Suspense",
        "Joy",
        "Calm"
    )

    val MANUAL_OPTIONS = listOf(
        "Fear",
        "Anger",
        "Stress",
        "Sadness",
        "Suspense",
        "Joy",
        "Calm"
    )

    val INTENSITIES = listOf("Natural", "Expressive", "Dramatic")

    fun directionFor(emotion: String, intensity: String): String {
        val levelText = when (intensity) {
            "Dramatic" -> "deeply expressive storytelling energy"
            "Natural" -> "authentic conversational warmth"
            else -> "vivid engaging vocal acting"
        }
        return when (emotion.lowercase()) {
            "fear" -> "with $levelText, anxious nervous tone, soft quick breaths, and hesitant pauses"
            "anger" -> "with $levelText, firm assertive delivery, bold projection, and crisp punchy pacing"
            "stress" -> "with $levelText, brisk urgent pacing, lively elevated tone, and hurried cadence"
            "sadness" -> "with $levelText, gentle tender tone, slow reflective pacing, and warm quiet sighs"
            "suspense" -> "with $levelText, hushed close-mic storytelling tone and deliberate suspenseful pauses"
            "joy" -> "with $levelText, bright smiling resonance, upbeat bounce, and warm enthusiasm"
            "calm" -> "with $levelText, soothing steady breath and smooth unhurried rhythm"
            else -> "with $levelText matching the natural flow of the script"
        }
    }

    fun acousticAdjustments(emotion: String, intensity: String): Pair<Float, Float> {
        val factor = when (intensity) {
            "Dramatic" -> 1.25f
            "Natural" -> 0.7f
            else -> 1.0f
        }
        val (basePitchDelta, baseSpeedDelta) = when (emotion.lowercase()) {
            "fear" -> 0.04f to 0.06f
            "anger" -> -0.02f to 0.08f
            "stress" -> 0.03f to 0.12f
            "sadness" -> -0.04f to -0.10f
            "suspense" -> -0.03f to -0.08f
            "joy" -> 0.04f to 0.05f
            "calm" -> 0f to -0.04f
            else -> 0f to 0f
        }
        val pitch = (1.0f + basePitchDelta * factor).coerceIn(0.92f, 1.08f)
        val speed = (1.0f + baseSpeedDelta * factor).coerceIn(0.84f, 1.18f)
        return pitch to speed
    }

    fun detectLocally(script: String, requestedEmotion: String, intensity: String): EmotionAnalysis {
        val lower = script.lowercase()
        val chosen = if (requestedEmotion != "Auto") {
            requestedEmotion
        } else {
            when {
                listOf("fear", "scared", "ghost", "dar", "darr", "bhoot", "khatra", "bachao", "help", "horror", "shadow", "scream", "bhag", "chup", "aahat").any { it in lower } -> "Fear"
                listOf("angry", "anger", "hate", "gussa", "pagal", "bakwas", "band kar", "shut up", "furious", "rage", "dhokha", "bewakoof", "nonsense", "galti", "bas").any { it in lower } -> "Anger"
                listOf("stress", "panic", "urgent", "hurry", "jaldi", "deadline", "tension", "late", "problem", "emergency", "fast", "abhi", "wait", "stop", "minute").any { it in lower } -> "Stress"
                listOf("sad", "cry", "tears", "sorry", "alone", "lost", "dukh", "rona", "roya", "dard", "toot", "alvida", "miss", "broken", "heartbreak", "chhoot", "khamoshi").any { it in lower } -> "Sadness"
                listOf("secret", "mystery", "raaz", "sach", "twist", "raat", "midnight", "whisper", "truth", "shh", "baje").any { it in lower } -> "Suspense"
                listOf("wow", "amazing", "congrats", "badhai", "khushi", "party", "happy", "awesome", "viral", "kamaal", "next level", "special").any { it in lower } -> "Joy"
                else -> "Calm"
            }
        }
        val (pitch, speed) = acousticAdjustments(chosen, intensity)
        val pausedScript = infuseLocalPauses(script, chosen)
        return EmotionAnalysis(
            emotion = chosen,
            intensity = intensity,
            cueSummary = "$chosen • $intensity delivery",
            performanceDirection = directionFor(chosen, intensity),
            expressiveScript = pausedScript,
            pitchMultiplier = pitch,
            speedMultiplier = speed
        )
    }

    private fun infuseLocalPauses(script: String, emotion: String): String {
        val trimmed = script.trim()
        if (trimmed.isBlank() || "..." in trimmed || "—" in trimmed) return trimmed
        return when (emotion.lowercase()) {
            "fear", "suspense", "sadness" ->
                trimmed.replaceFirst(Regex("([,;:])\\s+"), "... ")
            "stress", "anger" ->
                trimmed.replaceFirst(Regex(",\\s+"), ", ")
            else -> trimmed
        }
    }
}

class GeminiVoiceService {
    companion object {
        private const val TAG = "GeminiVoiceService"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private const val TTS_PRIMARY_TIMEOUT_MS = 28_000L
        private const val TTS_FALLBACK_TIMEOUT_MS = 25_000L

        private const val PRIMARY_TTS_MODEL = "gemini-3.8-flash-tts"
        private const val FALLBACK_TTS_MODEL = "gemini-3.8-flash-lite-tts"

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

        // Official BCP-47 language codes accepted by Gemini 3.8 TTS; others rely on auto-detection.
        private val EXPLICIT_TTS_LANGUAGE_CODES = setOf("hi-IN", "mr-IN", "bn-IN", "en-IN")

        val SUPPORTED_VOICES = listOf(
            "Zephyr", "Puck", "Charon", "Kore", "Fenrir",
            "Leda", "Orus", "Aoede", "Achernar", "Gacrux", "Schedar", "Sulafat"
        )
    }

    fun isSafetyStopError(error: Throwable): Boolean {
        val hasStopped = generateSequence(error) { it.cause }
            .any { it is ResponseStoppedException }
        if (hasStopped) return true
        val msg = error.message.orEmpty()
        return msg.contains("SAFETY", ignoreCase = true) ||
            msg.contains("generation stopped", ignoreCase = true) ||
            msg.contains("PromptBlocked", ignoreCase = true)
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
                description = "Pitch multiplier between 0.90 and 1.10 matching speaker pitch"
            ),
            "recommendedSpeed" to Schema.double(
                description = "Speaking rate multiplier between 0.88 and 1.18 matching speaker cadence"
            ),
            "vocalSummary" to Schema.string(
                description = "Concise 1-sentence creator description of tone, energy, and timbre"
            ),
            "stylePrompt" to Schema.string(
                description = "Expressive TTS style description capturing accent, cadence, and emotion"
            ),
            "topTags" to Schema.string(
                description = "Comma-separated 2-3 short tags like Warm Bass,Fast Reels,Desi Swag"
            )
        )
    )

    private val emotionAnalysisSchema = Schema.obj(
        properties = mapOf(
            "emotion" to Schema.enumeration(
                values = listOf("Fear", "Anger", "Stress", "Sadness", "Suspense", "Joy", "Calm"),
                description = "Primary vocal emotion detected or applied for this script"
            ),
            "cueSummary" to Schema.string(
                description = "Short 3-5 word summary of vocal feel, e.g. Anxious hushed delivery"
            ),
            "performanceDirection" to Schema.string(
                description = "Voice acting style description for SpeechMetadata"
            ),
            "expressiveScript" to Schema.string(
                description = "Same script lightly punctuated with natural pauses (... or ,) so TTS sounds expressive without changing meaning or adding bracketed labels"
            ),
            "pitchMultiplier" to Schema.double(
                description = "Recommended pitch multiplier between 0.92 and 1.08"
            ),
            "speedMultiplier" to Schema.double(
                description = "Recommended speed multiplier between 0.84 and 1.18"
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

    private fun emotionConfig() = generationConfig {
        responseMimeType = "application/json"
        responseSchema = emotionAnalysisSchema
        maxOutputTokens = 2048
        thinkingConfig = thinkingConfig {
            thinkingLevel = ThinkingLevel.MINIMAL
        }
    }

    // Omit safetySettings to keep Firebase AI Logic's default OFF for configurable safety filters.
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

    private val fastEmotionModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = emotionConfig()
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

    suspend fun analyzeAndInfuseEmotion(
        script: String,
        requestedEmotion: String,
        intensity: String,
        accentStyle: String,
        vibe: String
    ): EmotionAnalysis {
        val emotionInstruction = if (requestedEmotion == "Auto") {
            "Automatically detect the best storytelling emotion in this script (Fear, Anger, Stress, Sadness, Suspense, Joy, or Calm)."
        } else {
            "Apply the storytelling emotion \"$requestedEmotion\" naturally to this script."
        }

        val prompt = """
            You are a voice-acting director for Indian content creators (Hindi, Punjabi, Bhojpuri, Marathi, Hinglish, and English).
            $emotionInstruction
            Intensity: "$intensity". Accent: "$accentStyle". Style: "$vibe".
            Keep the exact meaning and language of the script, and add natural spoken pauses (... or ,) so text-to-speech delivers authentic human emotion without adding bracketed labels.

            Script:
            $script
        """.trimIndent()

        val jsonString = withTimeout(20_000L) {
            val buffer = StringBuilder()
            fastEmotionModel.generateContentStream(prompt).collect { chunk ->
                buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
        }

        check(jsonString.isNotBlank()) { "Empty emotion response" }
        val json = JSONObject(jsonString)
        val detected = if (requestedEmotion != "Auto") {
            requestedEmotion
        } else {
            json.optString("emotion", "Calm").ifBlank { "Calm" }
        }
        val (defaultPitch, defaultSpeed) = EmotionPresets.acousticAdjustments(detected, intensity)
        return EmotionAnalysis(
            emotion = detected,
            intensity = intensity,
            cueSummary = json.optString("cueSummary", "$detected • $intensity").ifBlank { "$detected • $intensity" },
            performanceDirection = json.optString(
                "performanceDirection",
                EmotionPresets.directionFor(detected, intensity)
            ).ifBlank { EmotionPresets.directionFor(detected, intensity) },
            expressiveScript = json.optString("expressiveScript", script).ifBlank { script },
            pitchMultiplier = json.optDouble("pitchMultiplier", defaultPitch.toDouble())
                .toFloat()
                .coerceIn(0.92f, 1.08f),
            speedMultiplier = json.optDouble("speedMultiplier", defaultSpeed.toDouble())
                .toFloat()
                .coerceIn(0.84f, 1.18f)
        )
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
        val pitch = json.optDouble("recommendedPitch", 1.0).toFloat().coerceIn(0.90f, 1.10f)
        val speed = json.optDouble("recommendedSpeed", 1.0).toFloat().coerceIn(0.88f, 1.18f)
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
            Rewrite the creator's voiceover script below so it sounds natural, clear, and engaging when spoken in "$targetAccent" with a "$vibe" style.
            Keep the exact meaning, keep it concise for spoken audio, match the original script language, and return ONLY the ready-to-read script text with natural pauses.

            Script:
            $rawScript
        """.trimIndent()

        val result = try {
            runWithFallback(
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
        } catch (e: Exception) {
            if (isSafetyStopError(e)) {
                throw IllegalStateException(
                    "Cloud safety filter paused rewriting this text. Try Offline Device mode or edit the lines directly."
                )
            }
            throw e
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
        speed: Float,
        emotionLabel: String = "Expressive",
        emotionDirection: String = "",
        emotionIntensity: String = "Expressive"
    ): GeneratedAudioResult {
        val safeVoice = baseVoiceName.takeIf { it in SUPPORTED_VOICES } ?: "Puck"
        val explicitLang = languageTag.takeIf { it in EXPLICIT_TTS_LANGUAGE_CODES }
        val cleanTranscript = script
            .replace(Regex("\\[[^\\]]+]"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .ifBlank { script.trim() }

        val paceHint = when {
            speed >= 1.12f -> "fast lively pace"
            speed <= 0.90f -> "slow measured pace"
            else -> "natural creator pace"
        }
        val styleDescription = buildString {
            append(stylePrompt.take(100))
            append(", ")
            append(paceHint)
            if (emotionLabel != "Auto" && emotionLabel != "Expressive") {
                val dir = emotionDirection.ifBlank {
                    EmotionPresets.directionFor(emotionLabel, emotionIntensity)
                }
                append(", ")
                append(dir.take(90))
            }
        }.trim()

        suspend fun invokeModel(
            modelName: String,
            langCode: String?,
            styleMeta: String?,
            timeoutMs: Long
        ): GeneratedAudioResult {
            val model = Firebase.ai.generativeModel(
                modelName = modelName,
                generationConfig = generationConfig {
                    responseModalities = listOf(ResponseModality.AUDIO)
                    speechConfig = if (langCode != null) {
                        SpeechConfig(voice = Voice(safeVoice), languageCode = langCode)
                    } else {
                        SpeechConfig(voice = Voice(safeVoice))
                    }
                }
            )
            val promptContent = content {
                if (!styleMeta.isNullOrBlank()) {
                    text(
                        text = cleanTranscript,
                        speechMetadata = SpeechMetadata(style = styleMeta)
                    )
                } else {
                    text(text = cleanTranscript)
                }
            }
            val response = withTimeout(timeoutMs) {
                model.generateContent(promptContent)
            }
            val audioPart = response.inlineDataParts.firstOrNull {
                it.mimeType.startsWith("audio/", ignoreCase = true)
            } ?: response.inlineDataParts.firstOrNull()

            check(audioPart != null && audioPart.inlineData.isNotEmpty()) {
                "Gemini TTS did not return audio data."
            }
            return GeneratedAudioResult(
                bytes = audioPart.inlineData,
                mimeType = audioPart.mimeType
            )
        }

        return try {
            invokeModel(
                modelName = PRIMARY_TTS_MODEL,
                langCode = explicitLang,
                styleMeta = styleDescription,
                timeoutMs = TTS_PRIMARY_TIMEOUT_MS
            )
        } catch (firstErr: Exception) {
            if (firstErr is CancellationException && firstErr !is TimeoutCancellationException) {
                throw firstErr
            }
            val msg = firstErr.message.orEmpty().lowercase()
            if ("app check" in msg || "403" in msg || "401" in msg) {
                throw firstErr
            }
            Log.w(TAG, "$PRIMARY_TTS_MODEL attempt failed (${firstErr.message}); failing over to $FALLBACK_TTS_MODEL", firstErr)
            invokeModel(
                modelName = FALLBACK_TTS_MODEL,
                langCode = null,
                styleMeta = "natural clear expressive voice",
                timeoutMs = TTS_FALLBACK_TIMEOUT_MS
            )
        }
    }
}
