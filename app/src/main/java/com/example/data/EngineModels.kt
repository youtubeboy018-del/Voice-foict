package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class SkyPhase(val label: String, val bnLabel: String) {
    DAY("Day", "দিন"),
    AFTERNOON("Afternoon", "বিকাল"),
    NIGHT("Night", "রাত");

    companion object {
        fun fromRaw(raw: String?): SkyPhase =
            entries.firstOrNull { it.name == raw } ?: AFTERNOON
    }
}

enum class RenderQuality(val label: String, val maxShadowDetail: Float, val fogDensity: Float) {
    BALANCED("Smooth", 0.7f, 0.014f),
    HIGH("High", 1.0f, 0.011f),
    ULTRA("Ultra", 1.3f, 0.009f);

    companion object {
        fun fromRaw(raw: String?): RenderQuality =
            entries.firstOrNull { it.name == raw } ?: HIGH
    }
}

enum class ObjectCategory(val label: String) {
    BUILDING("Building"),
    ROAD("Road"),
    WATER("Water"),
    VEHICLE("Vehicle"),
    CHARACTER("Character"),
    RAMP("Ramp"),
    TREE("Nature"),
    PROP("Prop");

    companion object {
        fun fromRaw(raw: String?): ObjectCategory =
            entries.firstOrNull { it.name == raw } ?: PROP
    }
}

enum class MissionPreset(
    val label: String,
    val defaultStartMsg: String,
    val defaultFinishMsg: String,
    val defaultReward: Int,
    val defaultTimeSec: Int
) {
    RACE(
        label = "Street Race",
        defaultStartMsg = "RACE STARTED! Hit every glowing checkpoint.",
        defaultFinishMsg = "FINISH! New city record unlocked.",
        defaultReward = 1500,
        defaultTimeSec = 90
    ),
    CHECKPOINT(
        label = "Checkpoint Run",
        defaultStartMsg = "Reach all waypoints before the timer expires!",
        defaultFinishMsg = "All checkpoints cleared!",
        defaultReward = 900,
        defaultTimeSec = 60
    ),
    DELIVERY(
        label = "VIP Delivery",
        defaultStartMsg = "Pick up the cargo and drive to the drop zone.",
        defaultFinishMsg = "Delivery complete! Reward received.",
        defaultReward = 1200,
        defaultTimeSec = 120
    ),
    TRIGGER(
        label = "Zone Trigger",
        defaultStartMsg = "Welcome to the Neon District!",
        defaultFinishMsg = "Zone objective discovered.",
        defaultReward = 400,
        defaultTimeSec = 0
    );

    companion object {
        fun fromRaw(raw: String?): MissionPreset =
            entries.firstOrNull { it.name == raw } ?: RACE
    }
}

enum class CharacterAnim(val label: String) {
    IDLE("Idle"),
    RUN("Run"),
    WALK_BACK("Walk Back"),
    JUMP("Jump"),
    CROUCH("Crouch / Sit"),
    LOOK_UP("Look Up"),
    CLIMB("Climb"),
    SWIM("Swim"),
    VICTORY("Victory")
}

enum class TransformTool(val label: String) {
    MOVE("Move"),
    ROTATE("Rotate"),
    SCALE("Scale")
}

enum class EditorPanel {
    NONE,
    ASSETS,
    INSPECTOR,
    MISSIONS,
    CONTROLS,
    SKY_GFX
}

enum class MobileControlSlot(val key: String, val label: String) {
    JOYSTICK("JOYSTICK", "Joystick"),
    JUMP("JUMP", "Jump"),
    CROUCH("CROUCH", "Sit / Crouch"),
    RUN("RUN", "Run / Nitro"),
    CAR("CAR", "Car / Exit"),
    LOOKUP("LOOKUP", "Look Up"),
    PHONE("PHONE", "SMR Phone")
}

