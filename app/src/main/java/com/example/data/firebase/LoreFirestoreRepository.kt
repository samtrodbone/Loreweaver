package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.model.FolkTale
import com.example.data.model.LiteraryWorld
import com.example.data.model.StoryCharacter
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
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

class LoreFirestoreRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google to access your Loreweaver archive.")

    fun observeWorlds(userId: String): Flow<List<LiteraryWorld>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in account mismatch." }
        val path = "users/$uid/worlds"
        emitAll(
            db.collection("users").document(uid).collection("worlds")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        LiteraryWorld::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeWorld(userId: String, worldId: String): Flow<LiteraryWorld?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in account mismatch." }
        val path = "users/$uid/worlds/$worldId"
        emitAll(
            db.collection("users").document(uid).collection("worlds").document(worldId)
                .snapshots()
                .map { snapshot ->
                    if (!snapshot.exists()) null
                    else snapshot.toObject(
                        LiteraryWorld::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(ex, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeTales(userId: String, worldId: String): Flow<List<FolkTale>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in account mismatch." }
        val path = "users/$uid/worlds/$worldId/tales"
        emitAll(
            db.collection("users").document(uid).collection("worlds").document(worldId)
                .collection("tales")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        FolkTale::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createWorld(
        userId: String,
        title: String,
        sourceName: String,
        sourceType: String,
        sourceExcerpt: String?,
        mainPlotBasis: String,
        settingAndPlace: String,
        timeAndEra: String,
        folkloreVoice: String,
        themes: List<String>,
        characters: List<StoryCharacter>
    ): Result<String> {
        var docPath = "users/$userId/worlds"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in account mismatch." }
            val docRef = db.collection("users").document(uid).collection("worlds").document()
            docPath = docRef.path

            val cleanTitle = title.trim().ifBlank { "Untitled Chronicle" }.take(200)
            val cleanSourceName = sourceName.trim().ifBlank { "Manuscript" }.take(240)
            val validSourceType = if (sourceType in setOf("PDF", "DOCUMENT", "PASTED")) sourceType else "PASTED"
            val cleanExcerpt = sourceExcerpt?.trim()?.takeIf { it.isNotEmpty() }?.take(2000)

            val payload = mapOf(
                "userId" to uid,
                "title" to cleanTitle,
                "sourceName" to cleanSourceName,
                "sourceType" to validSourceType,
                "sourceExcerpt" to cleanExcerpt,
                "mainPlotBasis" to mainPlotBasis.trim().ifBlank { "A world shaped by its central conflict." }.take(6000),
                "settingAndPlace" to settingAndPlace.trim().ifBlank { "An evocative frontier realm." }.take(4000),
                "timeAndEra" to timeAndEra.trim().ifBlank { "An age of turning tides." }.take(2000),
                "folkloreVoice" to folkloreVoice.trim().ifBlank { "Fireside Fairy Tale" }.take(160),
                "themes" to themes.map { it.trim().take(80) }.filter { it.isNotEmpty() }.take(10),
                "characters" to characters.take(16).map { it.toFirestoreMap() },
                "taleCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveFolkTale(
        userId: String,
        worldId: String,
        title: String,
        epigraph: String?,
        storyBody: String,
        moralProverb: String?,
        traditionStyle: String,
        featuredCharacters: List<String>
    ): Result<String> {
        var docPath = "users/$userId/worlds/$worldId/tales"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in account mismatch." }
            require(worldId.isNotBlank()) { "World ID must not be blank." }

            val worldRef = db.collection("users").document(uid).collection("worlds").document(worldId)
            val taleRef = worldRef.collection("tales").document()
            docPath = taleRef.path

            val payload = mapOf(
                "userId" to uid,
                "worldId" to worldId,
                "title" to title.trim().ifBlank { "A Tale by the Hearth" }.take(240),
                "epigraph" to epigraph?.trim()?.takeIf { it.isNotEmpty() }?.take(800),
                "storyBody" to storyBody.trim().ifBlank { "The fire crackled softly..." }.take(40000),
                "moralProverb" to moralProverb?.trim()?.takeIf { it.isNotEmpty() }?.take(800),
                "traditionStyle" to traditionStyle.trim().ifBlank { "Fireside Fairy Tale" }.take(160),
                "featuredCharacters" to featuredCharacters.map { it.trim().take(100) }.filter { it.isNotEmpty() }.take(16),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }

            val batch = db.batch()
            batch.set(taleRef, payload)
            batch.update(
                worldRef,
                mapOf(
                    "taleCount" to FieldValue.increment(1L),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(taleRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteTale(userId: String, worldId: String, taleId: String, currentCount: Long): Result<Unit> {
        val docPath = "users/$userId/worlds/$worldId/tales/$taleId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in account mismatch." }
            val worldRef = db.collection("users").document(uid).collection("worlds").document(worldId)
            val taleRef = worldRef.collection("tales").document(taleId)
            val batch = db.batch()
            batch.delete(taleRef)
            if (currentCount > 0L) {
                batch.update(
                    worldRef,
                    mapOf(
                        "taleCount" to FieldValue.increment(-1L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteWorld(userId: String, worldId: String): Result<Unit> {
        val docPath = "users/$userId/worlds/$worldId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in account mismatch." }
            val worldRef = db.collection("users").document(uid).collection("worlds").document(worldId)
            val talesSnapshot = worldRef.collection("tales").get().await()
            val batch = db.batch()
            talesSnapshot.documents.forEach { taleDoc ->
                batch.delete(taleDoc.reference)
            }
            batch.delete(worldRef)
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
