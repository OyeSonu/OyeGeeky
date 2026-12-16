package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SwaraDao {
    @Query("SELECT * FROM voice_models ORDER BY CASE WHEN category = 'CLONED' THEN 0 WHEN category = 'EXTERNAL_API' THEN 1 ELSE 2 END, createdAt DESC")
    fun observeAllVoices(): Flow<List<VoiceModelEntity>>

    @Query("SELECT * FROM voice_models WHERE id = :id LIMIT 1")
    suspend fun getVoiceById(id: String): VoiceModelEntity?

    @Query("SELECT COUNT(*) FROM voice_models")
    suspend fun getVoiceCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertVoice(voice: VoiceModelEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertVoicesIgnore(voices: List<VoiceModelEntity>)

    @Update
    suspend fun updateVoice(voice: VoiceModelEntity)

    @Query("DELETE FROM voice_models WHERE id = :id")
    suspend fun deleteVoiceById(id: String)

    @Query("SELECT * FROM voice_reviews WHERE voiceId = :voiceId ORDER BY createdAt DESC")
    fun observeReviewsForVoice(voiceId: String): Flow<List<VoiceReviewEntity>>

    @Query("SELECT * FROM voice_reviews ORDER BY createdAt DESC")
    fun observeAllReviews(): Flow<List<VoiceReviewEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReview(review: VoiceReviewEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertReviewsIgnore(reviews: List<VoiceReviewEntity>)

    @Query("SELECT * FROM generated_clips ORDER BY createdAt DESC")
    fun observeAllClips(): Flow<List<GeneratedClipEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertClip(clip: GeneratedClipEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertClipsIgnore(clips: List<GeneratedClipEntity>)

    @Query("DELETE FROM generated_clips WHERE id = :id")
    suspend fun deleteClipById(id: String)

    @Query("SELECT * FROM external_api_configs ORDER BY createdAt DESC")
    fun observeApiConfigs(): Flow<List<ExternalApiConfigEntity>>

    @Query("SELECT * FROM external_api_configs WHERE id = :id LIMIT 1")
    suspend fun getApiConfigById(id: String): ExternalApiConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertApiConfig(config: ExternalApiConfigEntity)

    @Query("DELETE FROM external_api_configs WHERE id = :id")
    suspend fun deleteApiConfigById(id: String)
}
