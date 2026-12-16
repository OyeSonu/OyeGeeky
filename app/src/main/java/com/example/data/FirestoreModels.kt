package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class VoiceProfileDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val regionLabel: String = "Hindi",
    val languageTag: String = "hi-IN",
    val accentStyle: String = "",
    val description: String = "",
    val category: String = VoiceCategory.PACK,
    val engineType: String = VoiceEngine.GEMINI_HYBRID,
    val geminiVoiceName: String = "Puck",
    val stylePrompt: String = "",
    val pitch: Double = 1.0,
    val speed: Double = 1.0,
    val downloadState: String = DownloadState.NOT_DOWNLOADED,
    val userRating: Long = 0L,
    val topTags: String = "",
    val externalModelId: String = "",
    val externalVoiceId: String = "",
    val externalEndpoint: String = "",
    val apiConfigId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> {
        val raw = mapOf<String, Any?>(
            "userId" to uid,
            "name" to name.take(100).ifBlank { "Voice Model" },
            "regionLabel" to regionLabel.take(40).ifBlank { "Hindi" },
            "languageTag" to languageTag.take(20).ifBlank { "hi-IN" },
            "accentStyle" to accentStyle.take(120),
            "description" to description.take(500),
            "category" to category,
            "engineType" to engineType,
            "geminiVoiceName" to geminiVoiceName.take(40),
            "stylePrompt" to stylePrompt.take(600),
            "pitch" to pitch.coerceIn(0.5, 2.0),
            "speed" to speed.coerceIn(0.5, 2.0),
            "downloadState" to downloadState,
            "userRating" to userRating.coerceIn(0L, 5L),
            "topTags" to topTags.take(160),
            "externalModelId" to externalModelId.take(120),
            "externalVoiceId" to externalVoiceId.take(120),
            "externalEndpoint" to externalEndpoint.take(300),
            "apiConfigId" to apiConfigId.take(64),
            "createdAt" to (createdAt ?: FieldValue.serverTimestamp()),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        @Suppress("UNCHECKED_CAST")
        return raw.filterValues { it != null } as Map<String, Any>
    }
}

@Keep
@IgnoreExtraProperties
data class GeneratedClipDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val voiceId: String = "",
    val voiceName: String = "",
    val languageTag: String = "hi-IN",
    val scriptText: String = "",
    val vibe: String = "Creator Hype",
    val engineLabel: String = "",
    val durationMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> {
        val raw = mapOf<String, Any?>(
            "userId" to uid,
            "voiceId" to voiceId.take(128).ifBlank { "pack_hindi_aarav" },
            "voiceName" to voiceName.take(100).ifBlank { "Voice" },
            "languageTag" to languageTag.take(20),
            "scriptText" to scriptText.take(4000).ifBlank { "Sample" },
            "vibe" to vibe.take(60).ifBlank { "Natural" },
            "engineLabel" to engineLabel.take(80).ifBlank { "Gemini Flash TTS" },
            "durationMs" to durationMs.coerceIn(0L, 3600000L),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        @Suppress("UNCHECKED_CAST")
        return raw.filterValues { it != null } as Map<String, Any>
    }
}

@Keep
@IgnoreExtraProperties
data class PackReviewDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val voiceId: String = "",
    val authorAlias: String = "Creator",
    val stars: Long = 5L,
    val tag: String = "Natural Accent",
    val comment: String = "",
    val visibility: String = "public",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun toCreateMap(uid: String): Map<String, Any> {
        val raw = mapOf<String, Any?>(
            "userId" to uid,
            "voiceId" to voiceId.take(128),
            "authorAlias" to authorAlias.take(60).ifBlank { "Creator" },
            "stars" to stars.coerceIn(1L, 5L),
            "tag" to tag.take(40).ifBlank { "Creator Rating" },
            "comment" to comment.take(400).ifBlank { "Rated $stars/5 stars" },
            "visibility" to "public",
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        @Suppress("UNCHECKED_CAST")
        return raw.filterValues { it != null } as Map<String, Any>
    }
}
