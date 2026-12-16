package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "external_api_configs")
data class ExternalApiConfigEntity(
    @PrimaryKey val id: String,
    val provider: String,
    val displayName: String,
    val baseUrl: String,
    val modelId: String,
    val isPaidPlan: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)