data class CustomPhoneApp(
    val id: String = "",
    val title: String = "",
    val message: String = "",
    val colorHex: String = "#00E5FF"
) {
    fun toMap(): Map<String, Any> = mapOf(
        "id" to id.take(40),
        "title" to title.take(24),
        "message" to message.take(160),
        "colorHex" to colorHex.take(9)
    )

    companion object {
        fun fromMap(raw: Any?): CustomPhoneApp? {
            val map = raw as? Map<*, *> ?: return null
            val title = (map["title"] as? String)?.trim().orEmpty()
            if (title.isEmpty()) return null
            return CustomPhoneApp(
                id = (map["id"] as? String).orEmpty().ifBlank { title.lowercase() },
                title = title,
                message = (map["message"] as? String).orEmpty(),
                colorHex = (map["colorHex"] as? String).orEmpty().ifBlank { "#00E5FF" }
            )
        }
    }
}

data class AiRigProfile(
    val headY: Float = 1.62f,
    val shoulderY: Float = 1.32f,
    val elbowY: Float = 1.02f,
    val hipY: Float = 0.88f,
    val kneeY: Float = 0.46f,
    val ankleY: Float = 0.08f,
    val shoulderWidth: Float = 0.56f,
    val hipWidth: Float = 0.34f,
    val armLength: Float = 0.58f,
    val spineTilt: Float = 0f,
    val strideScale: Float = 1.0f,
    val confidence: Float = 0.92f,
    val rigSummary: String = "Humanoid skeleton fitted",
    val verifiedByAi: Boolean = false
) {
    fun toMap(): Map<String, Any> = mapOf(
        "headY" to headY.toDouble(),
        "shoulderY" to shoulderY.toDouble(),
        "elbowY" to elbowY.toDouble(),
        "hipY" to hipY.toDouble(),
        "kneeY" to kneeY.toDouble(),
        "ankleY" to ankleY.toDouble(),
        "shoulderWidth" to shoulderWidth.toDouble(),
        "hipWidth" to hipWidth.toDouble(),
        "armLength" to armLength.toDouble(),
        "spineTilt" to spineTilt.toDouble(),
        "strideScale" to strideScale.toDouble(),
        "confidence" to confidence.toDouble(),
        "rigSummary" to rigSummary.take(160),
        "verifiedByAi" to verifiedByAi
    )

    companion object {
        fun fromMap(map: Map<String, Any>?): AiRigProfile {
            if (map == null) return AiRigProfile()
            fun f(key: String, def: Float): Float = (map[key] as? Number)?.toFloat() ?: def
            return AiRigProfile(
                headY = f("headY", 1.62f).coerceIn(1.2f, 2.4f),
                shoulderY = f("shoulderY", 1.32f).coerceIn(0.9f, 2.0f),
                elbowY = f("elbowY", 1.02f).coerceIn(0.6f, 1.7f),
                hipY = f("hipY", 0.88f).coerceIn(0.4f, 1.4f),
                kneeY = f("kneeY", 0.46f).coerceIn(0.2f, 1.0f),
                ankleY = f("ankleY", 0.08f).coerceIn(0.02f, 0.3f),
                shoulderWidth = f("shoulderWidth", 0.56f).coerceIn(0.25f, 1.2f),
                hipWidth = f("hipWidth", 0.34f).coerceIn(0.18f, 0.9f),
                armLength = f("armLength", 0.58f).coerceIn(0.25f, 1.2f),
                spineTilt = f("spineTilt", 0f).coerceIn(-0.35f, 0.35f),
                strideScale = f("strideScale", 1.0f).coerceIn(0.5f, 1.6f),
                confidence = f("confidence", 0.92f).coerceIn(0f, 1f),
                rigSummary = (map["rigSummary"] as? String).orEmpty().ifBlank { "Humanoid skeleton fitted" },
                verifiedByAi = (map["verifiedByAi"] as? Boolean) ?: false
            )
        }
    }
}

