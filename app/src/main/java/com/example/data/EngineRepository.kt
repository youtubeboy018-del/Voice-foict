package com.example.data

import com.example.core.OperationType
import com.example.core.handleFirestoreError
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

class EngineRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google before saving projects.")

    private fun projectsCol(uid: String) =
        db.collection("users").document(uid).collection("projects")

    private fun objectsCol(uid: String, projectId: String) =
        projectsCol(uid).document(projectId).collection("objects")

    private fun missionsCol(uid: String, projectId: String) =
        projectsCol(uid).document(projectId).collection("missions")

    fun observeProjects(userId: String): Flow<List<GameProject>> = flow {
        val path = "users/$userId/projects"
        emitAll(
            projectsCol(userId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(GameProject::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.updatedAt?.seconds ?: it.createdAt?.seconds ?: 0L }
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeProject(userId: String, projectId: String): Flow<GameProject?> = flow {
        val path = "users/$userId/projects/$projectId"
        emitAll(
            projectsCol(userId).document(projectId)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(GameProject::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(fsError ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeObjects(userId: String, projectId: String): Flow<List<SceneObject>> = flow {
        val path = "users/$userId/projects/$projectId/objects"
        emitAll(
            objectsCol(userId, projectId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(SceneObject::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeMissions(userId: String, projectId: String): Flow<List<GameMission>> = flow {
        val path = "users/$userId/projects/$projectId/missions"
        emitAll(
            missionsCol(userId, projectId)
                .snapshots()
                .map { snap ->
                    snap.toObjects(GameMission::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val fsError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsError == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == userId) {
                        handleFirestoreError(fsError ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createProject(
        name: String,
        description: String,
        skyPhase: SkyPhase = SkyPhase.DAY,
        includeStarterCity: Boolean = false
    ): Result<String> {
        val safeName = name.trim().take(60)
        val safeDesc = description.trim().take(300)
        if (safeName.isEmpty()) return Result.failure(IllegalArgumentException("Project name is required."))
        var docPath = "users/unknown/projects"
        return try {
            val uid = requireUserId()
            val docRef = projectsCol(uid).document()
            docPath = docRef.path
            val projectId = docRef.id

            // Clean open green grass world only — no default city map or default spawn point!
            val projectPayload = mapOf(
                "userId" to uid,
                "name" to safeName,
                "description" to safeDesc,
                "skyPhase" to skyPhase.name,
                "autoCycle" to false,
                "cycleSpeed" to 1.0,
                "timeOfDayHours" to skyPhase.defaultHour.toDouble(),
                "playerCash" to 25000L,
                "renderQuality" to RenderQuality.HIGH.name,
                "chunkLoadRadius" to 2L,
                "showColliders" to false,
                "showCullingMap" to true,
                "objectCount" to 0L,
                "missionCount" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(projectPayload).await()
            Result.success(projectId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteProject(projectId: String): Result<Unit> {
        var docPath = "users/unknown/projects/$projectId"
        return try {
            val uid = requireUserId()
            docPath = projectsCol(uid).document(projectId).path
            val objs = objectsCol(uid, projectId).get().await()
            for (d in objs.documents) d.reference.delete().await()
            val missions = missionsCol(uid, projectId).get().await()
            for (d in missions.documents) d.reference.delete().await()
            projectsCol(uid).document(projectId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateProjectSettings(
        projectId: String,
        updates: Map<String, Any>
    ): Result<Unit> {
        var docPath = "users/unknown/projects/$projectId"
        return try {
            val uid = requireUserId()
            docPath = projectsCol(uid).document(projectId).path
            val safeUpdates = updates.toMutableMap().apply {
                put("updatedAt", FieldValue.serverTimestamp())
            }
            projectsCol(uid).document(projectId).update(safeUpdates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addSceneObject(
        projectId: String,
        name: String,
        category: ObjectCategory,
        meshPreset: String,
        customObjPath: String? = null,
        posX: Float,
        posY: Float = 0f,
        posZ: Float,
        rotY: Float = 0f,
        scale: Float = 1f,
        colorHex: String,
        colliderW: Float,
        colliderH: Float,
        colliderD: Float,
        vehicleConfirmed: Boolean = false,
        waterVolume: Boolean = (category == ObjectCategory.WATER),
        npcMode: Boolean = false,
        npcWaypoints: List<NpcWaypoint> = emptyList(),
        safeHouseEnabled: Boolean = (category == ObjectCategory.HOUSE),
        housePrice: Long = 15000L,
        houseOwned: Boolean = false,
        houseSpawnX: Float = posX,
        houseSpawnY: Float = posY,
        houseSpawnZ: Float = posZ,
        houseImagePath: String? = null,
        aiRigConfig: AiRigProfile? = null,
        aiVehicleConfig: AiVehicleProfile? = null
    ): Result<String> {
        var docPath = "users/unknown/projects/$projectId/objects"
        return try {
            val uid = requireUserId()
            val docRef = objectsCol(uid, projectId).document()
            docPath = docRef.path
            val isNonSolid = category == ObjectCategory.ROAD || category == ObjectCategory.WATER || category == ObjectCategory.SPAWN
            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "projectId" to projectId,
                "name" to name.trim().ifBlank { "Object" }.take(60),
                "category" to category.name,
                "meshPreset" to meshPreset.take(60),
                "posX" to posX.toDouble().coerceIn(-100000.0, 100000.0),
                "posY" to posY.toDouble().coerceIn(-10000.0, 100000.0),
                "posZ" to posZ.toDouble().coerceIn(-100000.0, 100000.0),
                "rotY" to rotY.toDouble().coerceIn(-360.0, 360.0),
                "scale" to scale.toDouble().coerceIn(0.001, 100000.0),
                "colorHex" to colorHex.take(9),
                "colliderEnabled" to !isNonSolid,
                "colliderW" to colliderW.toDouble().coerceIn(0.001, 100000.0),
                "colliderH" to colliderH.toDouble().coerceIn(0.001, 100000.0),
                "colliderD" to colliderD.toDouble().coerceIn(0.001, 100000.0),
                "vehicleConfirmed" to vehicleConfirmed,
                "waterVolume" to waterVolume,
                "npcMode" to npcMode,
                "npcWaypoints" to npcWaypoints.take(24).map { it.toMap() },
                "safeHouseEnabled" to safeHouseEnabled,
                "housePrice" to housePrice.coerceIn(0L, 100000000L),
                "houseOwned" to houseOwned,
                "houseSpawnX" to houseSpawnX.toDouble().coerceIn(-100000.0, 100000.0),
                "houseSpawnY" to houseSpawnY.toDouble().coerceIn(-10000.0, 100000.0),
                "houseSpawnZ" to houseSpawnZ.toDouble().coerceIn(-100000.0, 100000.0),
                "aiRigReady" to (aiRigConfig?.verifiedByAi == true),
                "aiCarReady" to (aiVehicleConfig?.verifiedByAi == true),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!customObjPath.isNullOrBlank()) {
                payload["customObjPath"] = customObjPath.take(500)
            }
            if (!houseImagePath.isNullOrBlank()) {
                payload["houseImagePath"] = houseImagePath.take(500)
            }
            if (aiRigConfig != null) {
                payload["aiRigConfig"] = aiRigConfig.toMap()
            }
            if (aiVehicleConfig != null) {
                payload["aiVehicleConfig"] = aiVehicleConfig.toMap()
            }
            docRef.set(payload).await()
            projectsCol(uid).document(projectId).update(
                mapOf(
                    "objectCount" to FieldValue.increment(1),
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

    suspend fun updateSceneObject(
        projectId: String,
        objectId: String,
        updates: Map<String, Any>
    ): Result<Unit> {
        var docPath = "users/unknown/projects/$projectId/objects/$objectId"
        return try {
            val uid = requireUserId()
            docPath = objectsCol(uid, projectId).document(objectId).path
            val safeUpdates = updates.toMutableMap().apply {
                put("updatedAt", FieldValue.serverTimestamp())
            }
            objectsCol(uid, projectId).document(objectId).update(safeUpdates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteSceneObject(projectId: String, objectId: String): Result<Unit> {
        var docPath = "users/unknown/projects/$projectId/objects/$objectId"
        return try {
            val uid = requireUserId()
            docPath = objectsCol(uid, projectId).document(objectId).path
            objectsCol(uid, projectId).document(objectId).delete().await()
            projectsCol(uid).document(projectId).update(
                mapOf(
                    "objectCount" to FieldValue.increment(-1),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveMission(
        projectId: String,
        missionId: String? = null,
        title: String,
        presetType: MissionPreset,
        startX: Float,
        startZ: Float,
        startMessage: String,
        finishMessage: String,
        waypoints: List<MissionWaypoint>,
        rewardPoints: Int,
        timeLimitSec: Int,
        autoTrigger: Boolean
    ): Result<String> {
        var docPath = "users/unknown/projects/$projectId/missions"
        return try {
            val uid = requireUserId()
            val boundedWps = waypoints.take(12).map { it.toMap() }
            if (missionId.isNullOrBlank()) {
                val docRef = missionsCol(uid, projectId).document()
                docPath = docRef.path
                val payload = mapOf(
                    "userId" to uid,
                    "projectId" to projectId,
                    "title" to title.trim().ifBlank { presetType.label }.take(60),
                    "presetType" to presetType.name,
                    "startX" to startX.toDouble().coerceIn(-100000.0, 100000.0),
                    "startZ" to startZ.toDouble().coerceIn(-100000.0, 100000.0),
                    "startMessage" to startMessage.take(200),
                    "finishMessage" to finishMessage.take(200),
                    "waypoints" to boundedWps,
                    "rewardPoints" to rewardPoints.coerceIn(0, 1000000).toLong(),
                    "timeLimitSec" to timeLimitSec.coerceIn(0, 3600).toLong(),
                    "autoTrigger" to autoTrigger,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
                projectsCol(uid).document(projectId).update(
                    mapOf(
                        "missionCount" to FieldValue.increment(1),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                Result.success(docRef.id)
            } else {
                val docRef = missionsCol(uid, projectId).document(missionId)
                docPath = docRef.path
                docRef.update(
                    mapOf(
                        "title" to title.trim().ifBlank { presetType.label }.take(60),
                        "presetType" to presetType.name,
                        "startX" to startX.toDouble().coerceIn(-100000.0, 100000.0),
                        "startZ" to startZ.toDouble().coerceIn(-100000.0, 100000.0),
                        "startMessage" to startMessage.take(200),
                        "finishMessage" to finishMessage.take(200),
                        "waypoints" to boundedWps,
                        "rewardPoints" to rewardPoints.coerceIn(0, 1000000).toLong(),
                        "timeLimitSec" to timeLimitSec.coerceIn(0, 3600).toLong(),
                        "autoTrigger" to autoTrigger,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                Result.success(missionId)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (missionId == null) OperationType.CREATE else OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteMission(projectId: String, missionId: String): Result<Unit> {
        var docPath = "users/unknown/projects/$projectId/missions/$missionId"
        return try {
            val uid = requireUserId()
            docPath = missionsCol(uid, projectId).document(missionId).path
            missionsCol(uid, projectId).document(missionId).delete().await()
            projectsCol(uid).document(projectId).update(
                mapOf(
                    "missionCount" to FieldValue.increment(-1),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

}
