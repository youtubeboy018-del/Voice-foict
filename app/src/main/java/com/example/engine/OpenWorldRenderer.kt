package com.example.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.opengl.Matrix
import com.example.R
import com.example.data.AiRigProfile
import com.example.data.AiVehicleProfile
import com.example.data.CharacterAnim
import com.example.data.ChunkStatus
import com.example.data.EngineTelemetry
import com.example.data.GameMission
import com.example.data.MapEntityDot
import com.example.data.NpcWaypoint
import com.example.data.ObjectCategory
import com.example.data.RenderQuality
import com.example.data.SceneObject
import com.example.data.SkyPhase
import com.example.data.SoundSlot
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicReference
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Hardware-accelerated OpenGL ES 2.0 landscape open-world renderer for FAYSAL OWGE:
 * - Clean green grass chunk streaming grid (no default city or default spawn)
 * - 6-plane camera frustum culling
 * - Realistic 24-minute = 24-hour continuous Day / Sunset / Night cycle
 * - High-quality multi-segment articulated animations (thigh/shin, upper/lower arm, torso, punch, shoot, swim)
 * - Skeleton bone overlay strictly hidden during gameplay (Editor selected-object only)
 * - Spawn Points strictly hidden during gameplay (Editor dev beacon only)
 * - AI NPC Traffic Cars (stop for player & queue behind other cars, stealable!)
 * - AI NPC Pedestrians (patrol custom waypoints)
 * - Procedural 3D Bank (Bank Robbery preset) & Safe Houses with interior spawn
 */