data class AiVehicleProfile(
    val flX: Float = -0.92f,
    val flZ: Float = 1.32f,
    val frX: Float = 0.92f,
    val frZ: Float = 1.32f,
    val rlX: Float = -0.92f,
    val rlZ: Float = -1.28f,
    val rrX: Float = 0.92f,
    val rrZ: Float = -1.28f,
    val wheelRadius: Float = 0.38f,
    val wheelWidth: Float = 0.28f,
    val wheelY: Float = 0.38f,
    val suspensionHeight: Float = 0.24f,
    val steeringMaxDeg: Float = 32f,
    val maxSpeed: Float = 26f,
    val acceleration: Float = 16f,
    val grip: Float = 0.88f,
    val driveType: String = "AWD",
    val bodySummary: String = "4-wheel chassis configured",
    val verifiedByAi: Boolean = false
) {
    fun toMap(): Map<String, Any> = mapOf(
        "flX" to flX.toDouble(),
        "flZ" to flZ.toDouble(),
        "frX" to frX.toDouble(),
        "frZ" to frZ.toDouble(),
        "rlX" to rlX.toDouble(),
        "rlZ" to rlZ.toDouble(),
        "rrX" to rrX.toDouble(),
        "rrZ" to rrZ.toDouble(),
        "wheelRadius" to wheelRadius.toDouble(),
        "wheelWidth" to wheelWidth.toDouble(),
        "wheelY" to wheelY.toDouble(),
        "suspensionHeight" to suspensionHeight.toDouble(),
        "steeringMaxDeg" to steeringMaxDeg.toDouble(),
        "maxSpeed" to maxSpeed.toDouble(),
        "acceleration" to acceleration.toDouble(),
        "grip" to grip.toDouble(),
        "driveType" to driveType,
        "bodySummary" to bodySummary.take(160),
        "verifiedByAi" to verifiedByAi
    )

    companion object {
        fun fromMap(map: Map<String, Any>?): AiVehicleProfile {
            if (map == null) return AiVehicleProfile()
            fun f(key: String, def: Float): Float = (map[key] as? Number)?.toFloat() ?: def
            val drive = (map["driveType"] as? String)?.takeIf { it in listOf("FWD", "RWD", "AWD") } ?: "AWD"
            return AiVehicleProfile(
                flX = f("flX", -0.92f).coerceIn(-3f, 0f),
                flZ = f("flZ", 1.32f).coerceIn(0.2f, 4f),
                frX = f("frX", 0.92f).coerceIn(0f, 3f),
                frZ = f("frZ", 1.32f).coerceIn(0.2f, 4f),
                rlX = f("rlX", -0.92f).coerceIn(-3f, 0f),
                rlZ = f("rlZ", -1.28f).coerceIn(-4f, -0.2f),
                rrX = f("rrX", 0.92f).coerceIn(0f, 3f),
                rrZ = f("rrZ", -1.28f).coerceIn(-4f, -0.2f),
                wheelRadius = f("wheelRadius", 0.38f).coerceIn(0.2f, 1.0f),
                wheelWidth = f("wheelWidth", 0.28f).coerceIn(0.14f, 0.7f),
                wheelY = f("wheelY", 0.38f).coerceIn(0.18f, 1.0f),
                suspensionHeight = f("suspensionHeight", 0.24f).coerceIn(0.05f, 0.9f),
                steeringMaxDeg = f("steeringMaxDeg", 32f).coerceIn(15f, 45f),
                maxSpeed = f("maxSpeed", 26f).coerceIn(8f, 65f),
                acceleration = f("acceleration", 16f).coerceIn(4f, 40f),
                grip = f("grip", 0.88f).coerceIn(0.3f, 1.0f),
                driveType = drive,
                bodySummary = (map["bodySummary"] as? String).orEmpty().ifBlank { "4-wheel chassis configured" },
                verifiedByAi = (map["verifiedByAi"] as? Boolean) ?: false
            )
        }
    }
}

