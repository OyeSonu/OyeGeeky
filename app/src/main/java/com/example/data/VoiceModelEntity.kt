package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

object VoiceCategory {
    const val PACK = "PACK"
    const val CLONED = "CLONED"
    const val EXTERNAL_API = "EXTERNAL_API"
}

object VoiceEngine {
    const val GEMINI_HYBRID = "GEMINI_HYBRID"
    const val OFFLINE_SYSTEM = "OFFLINE_SYSTEM"
    const val ELEVENLABS = "ELEVENLABS"
    const val SARVAM = "SARVAM"
    const val OPENAI = "OPENAI"
    const val CUSTOM_API = "CUSTOM_API"
}

object DownloadState {
    const val NOT_DOWNLOADED = "NOT_DOWNLOADED"
    const val DOWNLOADING = "DOWNLOADING"
    const val DOWNLOADED = "DOWNLOADED"
}

@Entity(tableName = "voice_models")
data class VoiceModelEntity(
    @PrimaryKey val id: String,
    val name: String,
    val regionLabel: String,
    val languageTag: String,
    val accentStyle: String,
    val description: String,
    val category: String,
    val engineType: String,
    val geminiVoiceName: String,
    val stylePrompt: String,
    val pitch: Float = 1.0f,
    val speed: Float = 1.0f,
    val sampleFilePath: String? = null,
    val previewSampleText: String,
    val packSizeLabel: String = "1.8 MB",
    val downloadState: String = DownloadState.NOT_DOWNLOADED,
    val isFree: Boolean = true,
    val averageRating: Float = 4.8f,
    val ratingCount: Int = 0,
    val userRating: Int = 0,
    val topTags: String = "Natural Accent,Reels Ready",
    val externalModelId: String = "",
    val externalVoiceId: String = "",
    val externalEndpoint: String = "",
    val apiConfigId: String = "",
    val createdAt: Long = System.currentTimeMillis()
)