class OpenWorldRenderer(
    private val context: Context,
    private val onTelemetry: (EngineTelemetry) -> Unit,
    private val onMissionBanner: (String, Boolean) -> Unit,
    private val onSoundEvent: (SoundSlot) -> Unit = {},
    private val onEngineAudio: (Boolean, Float) -> Unit = { _, _ -> },
    private val onMissionReward: (Int) -> Unit = {},
    private val onMissionWin: (String, Int) -> Unit = { _, _ -> }
) : GLSurfaceView.Renderer {

    companion object {
        const val CHUNK_SIZE = 24f
        const val GRID_HALF = 2 // 5x5 chunks: -2..+2
    }

    // Scene state pushed from ViewModel
    @Volatile var sceneObjects: List<SceneObject> = emptyList()
    @Volatile var missions: List<GameMission> = emptyList()
    @Volatile var selectedObjectId: String? = null
    @Volatile var skyPhase: SkyPhase = SkyPhase.DAY
    @Volatile var autoCycle: Boolean = false
    @Volatile var cycleSpeed: Float = 1f
    @Volatile var timeOfDayHours: Float = 12.0f
    @Volatile var customSkyPaths: Map<SkyPhase, String> = emptyMap()
    @Volatile var renderQuality: RenderQuality = RenderQuality.HIGH
    @Volatile var chunkLoadRadius: Int = 2
    @Volatile var showColliders: Boolean = false
    @Volatile var showRigOverlay: Boolean = false
    @Volatile var isPlaytest: Boolean = false
    @Volatile var isLobbyPreview: Boolean = false
    @Volatile var lobbyYawDeg: Float = 0f
    @Volatile var lobbyBgPath: String? = null
    @Volatile var maxPlayerHealth: Int = 100
    @Volatile var policeEnabled: Boolean = true
    @Volatile var policeModelPath: String? = null
    @Volatile var gpsTargetX: Float? = null
    @Volatile var gpsTargetZ: Float? = null
    @Volatile var gpsTargetLabel: String? = null
    @Volatile var previewAnim: CharacterAnim = CharacterAnim.IDLE

    // Playtest input controls (multi-touch safe volatile flags)
    @Volatile var joyX: Float = 0f
    @Volatile var joyY: Float = 0f
    @Volatile var wantsJump: Boolean = false
    @Volatile var wantsCrouch: Boolean = false
    @Volatile var wantsLookUp: Boolean = false
    @Volatile var wantsRun: Boolean = false
    @Volatile var wantsTurbo: Boolean = false
    @Volatile var wantsBrake: Boolean = false

    // One-shot action timers (punch / shoot)
    @Volatile private var punchTimer: Float = 0f
    @Volatile private var shootTimer: Float = 0f

    // Camera state
    @Volatile var orbitYawDeg: Float = 38f
    @Volatile var orbitPitchDeg: Float = 22f
    @Volatile var orbitDistance: Float = 22f
    @Volatile var focusX: Float = 0f
    @Volatile var focusY: Float = 1.6f
    @Volatile var focusZ: Float = 0f

    // Player & Driving runtime state
    private var playerX = 0f
    private var playerY = 0f
    private var playerZ = 0f
    private var playerVelY = 0f
    private var playerYawDeg = 0f
    private var activeAnim = CharacterAnim.IDLE
    private var smoothSpeed = 0f
    private var drivingVehicleId: String? = null
    private var vehicleSpeed = 0f
    private var vehicleSteerDeg = 0f
    private var wheelSpinRad = 0f
    private var isPlayerSwimming = false
    private var crashCooldown = 0f
    private var brakeCooldown = 0f

    // Health, Death & Wanted Police runtime state
    @Volatile private var playerHealth: Float = 100f
    @Volatile private var isPlayerDead: Boolean = false
    @Volatile private var wantedStars: Int = 0
    @Volatile private var npcKills: Int = 0
    private var peakFallSpeed: Float = 0f
    private var damageFlashTimer: Float = 0f

    // Police officer runtime state (1-to-5 star chase AI)
    private data class PoliceOfficer(
        val id: Int,
        var x: Float,
        var z: Float,
        var yawDeg: Float,
        var shootCooldown: Float = 0.9f,
        var moving: Boolean = true,
        var flashTimer: Float = 0f
    )
    private val policeOfficers = ArrayList<PoliceOfficer>()
    private var nextPoliceId = 1

    // Smooth animation blend cache for fluid transitions
    private var blendHipBob = 0f
    private var blendSpine = 0f
    private var blendLThigh = 0f; private var blendRThigh = 0f
    private var blendLKnee = 0f; private var blendRKnee = 0f
    private var blendLArm = 0f; private var blendRArm = 0f
    private var blendLElbow = -8f; private var blendRElbow = -8f
    private var blendCrouch = 0f
    private var blendHead = 0f

    // NPC runtime tracking (so cars obey traffic & pedestrians walk routes live)
    private data class NpcRuntimeState(
        var x: Float,
        var y: Float,
        var z: Float,
        var yawDeg: Float,
        var speed: Float = 0f,
        var waypointIdx: Int = 0,
        var waitTimer: Float = 0f,
        var wheelSpin: Float = 0f,
        var moving: Boolean = false,
        var hp: Float = 100f,
        var alive: Boolean = true,
        var hitFlash: Float = 0f
    )
    private val npcStates = ConcurrentHashMap<String, NpcRuntimeState>()

    // Mission runtime state
    private var activeMissionId: String? = null
    private var activeWaypointIdx = 0
    private var completedMissions = HashSet<String>()

    // GL handles
    private var litProgram = 0
    private var skyProgram = 0
    private var flatProgram = 0

    private lateinit var boxMesh: MeshBuffer
    private lateinit var rampMesh: MeshBuffer
    private lateinit var wheelMesh: MeshBuffer
    private lateinit var cylinderMesh: MeshBuffer
    private lateinit var wireBoxMesh: MeshBuffer
    private lateinit var skyDomeMesh: MeshBuffer

    // Sky textures per phase + override tracking
    private val defaultSkyTexIds = IntArray(3)
    private val customSkyTexIds = ConcurrentHashMap<String, Int>()
    private var loadedCustomPaths = HashSet<String>()
    private val customObjCache = ConcurrentHashMap<String, MeshBuffer>()
    private val failedObjPaths = HashSet<String>()
    private val identityMatrix = FloatArray(16).also { Matrix.setIdentityM(it, 0) }
    private val lobbyQuadVerts: java.nio.FloatBuffer = java.nio.ByteBuffer
        .allocateDirect(6 * 3 * 4)
        .order(java.nio.ByteOrder.nativeOrder())
        .asFloatBuffer()
        .apply {
            put(
                floatArrayOf(
                    -1f, -1f, 0f,
                     1f, -1f, 0f,
                     1f,  1f, 0f,
                    -1f, -1f, 0f,
                     1f,  1f, 0f,
                    -1f,  1f, 0f
                )
            )
            position(0)
        }
    private val lobbyQuadUvs: java.nio.FloatBuffer = java.nio.ByteBuffer
        .allocateDirect(6 * 2 * 4)
        .order(java.nio.ByteOrder.nativeOrder())
        .asFloatBuffer()
        .apply {
            put(
                floatArrayOf(
                    0f, 1f,
                    1f, 1f,
                    1f, 0f,
                    0f, 1f,
                    1f, 0f,
                    0f, 0f
                )
            )
            position(0)
        }

    // Snapshot capture for AI Vision
    private val pendingSnapshotCallback = AtomicReference<((Bitmap?) -> Unit)?>(null)
    private var surfaceW = 1
    private var surfaceH = 1

    // Matrices & Frustum
    private val projMatrix = FloatArray(16)
    private val viewMatrix = FloatArray(16)
    private val vpMatrix = FloatArray(16)
    private val modelMatrix = FloatArray(16)
    private val mvpMatrix = FloatArray(16)
    private val frustumPlanes = Array(6) { FloatArray(4) }
    private val camPos = FloatArray(3)

    // Timing & telemetry
    private var lastFrameNs = System.nanoTime()
    private var animTime = 0f
    private var fpsFrameCount = 0
    private var fpsLastReportNs = System.nanoTime()
    private var currentFps = 60

    fun requestSnapshot(callback: (Bitmap?) -> Unit) {
        pendingSnapshotCallback.set(callback)
    }

    fun triggerPunch() {
        if (isPlayerDead) return
        punchTimer = 0.48f
        onSoundEvent(SoundSlot.PUNCH)
        applyPlayerAttack(range = 4.2f, damage = 50f)
    }

    fun triggerShoot() {
        if (isPlayerDead) return
        shootTimer = 0.36f
        onSoundEvent(SoundSlot.GUNSHOT)
        applyPlayerAttack(range = 24.0f, damage = 55f)
    }

    fun setGpsTarget(x: Float, z: Float, label: String) {
        gpsTargetX = x
        gpsTargetZ = z
        gpsTargetLabel = label
    }

    fun clearGpsTarget() {
        gpsTargetX = null
        gpsTargetZ = null
        gpsTargetLabel = null
    }

    private fun applyPlayerAttack(range: Float, damage: Float) {
        val fwdRad = Math.toRadians(playerYawDeg.toDouble()).toFloat()
        val fwdX = sin(fwdRad)
        val fwdZ = cos(fwdRad)
        val rangeSq = range * range

        var hitAny = false
        // Check NPC pedestrians
        for (obj in sceneObjects) {
            if (obj.categoryEnum != ObjectCategory.CHARACTER || !obj.npcMode) continue
            val st = npcStates.getOrPut(obj.id) {
                NpcRuntimeState(obj.posX.toFloat(), obj.posY.toFloat(), obj.posZ.toFloat(), obj.rotY.toFloat())
            }
            if (!st.alive) continue
            val dx = st.x - playerX
            val dz = st.z - playerZ
            val dSq = dx * dx + dz * dz
            if (dSq > rangeSq) continue
            val d = sqrt(dSq).coerceAtLeast(0.01f)
            val dot = (dx / d) * fwdX + (dz / d) * fwdZ
            if (d < 2.2f || dot > 0.35f) {
                st.hp -= damage
                st.hitFlash = 0.25f
                hitAny = true
                if (st.hp <= 0f) {
                    st.alive = false
                    st.moving = false
                    npcKills++
                    if (policeEnabled && wantedStars < 5) {
                        wantedStars = (wantedStars + 1).coerceAtMost(5)
                        onMissionBanner("★".repeat(wantedStars) + " WANTED LEVEL $wantedStars!", false)
                    } else if (!policeEnabled) {
                        onMissionBanner("NPC Defeated ($npcKills)", false)
                    }
                }
                break
            }
        }
        // Check attacking police officers (can knock one out while shooting/punching!)
        if (!hitAny && policeOfficers.isNotEmpty()) {
            val iter = policeOfficers.iterator()
            while (iter.hasNext()) {
                val p = iter.next()
                val dx = p.x - playerX
                val dz = p.z - playerZ
                val dSq = dx * dx + dz * dz
                if (dSq <= rangeSq) {
                    val d = sqrt(dSq).coerceAtLeast(0.01f)
                    val dot = (dx / d) * fwdX + (dz / d) * fwdZ
                    if (d < 2.2f || dot > 0.35f) {
                        iter.remove()
                        if (policeEnabled && wantedStars < 5) {
                            wantedStars = (wantedStars + 1).coerceAtMost(5)
                        }
                        break
                    }
                }
            }
        }
    }

    private fun applyDamage(amount: Float) {
        if (isPlayerDead || !isPlaytest) return
        playerHealth = (playerHealth - amount).coerceAtLeast(0f)
        damageFlashTimer = 0.25f
        if (playerHealth <= 0f) {
            isPlayerDead = true
            vehicleSpeed = 0f
            onEngineAudio(false, 0f)
            onSoundEvent(SoundSlot.CRASH)
        }
    }

    fun respawnPlayer(activeHomeHouseId: String? = null) {
        resetPlaytestFromSpawn(activeHomeHouseId)
    }

    /**
     * Spawns the player at the configured Safe House (if active) or required explicit Spawn Point.
     * Returns false when no explicit Spawn Point exists on the map.
     */
    fun resetPlaytestFromSpawn(activeHomeHouseId: String? = null): Boolean {
        val homeHouse = activeHomeHouseId?.let { id ->
            sceneObjects.firstOrNull { it.id == id && it.actsAsSafeHouse && it.houseOwned }
        }
        val spawn = sceneObjects.firstOrNull { it.categoryEnum == ObjectCategory.SPAWN }
        if (homeHouse == null && spawn == null) {
            return false
        }
        if (homeHouse != null) {
            playerX = homeHouse.houseSpawnX.toFloat()
            playerY = homeHouse.houseSpawnY.toFloat().coerceAtLeast(0f)
            playerZ = homeHouse.houseSpawnZ.toFloat()
            playerYawDeg = homeHouse.rotY.toFloat()
        } else if (spawn != null) {
            playerX = spawn.posX.toFloat()
            playerY = spawn.posY.toFloat().coerceAtLeast(0f)
            playerZ = spawn.posZ.toFloat()
            playerYawDeg = spawn.rotY.toFloat()
        }
        playerVelY = 0f
        peakFallSpeed = 0f
        playerHealth = maxPlayerHealth.coerceIn(50, 1000).toFloat()
        isPlayerDead = false
        wantedStars = 0
        npcKills = 0
        damageFlashTimer = 0f
        policeOfficers.clear()
        drivingVehicleId = null
        vehicleSpeed = 0f
        isPlayerSwimming = false
        punchTimer = 0f
        shootTimer = 0f
        activeMissionId = null
        activeWaypointIdx = 0
        completedMissions.clear()
        npcStates.clear()
        return true
    }

    fun teleportToCoordinates(x: Float, y: Float, z: Float, yawDeg: Float = 0f) {
        drivingVehicleId = null
        vehicleSpeed = 0f
        isPlayerSwimming = false
        playerX = x
        playerY = y.coerceAtLeast(0f)
        playerZ = z
        playerYawDeg = yawDeg
        playerVelY = 0f
    }

    fun startMissionFromPhone(missionId: String): String? {
        val m = missions.firstOrNull { it.id == missionId } ?: return null
        completedMissions.remove(m.id)
        activeMissionId = m.id
        activeWaypointIdx = 0
        drivingVehicleId = null
        vehicleSpeed = 0f
        playerX = m.startX.toFloat()
        playerZ = m.startZ.toFloat()
        playerY = 0f
        playerVelY = 0f
        onMissionBanner(m.startMessage.ifBlank { "${m.title} started!" }, false)
        return m.title
    }

    fun abortActiveMission(): Boolean {
        val had = activeMissionId != null
        activeMissionId = null
        activeWaypointIdx = 0
        if (had) onMissionBanner("Mission cancelled.", false)
        return had
    }

    fun summonAndEnterNearestCar(): String? {
        val vehicles = sceneObjects.filter { it.vehicleConfirmed || it.categoryEnum == ObjectCategory.VEHICLE }
        if (vehicles.isEmpty()) return null
        val nearest = vehicles.minByOrNull { obj ->
            val st = npcStates[obj.id]
            val cx = st?.x ?: obj.posX.toFloat()
            val cz = st?.z ?: obj.posZ.toFloat()
            distSq(playerX, playerZ, cx, cz)
        } ?: return null
        val st = npcStates[nearest.id]
        playerX = st?.x ?: nearest.posX.toFloat()
        playerZ = st?.z ?: nearest.posZ.toFloat()
        playerY = st?.y ?: nearest.posY.toFloat()
        playerYawDeg = st?.yawDeg ?: nearest.rotY.toFloat()
        drivingVehicleId = nearest.id
        vehicleSpeed = 0f
        isPlayerSwimming = false
        return nearest.name
    }

    /**
     * Enters/exits the nearest vehicle (including stealing live AI NPC traffic cars!).
     */
    fun toggleEnterExitVehicle(): String? {
        val activeCarId = drivingVehicleId
        if (activeCarId != null) {
            // Leave stolen/driven car at its current runtime position
            npcStates[activeCarId] = NpcRuntimeState(playerX, playerY, playerZ, playerYawDeg, speed = 0f)
            playerX -= 2.2f
            drivingVehicleId = null
            vehicleSpeed = 0f
            onEngineAudio(false, 0f)
            return null
        }
        val nearestCar = sceneObjects
            .filter { it.vehicleConfirmed || it.categoryEnum == ObjectCategory.VEHICLE }
            .map { obj ->
                val st = npcStates[obj.id]
                val cx = st?.x ?: obj.posX.toFloat()
                val cy = st?.y ?: obj.posY.toFloat()
                val cz = st?.z ?: obj.posZ.toFloat()
                val cyaw = st?.yawDeg ?: obj.rotY.toFloat()
                Triple(obj, Triple(cx, cy, cz), cyaw)
            }
            .minByOrNull { (_, pos, _) -> distSq(playerX, playerZ, pos.first, pos.third) }

        if (nearestCar != null && distSq(playerX, playerZ, nearestCar.second.first, nearestCar.second.third) < 42f) {
            val (obj, pos, yaw) = nearestCar
            drivingVehicleId = obj.id
            playerX = pos.first
            playerY = pos.second
            playerZ = pos.third
            playerYawDeg = yaw
            vehicleSpeed = 0f
            return if (obj.npcMode) "${obj.name} (Stolen!)" else obj.name
        }
        return null
    }

    fun focusOnObject(obj: SceneObject) {
        focusX = obj.posX.toFloat()
        focusY = (obj.posY.toFloat() + (obj.colliderH.toFloat() * 0.45f)).coerceIn(1f, 8f)
        focusZ = obj.posZ.toFloat()
        orbitDistance = when (obj.categoryEnum) {
            ObjectCategory.CHARACTER -> 5.8f
            ObjectCategory.VEHICLE -> 7.6f
            ObjectCategory.SPAWN -> 8.0f
            ObjectCategory.BUILDING, ObjectCategory.BANK, ObjectCategory.HOUSE -> 22f
            else -> 11f
        }
    }

    /** World-ray vs bounding sphere object picking on touch tap. */
    fun pickObjectId(touchX: Float, touchY: Float): String? {
        if (surfaceW <= 0 || surfaceH <= 0) return null
        val ndcX = (2f * touchX / surfaceW) - 1f
        val ndcY = 1f - (2f * touchY / surfaceH)

        val invVp = FloatArray(16)
        if (!Matrix.invertM(invVp, 0, vpMatrix, 0)) return null

        val nearWorld = unproject(invVp, ndcX, ndcY, -1f)
        val farWorld = unproject(invVp, ndcX, ndcY, 1f)
        val dx = farWorld[0] - nearWorld[0]
        val dy = farWorld[1] - nearWorld[1]
        val dz = farWorld[2] - nearWorld[2]
        val len = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-5f)
        val rx = dx / len; val ry = dy / len; val rz = dz / len

        var bestId: String? = null
        var bestT = Float.MAX_VALUE
        for (obj in sceneObjects) {
            if (obj.categoryEnum == ObjectCategory.ROAD) continue
            val ox = obj.posX.toFloat()
            val s = obj.scale.toFloat().coerceAtLeast(0.15f)
            val oy = obj.posY.toFloat() + (obj.colliderH.toFloat() * s * 0.5f)
            val oz = obj.posZ.toFloat()
            val radius = max(obj.colliderW.toFloat(), max(obj.colliderH.toFloat(), obj.colliderD.toFloat())) * s * 0.65f + 0.9f

            val ocX = ox - nearWorld[0]
            val ocY = oy - nearWorld[1]
            val ocZ = oz - nearWorld[2]
            val proj = ocX * rx + ocY * ry + ocZ * rz
            if (proj < 0f) continue
            val closestSq = (ocX * ocX + ocY * ocY + ocZ * ocZ) - proj * proj
            if (closestSq <= radius * radius && proj < bestT) {
                bestT = proj
                bestId = obj.id
            }
        }
        return bestId
    }

    private fun unproject(invVp: FloatArray, x: Float, y: Float, z: Float): FloatArray {
        val inV = floatArrayOf(x, y, z, 1f)
        val out = FloatArray(4)
        Matrix.multiplyMV(out, 0, invVp, 0, inV, 0)
        val w = if (abs(out[3]) > 1e-6f) out[3] else 1f
        return floatArrayOf(out[0] / w, out[1] / w, out[2] / w)
    }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)

        litProgram = GlShaders.linkProgram(GlShaders.LIT_VERTEX_SHADER, GlShaders.LIT_FRAGMENT_SHADER)
        skyProgram = GlShaders.linkProgram(GlShaders.SKY_VERTEX_SHADER, GlShaders.SKY_FRAGMENT_SHADER)
        flatProgram = GlShaders.linkProgram(GlShaders.FLAT_VERTEX_SHADER, GlShaders.FLAT_FRAGMENT_SHADER)

        boxMesh = GlMeshPrimitives.createUnitBox()
        rampMesh = GlMeshPrimitives.createUnitRamp()
        wheelMesh = GlMeshPrimitives.createWheelCylinder(14)
        cylinderMesh = GlMeshPrimitives.createUprightCylinder(12)
        wireBoxMesh = GlMeshPrimitives.createWireBox()
        skyDomeMesh = GlMeshPrimitives.createSkyDome(150f, 14, 28)

        defaultSkyTexIds[0] = loadDrawableTexture(R.drawable.img_sky_day_1798279901949)
        defaultSkyTexIds[1] = loadDrawableTexture(R.drawable.img_sky_afternoon_1798279903201)
        defaultSkyTexIds[2] = loadDrawableTexture(R.drawable.img_sky_night_1798279903615)
        customSkyTexIds.clear()
        loadedCustomPaths.clear()
        customObjCache.clear()
        failedObjPaths.clear()
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        surfaceW = width.coerceAtLeast(1)
        surfaceH = height.coerceAtLeast(1)
        GLES20.glViewport(0, 0, surfaceW, surfaceH)
        val ratio = surfaceW.toFloat() / surfaceH.toFloat()
        Matrix.perspectiveM(projMatrix, 0, 56f, ratio, 0.4f, 260f)
    }

    override fun onDrawFrame(gl: GL10?) {
        val nowNs = System.nanoTime()
        val dt = ((nowNs - lastFrameNs) / 1_000_000_000f).coerceIn(0.001f, 0.08f)
        lastFrameNs = nowNs
        animTime += dt
        if (punchTimer > 0f) punchTimer = (punchTimer - dt).coerceAtLeast(0f)
        if (shootTimer > 0f) shootTimer = (shootTimer - dt).coerceAtLeast(0f)
        if (crashCooldown > 0f) crashCooldown = (crashCooldown - dt).coerceAtLeast(0f)
        if (brakeCooldown > 0f) brakeCooldown = (brakeCooldown - dt).coerceAtLeast(0f)

        // Realistic open-world 24-minute = 24-hour cycle (1 real minute = 1 game hour at 1.0x!)
        if (autoCycle) {
            timeOfDayHours = (timeOfDayHours + (dt / 60f) * cycleSpeed) % 24f
            skyPhase = when {
                timeOfDayHours in 6.5f..16.2f -> SkyPhase.DAY
                timeOfDayHours in 16.2f..19.5f || timeOfDayHours in 5.0f..6.5f -> SkyPhase.AFTERNOON
                else -> SkyPhase.NIGHT
            }
        }

        if (isLobbyPreview) {
            onEngineAudio(false, 0f)
            drawStartLobbyScene()
            return
        }

        if (damageFlashTimer > 0f) damageFlashTimer = (damageFlashTimer - dt).coerceAtLeast(0f)
        if (isPlaytest) {
            if (!isPlayerDead) {
                stepPlaytestSimulation(dt)
                stepNpcTrafficAndPeds(dt)
                stepPoliceWantedAi(dt)
            } else {
                onEngineAudio(false, 0f)
            }
        } else {
            activeAnim = previewAnim
            onEngineAudio(false, 0f)
        }

        updateCamera()
        extractFrustumPlanes(vpMatrix)

        val atm = atmosphereForHour(timeOfDayHours)
        GLES20.glClearColor(atm.fogR, atm.fogG, atm.fogB, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        drawSkyDome(atm)
        setupLitUniforms(atm)

        // Chunk streaming + Frustum culling pass
        val camChunkX = floor(camPos[0] / CHUNK_SIZE).toInt()
        val camChunkZ = floor(camPos[2] / CHUNK_SIZE).toInt()

        val objectsByChunk = HashMap<Pair<Int, Int>, MutableList<SceneObject>>()
        for (obj in sceneObjects) {
            val st = npcStates[obj.id]
            val ox = if (isPlaytest && st != null) st.x else obj.posX.toFloat()
            val oz = if (isPlaytest && st != null) st.z else obj.posZ.toFloat()
            val cx = floor(ox / CHUNK_SIZE).toInt()
            val cz = floor(oz / CHUNK_SIZE).toInt()
            objectsByChunk.getOrPut(cx to cz) { ArrayList() }.add(obj)
        }

        val chunkStatuses = ArrayList<ChunkStatus>(25)
        var loadedCount = 0
        var culledCount = 0
        var renderedObjects = 0
        var renderedTris = 0

        for (cx in -GRID_HALF..GRID_HALF) {
            for (cz in -GRID_HALF..GRID_HALF) {
                val distChunks = max(abs(cx - camChunkX), abs(cz - camChunkZ))
                val inRadius = distChunks <= chunkLoadRadius
                val minX = cx * CHUNK_SIZE
                val maxX = minX + CHUNK_SIZE
                val minZ = cz * CHUNK_SIZE
                val maxZ = minZ + CHUNK_SIZE
                val objs = objectsByChunk[cx to cz].orEmpty()

                val visible = inRadius && isAabbInFrustum(minX, -1f, minZ, maxX, 34f, maxZ)
                if (inRadius) loadedCount++
                if (inRadius && !visible) culledCount++

                chunkStatuses.add(ChunkStatus(cx, cz, inRadius, visible, objs.size))

                if (visible) {
                    drawGrassGroundChunk(minX, minZ, cx, cz, atm)
                    renderedTris += 2

                    for (obj in objs) {
                        val isSelected = !isPlaytest && obj.id == selectedObjectId
                        val tris = drawSceneObject(obj, atm, isSelected)
                        renderedObjects++
                        renderedTris += tris
                    }
                }
            }
        }

        // In Playtest mode, always draw the player's own articulated hero avatar if not driving!
        if (isPlaytest && drivingVehicleId == null) {
            val heroObj = sceneObjects.firstOrNull { it.categoryEnum == ObjectCategory.CHARACTER && !it.npcMode }
                ?: SceneObject(id = "__player__", name = "Player", category = ObjectCategory.CHARACTER.name, colorHex = "#00E5FF")
            val heroMesh = heroObj.customObjPath?.let { getOrLoadCustomObj(it) }
            drawCharacter(
                obj = heroObj,
                px = playerX, py = playerY, pz = playerZ, ry = playerYawDeg,
                s = heroObj.scale.toFloat().coerceIn(0.001f, 100000f),
                rgb = parseColorRgb(heroObj.colorHex),
                isSelected = false,
                anim = activeAnim,
                customMesh = heroMesh
            )
            renderedTris += 260
        }

        // Draw active chasing Police Officers (1-to-5 star Wanted system!)
        if (isPlaytest && policeOfficers.isNotEmpty()) {
            val customPolMesh = policeModelPath?.takeIf { it.isNotBlank() }?.let { getOrLoadCustomObj(it) }
            val policeObjTemplate = SceneObject(
                id = "__police__",
                name = "Police Officer",
                category = ObjectCategory.CHARACTER.name,
                colorHex = "#1D4ED8"
            )
            for (p in policeOfficers) {
                drawCharacter(
                    obj = policeObjTemplate,
                    px = p.x, py = 0f, pz = p.z, ry = p.yawDeg,
                    s = 1.0f,
                    rgb = floatArrayOf(0.11f, 0.25f, 0.65f),
                    isSelected = false,
                    anim = if (p.moving) CharacterAnim.RUN else CharacterAnim.SHOOT,
                    customMesh = customPolMesh
                )
                // Flashing red/blue police siren shoulder badge
                val redOn = sin(animTime * 16f + p.id) > 0f
                drawLitBox(
                    p.x, 1.98f, p.z, 0.28f, 0.14f, 0.18f, p.yawDeg,
                    if (redOn) 1f else 0.1f, 0.1f, if (redOn) 0.15f else 1f, 1f, 0.9f, 1.2f
                )
                renderedTris += 260
            }
        }

        drawMissions()

        val snapshotCb = pendingSnapshotCallback.getAndSet(null)
        if (snapshotCb != null) {
            snapshotCb(captureViewportBitmap())
        }

        fpsFrameCount++
        if (nowNs - fpsLastReportNs >= 350_000_000L) {
            val elapsed = (nowNs - fpsLastReportNs) / 1_000_000_000f
            currentFps = (fpsFrameCount / elapsed).toInt().coerceIn(1, 120)
            fpsFrameCount = 0
            fpsLastReportNs = nowNs

            val carName = drivingVehicleId?.let { id -> sceneObjects.firstOrNull { it.id == id }?.name }
            val entities = ArrayList<MapEntityDot>(sceneObjects.size + missions.size + policeOfficers.size)
            for (o in sceneObjects) {
                val st = npcStates[o.id]
                val ex = st?.x ?: o.posX.toFloat()
                val ez = st?.z ?: o.posZ.toFloat()
                when {
                    o.categoryEnum == ObjectCategory.BANK -> entities.add(MapEntityDot(ex, ez, "BANK", o.name))
                    o.actsAsSafeHouse -> entities.add(MapEntityDot(ex, ez, "HOUSE", o.name))
                    o.categoryEnum == ObjectCategory.VEHICLE || o.vehicleConfirmed -> {
                        if (o.id != drivingVehicleId) entities.add(MapEntityDot(ex, ez, "VEHICLE", o.name))
                    }
                    o.categoryEnum == ObjectCategory.CHARACTER && o.npcMode && (st?.alive != false) -> {
                        entities.add(MapEntityDot(ex, ez, "NPC", o.name))
                    }
                }
            }
            for (m in missions) {
                if (m.id !in completedMissions) {
                    entities.add(MapEntityDot(m.startX.toFloat(), m.startZ.toFloat(), "MISSION", m.title))
                }
            }
            for (p in policeOfficers) {
                entities.add(MapEntityDot(p.x, p.z, "POLICE", "Police"))
            }

            onTelemetry(
                EngineTelemetry(
                    fps = currentFps,
                    loadedChunks = loadedCount,
                    totalChunks = 25,
                    culledChunks = culledCount,
                    renderedObjects = renderedObjects,
                    totalTriangles = renderedTris,
                    playerX = playerX,
                    playerY = playerY,
                    playerZ = playerZ,
                    playerYawDeg = playerYawDeg,
                    cameraYawDeg = orbitYawDeg,
                    timeOfDayHours = timeOfDayHours,
                    activeAnim = activeAnim,
                    drivingVehicleName = carName,
                    vehicleSpeedKmh = abs(vehicleSpeed * 3.6f).toInt(),
                    isSwimming = isPlayerSwimming,
                    health = playerHealth.toInt().coerceIn(0, maxPlayerHealth.coerceAtLeast(50)),
                    maxHealth = maxPlayerHealth.coerceAtLeast(50),
                    isDead = isPlayerDead,
                    wantedStars = wantedStars,
                    activePoliceCount = policeOfficers.size,
                    npcKills = npcKills,
                    gpsTargetX = gpsTargetX,
                    gpsTargetZ = gpsTargetZ,
                    gpsTargetLabel = gpsTargetLabel,
                    mapEntities = entities,
                    activeMissionId = activeMissionId,
                    activeWaypointIdx = activeWaypointIdx,
                    completedMissionIds = completedMissions.toSet(),
                    activeChunks = chunkStatuses
                )
            )
        }
    }

    private fun stepPlaytestSimulation(dt: Float) {
        val yawRad = Math.toRadians(orbitYawDeg.toDouble()).toFloat()
        val fwdX = -sin(yawRad)
        val fwdZ = -cos(yawRad)
        val rightX = cos(yawRad)
        val rightZ = -sin(yawRad)

        val moveX = rightX * joyX + fwdX * joyY
        val moveZ = rightZ * joyX + fwdZ * joyY
        val mag = sqrt(moveX * moveX + moveZ * moveZ).coerceAtMost(1f)

        val currentCar = drivingVehicleId?.let { id -> sceneObjects.firstOrNull { it.id == id } }
        if (currentCar != null) {
            val profile = currentCar.vehicleProfile
            val throttle = if (wantsBrake) -1.2f else joyY
            val maxSpd = if (wantsTurbo) profile.maxSpeed * 1.45f else profile.maxSpeed
            vehicleSpeed += throttle * profile.acceleration * dt
            if (wantsBrake && abs(vehicleSpeed) > 3f && brakeCooldown <= 0f) {
                onSoundEvent(SoundSlot.BRAKE)
                brakeCooldown = 0.8f
            }
            val drag = if (wantsBrake) 4.2f else 1.7f
            vehicleSpeed *= (1f - (drag * dt)).coerceIn(0.45f, 1f)
            vehicleSpeed = vehicleSpeed.coerceIn(-maxSpd * 0.45f, maxSpd)

            vehicleSteerDeg = (-joyX * profile.steeringMaxDeg)
            val turnRate = (vehicleSpeed * 0.085f) * (-joyX) * 68f * dt
            playerYawDeg += turnRate

            val carYawRad = Math.toRadians(playerYawDeg.toDouble()).toFloat()
            val nextX = playerX + sin(carYawRad) * vehicleSpeed * dt
            val nextZ = playerZ + cos(carYawRad) * vehicleSpeed * dt
            if (!hitsSolidCollider(nextX, nextZ, 1.3f, excludeId = currentCar.id)) {
                playerX = nextX.coerceIn(-58f, 58f)
                playerZ = nextZ.coerceIn(-58f, 58f)
            } else {
                if (abs(vehicleSpeed) > 3.5f && crashCooldown <= 0f) {
                    onSoundEvent(SoundSlot.CRASH)
                    if (abs(vehicleSpeed) > 9f) {
                        applyDamage((abs(vehicleSpeed) - 6f) * 1.4f)
                    }
                    crashCooldown = 0.65f
                }
                vehicleSpeed *= -0.25f
            }
            wheelSpinRad += (vehicleSpeed / profile.wheelRadius.coerceAtLeast(0.2f)) * dt
            onEngineAudio(true, abs(vehicleSpeed) / maxSpd.coerceAtLeast(1f))
            isPlayerSwimming = false
            activeAnim = CharacterAnim.CROUCH
        } else {
            onEngineAudio(false, 0f)
            val waterObj = findWaterAt(playerX, playerZ)
            val waterSurfaceY = waterObj?.let {
                it.posY.toFloat() + (it.colliderH.toFloat() * it.scale.toFloat().coerceAtLeast(0.001f) * 0.6f)
            }
            val inWater = waterSurfaceY != null && playerY <= (waterSurfaceY + 0.55f)
            isPlayerSwimming = inWater

            val targetSpeed = if (inWater) {
                if (wantsRun) 6.6f else 4.5f
            } else {
                if (wantsRun) 11.5f else if (wantsCrouch) 3.2f else 6.8f
            }
            smoothSpeed += ((mag * targetSpeed) - smoothSpeed) * (10f * dt).coerceIn(0f, 1f)

            if (mag > 0.08f) {
                val nx = moveX / mag
                val nz = moveZ / mag
                val nextX = playerX + nx * smoothSpeed * dt
                val nextZ = playerZ + nz * smoothSpeed * dt
                if (!hitsSolidCollider(nextX, nextZ, 0.55f)) {
                    playerX = nextX.coerceIn(-58f, 58f)
                    playerZ = nextZ.coerceIn(-58f, 58f)
                }
                val targetYaw = Math.toDegrees(atan2(nx.toDouble(), nz.toDouble())).toFloat()
                playerYawDeg = lerpAngleDeg(playerYawDeg, targetYaw, (12f * dt).coerceIn(0f, 1f))
            }

            if (inWater && waterSurfaceY != null) {
                val targetY = waterSurfaceY - 0.15f + sin(animTime * 3.2f) * 0.06f
                playerY += (targetY - playerY) * (6f * dt).coerceIn(0f, 1f)
                playerVelY = 0f
                if (wantsJump) {
                    playerVelY = 6.4f
                    playerY = waterSurfaceY + 0.72f
                    wantsJump = false
                }
            } else {
                if (wantsJump && playerY <= 0.02f) {
                    playerVelY = 8.4f
                    wantsJump = false
                }
                playerVelY -= 21f * dt
                if (playerVelY < peakFallSpeed) peakFallSpeed = playerVelY
                playerY += playerVelY * dt
                if (playerY <= 0f) {
                    // Realistic Fall Damage when landing hard from high drop!
                    if (peakFallSpeed < -11.5f) {
                        val fallDmg = (-peakFallSpeed - 10.5f) * 6.5f
                        applyDamage(fallDmg)
                        onSoundEvent(SoundSlot.CRASH)
                        onMissionBanner("Fall damage -${fallDmg.toInt()} HP!", false)
                    }
                    peakFallSpeed = 0f
                    playerY = 0f
                    playerVelY = 0f
                }
            }

            activeAnim = when {
                punchTimer > 0f -> CharacterAnim.PUNCH
                shootTimer > 0f -> CharacterAnim.SHOOT
                inWater -> CharacterAnim.SWIM
                playerY > 0.15f -> CharacterAnim.JUMP
                wantsCrouch -> CharacterAnim.CROUCH
                wantsLookUp -> CharacterAnim.LOOK_UP
                mag > 0.12f && joyY < -0.35f -> CharacterAnim.WALK_BACK
                mag > 0.12f -> CharacterAnim.RUN
                else -> CharacterAnim.IDLE
            }
        }

        checkMissionTriggers()
    }

    /**
     * Live AI loop for NPC Traffic Cars (stops smoothly if player or another car blocks ahead!)
     * and NPC Pedestrians (walks waypoints with smooth turning & animations).
     */
    private fun stepNpcTrafficAndPeds(dt: Float) {
        val npcObjects = sceneObjects.filter { it.npcMode && it.id != drivingVehicleId }
        for (obj in npcObjects) {
            val wps = obj.parsedNpcWaypoints
            if (wps.isEmpty()) continue
            val st = npcStates.getOrPut(obj.id) {
                NpcRuntimeState(obj.posX.toFloat(), obj.posY.toFloat(), obj.posZ.toFloat(), obj.rotY.toFloat())
            }
            val wp = wps[st.waypointIdx % wps.size]
            val dx = wp.x - st.x
            val dz = wp.z - st.z
            val dist = sqrt(dx * dx + dz * dz)

            if (dist < 1.8f) {
                st.waypointIdx = (st.waypointIdx + 1) % wps.size
                st.moving = false
                continue
            }

            val dirX = dx / dist.coerceAtLeast(0.01f)
            val dirZ = dz / dist.coerceAtLeast(0.01f)

            val isCar = obj.vehicleConfirmed || obj.categoryEnum == ObjectCategory.VEHICLE
            val blocked = if (isCar) {
                isTrafficBlockedAhead(obj.id, st.x, st.z, dirX, dirZ)
            } else {
                distSq(st.x + dirX * 1.4f, st.z + dirZ * 1.4f, playerX, playerZ) < 2.2f
            }

            val maxSpeed = if (isCar) 7.5f else 2.2f
            val targetSpd = if (blocked) 0f else maxSpeed
            val accel = if (blocked) 9f else 3.5f
            st.speed += (targetSpd - st.speed) * (accel * dt).coerceIn(0f, 1f)

            if (st.speed > 0.12f) {
                st.x += dirX * st.speed * dt
                st.z += dirZ * st.speed * dt
                val desiredYaw = Math.toDegrees(atan2(dirX.toDouble(), dirZ.toDouble())).toFloat()
                st.yawDeg = lerpAngleDeg(st.yawDeg, desiredYaw, (5f * dt).coerceIn(0f, 1f))
                if (isCar) {
                    st.wheelSpin += (st.speed / obj.vehicleProfile.wheelRadius.coerceAtLeast(0.25f)) * dt
                }
                st.moving = true
            } else {
                st.moving = false
            }
            if (st.hitFlash > 0f) st.hitFlash = (st.hitFlash - dt).coerceAtLeast(0f)
        }
    }

    /** Dynamic 1★-to-5★ Police Wanted AI: spawns & swarms toward the player. */
    private fun stepPoliceWantedAi(dt: Float) {
        if (!policeEnabled || wantedStars <= 0) {
            policeOfficers.clear()
            return
        }
        val desiredCount = when (wantedStars) {
            1 -> 2
            2 -> 4
            3 -> 6
            4 -> 9
            else -> 14
        }
        while (policeOfficers.size < desiredCount) {
            val ang = (nextPoliceId * 1.15f) + animTime
            val dist = 16f + (nextPoliceId % 3) * 5f
            val sx = (playerX + cos(ang) * dist).coerceIn(-55f, 55f)
            val sz = (playerZ + sin(ang) * dist).coerceIn(-55f, 55f)
            policeOfficers.add(PoliceOfficer(nextPoliceId++, sx, sz, 0f))
        }

        val speed = 4.2f + wantedStars * 0.55f
        val dps = 3.5f + wantedStars * 2.1f

        for (p in policeOfficers) {
            val dx = playerX - p.x
            val dz = playerZ - p.z
            val d = sqrt(dx * dx + dz * dz).coerceAtLeast(0.01f)
            p.yawDeg = Math.toDegrees(atan2(dx.toDouble(), dz.toDouble())).toFloat()
            p.flashTimer += dt

            if (d > 5.8f) {
                p.x += (dx / d) * speed * dt
                p.z += (dz / d) * speed * dt
                p.moving = true
            } else {
                p.moving = false
                p.shootCooldown -= dt
                if (p.shootCooldown <= 0f) {
                    p.shootCooldown = (1.15f - wantedStars * 0.14f).coerceAtLeast(0.35f)
                    onSoundEvent(SoundSlot.GUNSHOT)
                    applyDamage(dps)
                }
            }
        }
    }

    /** Traffic rule: stop cleanly if player OR any other vehicle is ahead within braking cone. */
    private fun isTrafficBlockedAhead(selfId: String, x: Float, z: Float, dirX: Float, dirZ: Float): Boolean {
        val probeX = x + dirX * 5.2f
        val probeZ = z + dirZ * 5.2f
        // Player standing in front
        if (distSq(playerX, playerZ, probeX, probeZ) < 16f || distSq(playerX, playerZ, x + dirX * 3.0f, z + dirZ * 3.0f) < 9f) {
            return true
        }
        // Another car queued directly ahead
        for (other in sceneObjects) {
            if (other.id == selfId) continue
            if (!other.vehicleConfirmed && other.categoryEnum != ObjectCategory.VEHICLE) continue
            val ost = npcStates[other.id]
            val ox = if (other.id == drivingVehicleId) playerX else ost?.x ?: other.posX.toFloat()
            val oz = if (other.id == drivingVehicleId) playerZ else ost?.z ?: other.posZ.toFloat()
            val relX = ox - x
            val relZ = oz - z
            val forwardDot = relX * dirX + relZ * dirZ
            val lateral = abs(relX * -dirZ + relZ * dirX)
            if (forwardDot in 1.2f..8.2f && lateral < 2.8f) {
                return true
            }
        }
        return false
    }

    private fun findWaterAt(x: Float, z: Float): SceneObject? {
        for (obj in sceneObjects) {
            if (!obj.actsAsWater) continue
            val s = obj.scale.toFloat().coerceAtLeast(0.001f)
            val hw = obj.colliderW.toFloat() * s * 0.5f
            val hd = obj.colliderD.toFloat() * s * 0.5f
            if (abs(x - obj.posX.toFloat()) <= hw && abs(z - obj.posZ.toFloat()) <= hd) {
                return obj
            }
        }
        return null
    }

    private fun checkMissionTriggers() {
        val active = activeMissionId?.let { id -> missions.firstOrNull { it.id == id } }
        if (active == null) {
            for (m in missions) {
                if (!m.autoTrigger || m.id in completedMissions) continue
                if (distSq(playerX, playerZ, m.startX.toFloat(), m.startZ.toFloat()) < 20f) {
                    activeMissionId = m.id
                    activeWaypointIdx = 0
                    onMissionBanner(m.startMessage.ifBlank { "${m.title} started!" }, false)
                    break
                }
            }
            return
        }

        val wps = active.parsedWaypoints
        if (wps.isEmpty()) {
            completedMissions.add(active.id)
            activeMissionId = null
            onMissionReward(active.rewardPoints.toInt())
            onMissionWin(active.title, active.rewardPoints.toInt())
            onMissionBanner(active.finishMessage.ifBlank { "Mission Complete! +$${active.rewardPoints}" }, true)
            return
        }
        val target = wps.getOrNull(activeWaypointIdx) ?: return
        val r = target.radius.coerceAtLeast(2.4f)
        if (distSq(playerX, playerZ, target.x, target.z) <= r * r) {
            if (activeWaypointIdx + 1 >= wps.size) {
                completedMissions.add(active.id)
                activeMissionId = null
                onMissionReward(active.rewardPoints.toInt())
                onMissionWin(active.title, active.rewardPoints.toInt())
                onMissionBanner(active.finishMessage.ifBlank { "Mission Complete! +$${active.rewardPoints}" }, true)
            } else {
                val msg = target.message.ifBlank { "Checkpoint ${activeWaypointIdx + 1}/${wps.size} cleared!" }
                activeWaypointIdx++
                onMissionBanner(msg, false)
            }
        }
    }

    private fun hitsSolidCollider(x: Float, z: Float, radius: Float, excludeId: String? = null): Boolean {
        for (obj in sceneObjects) {
            if (!obj.colliderEnabled || obj.id == excludeId || obj.actsAsWater) continue
            if (obj.categoryEnum == ObjectCategory.ROAD ||
                obj.categoryEnum == ObjectCategory.CHARACTER ||
                obj.categoryEnum == ObjectCategory.SPAWN ||
                obj.categoryEnum == ObjectCategory.RAMP ||
                obj.categoryEnum == ObjectCategory.BANK ||
                obj.categoryEnum == ObjectCategory.HOUSE
            ) continue
            val s = obj.scale.toFloat().coerceAtLeast(0.001f)
            val hw = obj.colliderW.toFloat() * s * 0.5f + radius
            val hd = obj.colliderD.toFloat() * s * 0.5f + radius
            if (abs(x - obj.posX.toFloat()) < hw && abs(z - obj.posZ.toFloat()) < hd) {
                return true
            }
        }
        return false
    }

    private fun updateCamera() {
        val targetX = if (isPlaytest) playerX else focusX
        val targetY = if (isPlaytest) (playerY + if (drivingVehicleId != null) 2.2f else 1.85f) else focusY
        val targetZ = if (isPlaytest) playerZ else focusZ
        val dist = if (isPlaytest) (if (drivingVehicleId != null) 11.2f else 8.4f) else orbitDistance

        val yawRad = Math.toRadians(orbitYawDeg.toDouble()).toFloat()
        val pitchRad = Math.toRadians(orbitPitchDeg.coerceIn(6f, 75f).toDouble()).toFloat()
        val horiz = dist * cos(pitchRad)
        camPos[0] = targetX + sin(yawRad) * horiz
        camPos[1] = (targetY + dist * sin(pitchRad)).coerceAtLeast(1.1f)
        camPos[2] = targetZ + cos(yawRad) * horiz

        Matrix.setLookAtM(viewMatrix, 0, camPos[0], camPos[1], camPos[2], targetX, targetY, targetZ, 0f, 1f, 0f)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)
    }

    private fun drawSkyDome(atm: Atmosphere) {
        GLES20.glDepthMask(false)
        GLES20.glUseProgram(skyProgram)

        val texId = resolveSkyTexture(skyPhase)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texId)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(skyProgram, "uTexture"), 0)
        GLES20.glUniform3f(GLES20.glGetUniformLocation(skyProgram, "uTint"), atm.skyTintR, atm.skyTintG, atm.skyTintB)

        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, camPos[0], camPos[1] - 4f, camPos[2])
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(skyProgram, "uMVPMatrix"), 1, false, mvpMatrix, 0)

        val posLoc = GLES20.glGetAttribLocation(skyProgram, "aPosition")
        val uvLoc = GLES20.glGetAttribLocation(skyProgram, "aTexCoord")
        GLES20.glEnableVertexAttribArray(posLoc)
        GLES20.glEnableVertexAttribArray(uvLoc)
        GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, skyDomeMesh.vertexBuffer)
        GLES20.glVertexAttribPointer(uvLoc, 2, GLES20.GL_FLOAT, false, 0, skyDomeMesh.uvBuffer)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, skyDomeMesh.vertexCount)
        GLES20.glDisableVertexAttribArray(posLoc)
        GLES20.glDisableVertexAttribArray(uvLoc)

        GLES20.glDepthMask(true)
    }

    private fun drawStartLobbyScene() {
        val atm = atmosphereForHour(timeOfDayHours)
        GLES20.glClearColor(0.03f, 0.06f, 0.13f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        // 1. Draw full-screen background image (uploaded image OR current skybox fallback)
        val bgTex = resolveLobbyBgTexture()
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthMask(false)
        GLES20.glUseProgram(skyProgram)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, bgTex)
        GLES20.glUniform1i(GLES20.glGetUniformLocation(skyProgram, "uTexture"), 0)
        val hasCustomBg = !lobbyBgPath.isNullOrBlank() && File(lobbyBgPath!!).exists()
        if (hasCustomBg) {
            GLES20.glUniform3f(GLES20.glGetUniformLocation(skyProgram, "uTint"), 1f, 1f, 1f)
        } else {
            GLES20.glUniform3f(GLES20.glGetUniformLocation(skyProgram, "uTint"), atm.skyTintR * 0.8f, atm.skyTintG * 0.85f, atm.skyTintB * 0.95f)
        }
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(skyProgram, "uMVPMatrix"), 1, false, identityMatrix, 0)
        val posLoc = GLES20.glGetAttribLocation(skyProgram, "aPosition")
        val uvLoc = GLES20.glGetAttribLocation(skyProgram, "aTexCoord")
        GLES20.glEnableVertexAttribArray(posLoc)
        GLES20.glEnableVertexAttribArray(uvLoc)
        lobbyQuadVerts.position(0)
        lobbyQuadUvs.position(0)
        GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, lobbyQuadVerts)
        GLES20.glVertexAttribPointer(uvLoc, 2, GLES20.GL_FLOAT, false, 0, lobbyQuadUvs)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, 6)
        GLES20.glDisableVertexAttribArray(posLoc)
        GLES20.glDisableVertexAttribArray(uvLoc)
        GLES20.glDepthMask(true)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)

        // 2. Position studio camera facing the hero for 360-degree Free-Fire-style rotation
        camPos[0] = 0f
        camPos[1] = 1.25f
        camPos[2] = 3.55f
        Matrix.setLookAtM(viewMatrix, 0, camPos[0], camPos[1], camPos[2], 0f, 0.92f, 0f, 0f, 1f, 0f)
        Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

        val studioAtm = atm.copy(
            sunX = 0.45f, sunY = 0.72f, sunZ = 0.55f,
            lightR = 1.0f, lightG = 0.98f, lightB = 0.94f,
            ambSkyR = 0.48f, ambSkyG = 0.54f, ambSkyB = 0.64f,
            ambGndR = 0.25f, ambGndG = 0.28f, ambGndB = 0.34f,
            fogScale = 0.0f
        )
        setupLitUniforms(studioAtm)

        // 3. Draw glowing circular lobby pedestal under character
        drawLitMesh(cylinderMesh, 0f, -0.06f, 0f, 0f, 0f, 0f, 1.05f, 0.12f, 1.05f, 0.09f, 0.13f, 0.22f, 1f, 0.6f, 0.05f)
        drawLitMesh(cylinderMesh, 0f, -0.01f, 0f, 0f, 0f, 0f, 1.12f, 0.03f, 1.12f, 0.0f, 0.88f, 1.0f, 1f, 0.9f, 0.75f)

        // 4. Draw player's 3D Hero Character rotating 360° via lobbyYawDeg (zero skeleton lines!)
        val heroObj = sceneObjects.firstOrNull { it.categoryEnum == ObjectCategory.CHARACTER && !it.npcMode }
            ?: SceneObject(id = "__lobby_hero__", name = "Hero", category = ObjectCategory.CHARACTER.name, colorHex = "#00E5FF")
        val heroMesh = heroObj.customObjPath?.let { getOrLoadCustomObj(it) }
        val prevShowRig = showRigOverlay
        showRigOverlay = false
        drawCharacter(
            obj = heroObj,
            px = 0f, py = 0.0f, pz = 0f,
            ry = lobbyYawDeg,
            s = 1.0f,
            rgb = parseColorRgb(heroObj.colorHex),
            isSelected = false,
            anim = CharacterAnim.IDLE,
            customMesh = heroMesh
        )
        showRigOverlay = prevShowRig
    }

    private fun resolveLobbyBgTexture(): Int {
        val path = lobbyBgPath
        if (!path.isNullOrBlank()) {
            val cached = customSkyTexIds[path]
            if (cached != null) return cached
            if (path !in loadedCustomPaths) {
                loadedCustomPaths.add(path)
                val file = File(path)
                if (file.exists()) {
                    val bmp = BitmapFactory.decodeFile(file.absolutePath)
                    if (bmp != null) {
                        val tid = uploadBitmapTexture(bmp)
                        bmp.recycle()
                        customSkyTexIds[path] = tid
                        return tid
                    }
                }
            }
        }
        return resolveSkyTexture(skyPhase)
    }

    private fun resolveSkyTexture(phase: SkyPhase): Int {
        val customPath = customSkyPaths[phase]
        if (!customPath.isNullOrBlank()) {
            val cached = customSkyTexIds[customPath]
            if (cached != null) return cached
            if (customPath !in loadedCustomPaths) {
                loadedCustomPaths.add(customPath)
                val file = File(customPath)
                if (file.exists()) {
                    val bmp = BitmapFactory.decodeFile(file.absolutePath)
                    if (bmp != null) {
                        val tid = uploadBitmapTexture(bmp)
                        bmp.recycle()
                        customSkyTexIds[customPath] = tid
                        return tid
                    }
                }
            }
        }
        return when (phase) {
            SkyPhase.DAY -> defaultSkyTexIds[0]
            SkyPhase.AFTERNOON -> defaultSkyTexIds[1]
            SkyPhase.NIGHT -> defaultSkyTexIds[2]
        }
    }

    private fun setupLitUniforms(atm: Atmosphere) {
        GLES20.glUseProgram(litProgram)
        GLES20.glUniform3f(GLES20.glGetUniformLocation(litProgram, "uLightDir"), atm.sunX, atm.sunY, atm.sunZ)
        GLES20.glUniform3f(GLES20.glGetUniformLocation(litProgram, "uLightColor"), atm.lightR, atm.lightG, atm.lightB)
        GLES20.glUniform3f(GLES20.glGetUniformLocation(litProgram, "uAmbientSky"), atm.ambSkyR, atm.ambSkyG, atm.ambSkyB)
        GLES20.glUniform3f(GLES20.glGetUniformLocation(litProgram, "uAmbientGround"), atm.ambGndR, atm.ambGndG, atm.ambGndB)
        GLES20.glUniform3f(GLES20.glGetUniformLocation(litProgram, "uFogColor"), atm.fogR, atm.fogG, atm.fogB)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(litProgram, "uFogDensity"), renderQuality.fogDensity * atm.fogScale)
        GLES20.glUniform3f(GLES20.glGetUniformLocation(litProgram, "uCameraPos"), camPos[0], camPos[1], camPos[2])
    }

    /** Lush green grass ground chunk (clean open world with zero default city buildings!). */
    private fun drawGrassGroundChunk(minX: Float, minZ: Float, cx: Int, cz: Int, atm: Atmosphere) {
        val even = ((cx + cz) and 1) == 0
        val baseR = atm.grassR * (if (even) 1.0f else 0.90f)
        val baseG = atm.grassG * (if (even) 1.0f else 0.93f)
        val baseB = atm.grassB * (if (even) 1.0f else 0.88f)
        drawLitBox(minX + CHUNK_SIZE * 0.5f, -0.15f, minZ + CHUNK_SIZE * 0.5f, CHUNK_SIZE, 0.15f, CHUNK_SIZE, 0f, baseR, baseG, baseB, 1f, 0.04f, 0f)
    }

    private fun drawSceneObject(obj: SceneObject, atm: Atmosphere, isSelected: Boolean): Int {
        // SPAWN POINT is strictly Editor/Dev only — NEVER rendered during Playtest/Game mode!
        if (obj.categoryEnum == ObjectCategory.SPAWN) {
            if (isPlaytest) return 0
            drawSpawnBeacon(obj.posX.toFloat(), obj.posY.toFloat(), obj.posZ.toFloat(), obj.scale.toFloat().coerceIn(0.4f, 5f))
            if (isSelected) {
                drawWireBox(obj.posX.toFloat(), obj.posY.toFloat(), obj.posZ.toFloat(), 2.6f, 2.6f, 2.6f, obj.rotY.toFloat(), 0f, 0.9f, 1f, 0.95f)
            }
            return 24
        }

        val isDrivingThis = isPlaytest && obj.id == drivingVehicleId
        val isPlayerAvatar = isPlaytest && obj.categoryEnum == ObjectCategory.CHARACTER && !obj.npcMode
        if (isPlayerAvatar) return 0 // Rendered explicitly at player runtime coords above

        val st = if (isPlaytest) npcStates[obj.id] else null
        val px = if (isDrivingThis) playerX else st?.x ?: obj.posX.toFloat()
        val py = if (isDrivingThis) playerY else st?.y ?: obj.posY.toFloat()
        val pz = if (isDrivingThis) playerZ else st?.z ?: obj.posZ.toFloat()
        val ry = if (isDrivingThis) playerYawDeg else st?.yawDeg ?: obj.rotY.toFloat()
        val s = obj.scale.toFloat().coerceIn(0.001f, 100000f)
        val rgb = parseColorRgb(obj.colorHex)

        var tris = 0
        val customPath = obj.customObjPath
        val customMesh = if (!customPath.isNullOrBlank()) getOrLoadCustomObj(customPath) else null

        when {
            obj.actsAsWater -> {
                if (customMesh != null) {
                    val waveY = sin(animTime * 2.2f + px * 0.1f) * 0.06f * s.coerceAtMost(4f)
                    drawLitMesh(customMesh, px, py + waveY, pz, 0f, ry, 0f, s, s, s, 0.06f, 0.68f, 0.94f, 0.68f, 1.0f, 0.22f)
                    tris += customMesh.vertexCount / 3
                } else {
                    drawWater(obj, px, py, pz, ry, s, rgb, atm)
                    tris += 36
                }
            }
            obj.categoryEnum == ObjectCategory.BANK -> {
                drawBank(px, py, pz, ry, s, atm)
                tris += 160
            }
            obj.actsAsSafeHouse && customMesh == null -> {
                drawSafeHouse(obj, px, py, pz, ry, s, rgb, atm)
                tris += 110
            }
            customMesh != null && !obj.vehicleConfirmed && obj.categoryEnum != ObjectCategory.CHARACTER -> {
                drawCustomMesh(customMesh, px, py, pz, ry, s, rgb[0], rgb[1], rgb[2], 0.35f)
                tris += customMesh.vertexCount / 3
            }
            obj.categoryEnum == ObjectCategory.ROAD -> {
                drawRoad(obj.meshPreset, px, py, pz, ry, s, atm)
                tris += 36
            }
            obj.categoryEnum == ObjectCategory.BUILDING -> {
                drawBuilding(obj, px, py, pz, ry, s, rgb, atm)
                tris += 96
            }
            obj.vehicleConfirmed || obj.categoryEnum == ObjectCategory.VEHICLE -> {
                val spin = if (isDrivingThis) wheelSpinRad else st?.wheelSpin ?: 0f
                drawVehicle(obj, px, py, pz, ry, s, rgb, atm, isDrivingThis, spin, customMesh)
                tris += 240
            }
            obj.categoryEnum == ObjectCategory.CHARACTER -> {
                val isAlive = st?.alive != false
                val npcRgb = if (st != null && st.hitFlash > 0f) floatArrayOf(1f, 0.2f, 0.2f) else rgb
                val npcAnim = when {
                    !isAlive -> CharacterAnim.CROUCH
                    isPlaytest && obj.npcMode && st?.moving == true -> CharacterAnim.RUN
                    isPlaytest -> CharacterAnim.IDLE
                    isSelected -> activeAnim
                    else -> CharacterAnim.IDLE
                }
                if (isAlive) {
                    drawCharacter(obj, px, py, pz, ry, s, npcRgb, isSelected, npcAnim, customMesh)
                    tris += 260
                } else {
                    // Fallen knocked-out NPC flat on the ground
                    drawLitBox(px, 0.16f, pz, 0.55f * s, 0.28f * s, 1.55f * s, ry, rgb[0] * 0.65f, rgb[1] * 0.65f, rgb[2] * 0.65f, 1f, 0.1f, 0f)
                    tris += 12
                }
            }
            obj.categoryEnum == ObjectCategory.RAMP -> {
                drawLitMesh(rampMesh, px, py, pz, 0f, ry, 0f, 5f * s, 2.2f * s, 7f * s, rgb[0], rgb[1], rgb[2], 1f, 0.2f, 0.08f)
                tris += 6
            }
            obj.categoryEnum == ObjectCategory.TREE -> {
                drawTree(obj.meshPreset, px, py, pz, ry, s)
                tris += 64
            }
            else -> {
                drawProp(obj.meshPreset, px, py, pz, ry, s, rgb, atm)
                tris += 48
            }
        }

        // Draw NPC waypoint path in Editor mode only!
        if (!isPlaytest && isSelected && obj.parsedNpcWaypoints.isNotEmpty()) {
            drawNpcRouteLines(obj.posX.toFloat(), obj.posZ.toFloat(), obj.parsedNpcWaypoints)
        }

        // Draw Safe House interior spawn indicator in Editor mode only!
        if (!isPlaytest && isSelected && obj.actsAsSafeHouse) {
            drawSpawnBeacon(obj.houseSpawnX.toFloat(), obj.houseSpawnY.toFloat(), obj.houseSpawnZ.toFloat(), 0.7f)
        }

        if (!isPlaytest && showColliders && obj.colliderEnabled) {
            drawWireBox(px, py, pz, obj.colliderW.toFloat() * s, obj.colliderH.toFloat() * s, obj.colliderD.toFloat() * s, ry, 0f, 0.90f, 0.46f, 0.72f)
        }
        if (isSelected) {
            drawWireBox(
                px, py - 0.02f, pz,
                (obj.colliderW.toFloat() * s) + 0.35f,
                (obj.colliderH.toFloat() * s) + 0.35f,
                (obj.colliderD.toFloat() * s) + 0.35f,
                ry, 0f, 0.90f, 1.0f, 0.95f
            )
        }
        return tris
    }

    private fun drawSpawnBeacon(px: Float, py: Float, pz: Float, s: Float) {
        val pulse = 0.75f + 0.25f * sin(animTime * 4f)
        drawLitMesh(cylinderMesh, px, py + 0.05f, pz, 0f, animTime * 45f, 0f, 1.8f * s * pulse, 0.25f, 1.8f * s * pulse, 0f, 0.92f, 0.46f, 0.85f, 0.8f, 0.9f)
        drawLitMesh(cylinderMesh, px, py + 0.2f, pz, 0f, -animTime * 25f, 0f, 0.32f * s, 5.2f * s, 0.32f * s, 0f, 0.92f, 0.65f, 0.36f, 0.9f, 1.2f)
    }

    private fun drawNpcRouteLines(startX: Float, startZ: Float, wps: List<NpcWaypoint>) {
        val pts = ArrayList<Float>()
        var lx = startX; var lz = startZ
        for (wp in wps) {
            pts.add(lx); pts.add(0.45f); pts.add(lz)
            pts.add(wp.x); pts.add(0.45f); pts.add(wp.z)
            drawLitMesh(cylinderMesh, wp.x, 0.05f, wp.z, 0f, animTime * 40f, 0f, 1.0f, 1.2f, 1.0f, 1.0f, 0.72f, 0.0f, 0.75f, 0.8f, 0.9f)
            lx = wp.x; lz = wp.z
        }
        // Loop back to first waypoint
        if (wps.size > 1) {
            pts.add(lx); pts.add(0.45f); pts.add(lz)
            pts.add(wps.first().x); pts.add(0.45f); pts.add(wps.first().z)
        }
        if (pts.isNotEmpty()) {
            drawLines(pts.toFloatArray(), 1.0f, 0.76f, 0.0f, 0.95f)
        }
    }

    /** Grand 3D City Bank for the Bank Robbery mission preset (walkable interior + glowing gold vault). */
    private fun drawBank(px: Float, py: Float, pz: Float, ry: Float, s: Float, atm: Atmosphere) {
        val rad = Math.toRadians(ry.toDouble()).toFloat()
        val fX = sin(rad); val fZ = cos(rad)
        val rX = cos(rad); val rZ = -sin(rad)
        // Marble floor
        drawLitBox(px, py + 0.05f, pz, 14f * s, 0.25f * s, 11f * s, ry, 0.84f, 0.85f, 0.88f, 1f, 0.55f, 0.02f)
        // Back wall & side walls (open front doorway for entering robbery!)
        drawLitBox(px - fX * 5.2f * s, py + 0.2f * s, pz - fZ * 5.2f * s, 14f * s, 8.8f * s, 0.7f * s, ry, 0.78f, 0.81f, 0.86f, 1f, 0.25f, 0f)
        drawLitBox(px - rX * 6.6f * s, py + 0.2f * s, pz - rZ * 6.6f * s, 0.7f * s, 8.8f * s, 11f * s, ry, 0.78f, 0.81f, 0.86f, 1f, 0.25f, 0f)
        drawLitBox(px + rX * 6.6f * s, py + 0.2f * s, pz + rZ * 6.6f * s, 0.7f * s, 8.8f * s, 11f * s, ry, 0.78f, 0.81f, 0.86f, 1f, 0.25f, 0f)
        // Roof & classical pediment
        drawLitBox(px, py + 9.0f * s, pz, 15.2f * s, 0.9f * s, 12.2f * s, ry, 0.22f, 0.27f, 0.36f, 1f, 0.45f, 0.04f)
        // Neon "BANK" gold fascia
        drawLitBox(px + fX * 6.0f * s, py + 7.6f * s, pz + fZ * 6.0f * s, 8.8f * s, 1.3f * s, 0.35f * s, ry, 1.0f, 0.78f, 0.12f, 1f, 0.9f, 0.65f + atm.windowEmissive * 0.4f)
        // 4 grand front marble columns
        for (ox in listOf(-5.2f, -2.2f, 2.2f, 5.2f)) {
            drawLitMesh(cylinderMesh, px + fX * 5.0f * s + rX * ox * s, py + 0.2f * s, pz + fZ * 5.0f * s + rZ * ox * s, 0f, ry, 0f, 0.85f * s, 8.6f * s, 0.85f * s, 0.92f, 0.93f, 0.96f, 1f, 0.4f, 0f)
        }
        // Steel Vault door + glowing gold bars stack at the back!
        drawLitMesh(wheelMesh, px - fX * 4.5f * s, py + 2.4f * s, pz - fZ * 4.5f * s, 0f, ry + 90f, 0f, 0.5f * s, 2.0f * s, 2.0f * s, 0.25f, 0.30f, 0.38f, 1f, 0.95f, 0.08f)
        drawLitBox(px - fX * 3.1f * s - rX * 2.2f * s, py + 0.3f * s, pz - fZ * 3.1f * s - rZ * 2.2f * s, 2.2f * s, 1.1f * s, 1.4f * s, ry, 1.0f, 0.82f, 0.10f, 1f, 1.0f, 0.5f)
        drawLitBox(px - fX * 3.1f * s + rX * 2.2f * s, py + 0.3f * s, pz - fZ * 3.1f * s + rZ * 2.2f * s, 2.2f * s, 1.1f * s, 1.4f * s, ry, 1.0f, 0.82f, 0.10f, 1f, 1.0f, 0.5f)
    }

    /** Modern walkable 3D Safe House. */
    private fun drawSafeHouse(obj: SceneObject, px: Float, py: Float, pz: Float, ry: Float, s: Float, rgb: FloatArray, atm: Atmosphere) {
        val rad = Math.toRadians(ry.toDouble()).toFloat()
        val fX = sin(rad); val fZ = cos(rad)
        val rX = cos(rad); val rZ = -sin(rad)
        val w = obj.colliderW.toFloat() * s
        val h = obj.colliderH.toFloat() * s
        val d = obj.colliderD.toFloat() * s
        // Main walls (open doorway)
        drawLitBox(px - fX * d * 0.45f, py, pz - fZ * d * 0.45f, w, h, 0.5f * s, ry, rgb[0], rgb[1], rgb[2], 1f, 0.35f, 0.02f)
        drawLitBox(px - rX * w * 0.45f, py, pz - rZ * w * 0.45f, 0.5f * s, h, d, ry, rgb[0], rgb[1], rgb[2], 1f, 0.35f, 0.02f)
        drawLitBox(px + rX * w * 0.45f, py, pz + rZ * w * 0.45f, 0.5f * s, h, d, ry, rgb[0], rgb[1], rgb[2], 1f, 0.35f, 0.02f)
        // Roof deck
        drawLitBox(px, py + h, pz, w + 1.2f * s, 0.6f * s, d + 1.2f * s, ry, 0.12f, 0.18f, 0.28f, 1f, 0.6f, 0.02f)
        // Glowing Owned sign on roof
        val sr = if (obj.houseOwned) 0f else 1f
        val sg = if (obj.houseOwned) 0.90f else 0.72f
        val sb = if (obj.houseOwned) 0.46f else 0.10f
        drawLitBox(px + fX * (d * 0.48f), py + h * 0.85f, pz + fZ * (d * 0.48f), w * 0.45f, 0.45f * s, 0.2f * s, ry, sr, sg, sb, 1f, 0.8f, 0.6f + atm.windowEmissive * 0.4f)
        // Interior warm floor rug
        drawLitBox(px, py + 0.04f, pz, w * 0.82f, 0.08f, d * 0.82f, ry, 0.42f, 0.34f, 0.28f, 1f, 0.1f, 0f)
    }

    private fun drawBuilding(obj: SceneObject, px: Float, py: Float, pz: Float, ry: Float, s: Float, rgb: FloatArray, atm: Atmosphere) {
        val w = obj.colliderW.toFloat() * s
        val h = obj.colliderH.toFloat() * s
        val d = obj.colliderD.toFloat() * s
        drawLitBox(px, py, pz, w, h, d, ry, rgb[0], rgb[1], rgb[2], 1f, 0.45f, 0.02f)
        val nightGlow = atm.windowEmissive
        val floors = (h / 3.4f).toInt().coerceIn(2, 7)
        for (i in 1 until floors) {
            val fy = py + i * (h / floors)
            val isCyan = (obj.meshPreset == "skyscraper_cyber") && (i == floors - 1)
            val wr = if (isCyan) 0.0f else 1.0f
            val wg = if (isCyan) 0.9f else 0.76f
            val wb = if (isCyan) 1.0f else 0.38f
            drawLitBox(px, fy, pz, w + 0.14f, 0.55f * s, d + 0.14f, ry, wr, wg, wb, 1f, 0.8f, nightGlow)
        }
    }

    private fun drawRoad(preset: String, px: Float, py: Float, pz: Float, ry: Float, s: Float, atm: Atmosphere) {
        val wetSpec = if (skyPhase == SkyPhase.NIGHT) 0.65f else 0.18f
        drawLitBox(px, py + 0.01f, pz, 10f * s, 0.08f, 10f * s, ry, 0.11f, 0.14f, 0.18f, 1f, wetSpec, 0f)
        val rad = Math.toRadians(ry.toDouble()).toFloat()
        val dx = sin(rad); val dz = cos(rad)
        for (o in listOf(-3.2f, 0f, 3.2f)) {
            drawLitBox(px + dx * o * s, py + 0.095f, pz + dz * o * s, 0.22f * s, 0.02f, 1.4f * s, ry, 0.96f, 0.78f, 0.18f, 1f, 0.1f, atm.windowEmissive * 0.2f)
        }
        if (preset == "road_cross") {
            drawLitBox(px, py + 0.10f, pz, 8.2f * s, 0.02f, 0.35f * s, ry, 0.90f, 0.92f, 0.95f, 1f, 0.1f, 0f)
        }
    }

    private fun drawWater(obj: SceneObject, px: Float, py: Float, pz: Float, ry: Float, s: Float, rgb: FloatArray, atm: Atmosphere) {
        val w = obj.colliderW.toFloat() * s
        val h = (obj.colliderH.toFloat() * s).coerceAtLeast(0.18f)
        val d = obj.colliderD.toFloat() * s
        val wave = sin(animTime * 2.4f + px * 0.15f + pz * 0.15f) * 0.045f
        val r = (rgb[0] * 0.45f + 0.04f).coerceIn(0f, 0.35f)
        val g = (rgb[1] * 0.72f + 0.16f).coerceIn(0.35f, 0.85f)
        val b = (rgb[2] * 0.85f + 0.15f).coerceIn(0.65f, 1.0f)
        drawLitBox(px, py + 0.02f + wave, pz, w, h, d, ry, r, g, b, 0.68f, 1.0f, 0.18f + atm.windowEmissive * 0.15f)
        val rippleOffset = sin(animTime * 1.9f) * (d * 0.12f)
        drawLitBox(px, py + h + 0.02f + wave, pz + rippleOffset, w * 0.82f, 0.03f, d * 0.08f, ry, 0.75f, 0.95f, 1.0f, 0.45f, 1.0f, 0.35f)
    }

    private fun drawVehicle(
        obj: SceneObject,
        px: Float, py: Float, pz: Float, ry: Float, s: Float,
        rgb: FloatArray, atm: Atmosphere, isDriving: Boolean, spinRad: Float,
        customMesh: MeshBuffer?
    ) {
        val vp: AiVehicleProfile = obj.vehicleProfile
        val rad = Math.toRadians(ry.toDouble()).toFloat()
        val fwdX = sin(rad); val fwdZ = cos(rad)
        val rightX = cos(rad); val rightZ = -sin(rad)
        val bodyBounce = if (isDriving && abs(vehicleSpeed) > 0.5f) sin(animTime * 16f) * 0.03f else 0f
        val baseY = py + (vp.suspensionHeight * 0.75f + bodyBounce) * s

        if (customMesh != null) {
            drawCustomMesh(customMesh, px, py + vp.wheelRadius * 0.25f * s, pz, ry, s, rgb[0], rgb[1], rgb[2], 0.85f)
        } else {
            val isSuv = obj.meshPreset == "car_suv"
            val bodyH = (if (isSuv) 0.92f else 0.58f) * s
            val cabinH = (if (isSuv) 0.72f else 0.52f) * s
            val cabinLen = (if (isSuv) 2.5f else 1.85f) * s
            val len = obj.colliderD.toFloat() * s
            val wid = obj.colliderW.toFloat() * s
            drawLitBox(px, baseY, pz, wid, bodyH, len, ry, rgb[0], rgb[1], rgb[2], 1f, 0.95f, 0.05f)
            drawLitBox(px - fwdX * 0.15f * s, baseY + bodyH, pz - fwdZ * 0.15f * s, wid * 0.82f, cabinH, cabinLen, ry, 0.08f, 0.14f, 0.24f, 1f, 1.0f, 0.06f)
            val hlGlow = if (skyPhase == SkyPhase.NIGHT) 1.35f else 0.55f
            for (sx in listOf(-wid * 0.32f, wid * 0.32f)) {
                drawLitBox(px + fwdX * (len * 0.51f) + rightX * sx, baseY + bodyH * 0.45f, pz + fwdZ * (len * 0.51f) + rightZ * sx, 0.42f * s, 0.18f * s, 0.08f * s, ry, 0.95f, 0.98f, 1f, 1f, 1f, hlGlow)
                drawLitBox(px - fwdX * (len * 0.51f) + rightX * sx, baseY + bodyH * 0.5f, pz - fwdZ * (len * 0.51f) + rightZ * sx, 0.48f * s, 0.16f * s, 0.08f * s, ry, 1f, 0.15f, 0.22f, 1f, 0.9f, hlGlow * 0.9f)
            }
        }

        val wheels = listOf(Triple(vp.flX, vp.flZ, true), Triple(vp.frX, vp.frZ, true), Triple(vp.rlX, vp.rlZ, false), Triple(vp.rrX, vp.rrZ, false))
        val spinDeg = Math.toDegrees(spinRad.toDouble()).toFloat()
        for ((wx, wz, isFront) in wheels) {
            val worldX = px + rightX * wx * s + fwdX * wz * s
            val worldZ = pz + rightZ * wx * s + fwdZ * wz * s
            val worldY = py + vp.wheelY * s
            val steer = if (isFront && isDriving) vehicleSteerDeg else 0f
            drawLitMesh(wheelMesh, worldX, worldY, worldZ, spinDeg, ry + steer, 0f, vp.wheelWidth * s, vp.wheelRadius * s, vp.wheelRadius * s, 0.10f, 0.11f, 0.14f, 1f, 0.35f, 0f)
        }
    }

    /**
     * High-quality multi-segment articulated humanoid character (upper thigh + shin knee bend,
     * upper arm + forearm elbow bend, smooth breathing, punch, shoot muzzle flash, swim stroke).
     * Skeleton bones are STRICTLY hidden in Playtest/Game mode!
     */
    private fun drawCharacter(
        obj: SceneObject,
        px: Float, py: Float, pz: Float, ry: Float, s: Float,
        rgb: FloatArray,
        isSelected: Boolean,
        anim: CharacterAnim,
        customMesh: MeshBuffer?
    ) {
        val rig: AiRigProfile = obj.rigProfile
        val t = animTime

        var hipBob = 0f
        var spinePitch = rig.spineTilt * 57.3f
        var lThigh = 0f; var rThigh = 0f
        var lKnee = 0f; var rKnee = 0f
        var lArm = 0f; var rArm = 0f
        var lElbow = -8f; var rElbow = -8f
        var crouchDrop = 0f
        var headPitch = 0f

        when (anim) {
            CharacterAnim.IDLE -> {
                hipBob = sin(t * 2.4f) * 0.02f
                lArm = sin(t * 2.4f) * 4f
                rArm = -sin(t * 2.4f) * 4f
                lElbow = -10f; rElbow = -10f
            }
            CharacterAnim.RUN -> {
                val p = t * 10.5f
                hipBob = abs(sin(p)) * 0.09f
                lThigh = sin(p) * 38f * rig.strideScale
                rThigh = -sin(p) * 38f * rig.strideScale
                lKnee = max(0f, -sin(p + 0.6f)) * 48f
                rKnee = max(0f, sin(p + 0.6f)) * 48f
                lArm = -sin(p) * 42f
                rArm = sin(p) * 42f
                lElbow = -38f; rElbow = -38f
                spinePitch += 13f
            }
            CharacterAnim.WALK_BACK -> {
                val p = t * 6.5f
                hipBob = abs(sin(p)) * 0.045f
                lThigh = -sin(p) * 24f; rThigh = sin(p) * 24f
                lKnee = max(0f, sin(p)) * 22f; rKnee = max(0f, -sin(p)) * 22f
                lArm = sin(p) * 18f; rArm = -sin(p) * 18f
                spinePitch -= 6f
            }
            CharacterAnim.JUMP -> {
                hipBob = 0.16f
                lThigh = 28f; rThigh = -16f
                lKnee = 42f; rKnee = 26f
                lArm = -42f; rArm = -42f
                lElbow = -25f; rElbow = -25f
            }
            CharacterAnim.CROUCH -> {
                crouchDrop = 0.34f
                spinePitch += 24f
                lThigh = 42f; rThigh = 42f
                lKnee = 52f; rKnee = 52f
            }
            CharacterAnim.LOOK_UP -> {
                headPitch = -36f
                lArm = -16f; rArm = -16f
            }
            CharacterAnim.PUNCH -> {
                val thrust = sin((punchTimer / 0.48f).coerceIn(0f, 1f) * PI.toFloat())
                spinePitch = 14f * thrust
                rArm = -88f * thrust
                rElbow = -15f * (1f - thrust)
                lArm = -45f; lElbow = -75f
            }
            CharacterAnim.SHOOT -> {
                rArm = -86f; rElbow = -6f
                lArm = -62f; lElbow = -40f
                spinePitch = 6f
            }
            CharacterAnim.CLIMB -> {
                val p = t * 7.5f
                hipBob = sin(p) * 0.1f
                lThigh = sin(p) * 32f; rThigh = -sin(p) * 32f
                lKnee = 36f; rKnee = 36f
                lArm = -110f + sin(p) * 38f; rArm = -110f - sin(p) * 38f
            }
            CharacterAnim.SWIM -> {
                val p = t * 5.8f
                hipBob = sin(t * 3.2f) * 0.08f - 0.16f
                spinePitch = 74f
                lThigh = sin(p * 2f) * 20f; rThigh = -sin(p * 2f) * 20f
                lKnee = 14f; rKnee = 14f
                lArm = -95f + sin(p) * 65f; rArm = -95f - sin(p) * 65f
                headPitch = -34f
            }
            CharacterAnim.VICTORY -> {
                hipBob = abs(sin(t * 6f)) * 0.14f
                lArm = -148f + sin(t * 10f) * 14f
                rArm = -148f - sin(t * 10f) * 14f
            }
        }

        val rad = Math.toRadians(ry.toDouble()).toFloat()
        val rx = cos(rad); val rz = -sin(rad)
        val fx = sin(rad); val fz = cos(rad)
        // Silky-smooth pose blending for the player hero avatar (eliminates jerky snapping!)
        if (obj.id == "__player__" || (isPlaytest && drivingVehicleId == null && obj.id == sceneObjects.firstOrNull { it.categoryEnum == ObjectCategory.CHARACTER && !it.npcMode }?.id)) {
            val k = 0.22f
            blendHipBob += (hipBob - blendHipBob) * k
            blendSpine += (spinePitch - blendSpine) * k
            blendLThigh += (lThigh - blendLThigh) * k
            blendRThigh += (rThigh - blendRThigh) * k
            blendLKnee += (lKnee - blendLKnee) * k
            blendRKnee += (rKnee - blendRKnee) * k
            blendLArm += (lArm - blendLArm) * k
            blendRArm += (rArm - blendRArm) * k
            blendLElbow += (lElbow - blendLElbow) * k
            blendRElbow += (rElbow - blendRElbow) * k
            blendCrouch += (crouchDrop - blendCrouch) * k
            blendHead += (headPitch - blendHead) * k

            hipBob = blendHipBob
            spinePitch = blendSpine
            lThigh = blendLThigh; rThigh = blendRThigh
            lKnee = blendLKnee; rKnee = blendRKnee
            lArm = blendLArm; rArm = blendRArm
            lElbow = blendLElbow; rElbow = blendRElbow
            crouchDrop = blendCrouch
            headPitch = blendHead
        }

        val hipY = (rig.hipY - crouchDrop + hipBob) * s
        val torsoH = (rig.shoulderY - rig.hipY).coerceAtLeast(0.32f) * s

        if (customMesh != null) {
            drawCustomMesh(customMesh, px, py + (hipBob - crouchDrop * 0.3f) * s, pz, ry, s, rgb[0], rgb[1], rgb[2], 0.4f)
        } else {
            val legHalf = (rig.hipY - crouchDrop * 0.45f).coerceAtLeast(0.35f) * 0.5f * s
            val hipHalf = rig.hipWidth * 0.5f * s
            // Articulated Left & Right Legs (Thigh + Shin)
            for ((side, thighAng, kneeAng) in listOf(Triple(-1f, lThigh, lKnee), Triple(1f, rThigh, rKnee))) {
                val lx = px + rx * hipHalf * side
                val lz = pz + rz * hipHalf * side
                drawLitMesh(boxMesh, lx, py + hipY, lz, thighAng, ry, 0f, 0.21f * s, -legHalf, 0.21f * s, 0.12f, 0.16f, 0.25f, 1f, 0.25f, 0f)
                val tRad = Math.toRadians(thighAng.toDouble()).toFloat()
                val kx = lx + fx * sin(tRad) * legHalf
                val ky = py + hipY - cos(tRad) * legHalf
                val kz = lz + fz * sin(tRad) * legHalf
                drawLitMesh(boxMesh, kx, ky, kz, thighAng + kneeAng, ry, 0f, 0.18f * s, -legHalf, 0.18f * s, 0.10f, 0.13f, 0.21f, 1f, 0.2f, 0f)
            }
            // Torso jacket
            drawLitMesh(boxMesh, px, py + hipY, pz, spinePitch, ry, 0f, rig.shoulderWidth * 0.88f * s, torsoH, 0.32f * s, rgb[0], rgb[1], rgb[2], 1f, 0.38f, 0.04f)
            // Articulated Arms (Upper + Forearm)
            val shHalf = rig.shoulderWidth * 0.56f * s
            val shY = py + hipY + torsoH - 0.06f * s
            val armHalf = rig.armLength * 0.52f * s
            for ((side, armAng, elbowAng) in listOf(Triple(-1f, lArm, lElbow), Triple(1f, rArm, rElbow))) {
                val ax = px + rx * shHalf * side
                val az = pz + rz * shHalf * side
                drawLitMesh(boxMesh, ax, shY, az, armAng, ry, 0f, 0.16f * s, -armHalf, 0.16f * s, rgb[0] * 0.88f, rgb[1] * 0.88f, rgb[2] * 0.88f, 1f, 0.22f, 0f)
                val aRad = Math.toRadians(armAng.toDouble()).toFloat()
                val ex = ax + fx * sin(aRad) * armHalf
                val ey = shY - cos(aRad) * armHalf
                val ez = az + fz * sin(aRad) * armHalf
                drawLitMesh(boxMesh, ex, ey, ez, armAng + elbowAng, ry, 0f, 0.14f * s, -armHalf, 0.14f * s, 0.90f, 0.76f, 0.66f, 1f, 0.25f, 0f)
            }
            // Weapon muzzle flash during SHOOT animation!
            if (anim == CharacterAnim.SHOOT && shootTimer > 0.22f) {
                val mx = px + rx * shHalf + fx * (armHalf * 2.15f)
                val my = shY + 0.06f * s
                val mz = pz + rz * shHalf + fz * (armHalf * 2.15f)
                drawLitBox(mx, my, mz, 0.26f * s, 0.26f * s, 0.48f * s, ry, 1.0f, 0.86f, 0.22f, 0.95f, 1f, 2.2f)
            }
            // Head + cyber visor
            val headY = py + (rig.headY - crouchDrop + hipBob) * s - 0.16f * s
            drawLitMesh(boxMesh, px, headY, pz, headPitch, ry, 0f, 0.34f * s, 0.34f * s, 0.34f * s, 0.92f, 0.78f, 0.68f, 1f, 0.25f, 0f)
            drawLitMesh(boxMesh, px + fx * 0.16f * s, headY + 0.16f * s, pz + fz * 0.16f * s, headPitch, ry, 0f, 0.28f * s, 0.08f * s, 0.08f * s, 0f, 0.9f, 1f, 1f, 1f, 0.7f)
        }

        // CRITICAL FIX: Skeleton rig overlay is STRICTLY hidden during Playtest/Gameplay!
        // Shown only in Editor Mode when user explicitly enables Bones on the selected character.
        if (!isPlaytest && showRigOverlay && isSelected) {
            val joints = floatArrayOf(
                px, py + (rig.headY - crouchDrop + hipBob) * s, pz,
                px, py + (rig.shoulderY - crouchDrop + hipBob) * s, pz,
                px - rx * rig.shoulderWidth * 0.5f * s, py + (rig.shoulderY - crouchDrop + hipBob) * s, pz - rz * rig.shoulderWidth * 0.5f * s,
                px + rx * rig.shoulderWidth * 0.5f * s, py + (rig.shoulderY - crouchDrop + hipBob) * s, pz + rz * rig.shoulderWidth * 0.5f * s,
                px, py + (rig.hipY - crouchDrop + hipBob) * s, pz,
                px - rx * rig.hipWidth * 0.5f * s, py + (rig.kneeY - crouchDrop * 0.5f) * s, pz - rz * rig.hipWidth * 0.5f * s,
                px + rx * rig.hipWidth * 0.5f * s, py + (rig.kneeY - crouchDrop * 0.5f) * s, pz + rz * rig.hipWidth * 0.5f * s,
                px - rx * rig.hipWidth * 0.5f * s, py + rig.ankleY * s, pz - rz * rig.hipWidth * 0.5f * s,
                px + rx * rig.hipWidth * 0.5f * s, py + rig.ankleY * s, pz + rz * rig.hipWidth * 0.5f * s
            )
            drawPoints(joints, 0.66f, 0.33f, 0.97f, 1f)
            val lines = floatArrayOf(
                joints[0], joints[1], joints[2], joints[3], joints[4], joints[5],
                joints[3], joints[4], joints[5], joints[12], joints[13], joints[14],
                joints[6], joints[7], joints[8], joints[9], joints[10], joints[11],
                joints[12], joints[13], joints[14], joints[15], joints[16], joints[17],
                joints[15], joints[16], joints[17], joints[21], joints[22], joints[23],
                joints[12], joints[13], joints[14], joints[18], joints[19], joints[20],
                joints[18], joints[19], joints[20], joints[24], joints[25], joints[26]
            )
            drawLines(lines, 0f, 0.92f, 0.65f, 0.95f)
        }
    }

    private fun drawTree(preset: String, px: Float, py: Float, pz: Float, ry: Float, s: Float) {
        drawLitMesh(cylinderMesh, px, py, pz, 0f, ry, 0f, 0.45f * s, 3.6f * s, 0.45f * s, 0.38f, 0.25f, 0.14f, 1f, 0.08f, 0f)
        if (preset == "tree_palm") {
            drawLitBox(px, py + 3.5f * s, pz, 2.8f * s, 0.45f * s, 0.7f * s, ry, 0.06f, 0.62f, 0.34f, 1f, 0.1f, 0f)
            drawLitBox(px, py + 3.5f * s, pz, 0.7f * s, 0.45f * s, 2.8f * s, ry + 18f, 0.05f, 0.56f, 0.30f, 1f, 0.1f, 0f)
        } else {
            drawLitBox(px, py + 2.4f * s, pz, 2.2f * s, 1.5f * s, 2.2f * s, ry, 0.04f, 0.48f, 0.26f, 1f, 0.1f, 0f)
            drawLitBox(px, py + 3.7f * s, pz, 1.4f * s, 1.6f * s, 1.4f * s, ry + 45f, 0.05f, 0.58f, 0.30f, 1f, 0.1f, 0f)
        }
    }

    private fun drawProp(preset: String, px: Float, py: Float, pz: Float, ry: Float, s: Float, rgb: FloatArray, atm: Atmosphere) {
        if (preset == "lamp_street") {
            drawLitBox(px, py, pz, 0.22f * s, 5.2f * s, 0.22f * s, ry, 0.26f, 0.30f, 0.36f, 1f, 0.6f, 0f)
            drawLitBox(px, py + 5.1f * s, pz, 0.8f * s, 0.22f * s, 1.3f * s, ry, 1f, 0.92f, 0.65f, 1f, 0.8f, atm.windowEmissive * 1.15f)
        } else {
            drawLitBox(px, py, pz, 3.6f * s, 1.0f * s, 0.7f * s, ry, rgb[0], rgb[1], rgb[2], 1f, 0.35f, 0.22f)
        }
    }

    private fun drawMissions() {
        val pulse = 0.7f + 0.3f * sin(animTime * 4f)
        for (m in missions) {
            if (m.id in completedMissions) continue
            val isActive = activeMissionId == m.id
            if (!isActive) {
                drawLitMesh(cylinderMesh, m.startX.toFloat(), 0.06f, m.startZ.toFloat(), 0f, animTime * 35f, 0f, 3.8f * pulse, 2.8f, 3.8f * pulse, 1.0f, 0.70f, 0.0f, 0.42f, 0.8f, 0.95f)
            } else {
                val wp = m.parsedWaypoints.getOrNull(activeWaypointIdx) ?: continue
                drawLitMesh(cylinderMesh, wp.x, 0.06f, wp.z, 0f, animTime * 55f, 0f, wp.radius * 1.1f * pulse, 4.5f, wp.radius * 1.1f * pulse, 0.0f, 0.90f, 1.0f, 0.48f, 0.9f, 1.1f)
            }
        }

        // Tall pulsing GPS waypoint beacon pillar set from the Full-Screen Map!
        val gx = gpsTargetX
        val gz = gpsTargetZ
        if (gx != null && gz != null) {
            drawLitMesh(cylinderMesh, gx, 0.1f, gz, 0f, animTime * 75f, 0f, 1.6f * pulse, 28f, 1.6f * pulse, 0.96f, 0.25f, 0.65f, 0.42f, 1f, 1.3f)
            drawLitMesh(cylinderMesh, gx, 0.08f, gz, 0f, 0f, 0f, 3.2f * pulse, 0.22f, 3.2f * pulse, 0.0f, 0.95f, 1.0f, 0.7f, 1f, 1.2f)
        }
    }

    private fun drawLitBox(x: Float, y: Float, z: Float, sx: Float, sy: Float, sz: Float, rotY: Float, r: Float, g: Float, b: Float, a: Float, spec: Float, emissive: Float) {
        drawLitMesh(boxMesh, x, y, z, 0f, rotY, 0f, sx, sy, sz, r, g, b, a, spec, emissive)
    }

    private fun drawLitMesh(
        mesh: MeshBuffer,
        x: Float, y: Float, z: Float,
        rotX: Float, rotY: Float, rotZ: Float,
        sx: Float, sy: Float, sz: Float,
        r: Float, g: Float, b: Float, a: Float,
        spec: Float, emissive: Float
    ) {
        GLES20.glUseProgram(litProgram)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        if (rotY != 0f) Matrix.rotateM(modelMatrix, 0, rotY, 0f, 1f, 0f)
        if (rotX != 0f) Matrix.rotateM(modelMatrix, 0, rotX, 1f, 0f, 0f)
        if (rotZ != 0f) Matrix.rotateM(modelMatrix, 0, rotZ, 0f, 0f, 1f)
        Matrix.scaleM(modelMatrix, 0, sx, sy, sz)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)

        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(litProgram, "uMVPMatrix"), 1, false, mvpMatrix, 0)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(litProgram, "uModelMatrix"), 1, false, modelMatrix, 0)
        GLES20.glUniform4f(GLES20.glGetUniformLocation(litProgram, "uColor"), r, g, b, a)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(litProgram, "uSpecularStrength"), spec)
        GLES20.glUniform1f(GLES20.glGetUniformLocation(litProgram, "uEmissiveStrength"), emissive)

        val posLoc = GLES20.glGetAttribLocation(litProgram, "aPosition")
        val nrmLoc = GLES20.glGetAttribLocation(litProgram, "aNormal")
        GLES20.glEnableVertexAttribArray(posLoc)
        GLES20.glEnableVertexAttribArray(nrmLoc)
        GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, mesh.vertexBuffer)
        GLES20.glVertexAttribPointer(nrmLoc, 3, GLES20.GL_FLOAT, false, 0, mesh.normalBuffer)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, mesh.vertexCount)
        GLES20.glDisableVertexAttribArray(posLoc)
        GLES20.glDisableVertexAttribArray(nrmLoc)
    }

    private fun drawCustomMesh(mesh: MeshBuffer, x: Float, y: Float, z: Float, rotY: Float, s: Float, r: Float, g: Float, b: Float, spec: Float) {
        drawLitMesh(mesh, x, y, z, 0f, rotY, 0f, s, s, s, r, g, b, 1f, spec, 0.05f)
    }

    private fun drawWireBox(x: Float, y: Float, z: Float, w: Float, h: Float, d: Float, rotY: Float, r: Float, g: Float, b: Float, a: Float) {
        GLES20.glUseProgram(flatProgram)
        Matrix.setIdentityM(modelMatrix, 0)
        Matrix.translateM(modelMatrix, 0, x, y, z)
        Matrix.rotateM(modelMatrix, 0, rotY, 0f, 1f, 0f)
        Matrix.scaleM(modelMatrix, 0, w, h, d)
        Matrix.multiplyMM(mvpMatrix, 0, vpMatrix, 0, modelMatrix, 0)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(flatProgram, "uMVPMatrix"), 1, false, mvpMatrix, 0)
        GLES20.glUniform4f(GLES20.glGetUniformLocation(flatProgram, "uColor"), r, g, b, a)
        val posLoc = GLES20.glGetAttribLocation(flatProgram, "aPosition")
        GLES20.glEnableVertexAttribArray(posLoc)
        GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, wireBoxMesh.vertexBuffer)
        GLES20.glDrawArrays(GLES20.GL_LINES, 0, wireBoxMesh.vertexCount)
        GLES20.glDisableVertexAttribArray(posLoc)
    }

    private fun drawLines(vertices: FloatArray, r: Float, g: Float, b: Float, a: Float) {
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glUseProgram(flatProgram)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(flatProgram, "uMVPMatrix"), 1, false, vpMatrix, 0)
        GLES20.glUniform4f(GLES20.glGetUniformLocation(flatProgram, "uColor"), r, g, b, a)
        val buf = GlMeshPrimitives.toFloatBuffer(vertices)
        val posLoc = GLES20.glGetAttribLocation(flatProgram, "aPosition")
        GLES20.glEnableVertexAttribArray(posLoc)
        GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, buf)
        GLES20.glDrawArrays(GLES20.GL_LINES, 0, vertices.size / 3)
        GLES20.glDisableVertexAttribArray(posLoc)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
    }

    private fun drawPoints(vertices: FloatArray, r: Float, g: Float, b: Float, a: Float) {
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glUseProgram(flatProgram)
        GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(flatProgram, "uMVPMatrix"), 1, false, vpMatrix, 0)
        GLES20.glUniform4f(GLES20.glGetUniformLocation(flatProgram, "uColor"), r, g, b, a)
        val buf = GlMeshPrimitives.toFloatBuffer(vertices)
        val posLoc = GLES20.glGetAttribLocation(flatProgram, "aPosition")
        GLES20.glEnableVertexAttribArray(posLoc)
        GLES20.glVertexAttribPointer(posLoc, 3, GLES20.GL_FLOAT, false, 0, buf)
        GLES20.glDrawArrays(GLES20.GL_POINTS, 0, vertices.size / 3)
        GLES20.glDisableVertexAttribArray(posLoc)
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
    }

    private fun getOrLoadCustomObj(path: String): MeshBuffer? {
        customObjCache[path]?.let { return it }
        if (path in failedObjPaths) return null
        val file = File(path)
        if (!file.exists() || !path.lowercase().endsWith(".obj")) {
            failedObjPaths.add(path)
            return null
        }
        val parsed = ObjMeshParser.parseObjFile(file, 3.4f) ?: run {
            failedObjPaths.add(path)
            return null
        }
        val buf = MeshBuffer(GlMeshPrimitives.toFloatBuffer(parsed.positions), GlMeshPrimitives.toFloatBuffer(parsed.normals), null, parsed.vertexCount)
        customObjCache[path] = buf
        return buf
    }

    private fun extractFrustumPlanes(m: FloatArray) {
        setPlane(0, m[3] + m[0], m[7] + m[4], m[11] + m[8], m[15] + m[12])
        setPlane(1, m[3] - m[0], m[7] - m[4], m[11] - m[8], m[15] - m[12])
        setPlane(2, m[3] + m[1], m[7] + m[5], m[11] + m[9], m[15] + m[13])
        setPlane(3, m[3] - m[1], m[7] - m[5], m[11] - m[9], m[15] - m[13])
        setPlane(4, m[3] + m[2], m[7] + m[6], m[11] + m[10], m[15] + m[14])
        setPlane(5, m[3] - m[2], m[7] - m[6], m[11] - m[10], m[15] - m[14])
    }

    private fun setPlane(idx: Int, a: Float, b: Float, c: Float, d: Float) {
        val len = sqrt(a * a + b * b + c * c).coerceAtLeast(1e-6f)
        frustumPlanes[idx][0] = a / len; frustumPlanes[idx][1] = b / len; frustumPlanes[idx][2] = c / len; frustumPlanes[idx][3] = d / len
    }

    private fun isAabbInFrustum(minX: Float, minY: Float, minZ: Float, maxX: Float, maxY: Float, maxZ: Float): Boolean {
        for (p in frustumPlanes) {
            val px = if (p[0] >= 0f) maxX else minX
            val py = if (p[1] >= 0f) maxY else minY
            val pz = if (p[2] >= 0f) maxZ else minZ
            if (p[0] * px + p[1] * py + p[2] * pz + p[3] < 0f) return false
        }
        return true
    }

    private fun captureViewportBitmap(): Bitmap? = try {
        val buf = ByteBuffer.allocateDirect(surfaceW * surfaceH * 4).order(ByteOrder.nativeOrder())
        GLES20.glReadPixels(0, 0, surfaceW, surfaceH, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buf)
        val full = Bitmap.createBitmap(surfaceW, surfaceH, Bitmap.Config.ARGB_8888)
        buf.rewind(); full.copyPixelsFromBuffer(buf)
        val matrix = android.graphics.Matrix().apply { preScale(1f, -1f) }
        val flipped = Bitmap.createBitmap(full, 0, 0, full.width, full.height, matrix, false)
        full.recycle()
        val targetW = 512
        val targetH = ((flipped.height.toFloat() / flipped.width.toFloat()) * targetW).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(flipped, targetW, targetH, true)
        flipped.recycle()
        scaled
    } catch (_: Exception) { null }

    private fun loadDrawableTexture(resId: Int): Int {
        val opts = BitmapFactory.Options().apply { inScaled = false }
        val bmp = BitmapFactory.decodeResource(context.resources, resId, opts) ?: return 0
        val id = uploadBitmapTexture(bmp); bmp.recycle(); return id
    }

    private fun uploadBitmapTexture(bitmap: Bitmap): Int {
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, ids[0])
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_REPEAT)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
        return ids[0]
    }

    private fun parseColorRgb(hex: String): FloatArray = try {
        val c = Color.parseColor(hex)
        floatArrayOf(Color.red(c) / 255f, Color.green(c) / 255f, Color.blue(c) / 255f)
    } catch (_: Exception) { floatArrayOf(0.2f, 0.72f, 0.95f) }

    private fun distSq(ax: Float, az: Float, bx: Float, bz: Float): Float {
        val dx = ax - bx; val dz = az - bz
        return dx * dx + dz * dz
    }

    private fun lerpAngleDeg(current: Float, target: Float, alpha: Float): Float {
        var delta = ((target - current + 540f) % 360f) - 180f
        return current + delta * alpha
    }

    private data class Atmosphere(
        val sunX: Float, val sunY: Float, val sunZ: Float,
        val lightR: Float, val lightG: Float, val lightB: Float,
        val ambSkyR: Float, val ambSkyG: Float, val ambSkyB: Float,
        val ambGndR: Float, val ambGndG: Float, val ambGndB: Float,
        val fogR: Float, val fogG: Float, val fogB: Float,
        val fogScale: Float,
        val grassR: Float, val grassG: Float, val grassB: Float,
        val windowEmissive: Float,
        val skyTintR: Float, val skyTintG: Float, val skyTintB: Float
    )

    private fun lerpAtm(a: Atmosphere, b: Atmosphere, tRaw: Float): Atmosphere {
        val t = tRaw.coerceIn(0f, 1f)
        fun l(x: Float, y: Float) = x + (y - x) * t
        return Atmosphere(
            l(a.sunX, b.sunX), l(a.sunY, b.sunY), l(a.sunZ, b.sunZ),
            l(a.lightR, b.lightR), l(a.lightG, b.lightG), l(a.lightB, b.lightB),
            l(a.ambSkyR, b.ambSkyR), l(a.ambSkyG, b.ambSkyG), l(a.ambSkyB, b.ambSkyB),
            l(a.ambGndR, b.ambGndR), l(a.ambGndG, b.ambGndG), l(a.ambGndB, b.ambGndB),
            l(a.fogR, b.fogR), l(a.fogG, b.fogG), l(a.fogB, b.fogB),
            l(a.fogScale, b.fogScale),
            l(a.grassR, b.grassR), l(a.grassG, b.grassG), l(a.grassB, b.grassB),
            l(a.windowEmissive, b.windowEmissive),
            l(a.skyTintR, b.skyTintR), l(a.skyTintG, b.skyTintG), l(a.skyTintB, b.skyTintB)
        )
    }

    private fun atmosphereForHour(hourRaw: Float): Atmosphere {
        val h = ((hourRaw % 24f) + 24f) % 24f
        val day = Atmosphere(0.5f, 0.9f, 0.4f, 1.0f, 0.98f, 0.92f, 0.42f, 0.58f, 0.78f, 0.28f, 0.36f, 0.24f, 0.62f, 0.80f, 0.95f, 0.72f, 0.16f, 0.46f, 0.18f, 0.14f, 1.0f, 1.0f, 1.0f)
        val aft = Atmosphere(-0.6f, 0.45f, 0.65f, 1.0f, 0.62f, 0.34f, 0.44f, 0.26f, 0.34f, 0.22f, 0.18f, 0.14f, 0.38f, 0.20f, 0.22f, 0.95f, 0.13f, 0.34f, 0.14f, 0.58f, 1.0f, 0.96f, 0.92f)
        val night = Atmosphere(0.3f, 0.75f, -0.5f, 0.36f, 0.52f, 0.85f, 0.14f, 0.20f, 0.36f, 0.08f, 0.12f, 0.10f, 0.05f, 0.08f, 0.16f, 1.15f, 0.06f, 0.20f, 0.09f, 1.15f, 0.92f, 0.95f, 1.0f)
        return when {
            h in 8f..15.5f -> day
            h in 15.5f..18.5f -> lerpAtm(day, aft, (h - 15.5f) / 3f)
            h in 18.5f..21f -> lerpAtm(aft, night, (h - 18.5f) / 2.5f)
            h in 5f..8f -> lerpAtm(night, day, (h - 5f) / 3f)
            else -> night
        }
    }
}