data class MissionWaypoint(
    val x: Float = 0f,
    val z: Float = 0f,
    val message: String = "",
    val radius: Float = 4.2f
) {
    fun toMap(): Map<String, Any> = mapOf(
        "x" to x.toDouble(),
        "z" to z.toDouble(),
        "message" to message.take(120),
        "radius" to radius.toDouble()
    )

    companion object {
        fun fromMap(raw: Any?): MissionWaypoint? {
            val map = raw as? Map<*, *> ?: return null
            val x = (map["x"] as? Number)?.toFloat() ?: return null
            val z = (map["z"] as? Number)?.toFloat() ?: return null
            val msg = (map["message"] as? String).orEmpty()
            val radius = (map["radius"] as? Number)?.toFloat() ?: 4.2f
            return MissionWaypoint(x = x, z = z, message = msg, radius = radius.coerceIn(1.5f, 15f))
        }
    }
}

@Keep
@IgnoreExtraProperties
data class GameProject(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val description: String = "",
    val skyPhase: String = SkyPhase.AFTERNOON.name,
    val autoCycle: Boolean = false,
    val cycleSpeed: Double = 1.0,
    val customSkyDayUri: String? = null,
    val customSkyAfternoonUri: String? = null,
    val customSkyNightUri: String? = null,
    val customControlIcons: Map<String, String> = emptyMap(),
    val customPhoneApps: List<Map<String, Any>> = emptyList(),
    val renderQuality: String = RenderQuality.HIGH.name,
    val chunkLoadRadius: Long = 2L,
    val showColliders: Boolean = false,
    val showCullingMap: Boolean = true,
    val objectCount: Long = 0L,
    val missionCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val skyPhaseEnum: SkyPhase get() = SkyPhase.fromRaw(skyPhase)
    val renderQualityEnum: RenderQuality get() = RenderQuality.fromRaw(renderQuality)
    val parsedPhoneApps: List<CustomPhoneApp> get() = customPhoneApps.mapNotNull { CustomPhoneApp.fromMap(it) }
    fun customSkyFor(phase: SkyPhase): String? = when (phase) {
        SkyPhase.DAY -> customSkyDayUri
        SkyPhase.AFTERNOON -> customSkyAfternoonUri
        SkyPhase.NIGHT -> customSkyNightUri
    }
    fun customIconFor(slot: MobileControlSlot): String? = customControlIcons[slot.key]?.takeIf { it.isNotBlank() }
}

@Keep
@IgnoreExtraProperties
data class SceneObject(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val name: String = "",
    val category: String = ObjectCategory.BUILDING.name,
    val meshPreset: String = "tower_glass",
    val customObjPath: String? = null,
    val posX: Double = 0.0,
    val posY: Double = 0.0,
    val posZ: Double = 0.0,
    val rotY: Double = 0.0,
    val scale: Double = 1.0,
    val colorHex: String = "#38BDF8",
    val colliderEnabled: Boolean = true,
    val colliderW: Double = 4.0,
    val colliderH: Double = 6.0,
    val colliderD: Double = 4.0,
    val vehicleConfirmed: Boolean = false,
    val waterVolume: Boolean = false,
    val aiRigReady: Boolean = false,
    val aiCarReady: Boolean = false,
    val aiRigConfig: Map<String, Any>? = null,
    val aiVehicleConfig: Map<String, Any>? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val categoryEnum: ObjectCategory get() = ObjectCategory.fromRaw(category)
    val rigProfile: AiRigProfile get() = AiRigProfile.fromMap(aiRigConfig)
    val vehicleProfile: AiVehicleProfile get() = AiVehicleProfile.fromMap(aiVehicleConfig)
    val actsAsWater: Boolean get() = waterVolume || categoryEnum == ObjectCategory.WATER
}

@Keep
@IgnoreExtraProperties
data class GameMission(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val title: String = "",
    val presetType: String = MissionPreset.RACE.name,
    val startX: Double = 0.0,
    val startZ: Double = 12.0,
    val startMessage: String = "",
    val finishMessage: String = "",
    val waypoints: List<Map<String, Any>> = emptyList(),
    val rewardPoints: Long = 1000L,
    val timeLimitSec: Long = 90L,
    val autoTrigger: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val presetEnum: MissionPreset get() = MissionPreset.fromRaw(presetType)
    val parsedWaypoints: List<MissionWaypoint> get() = waypoints.mapNotNull { MissionWaypoint.fromMap(it) }
}

