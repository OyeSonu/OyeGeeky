package com.example.audio

import android.util.Base64
import com.example.data.VoiceEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class ExternalRemoteVoice(
    val voiceId: String,
    val name: String,
    val accentLabel: String,
    val previewUrl: String?
)

data class ImportedPackManifest(
    val name: String,
    val regionLabel: String,
    val languageTag: String,
    val accentStyle: String,
    val description: String,
    val sampleAudioUrl: String?,
    val geminiVoiceName: String,
    val stylePrompt: String
)

class ExternalApiTtsClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun fetchElevenLabsVoices(apiKey: String): List<ExternalRemoteVoice> = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("https://api.elevenlabs.io/v1/voices")
            .addHeader("xi-api-key", apiKey.trim())
            .get()
            .build()

        client.newCall(request).execute().use { response ->
            val bodyStr = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException("ElevenLabs API error (${response.code}): ${extractError(bodyStr)}")
            }
            val root = JSONObject(bodyStr)
            val voices = root.optJSONArray("voices") ?: JSONArray()
            buildList {
                for (i in 0 until voices.length()) {
                    val item = voices.getJSONObject(i)
                    val labels = item.optJSONObject("labels")
                    val accent = labels?.optString("accent")
                        ?.takeIf { it.isNotBlank() }
                        ?: labels?.optString("description")
                        ?: "Custom ElevenLabs"
                    add(
                        ExternalRemoteVoice(
                            voiceId = item.getString("voice_id"),
                            name = item.getString("name"),
                            accentLabel = accent,
                            previewUrl = item.optString("preview_url").takeIf { it.isNotBlank() }
                        )
                    )
                }
            }
        }
    }

    suspend fun synthesizeExternal(
        engineType: String,
        apiKey: String,
        baseUrl: String,
        modelId: String,
        voiceId: String,
        languageTag: String,
        text: String,
        speed: Float,
        emotionLabel: String = "Expressive",
        emotionDirection: String = ""
    ): Pair<ByteArray, String> = withContext(Dispatchers.IO) {
        val cleanKey = apiKey.trim()
        require(cleanKey.isNotBlank()) { "API key is missing for this external voice provider." }

        when (engineType) {
            VoiceEngine.ELEVENLABS -> {
                val safeVoice = voiceId.ifBlank { "21m00Tcm4TlvDq8ikWAM" }
                val safeModel = modelId.ifBlank { "eleven_multilingual_v2" }
                val endpoint = baseUrl.ifBlank { "https://api.elevenlabs.io" }.trimEnd('/') +
                    "/v1/text-to-speech/$safeVoice"

                val (stability, styleExaggeration) = when (emotionLabel.lowercase()) {
                    "fear", "stress" -> 0.24 to 0.85
                    "anger" -> 0.22 to 0.90
                    "sadness" -> 0.30 to 0.78
                    "suspense" -> 0.34 to 0.72
                    "joy" -> 0.32 to 0.75
                    else -> 0.45 to 0.50
                }

                val payload = JSONObject().apply {
                    put("text", text)
                    put("model_id", safeModel)
                    put("voice_settings", JSONObject().apply {
                        put("stability", stability)
                        put("similarity_boost", 0.78)
                        put("style", styleExaggeration)
                    })
                }

                val req = Request.Builder()
                    .url(endpoint)
                    .addHeader("xi-api-key", cleanKey)
                    .addHeader("Accept", "audio/mpeg")
                    .post(payload.toString().toRequestBody(jsonMediaType))
                    .build()

                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) {
                        val err = res.body?.string().orEmpty()
                        throw IllegalStateException("ElevenLabs error (${res.code}): ${extractError(err)}")
                    }
                    val bytes = res.body?.bytes() ?: ByteArray(0)
                    check(bytes.isNotEmpty()) { "ElevenLabs returned empty audio." }
                    bytes to "audio/mpeg"
                }
            }

            VoiceEngine.SARVAM -> {
                val endpoint = baseUrl.ifBlank { "https://api.sarvam.ai/text-to-speech" }
                val sarvamLang = when (languageTag) {
                    "bho-IN" -> "hi-IN"
                    "hi-IN", "pa-IN", "mr-IN", "bn-IN", "en-IN" -> languageTag
                    else -> "hi-IN"
                }
                val sarvamLoudness = when (emotionLabel.lowercase()) {
                    "anger" -> 1.35
                    "stress", "joy" -> 1.18
                    "sadness", "suspense" -> 0.85
                    else -> 1.0
                }
                val payload = JSONObject().apply {
                    put("inputs", JSONArray().put(text))
                    put("target_language_code", sarvamLang)
                    put("speaker", voiceId.ifBlank { "meera" })
                    put("model", modelId.ifBlank { "bulbul:v2" })
                    put("pace", speed.coerceIn(0.5f, 2.0f).toDouble())
                    put("loudness", sarvamLoudness)
                }

                val req = Request.Builder()
                    .url(endpoint)
                    .addHeader("api-subscription-key", cleanKey)
                    .post(payload.toString().toRequestBody(jsonMediaType))
                    .build()

                client.newCall(req).execute().use { res ->
                    val bodyStr = res.body?.string().orEmpty()
                    if (!res.isSuccessful) {
                        throw IllegalStateException("Sarvam AI error (${res.code}): ${extractError(bodyStr)}")
                    }
                    val json = JSONObject(bodyStr)
                    val audios = json.optJSONArray("audios")
                    val b64 = audios?.optString(0).orEmpty()
                    check(b64.isNotBlank()) { "Sarvam AI returned no audio payload." }
                    val decoded = Base64.decode(b64, Base64.DEFAULT)
                    decoded to "audio/wav"
                }
            }

            VoiceEngine.OPENAI -> {
                val endpoint = baseUrl.ifBlank { "https://api.openai.com/v1/audio/speech" }
                val payload = JSONObject().apply {
                    put("model", modelId.ifBlank { "gpt-4o-mini-tts" })
                    put("input", text)
                    put("voice", voiceId.ifBlank { "coral" })
                    put("speed", speed.coerceIn(0.5f, 2.0f).toDouble())
                    put("response_format", "wav")
                    if (emotionDirection.isNotBlank()) {
                        put("instructions", emotionDirection)
                    }
                }

                val req = Request.Builder()
                    .url(endpoint)
                    .addHeader("Authorization", "Bearer $cleanKey")
                    .post(payload.toString().toRequestBody(jsonMediaType))
                    .build()

                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) {
                        val err = res.body?.string().orEmpty()
                        throw IllegalStateException("OpenAI TTS error (${res.code}): ${extractError(err)}")
                    }
                    val bytes = res.body?.bytes() ?: ByteArray(0)
                    check(bytes.isNotEmpty()) { "OpenAI TTS returned empty audio." }
                    bytes to "audio/wav"
                }
            }

            else -> {
                val endpoint = baseUrl.trim()
                require(endpoint.startsWith("https://") || endpoint.startsWith("http://")) {
                    "Custom endpoint must start with https:// or http://"
                }
                val payload = JSONObject().apply {
                    put("text", text)
                    put("model", modelId.ifBlank { "default" })
                    put("voice", voiceId.ifBlank { "default" })
                    put("language", languageTag)
                }
                val req = Request.Builder()
                    .url(endpoint)
                    .addHeader("Authorization", "Bearer $cleanKey")
                    .post(payload.toString().toRequestBody(jsonMediaType))
                    .build()

                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) {
                        val err = res.body?.string().orEmpty()
                        throw IllegalStateException("Custom API error (${res.code}): ${extractError(err)}")
                    }
                    val contentType = res.header("Content-Type").orEmpty()
                    val bytes = res.body?.bytes() ?: ByteArray(0)
                    check(bytes.isNotEmpty()) { "Custom API returned empty audio." }
                    bytes to (contentType.ifBlank { "audio/wav" })
                }
            }
        }
    }

    suspend fun downloadBytes(url: String): ByteArray = withContext(Dispatchers.IO) {
        val cleanUrl = url.trim()
        require(cleanUrl.startsWith("https://") || cleanUrl.startsWith("http://")) {
            "Enter a valid http:// or https:// download URL."
        }
        val req = Request.Builder().url(cleanUrl).get().build()
        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) {
                throw IllegalStateException("Download failed (${res.code}).")
            }
            res.body?.bytes() ?: throw IllegalStateException("Empty download response.")
        }
    }

    suspend fun fetchVoicePackManifest(url: String): ImportedPackManifest = withContext(Dispatchers.IO) {
        val bytes = downloadBytes(url)
        val raw = bytes.toString(Charsets.UTF_8)
        val json = JSONObject(raw)
        ImportedPackManifest(
            name = json.optString("name", "Imported Voice Pack"),
            regionLabel = json.optString("region", "Hindi"),
            languageTag = json.optString("languageTag", "hi-IN"),
            accentStyle = json.optString("accentStyle", "Custom Regional"),
            description = json.optString("description", "Downloaded external AI voice pack."),
            sampleAudioUrl = json.optString("sampleAudioUrl").takeIf { it.isNotBlank() },
            geminiVoiceName = json.optString("baseVoice", "Puck"),
            stylePrompt = json.optString("stylePrompt", "Speak naturally with clear creator diction.")
        )
    }

    private fun extractError(raw: String): String {
        return runCatching {
            val obj = JSONObject(raw)
            obj.optJSONObject("detail")?.optString("message")
                ?: obj.optJSONObject("error")?.optString("message")
                ?: obj.optString("message").takeIf { it.isNotBlank() }
                ?: raw.take(120)
        }.getOrElse { raw.take(120).ifBlank { "Request failed" } }
    }
}
