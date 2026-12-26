package com.example.ai

import android.graphics.Bitmap
import android.util.Log
import com.example.data.AiRigProfile
import com.example.data.AiVehicleProfile
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "EngineAiService"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

class EngineAiService {

    private val rigSchema = Schema.obj(
        properties = mapOf(
            "headY" to Schema.double("Normalized vertical Y position of head center (1.2 to 2.2)"),
            "shoulderY" to Schema.double("Normalized vertical Y of shoulders (0.95 to 1.85)"),
            "elbowY" to Schema.double("Normalized vertical Y of elbows (0.7 to 1.55)"),
            "hipY" to Schema.double("Normalized vertical Y of hips/pelvis (0.5 to 1.25)"),
            "kneeY" to Schema.double("Normalized vertical Y of knees (0.25 to 0.85)"),
            "ankleY" to Schema.double("Normalized vertical Y of ankles (0.04 to 0.22)"),
            "shoulderWidth" to Schema.double("Total shoulder span (0.35 to 1.0)"),
            "hipWidth" to Schema.double("Total hip span (0.22 to 0.7)"),
            "armLength" to Schema.double("Length of each arm (0.35 to 0.95)"),
            "spineTilt" to Schema.double("Forward lean compensation in radians (-0.25 to 0.25)"),
            "strideScale" to Schema.double("Animation stride multiplier (0.7 to 1.4)"),
            "confidence" to Schema.double("Rigging fit confidence score (0.0 to 1.0)"),
            "rigSummary" to Schema.string("Short diagnostic summary of bone rig alignment and animation fit")
        )
    )

    private val vehicleSchema = Schema.obj(
        properties = mapOf(
            "flX" to Schema.double("Front-left wheel X offset (-2.5 to -0.4)"),
            "flZ" to Schema.double("Front-left wheel Z offset (0.5 to 3.5)"),
            "frX" to Schema.double("Front-right wheel X offset (0.4 to 2.5)"),
            "frZ" to Schema.double("Front-right wheel Z offset (0.5 to 3.5)"),
            "rlX" to Schema.double("Rear-left wheel X offset (-2.5 to -0.4)"),
            "rlZ" to Schema.double("Rear-left wheel Z offset (-3.5 to -0.5)"),
            "rrX" to Schema.double("Rear-right wheel X offset (0.4 to 2.5)"),
            "rrZ" to Schema.double("Rear-right wheel Z offset (-3.5 to -0.5)"),
            "wheelRadius" to Schema.double("Detected wheel radius in meters (0.22 to 0.85)"),
            "wheelWidth" to Schema.double("Detected wheel tire width in meters (0.16 to 0.55)"),
            "wheelY" to Schema.double("Wheel hub height from ground (0.22 to 0.85)"),
            "suspensionHeight" to Schema.double("Suspension travel height (0.08 to 0.7)"),
            "steeringMaxDeg" to Schema.double("Max front wheel steering angle in degrees (18 to 42)"),
            "maxSpeed" to Schema.double("Recommended top speed in m/s (12 to 55)"),
            "acceleration" to Schema.double("Recommended acceleration force (6 to 34)"),
            "grip" to Schema.double("Lateral tire grip coefficient (0.45 to 0.98)"),
            "driveType" to Schema.enumeration(listOf("FWD", "RWD", "AWD"), "Drivetrain layout"),
            "bodySummary" to Schema.string("Short explanation of detected wheel placement and handling")
        )
    )

