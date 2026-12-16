package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FirestoreSyncRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun observeUserVoices(userId: String): Flow<List<VoiceProfileDoc>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/voices"
        emitAll(
            db.collection("users").document(userId).collection("voices")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        VoiceProfileDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeUserClips(userId: String): Flow<List<GeneratedClipDoc>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/clips"
        emitAll(
            db.collection("users").document(userId).collection("clips")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        GeneratedClipDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observePublicPackReviews(userId: String): Flow<List<PackReviewDoc>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "pack_reviews"
        emitAll(
            db.collection(path)
                .whereEqualTo("visibility", "public")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        PackReviewDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun syncVoice(voice: VoiceModelEntity): Result<Unit> {
        var docPath = "users/unauthenticated/voices/${voice.id}"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeDocId(voice.id)
            val docRef = db.collection("users").document(uid).collection("voices").document(safeId)
            docPath = docRef.path

            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "name" to voice.name.take(100),
                        "regionLabel" to voice.regionLabel.take(40),
                        "languageTag" to voice.languageTag.take(20),
                        "accentStyle" to voice.accentStyle.take(120),
                        "description" to voice.description.take(500),
                        "geminiVoiceName" to voice.geminiVoiceName.take(40),
                        "stylePrompt" to voice.stylePrompt.take(600),
                        "pitch" to voice.pitch.toDouble().coerceIn(0.5, 2.0),
                        "speed" to voice.speed.toDouble().coerceIn(0.5, 2.0),
                        "downloadState" to voice.downloadState,
                        "userRating" to voice.userRating.toLong().coerceIn(0L, 5L),
                        "topTags" to voice.topTags.take(160),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val doc = VoiceProfileDoc(
                    userId = uid,
                    name = voice.name,
                    regionLabel = voice.regionLabel,
                    languageTag = voice.languageTag,
                    accentStyle = voice.accentStyle,
                    description = voice.description,
                    category = voice.category,
                    engineType = voice.engineType,
                    geminiVoiceName = voice.geminiVoiceName,
                    stylePrompt = voice.stylePrompt,
                    pitch = voice.pitch.toDouble(),
                    speed = voice.speed.toDouble(),
                    downloadState = voice.downloadState,
                    userRating = voice.userRating.toLong(),
                    topTags = voice.topTags,
                    externalModelId = voice.externalModelId,
                    externalVoiceId = voice.externalVoiceId,
                    externalEndpoint = voice.externalEndpoint,
                    apiConfigId = voice.apiConfigId
                )
                docRef.set(doc.toCreateMap(uid)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteVoice(voiceId: String): Result<Unit> {
        var docPath = "users/unauthenticated/voices/$voiceId"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeDocId(voiceId)
            val docRef = db.collection("users").document(uid).collection("voices").document(safeId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun syncClip(clip: GeneratedClipEntity): Result<Unit> {
        var docPath = "users/unauthenticated/clips/${clip.id}"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeDocId(clip.id)
            val docRef = db.collection("users").document(uid).collection("clips").document(safeId)
            docPath = docRef.path
            val doc = GeneratedClipDoc(
                userId = uid,
                voiceId = clip.voiceId,
                voiceName = clip.voiceName,
                languageTag = clip.languageTag,
                scriptText = clip.scriptText,
                vibe = clip.vibe,
                engineLabel = clip.engineLabel,
                durationMs = clip.durationMs
            )
            docRef.set(doc.toCreateMap(uid)).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteClip(clipId: String): Result<Unit> {
        var docPath = "users/unauthenticated/clips/$clipId"
        return try {
            val uid = requireUserId()
            val safeId = sanitizeDocId(clipId)
            val docRef = db.collection("users").document(uid).collection("clips").document(safeId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun publishPackReview(
        voiceId: String,
        authorAlias: String,
        stars: Int,
        tag: String,
        comment: String
    ): Result<Unit> {
        var docPath = "pack_reviews/${voiceId}"
        return try {
            val uid = requireUserId()
            val safeVoiceId = sanitizeDocId(voiceId)
            val reviewId = sanitizeDocId("${safeVoiceId}_${uid.take(16)}")
            val docRef = db.collection("pack_reviews").document(reviewId)
            docPath = docRef.path

            val existing = docRef.get().await()
            val cleanComment = comment.trim().ifBlank { "Rated $stars/5 stars" }.take(400)
            val cleanTag = tag.trim().ifBlank { "Creator Rating" }.take(40)
            if (existing.exists()) {
                docRef.update(
                    mapOf(
                        "stars" to stars.coerceIn(1, 5).toLong(),
                        "tag" to cleanTag,
                        "comment" to cleanComment,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                val doc = PackReviewDoc(
                    userId = uid,
                    voiceId = safeVoiceId,
                    authorAlias = authorAlias.take(60).ifBlank { "Creator" },
                    stars = stars.coerceIn(1, 5).toLong(),
                    tag = cleanTag,
                    comment = cleanComment,
                    visibility = "public"
                )
                docRef.set(doc.toCreateMap(uid)).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    private fun sanitizeDocId(raw: String): String {
        return raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128).ifBlank { "doc_item" }
    }
}
