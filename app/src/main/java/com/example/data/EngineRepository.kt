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
        skyPhase: SkyPhase = SkyPhase.AFTERNOON,
        includeStarterCity: Boolean = true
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

            val starterObjects = if (includeStarterCity) buildStarterCity(uid, projectId) else emptyList()
            val starterMissions = if (includeStarterCity) buildStarterMissions(uid, projectId) else emptyList()

            val projectPayload = mapOf(
                "userId" to uid,
                "name" to safeName,
                "description" to safeDesc,
                "skyPhase" to skyPhase.name,
                "autoCycle" to false,
                "cycleSpeed" to 1.0,
                "renderQuality" to RenderQuality.HIGH.name,
                "chunkLoadRadius" to 2L,
                "showColliders" to false,
                "showCullingMap" to true,
                "objectCount" to starterObjects.size.toLong(),
                "missionCount" to starterMissions.size.toLong(),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(projectPayload).await()

            starterObjects.forEach { payload ->
                objectsCol(uid, projectId).document().set(payload).await()
            }
            starterMissions.forEach { payload ->
                missionsCol(uid, projectId).document().set(payload).await()
            }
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
        aiRigConfig: AiRigProfile? = null,
        aiVehicleConfig: AiVehicleProfile? = null
    ): Result<String> {
        var docPath = "users/unknown/projects/$projectId/objects"
        return try {
            val uid = requireUserId()
            val docRef = objectsCol(uid, projectId).document()
            docPath = docRef.path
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
                "colliderEnabled" to true,
                "colliderW" to colliderW.toDouble().coerceIn(0.001, 100000.0),
                "colliderH" to colliderH.toDouble().coerceIn(0.001, 100000.0),
                "colliderD" to colliderD.toDouble().coerceIn(0.001, 100000.0),
                "vehicleConfirmed" to vehicleConfirmed,
                "waterVolume" to waterVolume,
                "aiRigReady" to (aiRigConfig?.verifiedByAi == true),
                "aiCarReady" to (aiVehicleConfig?.verifiedByAi == true),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!customObjPath.isNullOrBlank()) {
                payload["customObjPath"] = customObjPath.take(500)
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
                    "startX" to startX.toDouble().coerceIn(-500.0, 500.0),
                    "startZ" to startZ.toDouble().coerceIn(-500.0, 500.0),
                    "startMessage" to startMessage.take(200),
                    "finishMessage" to finishMessage.take(200),
                    "waypoints" to boundedWps,
                    "rewardPoints" to rewardPoints.coerceIn(0, 100000).toLong(),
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
                        "startX" to startX.toDouble().coerceIn(-500.0, 500.0),
                        "startZ" to startZ.toDouble().coerceIn(-500.0, 500.0),
                        "startMessage" to startMessage.take(200),
                        "finishMessage" to finishMessage.take(200),
                        "waypoints" to boundedWps,
                        "rewardPoints" to rewardPoints.coerceIn(0, 100000).toLong(),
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

    private fun buildStarterCity(uid: String, projectId: String): List<Map<String, Any>> {
        fun item(
            name: String,
            cat: ObjectCategory,
            preset: String,
            x: Double,
            z: Double,
            rotY: Double = 0.0,
            color: String,
            w: Double,
            h: Double,
            d: Double,
            scale: Double = 1.0,
            isCar: Boolean = false
        ): Map<String, Any> = mapOf(
            "userId" to uid,
            "projectId" to projectId,
            "name" to name,
            "category" to cat.name,
            "meshPreset" to preset,
            "posX" to x,
            "posY" to 0.0,
            "posZ" to z,
            "rotY" to rotY,
            "scale" to scale,
            "colorHex" to color,
            "colliderEnabled" to (cat != ObjectCategory.ROAD && cat != ObjectCategory.WATER),
            "colliderW" to w,
            "colliderH" to h,
            "colliderD" to d,
            "vehicleConfirmed" to isCar,
            "waterVolume" to (cat == ObjectCategory.WATER),
            "aiRigReady" to (cat == ObjectCategory.CHARACTER),
            "aiCarReady" to isCar,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )

        return listOf(
            item("Hero Character", ObjectCategory.CHARACTER, "char_hero", 0.0, 2.0, 0.0, "#E2E8F0", 0.9, 1.85, 0.9),
            item("Apex GT Coupe", ObjectCategory.VEHICLE, "car_sports", 4.5, 4.0, 0.0, "#00E5FF", 2.1, 1.3, 4.2, isCar = true),
            item("Crystal Lagoon", ObjectCategory.WATER, "water_plane", -16.0, 26.0, 0.0, "#0EA5E9", 14.0, 0.6, 14.0),
            item("Main Blvd 1", ObjectCategory.ROAD, "road_straight", 0.0, 0.0, 0.0, "#1E293B", 10.0, 0.2, 10.0),
            item("Main Blvd 2", ObjectCategory.ROAD, "road_straight", 0.0, 10.0, 0.0, "#1E293B", 10.0, 0.2, 10.0),
            item("Main Blvd 3", ObjectCategory.ROAD, "road_straight", 0.0, 20.0, 0.0, "#1E293B", 10.0, 0.2, 10.0),
            item("Main Blvd 4", ObjectCategory.ROAD, "road_straight", 0.0, -10.0, 0.0, "#1E293B", 10.0, 0.2, 10.0),
            item("Cross Ave", ObjectCategory.ROAD, "road_cross", 0.0, 30.0, 0.0, "#1E293B", 10.0, 0.2, 10.0),
            item("Sky Tower West", ObjectCategory.BUILDING, "skyscraper_cyber", -13.0, 12.0, 0.0, "#1B263B", 7.0, 24.0, 7.0),
            item("Glass Plaza East", ObjectCategory.BUILDING, "tower_glass", 13.5, 14.0, 0.0, "#1E3A5F", 6.0, 18.0, 6.0),
            item("Metro Block SW", ObjectCategory.BUILDING, "apartment_block", -14.0, -6.0, 90.0, "#334155", 8.0, 10.0, 6.0),
            item("Fuel Plaza SE", ObjectCategory.BUILDING, "gas_station", 14.5, -5.0, -90.0, "#475569", 10.0, 4.5, 7.0),
            item("North Spire", ObjectCategory.BUILDING, "tower_glass", -13.0, 34.0, 0.0, "#0F2942", 6.0, 20.0, 6.0),
            item("Stunt Ramp", ObjectCategory.RAMP, "ramp_stunt", -1.0, 22.0, 0.0, "#FFB300", 5.0, 2.2, 7.0),
            item("Palm West", ObjectCategory.TREE, "tree_palm", -7.5, 6.0, 0.0, "#10B981", 1.8, 5.5, 1.8),
            item("Palm East", ObjectCategory.TREE, "tree_palm", 7.5, 22.0, 45.0, "#10B981", 1.8, 5.5, 1.8),
            item("Street Lamp N", ObjectCategory.PROP, "lamp_street", 6.2, 10.0, 0.0, "#CBD5E1", 0.6, 5.5, 0.6)
        )
    }

    private fun buildStarterMissions(uid: String, projectId: String): List<Map<String, Any>> {
        return listOf(
            mapOf(
                "userId" to uid,
                "projectId" to projectId,
                "title" to "Downtown Drift Race",
                "presetType" to MissionPreset.RACE.name,
                "startX" to 0.0,
                "startZ" to 12.0,
                "startMessage" to "RACE LIVE! Blast through the boulevard checkpoints.",
                "finishMessage" to "VICTORY! Boulevard Sprint cleared.",
                "waypoints" to listOf(
                    MissionWaypoint(0f, 26f, "Checkpoint 1/3 — Hit the ramp!", 4.5f).toMap(),
                    MissionWaypoint(10f, 32f, "Checkpoint 2/3 — Hard right drift!", 4.5f).toMap(),
                    MissionWaypoint(0f, -8f, "Final Checkpoint — Cross the line!", 5.0f).toMap()
                ),
                "rewardPoints" to 1500L,
                "timeLimitSec" to 90L,
                "autoTrigger" to true,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
    }
}