data class AssetPreset(
    val id: String,
    val name: String,
    val category: ObjectCategory,
    val colorHex: String,
    val colliderW: Float,
    val colliderH: Float,
    val colliderD: Float,
    val defaultScale: Float = 1f,
    val vehicleConfirmed: Boolean = false
)

object AssetCatalog {
    val presets: List<AssetPreset> = listOf(
        AssetPreset("tower_glass", "Glass Tower", ObjectCategory.BUILDING, "#1E3A5F", 6f, 18f, 6f),
        AssetPreset("skyscraper_cyber", "Apex Tower", ObjectCategory.BUILDING, "#1B263B", 7f, 24f, 7f),
        AssetPreset("apartment_block", "City Block", ObjectCategory.BUILDING, "#334155", 8f, 10f, 6f),
        AssetPreset("gas_station", "Fuel Plaza", ObjectCategory.BUILDING, "#475569", 10f, 4.5f, 7f),
        AssetPreset("road_straight", "Road Tile", ObjectCategory.ROAD, "#1E293B", 10f, 0.2f, 10f),
        AssetPreset("road_cross", "Junction", ObjectCategory.ROAD, "#1E293B", 10f, 0.2f, 10f),
        AssetPreset("water_plane", "Water Pool", ObjectCategory.WATER, "#0EA5E9", 14f, 0.6f, 14f),
        AssetPreset("car_sports", "GT Coupe", ObjectCategory.VEHICLE, "#00E5FF", 2.1f, 1.3f, 4.2f, vehicleConfirmed = true),
        AssetPreset("car_suv", "City SUV", ObjectCategory.VEHICLE, "#F59E0B", 2.3f, 1.7f, 4.6f, vehicleConfirmed = true),
        AssetPreset("char_hero", "Hero Rig", ObjectCategory.CHARACTER, "#E2E8F0", 0.9f, 1.85f, 0.9f),
        AssetPreset("char_tactical", "Runner Rig", ObjectCategory.CHARACTER, "#A855F7", 0.9f, 1.85f, 0.9f),
        AssetPreset("ramp_stunt", "Stunt Ramp", ObjectCategory.RAMP, "#FFB300", 5f, 2.2f, 7f),
        AssetPreset("tree_palm", "Palm Tree", ObjectCategory.TREE, "#10B981", 1.8f, 5.5f, 1.8f),
        AssetPreset("tree_pine", "Pine Tree", ObjectCategory.TREE, "#059669", 2.0f, 6.0f, 2.0f),
        AssetPreset("lamp_street", "Street Lamp", ObjectCategory.PROP, "#CBD5E1", 0.6f, 5.5f, 0.6f),
        AssetPreset("barrier_neon", "Barrier", ObjectCategory.PROP, "#EF4444", 3.6f, 1.1f, 0.8f)
    )
}

data class ChunkStatus(
    val cx: Int,
    val cz: Int,
    val loaded: Boolean,
    val visibleInFrustum: Boolean,
    val objectCount: Int
)

data class EngineTelemetry(
    val fps: Int = 60,
    val loadedChunks: Int = 0,
    val totalChunks: Int = 25,
    val culledChunks: Int = 0,
    val renderedObjects: Int = 0,
    val totalTriangles: Int = 0,
    val playerX: Float = 0f,
    val playerY: Float = 0f,
    val playerZ: Float = 0f,
    val cameraYawDeg: Float = 0f,
    val activeAnim: CharacterAnim = CharacterAnim.IDLE,
    val drivingVehicleName: String? = null,
    val vehicleSpeedKmh: Int = 0,
    val isSwimming: Boolean = false,
    val activeMissionId: String? = null,
    val activeWaypointIdx: Int = 0,
    val completedMissionIds: Set<String> = emptySet(),
    val activeChunks: List<ChunkStatus> = emptyList()
)
