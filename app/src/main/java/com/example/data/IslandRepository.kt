package com.example.data

import android.content.Context
import com.example.R
import com.example.model.BlockType
import com.example.model.IslandBlock
import com.example.model.IslandCreation
import com.example.model.IslandExplorer
import com.example.model.UserProfile
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.Firebase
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

class IslandRepository(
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

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId"
        emitAll(
            db.collection("users").document(userId)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            UserProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val fsError = unwrapFirestoreError(error)
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveUserProfile(
        userId: String,
        displayName: String,
        shirtColor: String,
        skinColor: String,
        hairColor: String,
        hatStyle: String,
        sfxEnabled: Boolean
    ): Result<Unit> {
        val docPath = "users/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            val cleanName = displayName.trim().take(30).ifEmpty { "Explorer" }
            val docRef = db.collection("users").document(uid)
            val exists = docRef.get().await().exists()
            if (exists) {
                docRef.update(
                    mapOf(
                        "displayName" to cleanName,
                        "shirtColor" to shirtColor,
                        "skinColor" to skinColor,
                        "hairColor" to hairColor,
                        "hatStyle" to hatStyle,
                        "sfxEnabled" to sfxEnabled,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to cleanName,
                        "shirtColor" to shirtColor,
                        "skinColor" to skinColor,
                        "hairColor" to hairColor,
                        "hatStyle" to hatStyle,
                        "sfxEnabled" to sfxEnabled,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    fun observeCreations(userId: String): Flow<List<IslandCreation>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "island_creations"
        emitAll(
            db.collection(path)
                .whereEqualTo("visibility", "public")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        IslandCreation::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val fsError = unwrapFirestoreError(error)
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createCreation(
        creatorName: String,
        title: String,
        prompt: String,
        worldX: Double,
        worldZ: Double,
        animStyle: String,
        statusText: String,
        voxels: List<String>
    ): Result<String> {
        var docPath = "island_creations"
        return try {
            val uid = requireUserId()
            val cleanCreator = creatorName.trim().take(30).ifEmpty { "Explorer" }
            val cleanTitle = title.trim().take(60).ifEmpty { "Voxel Creation" }
            val cleanPrompt = prompt.trim().take(480).ifEmpty { cleanTitle }
            val cleanStatus = statusText.trim().take(80)
            val safeVoxels = voxels.take(450).ifEmpty { listOf("0,0,0,#58B947") }
            val docRef = db.collection("island_creations").document()
            docPath = docRef.path
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "creatorName" to cleanCreator,
                    "visibility" to "public",
                    "title" to cleanTitle,
                    "prompt" to cleanPrompt,
                    "worldX" to worldX.coerceIn(-120.0, 120.0),
                    "worldZ" to worldZ.coerceIn(-120.0, 120.0),
                    "animStyle" to animStyle,
                    "statusText" to cleanStatus,
                    "voxels" to safeVoxels,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteCreation(creationId: String): Result<Unit> {
        val docPath = "island_creations/$creationId"
        return try {
            requireUserId()
            require(creationId.isNotBlank()) { "Creation ID must not be blank" }
            db.collection("island_creations").document(creationId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    fun observeBlocks(userId: String): Flow<List<IslandBlock>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "island_blocks"
        emitAll(
            db.collection(path)
                .whereEqualTo("visibility", "public")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        IslandBlock::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val fsError = unwrapFirestoreError(error)
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun placeBlock(bx: Int, by: Int, bz: Int, blockType: BlockType): Result<Unit> {
        val safeX = bx.coerceIn(-120, 120)
        val safeY = by.coerceIn(0, 40)
        val safeZ = bz.coerceIn(-120, 120)
        val blockId = IslandBlock.docIdFor(safeX, safeY, safeZ)
        val docPath = "island_blocks/$blockId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("island_blocks").document(blockId)
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "blockType" to blockType.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "visibility" to "public",
                        "bx" to safeX.toLong(),
                        "by" to safeY.toLong(),
                        "bz" to safeZ.toLong(),
                        "blockType" to blockType.name,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun removeBlock(blockId: String): Result<Unit> {
        val docPath = "island_blocks/$blockId"
        return try {
            requireUserId()
            require(blockId.isNotBlank()) { "Block ID must not be blank" }
            db.collection("island_blocks").document(blockId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    fun observeExplorers(userId: String): Flow<List<IslandExplorer>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "island_explorers"
        emitAll(
            db.collection(path)
                .whereEqualTo("visibility", "public")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        IslandExplorer::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val fsError = unwrapFirestoreError(error)
                    if (fsError == null && error is CancellationException) throw error
                    val toLog = fsError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun upsertExplorerPresence(
        userId: String,
        displayName: String,
        posX: Double,
        posY: Double,
        posZ: Double,
        yaw: Double,
        shirtColor: String,
        skinColor: String,
        hairColor: String,
        hatStyle: String
    ): Result<Unit> {
        val docPath = "island_explorers/$userId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user presence write." }
            val cleanName = displayName.trim().take(30).ifEmpty { "Explorer" }
            val docRef = db.collection("island_explorers").document(uid)
            val exists = docRef.get().await().exists()
            if (exists) {
                docRef.update(
                    mapOf(
                        "displayName" to cleanName,
                        "posX" to posX.coerceIn(-150.0, 150.0),
                        "posY" to posY.coerceIn(0.0, 50.0),
                        "posZ" to posZ.coerceIn(-150.0, 150.0),
                        "yaw" to yaw.coerceIn(-3600.0, 3600.0),
                        "shirtColor" to shirtColor,
                        "skinColor" to skinColor,
                        "hairColor" to hairColor,
                        "hatStyle" to hatStyle,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "visibility" to "public",
                        "displayName" to cleanName,
                        "posX" to posX.coerceIn(-150.0, 150.0),
                        "posY" to posY.coerceIn(0.0, 50.0),
                        "posZ" to posZ.coerceIn(-150.0, 150.0),
                        "yaw" to yaw.coerceIn(-3600.0, 3600.0),
                        "shirtColor" to shirtColor,
                        "skinColor" to skinColor,
                        "hairColor" to hairColor,
                        "hatStyle" to hatStyle,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun removeExplorerPresence(userId: String): Result<Unit> {
        val docPath = "island_explorers/$userId"
        return try {
            val uid = auth.currentUser?.uid ?: return Result.success(Unit)
            if (uid != userId) return Result.success(Unit)
            db.collection("island_explorers").document(uid).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    private fun unwrapFirestoreError(error: Throwable): FirebaseFirestoreException? =
        generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
}
