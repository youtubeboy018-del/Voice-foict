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
import com.example.data.ObjectCategory
import com.example.data.RenderQuality
import com.example.data.SceneObject
import com.example.data.SkyPhase
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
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
 * Hardware-accelerated OpenGL ES 2.0 open-world renderer featuring:
 * - 5x5 chunk streaming grid (only nearby chunks loaded)
 * - Real 6-plane camera frustum culling (off-screen chunks skipped)
 * - Dynamic Day / Fiery Afternoon / Night + custom uploaded skybox textures
 * - Articulated humanoid character auto-rig with 8 real-time animations
 * - 4-wheel rotating/steering vehicles powered by AI wheel/physics profiles
 * - Custom imported .OBJ mesh rendering with AABB colliders
 * - Interactive playtest physics + mission checkpoint detection
 */
class OpenWorldRenderer(
    private val context: Context,
    private val onTelemetry: (EngineTelemetry) -> Unit,
    private val onMissionBanner: (String, Boolean) -> Unit
) : GLSurfaceView.Renderer {

    companion object {
        const val CHUNK_SIZE = 24f
        const val GRID_HALF = 2 // 5x5 chunks: -2..+2
    }

    // Scene state pushed from ViewModel
    @Volatile var sceneObjects: List<SceneObject> = emptyList()
    @Volatile var missions: List<GameMission> = emptyList()
    @Volatile var selectedObjectId: String? = null
    @Volatile var skyPhase: SkyPhase = SkyPhase.AFTERNOON
    @Volatile var autoCycle: Boolean = false
    @Volatile var cycleSpeed: Float = 1f
    @Volatile var customSkyPaths: Map<SkyPhase, String> = emptyMap()
    @Volatile var renderQuality: RenderQuality = RenderQuality.HIGH
    @Volatile var chunkLoadRadius: Int = 2
    @Volatile var showColliders: Boolean = false
    @Volatile var showRigOverlay: Boolean = false
    @Volatile var isPlaytest: Boolean = false
    @Volatile var previewAnim: CharacterAnim = CharacterAnim.IDLE

    // Playtest input controls (mutated from Compose joystick/buttons)
    @Volatile var joyX: Float = 0f
    @Volatile var joyY: Float = 0f
    @Volatile var wantsJump: Boolean = false
    @Volatile var wantsCrouch: Boolean = false
    @Volatile var wantsLookUp: Boolean = false
    @Volatile var wantsRun: Boolean = false
    @Volatile var wantsTurbo: Boolean = false

    // Camera state
    @Volatile var orbitYawDeg: Float = 38f
    @Volatile var orbitPitchDeg: Float = 24f
    @Volatile var orbitDistance: Float = 22f
    @Volatile var focusX: Float = 0f
    @Volatile var focusY: Float = 1.8f
    @Volatile var focusZ: Float = 6f

    // Player & Driving runtime state
    private var playerX = 0f
    private var playerY = 0f
    private var playerZ = 2f
    private var playerVelY = 0f
    private var playerYawDeg = 0f
    private var activeAnim = CharacterAnim.IDLE
    private var drivingVehicleId: String? = null
    private var vehicleSpeed = 0f
    private var vehicleSteerDeg = 0f
    private var wheelSpinRad = 0f
    private var isPlayerSwimming = false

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

    // Snapshot capture for Gemini multimodal Vision AI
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
    private var cycleTimer = 0f
    private var fpsFrameCount = 0
    private var fpsLastReportNs = System.nanoTime()
    private var currentFps = 60

    fun requestSnapshot(callback: (Bitmap?) -> Unit) {
        pendingSnapshotCallback.set(callback)
    }

    fun resetPlaytestFromScene() {
        val hero = sceneObjects.firstOrNull { it.categoryEnum == ObjectCategory.CHARACTER }
        playerX = hero?.posX?.toFloat() ?: 0f
        playerY = hero?.posY?.toFloat() ?: 0f
        playerZ = hero?.posZ?.toFloat() ?: 2f
        playerYawDeg = hero?.rotY?.toFloat() ?: 0f
        playerVelY = 0f
        drivingVehicleId = null
        vehicleSpeed = 0f
        isPlayerSwimming = false
        activeMissionId = null
        activeWaypointIdx = 0
        completedMissions.clear()
    }

    fun startMissionFromPhone(missionId: String): String? {
        val m = missions.firstOrNull { it.id == missionId } ?: return null
        completedMissions.remove(m.id)
        activeMissionId = m.id
        activeWaypointIdx = 0
        playerX = m.startX.toFloat()
        playerZ = m.startZ.toFloat()
        playerY = 0f
        playerVelY = 0f
        val msg = m.startMessage.ifBlank { "${m.title} started!" }
        onMissionBanner(msg, false)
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
        val nearestCar = sceneObjects
            .filter { it.vehicleConfirmed || it.categoryEnum == ObjectCategory.VEHICLE }
            .minByOrNull { distSq(playerX, playerZ, it.posX.toFloat(), it.posZ.toFloat()) }
            ?: return null
        playerX = nearestCar.posX.toFloat()
        playerZ = nearestCar.posZ.toFloat()
        playerY = nearestCar.posY.toFloat()
        playerYawDeg = nearestCar.rotY.toFloat()
        drivingVehicleId = nearestCar.id
        vehicleSpeed = 0f
        isPlayerSwimming = false
        return nearestCar.name
    }

    fun toggleEnterExitVehicle(): String? {
        if (drivingVehicleId != null) {
            val car = sceneObjects.firstOrNull { it.id == drivingVehicleId }
            if (car != null) {
                playerX = car.posX.toFloat() - 2.2f
                playerZ = car.posZ.toFloat()
            }
            drivingVehicleId = null
            vehicleSpeed = 0f
            return null
        }
        val nearestCar = sceneObjects
            .filter { it.vehicleConfirmed || it.categoryEnum == ObjectCategory.VEHICLE }
            .minByOrNull { distSq(playerX, playerZ, it.posX.toFloat(), it.posZ.toFloat()) }
        if (nearestCar != null && distSq(playerX, playerZ, nearestCar.posX.toFloat(), nearestCar.posZ.toFloat()) < 36f) {
            drivingVehicleId = nearestCar.id
            vehicleSpeed = 0f
            return nearestCar.name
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
            ObjectCategory.BUILDING -> 22f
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
            val s = obj.scale.toFloat().coerceAtLeast(0.2f)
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

        if (autoCycle) {
            cycleTimer += dt * cycleSpeed
            if (cycleTimer > 12f) {
                cycleTimer = 0f
                skyPhase = when (skyPhase) {
                    SkyPhase.DAY -> SkyPhase.AFTERNOON
                    SkyPhase.AFTERNOON -> SkyPhase.NIGHT
                    SkyPhase.NIGHT -> SkyPhase.DAY
                }
            }
        }

        if (isPlaytest) {
            stepPlaytestSimulation(dt)
        } else {
            activeAnim = previewAnim
        }

        updateCamera()
        extractFrustumPlanes(vpMatrix)

        val atm = atmosphereFor(skyPhase)
        GLES20.glClearColor(atm.fogR, atm.fogG, atm.fogB, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        drawSkyDome(atm)
        setupLitUniforms(atm)

        // Chunk streaming + Frustum culling pass
        val camChunkX = floor(camPos[0] / CHUNK_SIZE).toInt()
        val camChunkZ = floor(camPos[2] / CHUNK_SIZE).toInt()

        val objectsByChunk = HashMap<Pair<Int, Int>, MutableList<SceneObject>>()
        for (obj in sceneObjects) {
            val cx = floor(obj.posX.toFloat() / CHUNK_SIZE).toInt()
            val cz = floor(obj.posZ.toFloat() / CHUNK_SIZE).toInt()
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

                chunkStatuses.add(
                    ChunkStatus(cx, cz, inRadius, visible, objs.size)
                )

                if (visible) {
                    drawGroundChunk(minX, minZ, cx, cz, atm)
                    renderedTris += 2

                    for (obj in objs) {
                        val isSelected = obj.id == selectedObjectId
                        val tris = drawSceneObject(obj, atm, isSelected)
                        renderedObjects++
                        renderedTris += tris
                    }
                }
            }
        }

        drawMissions(atm)

        // Capture snapshot if requested by AI Auto-Rig or AI Car Enhance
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
                    cameraYawDeg = orbitYawDeg,
                    activeAnim = activeAnim,
                    drivingVehicleName = carName,
                    vehicleSpeedKmh = abs(vehicleSpeed * 3.6f).toInt(),
                    isSwimming = isPlayerSwimming,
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
            val throttle = joyY
            val maxSpd = if (wantsTurbo) profile.maxSpeed * 1.45f else profile.maxSpeed
            vehicleSpeed += throttle * profile.acceleration * dt
            vehicleSpeed *= (1f - (1.8f * dt)).coerceIn(0.6f, 1f)
            vehicleSpeed = vehicleSpeed.coerceIn(-maxSpd * 0.45f, maxSpd)

            vehicleSteerDeg = (-joyX * profile.steeringMaxDeg)
            val turnRate = (vehicleSpeed * 0.085f) * (-joyX) * 65f * dt
            val nextYaw = (playerYawDeg + turnRate)
            playerYawDeg = nextYaw

            val carYawRad = Math.toRadians(playerYawDeg.toDouble()).toFloat()
            val nextX = playerX + sin(carYawRad) * vehicleSpeed * dt
            val nextZ = playerZ + cos(carYawRad) * vehicleSpeed * dt
            if (!hitsSolidCollider(nextX, nextZ, 1.3f, excludeId = currentCar.id)) {
                playerX = nextX.coerceIn(-55f, 55f)
                playerZ = nextZ.coerceIn(-55f, 55f)
            } else {
                vehicleSpeed *= -0.25f
            }
            wheelSpinRad += (vehicleSpeed / profile.wheelRadius.coerceAtLeast(0.2f)) * dt
            isPlayerSwimming = false
            activeAnim = CharacterAnim.CROUCH
        } else {
            val waterObj = findWaterAt(playerX, playerZ)
            val waterSurfaceY = waterObj?.let {
                it.posY.toFloat() + (it.colliderH.toFloat() * it.scale.toFloat().coerceAtLeast(0.001f) * 0.6f)
            }
            val inWater = waterSurfaceY != null && playerY <= (waterSurfaceY + 0.55f)
            isPlayerSwimming = inWater

            val speed = if (inWater) {
                if (wantsRun) 6.6f else 4.5f
            } else {
                if (wantsRun) 11.5f else if (wantsCrouch) 3.2f else 6.8f
            }
            if (mag > 0.08f) {
                val nx = moveX / mag
                val nz = moveZ / mag
                val nextX = playerX + nx * speed * mag * dt
                val nextZ = playerZ + nz * speed * mag * dt
                if (!hitsSolidCollider(nextX, nextZ, 0.55f)) {
                    playerX = nextX.coerceIn(-55f, 55f)
                    playerZ = nextZ.coerceIn(-55f, 55f)
                }
                playerYawDeg = Math.toDegrees(atan2(nx.toDouble(), nz.toDouble())).toFloat()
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
                playerY += playerVelY * dt
                if (playerY <= 0f) {
                    playerY = 0f
                    playerVelY = 0f
                }
            }

            activeAnim = when {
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
                if (m.id in completedMissions) continue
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
            onMissionBanner(active.finishMessage.ifBlank { "Mission Complete!" }, true)
            return
        }
        val target = wps.getOrNull(activeWaypointIdx) ?: return
        val r = target.radius.coerceAtLeast(2.2f)
        if (distSq(playerX, playerZ, target.x, target.z) <= r * r) {
            if (activeWaypointIdx + 1 >= wps.size) {
                completedMissions.add(active.id)
                activeMissionId = null
                onMissionBanner(active.finishMessage.ifBlank { "Mission Complete! +${active.rewardPoints}" }, true)
            } else {
                val msg = target.message.ifBlank { "Waypoint ${activeWaypointIdx + 1}/${wps.size} cleared!" }
                activeWaypointIdx++
                onMissionBanner(msg, false)
            }
        }
    }

    private fun hitsSolidCollider(x: Float, z: Float, radius: Float, excludeId: String? = null): Boolean {
        for (obj in sceneObjects) {
            if (!obj.colliderEnabled || obj.id == excludeId || obj.actsAsWater) continue
            if (obj.categoryEnum == ObjectCategory.ROAD || obj.categoryEnum == ObjectCategory.CHARACTER || obj.categoryEnum == ObjectCategory.RAMP) continue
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
        val targetY = if (isPlaytest) (playerY + if (drivingVehicleId != null) 2.2f else 2.0f) else focusY
        val targetZ = if (isPlaytest) playerZ else focusZ
        val dist = if (isPlaytest) (if (drivingVehicleId != null) 11.5f else 8.8f) else orbitDistance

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

    private fun drawGroundChunk(minX: Float, minZ: Float, cx: Int, cz: Int, atm: Atmosphere) {
        val even = ((cx + cz) and 1) == 0
        val baseR = atm.groundR * (if (even) 1.0f else 0.90f)
        val baseG = atm.groundG * (if (even) 1.0f else 0.90f)
        val baseB = atm.groundB * (if (even) 1.0f else 0.92f)
        drawLitBox(minX + CHUNK_SIZE * 0.5f, -0.15f, minZ + CHUNK_SIZE * 0.5f, CHUNK_SIZE, 0.15f, CHUNK_SIZE, 0f, baseR, baseG, baseB, 1f, 0.08f, 0f)
    }

    private fun drawSceneObject(obj: SceneObject, atm: Atmosphere, isSelected: Boolean): Int {
        val isDrivingThis = isPlaytest && obj.id == drivingVehicleId
        val isHeroInPlaytest = isPlaytest && obj.categoryEnum == ObjectCategory.CHARACTER && obj.id == sceneObjects.firstOrNull { it.categoryEnum == ObjectCategory.CHARACTER }?.id
        if (isHeroInPlaytest && drivingVehicleId != null) return 0

        val px = if (isDrivingThis || isHeroInPlaytest) playerX else obj.posX.toFloat()
        val py = if (isHeroInPlaytest) playerY else obj.posY.toFloat()
        val pz = if (isDrivingThis || isHeroInPlaytest) playerZ else obj.posZ.toFloat()
        val ry = if (isDrivingThis || isHeroInPlaytest) playerYawDeg else obj.rotY.toFloat()
        val s = obj.scale.toFloat().coerceIn(0.001f, 100000f)
        val rgb = parseColorRgb(obj.colorHex)

        var tris = 0
        val customPath = obj.customObjPath
        val customMesh = if (!customPath.isNullOrBlank()) getOrLoadCustomObj(customPath) else null

        when {
            obj.actsAsWater -> {
                if (customMesh != null) {
                    val waveY = sin(animTime * 2.2f + px * 0.1f) * 0.06f * s.coerceAtMost(4f)
                    drawLitMesh(
                        customMesh, px, py + waveY, pz, 0f, ry, 0f,
                        s, s, s,
                        0.06f, 0.68f, 0.94f, 0.68f, 1.0f, 0.22f
                    )
                    tris += customMesh.vertexCount / 3
                } else {
                    drawWater(obj, px, py, pz, ry, s, rgb, atm)
                    tris += 36
                }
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
                drawVehicle(obj, px, py, pz, ry, s, rgb, atm, isDrivingThis, customMesh)
                tris += 240
            }
            obj.categoryEnum == ObjectCategory.CHARACTER -> {
                drawCharacter(obj, px, py, pz, ry, s, rgb, atm, isSelected, customMesh)
                tris += 160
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

        if (showColliders && obj.colliderEnabled) {
            drawWireBox(
                px, py, pz,
                obj.colliderW.toFloat() * s,
                obj.colliderH.toFloat() * s,
                obj.colliderD.toFloat() * s,
                ry,
                0f, 0.90f, 0.46f, 0.72f
            )
        }
        if (isSelected) {
            drawWireBox(
                px, py - 0.02f, pz,
                (obj.colliderW.toFloat() * s) + 0.35f,
                (obj.colliderH.toFloat() * s) + 0.35f,
                (obj.colliderD.toFloat() * s) + 0.35f,
                ry,
                0f, 0.90f, 1.0f, 0.95f
            )
        }
        return tris
    }

    private fun drawBuilding(obj: SceneObject, px: Float, py: Float, pz: Float, ry: Float, s: Float, rgb: FloatArray, atm: Atmosphere) {
        val w = obj.colliderW.toFloat() * s
        val h = obj.colliderH.toFloat() * s
        val d = obj.colliderD.toFloat() * s
        drawLitBox(px, py, pz, w, h, d, ry, rgb[0], rgb[1], rgb[2], 1f, 0.45f, 0.02f)

        // Glowing window bands (warm amber / cyan neon rim at night)
        val nightGlow = atm.windowEmissive
        val floors = (h / 3.4f).toInt().coerceIn(2, 7)
        val rad = Math.toRadians(ry.toDouble()).toFloat()
        val fX = sin(rad); val fZ = cos(rad)
        for (i in 1 until floors) {
            val fy = py + i * (h / floors)
            val isCyan = (obj.meshPreset == "skyscraper_cyber") && (i == floors - 1)
            val wr = if (isCyan) 0.0f else 1.0f
            val wg = if (isCyan) 0.9f else 0.76f
            val wb = if (isCyan) 1.0f else 0.38f
            drawLitBox(px, fy, pz, w + 0.14f, 0.55f * s, d + 0.14f, ry, wr, wg, wb, 1f, 0.8f, nightGlow)
        }
        if (obj.meshPreset == "skyscraper_cyber" || obj.meshPreset == "tower_glass") {
            drawLitBox(px + fX * 0.2f, py + h, pz + fZ * 0.2f, w * 0.52f, 1.6f * s, d * 0.52f, ry, 0.05f, 0.65f, 0.88f, 1f, 0.9f, nightGlow * 0.8f)
        }
    }

    private fun drawRoad(preset: String, px: Float, py: Float, pz: Float, ry: Float, s: Float, atm: Atmosphere) {
        val wetSpec = if (skyPhase == SkyPhase.NIGHT) 0.65f else 0.18f
        drawLitBox(px, py + 0.01f, pz, 10f * s, 0.08f, 10f * s, ry, 0.11f, 0.14f, 0.18f, 1f, wetSpec, 0f)
        // Lane divider dashes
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
        // Translucent shimmering water body
        drawLitBox(px, py + 0.02f + wave, pz, w, h, d, ry, r, g, b, 0.68f, 1.0f, 0.18f + atm.windowEmissive * 0.15f)
        // Animated foam ripple bands
        val rippleOffset = sin(animTime * 1.9f) * (d * 0.12f)
        drawLitBox(px, py + h + 0.02f + wave, pz + rippleOffset, w * 0.82f, 0.03f, d * 0.08f, ry, 0.75f, 0.95f, 1.0f, 0.45f, 1.0f, 0.35f)
        drawLitBox(px, py + h + 0.02f - wave, pz - rippleOffset, w * 0.68f, 0.03f, d * 0.06f, ry, 0.68f, 0.92f, 1.0f, 0.38f, 1.0f, 0.3f)
    }

    private fun drawVehicle(
        obj: SceneObject,
        px: Float,
        py: Float,
        pz: Float,
        ry: Float,
        s: Float,
        rgb: FloatArray,
        atm: Atmosphere,
        isDriving: Boolean,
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

            // Lower chassis
            drawLitBox(px, baseY, pz, wid, bodyH, len, ry, rgb[0], rgb[1], rgb[2], 1f, 0.95f, 0.05f)
            // Tinted cabin
            drawLitBox(px - fwdX * 0.15f * s, baseY + bodyH, pz - fwdZ * 0.15f * s, wid * 0.82f, cabinH, cabinLen, ry, 0.08f, 0.14f, 0.24f, 1f, 1.0f, 0.06f)
            // Rear spoiler for sports car
            if (!isSuv) {
                drawLitBox(px - fwdX * (len * 0.44f), baseY + bodyH + 0.34f * s, pz - fwdZ * (len * 0.44f), wid * 0.92f, 0.08f * s, 0.38f * s, ry, 0.1f, 0.12f, 0.15f, 1f, 0.9f, 0f)
            }
            // Headlights (+Z front)
            val hlGlow = if (skyPhase == SkyPhase.NIGHT) 1.35f else 0.55f
            for (sx in listOf(-wid * 0.32f, wid * 0.32f)) {
                drawLitBox(
                    px + fwdX * (len * 0.51f) + rightX * sx,
                    baseY + bodyH * 0.45f,
                    pz + fwdZ * (len * 0.51f) + rightZ * sx,
                    0.42f * s, 0.18f * s, 0.08f * s, ry, 0.95f, 0.98f, 1f, 1f, 1f, hlGlow
                )
                // Taillights (-Z rear)
                drawLitBox(
                    px - fwdX * (len * 0.51f) + rightX * sx,
                    baseY + bodyH * 0.5f,
                    pz - fwdZ * (len * 0.51f) + rightZ * sx,
                    0.48f * s, 0.16f * s, 0.08f * s, ry, 1f, 0.15f, 0.22f, 1f, 0.9f, hlGlow * 0.9f
                )
            }
        }

        // 4 AI-positioned spinning & steering wheels!
        val wheels = listOf(
            Triple(vp.flX, vp.flZ, true),
            Triple(vp.frX, vp.frZ, true),
            Triple(vp.rlX, vp.rlZ, false),
            Triple(vp.rrX, vp.rrZ, false)
        )
        val spinDeg = Math.toDegrees(wheelSpinRad.toDouble()).toFloat()
        for ((wx, wz, isFront) in wheels) {
            val worldX = px + rightX * wx * s + fwdX * wz * s
            val worldZ = pz + rightZ * wx * s + fwdZ * wz * s
            val worldY = py + vp.wheelY * s
            val steer = if (isFront && isDriving) vehicleSteerDeg else 0f
            drawLitMesh(
                wheelMesh, worldX, worldY, worldZ,
                spinDeg, ry + steer, 0f,
                vp.wheelWidth * s, vp.wheelRadius * s, vp.wheelRadius * s,
                0.10f, 0.11f, 0.14f, 1f, 0.35f, 0f
            )
            // Glowing rim hub accent if AI verified!
            val rimR = if (obj.aiCarReady) 0f else 0.72f
            val rimG = if (obj.aiCarReady) 0.90f else 0.76f
            val rimB = if (obj.aiCarReady) 1.0f else 0.82f
            drawLitMesh(
                wheelMesh, worldX, worldY, worldZ,
                spinDeg, ry + steer, 0f,
                vp.wheelWidth * s + 0.05f, vp.wheelRadius * 0.56f * s, vp.wheelRadius * 0.56f * s,
                rimR, rimG, rimB, 1f, 0.9f, if (obj.aiCarReady) 0.35f else 0f
            )
        }
    }

    private fun drawCharacter(
        obj: SceneObject,
        px: Float,
        py: Float,
        pz: Float,
        ry: Float,
        s: Float,
        rgb: FloatArray,
        atm: Atmosphere,
        isSelected: Boolean,
        customMesh: MeshBuffer?
    ) {
        val rig: AiRigProfile = obj.rigProfile
        val anim = if (isPlaytest || isSelected) activeAnim else CharacterAnim.IDLE
        val t = animTime

        var hipBob = 0f
        var spinePitch = rig.spineTilt * 57.3f
        var legSwing = 0f
        var armSwing = 0f
        var crouchDrop = 0f
        var headPitch = 0f

        when (anim) {
            CharacterAnim.IDLE -> {
                hipBob = sin(t * 2.2f) * 0.025f
                armSwing = sin(t * 2.2f) * 4f
            }
            CharacterAnim.RUN -> {
                hipBob = abs(sin(t * 10f)) * 0.10f
                legSwing = sin(t * 10f) * 38f * rig.strideScale
                armSwing = -sin(t * 10f) * 42f
                spinePitch += 14f
            }
            CharacterAnim.WALK_BACK -> {
                hipBob = abs(sin(t * 6f)) * 0.05f
                legSwing = -sin(t * 6f) * 24f * rig.strideScale
                armSwing = sin(t * 6f) * 20f
                spinePitch -= 6f
            }
            CharacterAnim.JUMP -> {
                legSwing = 26f
                armSwing = -45f
                hipBob = 0.22f
            }
            CharacterAnim.CROUCH -> {
                crouchDrop = 0.32f
                spinePitch += 20f
                legSwing = 16f
            }
            CharacterAnim.LOOK_UP -> {
                headPitch = -35f
                armSwing = -20f
            }
            CharacterAnim.CLIMB -> {
                hipBob = sin(t * 7f) * 0.12f
                legSwing = sin(t * 7f) * 32f
                armSwing = sin(t * 7f + 1.5f) * 65f
                spinePitch += 10f
            }
            CharacterAnim.SWIM -> {
                hipBob = sin(t * 3.8f) * 0.09f - 0.18f
                spinePitch = 72f
                legSwing = sin(t * 11f) * 28f
                armSwing = sin(t * 5.8f) * 76f
                headPitch = -32f
            }
            CharacterAnim.VICTORY -> {
                hipBob = abs(sin(t * 6f)) * 0.15f
                armSwing = -140f + sin(t * 12f) * 18f
            }
        }

        val rad = Math.toRadians(ry.toDouble()).toFloat()
        val rx = cos(rad); val rz = -sin(rad)
        val fx = sin(rad); val fz = cos(rad)
        val hipY = (rig.hipY - crouchDrop + hipBob) * s
        val torsoH = (rig.shoulderY - rig.hipY).coerceAtLeast(0.32f) * s

        if (customMesh != null) {
            drawCustomMesh(customMesh, px, py + (hipBob - crouchDrop * 0.3f) * s, pz, ry, s, rgb[0], rgb[1], rgb[2], 0.4f)
        } else {
            val legH = (rig.hipY - crouchDrop * 0.5f).coerceAtLeast(0.35f) * s
            val hipHalf = rig.hipWidth * 0.5f * s
            // Legs
            drawLitMesh(boxMesh, px - rx * hipHalf, py + legH, pz - rz * hipHalf, legSwing, ry, 0f, 0.22f * s, -legH, 0.22f * s, 0.13f, 0.17f, 0.25f, 1f, 0.2f, 0f)
            drawLitMesh(boxMesh, px + rx * hipHalf, py + legH, pz + rz * hipHalf, -legSwing, ry, 0f, 0.22f * s, -legH, 0.22f * s, 0.13f, 0.17f, 0.25f, 1f, 0.2f, 0f)
            // Torso jacket
            drawLitMesh(boxMesh, px, py + hipY, pz, spinePitch, ry, 0f, rig.shoulderWidth * 0.85f * s, torsoH, 0.30f * s, rgb[0], rgb[1], rgb[2], 1f, 0.35f, if (obj.aiRigReady) 0.12f else 0f)
            // Arms
            val shHalf = rig.shoulderWidth * 0.55f * s
            val shY = py + hipY + torsoH - 0.06f * s
            val armL = rig.armLength * s
            drawLitMesh(boxMesh, px - rx * shHalf, shY, pz - rz * shHalf, armSwing, ry, 0f, 0.18f * s, -armL, 0.18f * s, rgb[0] * 0.86f, rgb[1] * 0.86f, rgb[2] * 0.86f, 1f, 0.2f, 0f)
            drawLitMesh(boxMesh, px + rx * shHalf, shY, pz + rz * shHalf, -armSwing, ry, 0f, 0.18f * s, -armL, 0.18f * s, rgb[0] * 0.86f, rgb[1] * 0.86f, rgb[2] * 0.86f, 1f, 0.2f, 0f)
            // Head + cyber visor
            val headY = py + (rig.headY - crouchDrop + hipBob) * s - 0.16f * s
            drawLitMesh(boxMesh, px, headY, pz, headPitch, ry, 0f, 0.34f * s, 0.34f * s, 0.34f * s, 0.92f, 0.78f, 0.68f, 1f, 0.25f, 0f)
            drawLitMesh(boxMesh, px + fx * 0.16f * s, headY + 0.16f * s, pz + fz * 0.16f * s, headPitch, ry, 0f, 0.28f * s, 0.08f * s, 0.08f * s, 0f, 0.9f, 1f, 1f, 1f, 0.7f)
        }

        // Visual Skeleton Bone Rig Overlay (so user sees AI Auto-Rigged joints!)
        if (showRigOverlay || isSelected) {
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
            drawPoints(joints, if (obj.aiRigReady) 0.66f else 0f, if (obj.aiRigReady) 0.33f else 0.9f, 0.97f, 1f)
            val lines = floatArrayOf(
                // Spine
                joints[0], joints[1], joints[2], joints[3], joints[4], joints[5],
                joints[3], joints[4], joints[5], joints[12], joints[13], joints[14],
                // Shoulders
                joints[6], joints[7], joints[8], joints[9], joints[10], joints[11],
                // Legs
                joints[12], joints[13], joints[14], joints[15], joints[16], joints[17],
                joints[15], joints[16], joints[17], joints[21], joints[22], joints[23],
                joints[12], joints[13], joints[14], joints[18], joints[19], joints[20],
                joints[18], joints[19], joints[20], joints[24], joints[25], joints[26]
            )
            drawLines(lines, if (obj.aiRigReady) 0f else 1f, 0.92f, if (obj.aiRigReady) 0.65f else 0.2f, 0.95f)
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

    private fun drawMissions(atm: Atmosphere) {
        val pulse = 0.7f + 0.3f * sin(animTime * 4f)
        for (m in missions) {
            if (m.id in completedMissions) continue
            val isActive = activeMissionId == m.id
            if (!isActive) {
                drawLitMesh(
                    cylinderMesh, m.startX.toFloat(), 0.06f, m.startZ.toFloat(),
                    0f, animTime * 35f, 0f,
                    3.8f * pulse, 2.8f, 3.8f * pulse,
                    1.0f, 0.70f, 0.0f, 0.42f, 0.8f, 0.95f
                )
            } else {
                val wp = m.parsedWaypoints.getOrNull(activeWaypointIdx) ?: continue
                drawLitMesh(
                    cylinderMesh, wp.x, 0.06f, wp.z,
                    0f, animTime * 55f, 0f,
                    wp.radius * 1.1f * pulse, 4.5f, wp.radius * 1.1f * pulse,
                    0.0f, 0.90f, 1.0f, 0.48f, 0.9f, 1.1f
                )
            }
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
        val parsed = ObjMeshParser.parseObjFile(file, 3.4f)
        if (parsed == null) {
            failedObjPaths.add(path)
            return null
        }
        val buf = MeshBuffer(
            GlMeshPrimitives.toFloatBuffer(parsed.positions),
            GlMeshPrimitives.toFloatBuffer(parsed.normals),
            null,
            parsed.vertexCount
        )
        customObjCache[path] = buf
        return buf
    }

    private fun extractFrustumPlanes(m: FloatArray) {
        // Gribb-Hartmann frustum plane extraction (column-major VP matrix)
        setPlane(0, m[3] + m[0], m[7] + m[4], m[11] + m[8], m[15] + m[12])   // Left
        setPlane(1, m[3] - m[0], m[7] - m[4], m[11] - m[8], m[15] - m[12])   // Right
        setPlane(2, m[3] + m[1], m[7] + m[5], m[11] + m[9], m[15] + m[13])   // Bottom
        setPlane(3, m[3] - m[1], m[7] - m[5], m[11] - m[9], m[15] - m[13])   // Top
        setPlane(4, m[3] + m[2], m[7] + m[6], m[11] + m[10], m[15] + m[14])  // Near
        setPlane(5, m[3] - m[2], m[7] - m[6], m[11] - m[10], m[15] - m[14])  // Far
    }

    private fun setPlane(idx: Int, a: Float, b: Float, c: Float, d: Float) {
        val len = sqrt(a * a + b * b + c * c).coerceAtLeast(1e-6f)
        frustumPlanes[idx][0] = a / len
        frustumPlanes[idx][1] = b / len
        frustumPlanes[idx][2] = c / len
        frustumPlanes[idx][3] = d / len
    }

    private fun isAabbInFrustum(minX: Float, minY: Float, minZ: Float, maxX: Float, maxY: Float, maxZ: Float): Boolean {
        for (p in frustumPlanes) {
            val px = if (p[0] >= 0f) maxX else minX
            val py = if (p[1] >= 0f) maxY else minY
            val pz = if (p[2] >= 0f) maxZ else minZ
            if (p[0] * px + p[1] * py + p[2] * pz + p[3] < 0f) {
                return false
            }
        }
        return true
    }

    private fun captureViewportBitmap(): Bitmap? {
        return try {
            val buf = ByteBuffer.allocateDirect(surfaceW * surfaceH * 4).order(ByteOrder.nativeOrder())
            GLES20.glReadPixels(0, 0, surfaceW, surfaceH, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, buf)
            val full = Bitmap.createBitmap(surfaceW, surfaceH, Bitmap.Config.ARGB_8888)
            buf.rewind()
            full.copyPixelsFromBuffer(buf)
            // Flip vertically for Android Bitmap coordinate origin
            val matrix = android.graphics.Matrix().apply { preScale(1f, -1f) }
            val flipped = Bitmap.createBitmap(full, 0, 0, full.width, full.height, matrix, false)
            full.recycle()
            val targetW = 512
            val targetH = ((flipped.height.toFloat() / flipped.width.toFloat()) * targetW).toInt().coerceAtLeast(1)
            val scaled = Bitmap.createScaledBitmap(flipped, targetW, targetH, true)
            flipped.recycle()
            scaled
        } catch (_: Exception) {
            null
        }
    }

    private fun loadDrawableTexture(resId: Int): Int {
        val opts = BitmapFactory.Options().apply { inScaled = false }
        val bmp = BitmapFactory.decodeResource(context.resources, resId, opts) ?: return 0
        val id = uploadBitmapTexture(bmp)
        bmp.recycle()
        return id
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

    private fun parseColorRgb(hex: String): FloatArray {
        return try {
            val c = Color.parseColor(hex)
            floatArrayOf(Color.red(c) / 255f, Color.green(c) / 255f, Color.blue(c) / 255f)
        } catch (_: Exception) {
            floatArrayOf(0.2f, 0.72f, 0.95f)
        }
    }

    private fun distSq(ax: Float, az: Float, bx: Float, bz: Float): Float {
        val dx = ax - bx; val dz = az - bz
        return dx * dx + dz * dz
    }

    private data class Atmosphere(
        val sunX: Float, val sunY: Float, val sunZ: Float,
        val lightR: Float, val lightG: Float, val lightB: Float,
        val ambSkyR: Float, val ambSkyG: Float, val ambSkyB: Float,
        val ambGndR: Float, val ambGndG: Float, val ambGndB: Float,
        val fogR: Float, val fogG: Float, val fogB: Float,
        val fogScale: Float,
        val groundR: Float, val groundG: Float, val groundB: Float,
        val windowEmissive: Float,
        val skyTintR: Float, val skyTintG: Float, val skyTintB: Float
    )

    private fun atmosphereFor(phase: SkyPhase): Atmosphere = when (phase) {
        SkyPhase.DAY -> Atmosphere(
            sunX = 0.5f, sunY = 0.9f, sunZ = 0.4f,
            lightR = 1.0f, lightG = 0.98f, lightB = 0.92f,
            ambSkyR = 0.42f, ambSkyG = 0.58f, ambSkyB = 0.78f,
            ambGndR = 0.28f, ambGndG = 0.30f, ambGndB = 0.26f,
            fogR = 0.62f, fogG = 0.80f, fogB = 0.95f, fogScale = 0.75f,
            groundR = 0.28f, groundG = 0.34f, groundB = 0.32f,
            windowEmissive = 0.14f,
            skyTintR = 1.0f, skyTintG = 1.0f, skyTintB = 1.0f
        )
        SkyPhase.AFTERNOON -> Atmosphere(
            sunX = -0.6f, sunY = 0.45f, sunZ = 0.65f,
            lightR = 1.0f, lightG = 0.62f, lightB = 0.34f,
            ambSkyR = 0.44f, ambSkyG = 0.26f, ambSkyB = 0.34f,
            ambGndR = 0.24f, ambGndG = 0.16f, ambGndB = 0.14f,
            fogR = 0.38f, fogG = 0.20f, fogB = 0.22f, fogScale = 1.0f,
            groundR = 0.22f, groundG = 0.20f, groundB = 0.24f,
            windowEmissive = 0.58f,
            skyTintR = 1.0f, skyTintG = 0.96f, skyTintB = 0.92f
        )
        SkyPhase.NIGHT -> Atmosphere(
            sunX = 0.3f, sunY = 0.75f, sunZ = -0.5f,
            lightR = 0.36f, lightG = 0.52f, lightB = 0.85f,
            ambSkyR = 0.14f, ambSkyG = 0.20f, ambSkyB = 0.36f,
            ambGndR = 0.08f, ambGndG = 0.10f, ambGndB = 0.14f,
            fogR = 0.05f, fogG = 0.08f, fogB = 0.16f, fogScale = 1.15f,
            groundR = 0.12f, groundG = 0.15f, groundB = 0.20f,
            windowEmissive = 1.15f,
            skyTintR = 0.92f, skyTintG = 0.95f, skyTintB = 1.0f
        )
    }
}
