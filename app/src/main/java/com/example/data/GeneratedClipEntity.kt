package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "generated_clips")
data class GeneratedClipEntity(
    @PrimaryKey val id: String,
    val voiceId: String,
    val voiceName: String,
    val languageTag: String,
    val scriptText: String,
    val vibe: String,
    val engineLabel: String,
    val audioFilePath: String,
    val durationMs: Long,
    val createdAt: Long = System.currentTimeMillis()
)
