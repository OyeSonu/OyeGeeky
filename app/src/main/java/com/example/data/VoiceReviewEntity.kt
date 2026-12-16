package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "voice_reviews")
data class VoiceReviewEntity(
    @PrimaryKey val id: String,
    val voiceId: String,
    val authorName: String,
    val stars: Int,
    val tag: String,
    val comment: String,
    val createdAt: Long = System.currentTimeMillis()
)