    private val missionSchema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string("Catchy short mission title under 40 chars"),
            "startMessage" to Schema.string("Exciting mission start banner message under 110 chars"),
            "finishMessage" to Schema.string("Mission complete message under 110 chars"),
            "rewardPoints" to Schema.integer("Cash reward between 2500 and 50000"),
            "timeLimitSec" to Schema.integer("Time limit in seconds between 60 and 300"),
            "step1Msg" to Schema.string("Objective message for first waypoint"),
            "step2Msg" to Schema.string("Objective message for second waypoint"),
            "step3Msg" to Schema.string("Objective message for final escape waypoint")
        )
    )

    private fun buildModel(
        modelName: String,
        level: ThinkingLevel,
        schema: Schema
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        generationConfig = generationConfig {
            responseMimeType = "application/json"
            responseSchema = schema
            maxOutputTokens = 4096
            thinkingConfig = thinkingConfig {
                thinkingLevel = level
            }
        }
    )

    private val primaryRigModel by lazy {
        buildModel("gemini-4-hydrogen", ThinkingLevel.LOW, rigSchema)
    }

    private val fallbackRigModel by lazy {
        buildModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, rigSchema)
    }

    private val primaryVehicleModel by lazy {
        buildModel("gemini-4-hydrogen", ThinkingLevel.LOW, vehicleSchema)
    }

    private val fallbackVehicleModel by lazy {
        buildModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, vehicleSchema)
    }

    private val primaryMissionModel by lazy {
        buildModel("gemini-4-hydrogen", ThinkingLevel.LOW, missionSchema)
    }

    private val fallbackMissionModel by lazy {
        buildModel("gemini-3.5-flash-lite", ThinkingLevel.MINIMAL, missionSchema)
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out; failing over to flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary model hit transient error; failing over", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun autoRigCharacter(
        modelName: String,
        colliderW: Float,
        colliderH: Float,
        colliderD: Float,
        viewportSnapshot: Bitmap?
    ): Result<AiRigProfile> {
        return try {
            val promptText = """
                You are an expert 3D character auto-rigging engine inside FAYSAL OWGE.
                Analyze this 3D character model and return optimal normalized humanoid skeleton joint coordinates so all animations (Idle, Run, Walk Backward, Jump, Crouch/Sit, Look Up, Climb, Swim, Victory) fit seamlessly with zero clipping.
                Model Name: $modelName
                Bounding Box Dimensions (meters): width=${"%.2f".format(colliderW)}, height=${"%.2f".format(colliderH)}, depth=${"%.2f".format(colliderD)}
                Ensure symmetric shoulders/hips, proper knee bend height (~25% of height), hip height (~48% of height), shoulder height (~72% of height), and head center (~88% of height).
                Keep rigSummary under 140 characters.
            """.trimIndent()

            val input = content {
                if (viewportSnapshot != null) {
                    image(viewportSnapshot)
                }
                text(promptText)
            }

            val jsonText = runWithFallback(primaryRigModel, fallbackRigModel) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(input).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }

            if (jsonText.isBlank()) {
                return Result.failure(IllegalStateException("AI returned an empty rigging response."))
            }

            val json = JSONObject(jsonText)
            Result.success(
                AiRigProfile(
                    headY = json.optDouble("headY", 1.62).toFloat().coerceIn(1.2f, 2.4f),
                    shoulderY = json.optDouble("shoulderY", 1.32).toFloat().coerceIn(0.9f, 2.0f),
                    elbowY = json.optDouble("elbowY", 1.02).toFloat().coerceIn(0.6f, 1.7f),
                    hipY = json.optDouble("hipY", 0.88).toFloat().coerceIn(0.4f, 1.4f),
                    kneeY = json.optDouble("kneeY", 0.46).toFloat().coerceIn(0.2f, 1.0f),
                    ankleY = json.optDouble("ankleY", 0.08).toFloat().coerceIn(0.02f, 0.3f),
                    shoulderWidth = json.optDouble("shoulderWidth", 0.56).toFloat().coerceIn(0.25f, 1.2f),
                    hipWidth = json.optDouble("hipWidth", 0.34).toFloat().coerceIn(0.18f, 0.9f),
                    armLength = json.optDouble("armLength", 0.58).toFloat().coerceIn(0.25f, 1.2f),
                    spineTilt = json.optDouble("spineTilt", 0.0).toFloat().coerceIn(-0.35f, 0.35f),
                    strideScale = json.optDouble("strideScale", 1.0).toFloat().coerceIn(0.5f, 1.6f),
                    confidence = json.optDouble("confidence", 0.94).toFloat().coerceIn(0f, 1f),
                    rigSummary = json.optString("rigSummary", "AI auto-rigged skeleton and animation joints."),
                    verifiedByAi = true
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI auto-rig timed out", e)
            Result.failure(Exception("AI rigging timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI auto-rig failed", e)
            Result.failure(e)
        }
    }

    suspend fun enhanceVehicle(
        modelName: String,
        colliderW: Float,
        colliderH: Float,
        colliderD: Float,
        viewportSnapshot: Bitmap?
    ): Result<AiVehicleProfile> {
        return try {
            val promptText = """
                You are an expert 3D vehicle rigging & physics engineer inside FAYSAL OWGE.
                The user confirmed this 3D model is a CAR/VEHICLE.
                Analyze the visual silhouette and dimensions to determine exact 4-wheel hub offsets (flX, flZ, frX, frZ, rlX, rlZ, rrX, rrZ), wheelRadius, wheelWidth, wheelY, suspensionHeight, steering angle, speed, acceleration, grip, and drivetrain (FWD/RWD/AWD).
                Model Name: $modelName
                Bounding Box Dimensions (meters): width=${"%.2f".format(colliderW)}, height=${"%.2f".format(colliderH)}, length/depth=${"%.2f".format(colliderD)}
                Ensure wheels sit cleanly flush on the ground (wheelY ≈ wheelRadius) and symmetrically on left/right sides near 42%-46% of width and 30%-34% of length from center.
                Keep bodySummary under 140 characters.
            """.trimIndent()

            val input = content {
                if (viewportSnapshot != null) {
                    image(viewportSnapshot)
                }
                text(promptText)
            }

            val jsonText = runWithFallback(primaryVehicleModel, fallbackVehicleModel) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(input).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }

            if (jsonText.isBlank()) {
                return Result.failure(IllegalStateException("AI returned an empty vehicle response."))
            }

            val json = JSONObject(jsonText)
            val driveRaw = json.optString("driveType", "AWD")
            val drive = if (driveRaw in listOf("FWD", "RWD", "AWD")) driveRaw else "AWD"
            val radius = json.optDouble("wheelRadius", 0.38).toFloat().coerceIn(0.2f, 1.0f)

            Result.success(
                AiVehicleProfile(
                    flX = json.optDouble("flX", -colliderW * 0.44).toFloat().coerceIn(-3f, -0.3f),
                    flZ = json.optDouble("flZ", colliderD * 0.31).toFloat().coerceIn(0.3f, 4f),
                    frX = json.optDouble("frX", colliderW * 0.44).toFloat().coerceIn(0.3f, 3f),
                    frZ = json.optDouble("frZ", colliderD * 0.31).toFloat().coerceIn(0.3f, 4f),
                    rlX = json.optDouble("rlX", -colliderW * 0.44).toFloat().coerceIn(-3f, -0.3f),
                    rlZ = json.optDouble("rlZ", -colliderD * 0.30).toFloat().coerceIn(-4f, -0.3f),
                    rrX = json.optDouble("rrX", colliderW * 0.44).toFloat().coerceIn(0.3f, 3f),
                    rrZ = json.optDouble("rrZ", -colliderD * 0.30).toFloat().coerceIn(-4f, -0.3f),
                    wheelRadius = radius,
                    wheelWidth = json.optDouble("wheelWidth", 0.28).toFloat().coerceIn(0.14f, 0.7f),
                    wheelY = json.optDouble("wheelY", radius.toDouble()).toFloat().coerceIn(0.18f, 1.0f),
                    suspensionHeight = json.optDouble("suspensionHeight", 0.24).toFloat().coerceIn(0.05f, 0.9f),
                    steeringMaxDeg = json.optDouble("steeringMaxDeg", 32.0).toFloat().coerceIn(15f, 45f),
                    maxSpeed = json.optDouble("maxSpeed", 28.0).toFloat().coerceIn(8f, 65f),
                    acceleration = json.optDouble("acceleration", 18.0).toFloat().coerceIn(4f, 40f),
                    grip = json.optDouble("grip", 0.88).toFloat().coerceIn(0.3f, 1.0f),
                    driveType = drive,
                    bodySummary = json.optString("bodySummary", "AI fitted 4 spinning/steering wheels & suspension."),
                    verifiedByAi = true
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "AI vehicle enhancement timed out", e)
            Result.failure(Exception("AI vehicle analysis timed out. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI vehicle enhancement failed", e)
            Result.failure(e)
        }
    }

    suspend fun generateMissionPlan(
        presetLabel: String,
        worldHint: String
    ): Result<GeneratedMissionPlan> {
        return try {
            val promptText = """
                You are a GTA-style open-world mission designer for FAYSAL OWGE (mobile landscape game engine).
                Design a fun, dramatic $presetLabel mission set in: $worldHint.
                Provide a crisp title, punchy startMessage, finishMessage, fair rewardPoints, timeLimitSec, and 3 escalating objective waypoint messages.
            """.trimIndent()
            val jsonText = runWithFallback(primaryMissionModel, fallbackMissionModel) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(promptText).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }
            if (jsonText.isBlank()) {
                return Result.failure(IllegalStateException("AI returned an empty mission plan."))
            }
            val json = JSONObject(jsonText)
            Result.success(
                GeneratedMissionPlan(
                    title = json.optString("title", presetLabel).take(55),
                    startMessage = json.optString("startMessage", "Mission live! Follow the glowing markers.").take(160),
                    finishMessage = json.optString("finishMessage", "Mission complete! Reward wired.").take(160),
                    rewardPoints = json.optInt("rewardPoints", 15000).coerceIn(500, 100000),
                    timeLimitSec = json.optInt("timeLimitSec", 180).coerceIn(30, 600),
                    step1Msg = json.optString("step1Msg", "Reach the entrance!").take(110),
                    step2Msg = json.optString("step2Msg", "Grab the vault loot!").take(110),
                    step3Msg = json.optString("step3Msg", "Escape to the safe zone!").take(110)
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "AI mission generation failed", e)
            Result.failure(e)
        }
    }
}

data class GeneratedMissionPlan(
    val title: String,
    val startMessage: String,
    val finishMessage: String,
    val rewardPoints: Int,
    val timeLimitSec: Int,
    val step1Msg: String,
    val step2Msg: String,
    val step3Msg: String
)
