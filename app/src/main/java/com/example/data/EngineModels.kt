package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class SkyPhase(val label: String, val bnLabel: String, val defaultHour: Float) {
    DAY("Day", "দিন", 12.0f),
    AFTERNOON("Afternoon", "বিকাল", 17.5f),
    NIGHT("Night", "রাত", 23.0f);

    companion object {
        fun fromRaw(raw: String?): SkyPhase =
            entries.firstOrNull { it.name == raw } ?: DAY
    }
}

enum class RenderQuality(val label: String, val maxShadowDetail: Float, val fogDensity: Float) {
    BALANCED("Smooth", 0.7f, 0.013f),
    HIGH("High", 1.0f, 0.010f),
    ULTRA("Ultra", 1.3f, 0.008f);

    companion object {
        fun fromRaw(raw: String?): RenderQuality =
            entries.firstOrNull { it.name == raw } ?: HIGH
    }
}

enum class ObjectCategory(val label: String) {
    SPAWN("Spawn"),
    BUILDING("Building"),
    BANK("Bank"),
    HOUSE("House"),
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
    BANK_ROBBERY(
        label = "Bank Robbery",
        defaultStartMsg = "HEIST LIVE! Crack the vault inside the bank and escape!",
        defaultFinishMsg = "HEIST COMPLETE! Cash wired to your SMR balance.",
        defaultReward = 15000,
        defaultTimeSec = 180
    ),
    RACE(
        label = "Street Race",
        defaultStartMsg = "RACE STARTED! Hit every glowing checkpoint.",
        defaultFinishMsg = "FINISH! New city record unlocked.",
        defaultReward = 2500,
        defaultTimeSec = 90
    ),
    CHECKPOINT(
        label = "Checkpoint Run",
        defaultStartMsg = "Reach all waypoints before the timer expires!",
        defaultFinishMsg = "All checkpoints cleared!",
        defaultReward = 1200,
        defaultTimeSec = 60
    ),
    DELIVERY(
        label = "VIP Delivery",
        defaultStartMsg = "Pick up the cargo and drive to the drop zone.",
        defaultFinishMsg = "Delivery complete! Reward received.",
        defaultReward = 1800,
        defaultTimeSec = 120
    ),
    TRIGGER(
        label = "Zone Trigger",
        defaultStartMsg = "Welcome to the mission zone!",
        defaultFinishMsg = "Zone objective discovered.",
        defaultReward = 500,
        defaultTimeSec = 0
    );

    companion object {
        fun fromRaw(raw: String?): MissionPreset =
            entries.firstOrNull { it.name == raw } ?: BANK_ROBBERY
    }
}

enum class CharacterAnim(val label: String) {
    IDLE("Idle"),
    RUN("Run"),
    WALK_BACK("Walk Back"),
    JUMP("Jump"),
    CROUCH("Crouch / Sit"),
    LOOK_UP("Look Up"),
    PUNCH("Punch"),
    SHOOT("Shoot"),
    CLIMB("Climb"),
    SWIM("Swim"),
    VICTORY("Victory")
}

enum class TransformTool(val label: String) {
    MOVE("Move"),
    ROTATE("Rotate"),
    SCALE("Scale")
}

enum class StartUiPreset(val label: String, val subtitle: String) {
    CHAR_360("Character 360°", "Free Fire style • Drag to rotate 360°"),
    SIMPLE("Simple Start", "Background image + START button")
    ;
    companion object {
        fun fromRaw(raw: String?): StartUiPreset =
            entries.firstOrNull { it.name == raw } ?: CHAR_360
    }
}

enum class EditorPanel {
    NONE,
    ASSETS,
    INSPECTOR,
    MISSIONS,
    CONTROLS,
    GAMEPLAY,
    START_UI,
    SOUND,
    SKY_GFX,
    EXPORT
}

enum class MobileControlSlot(val key: String, val label: String) {
    JOYSTICK("JOYSTICK", "Joystick"),
    JUMP("JUMP", "Jump / Swim"),
    CROUCH("CROUCH", "Sit / Crouch"),
    RUN("RUN", "Run / Nitro"),
    CAR("CAR", "Car / Steal"),
    LOOKUP("LOOKUP", "Look Up"),
    PUNCH("PUNCH", "Punch"),
    SHOOT("SHOOT", "Shoot"),
    PHONE("PHONE", "SMR Phone")
}

enum class SoundSlot(val key: String, val label: String, val description: String) {
    ENGINE("ENGINE", "Car Engine", "Driving motor loop"),
    BRAKE("BRAKE", "Car Brake", "Braking & tire skid"),
    CRASH("CRASH", "Car Crash", "Collision impact sound"),
    PUNCH("PUNCH", "Punch Hit", "Melee punch swoosh & hit"),
    GUNSHOT("GUNSHOT", "Gunshot", "Weapon fire sound"),
    BGM("BGM", "Background Music", "Open-world ambient loop")
}

data class HudPlacement(
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val scale: Float = 1f
)

data class HudLayout(
    val joystick: HudPlacement = HudPlacement(0f, 0f, 1.0f),
    val actions: HudPlacement = HudPlacement(0f, 0f, 1.0f),
    val phone: HudPlacement = HudPlacement(0f, 0f, 1.0f)
) {
    fun toMap(): Map<String, Any> = mapOf(
        "joyX" to joystick.offsetX.toDouble(),
        "joyY" to joystick.offsetY.toDouble(),
        "joyS" to joystick.scale.toDouble(),
        "actX" to actions.offsetX.toDouble(),
        "actY" to actions.offsetY.toDouble(),
        "actS" to actions.scale.toDouble(),
        "phX" to phone.offsetX.toDouble(),
        "phY" to phone.offsetY.toDouble(),
        "phS" to phone.scale.toDouble()
    )

    companion object {
        fun fromMap(map: Map<String, Any>?): HudLayout {
            if (map == null) return HudLayout()
            fun f(k: String, d: Float) = (map[k] as? Number)?.toFloat() ?: d
            return HudLayout(
                joystick = HudPlacement(f("joyX", 0f), f("joyY", 0f), f("joyS", 1f).coerceIn(0.6f, 1.8f)),
                actions = HudPlacement(f("actX", 0f), f("actY", 0f), f("actS", 1f).coerceIn(0.6f, 1.8f)),
                phone = HudPlacement(f("phX", 0f), f("phY", 0f), f("phS", 1f).coerceIn(0.6f, 1.5f))
            )
        }
    }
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

data class NpcWaypoint(
    val x: Float = 0f,
    val z: Float = 0f
) {
    fun toMap(): Map<String, Any> = mapOf("x" to x.toDouble(), "z" to z.toDouble())

    companion object {
        fun fromMap(raw: Any?): NpcWaypoint? {
            val map = raw as? Map<*, *> ?: return null
            val x = (map["x"] as? Number)?.toFloat() ?: return null
            val z = (map["z"] as? Number)?.toFloat() ?: return null
            return NpcWaypoint(x = x, z = z)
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
    val skyPhase: String = SkyPhase.DAY.name,
    val autoCycle: Boolean = false,
    val cycleSpeed: Double = 1.0,
    val timeOfDayHours: Double = 12.0,
    val customSkyDayUri: String? = null,
    val customSkyAfternoonUri: String? = null,
    val customSkyNightUri: String? = null,
    val customControlIcons: Map<String, String> = emptyMap(),
    val customPhoneApps: List<Map<String, Any>> = emptyList(),
    val customPhoneHtmlPath: String? = null,
    val customSounds: Map<String, String> = emptyMap(),
    val hudLayout: Map<String, Any>? = null,
    val playerCash: Long = 25000L,
    val activeHomeHouseId: String? = null,
    val exportGameName: String? = null,
    val exportPackageName: String? = null,
    val exportLogoPath: String? = null,
    val startUiEnabled: Boolean = false,
    val startUiPreset: String = StartUiPreset.CHAR_360.name,
    val startUiBgPath: String? = null,
    val maxHealth: Long = 100L,
    val policeEnabled: Boolean = true,
    val policeModelPath: String? = null,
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
    val startUiPresetEnum: StartUiPreset get() = StartUiPreset.fromRaw(startUiPreset)
    val renderQualityEnum: RenderQuality get() = RenderQuality.fromRaw(renderQuality)
    val parsedPhoneApps: List<CustomPhoneApp> get() = customPhoneApps.mapNotNull { CustomPhoneApp.fromMap(it) }
    val parsedHudLayout: HudLayout get() = HudLayout.fromMap(hudLayout)
    fun customSkyFor(phase: SkyPhase): String? = when (phase) {
        SkyPhase.DAY -> customSkyDayUri
        SkyPhase.AFTERNOON -> customSkyAfternoonUri
        SkyPhase.NIGHT -> customSkyNightUri
    }
    fun customIconFor(slot: MobileControlSlot): String? = customControlIcons[slot.key]?.takeIf { it.isNotBlank() }
    fun customSoundFor(slot: SoundSlot): String? = customSounds[slot.key]?.takeIf { it.isNotBlank() }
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
    val npcMode: Boolean = false,
    val npcWaypoints: List<Map<String, Any>> = emptyList(),
    val safeHouseEnabled: Boolean = false,
    val housePrice: Long = 10000L,
    val houseOwned: Boolean = false,
    val houseSpawnX: Double = 0.0,
    val houseSpawnY: Double = 0.0,
    val houseSpawnZ: Double = 0.0,
    val houseImagePath: String? = null,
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
    val parsedNpcWaypoints: List<NpcWaypoint> get() = npcWaypoints.mapNotNull { NpcWaypoint.fromMap(it) }
    val actsAsSafeHouse: Boolean get() = safeHouseEnabled || categoryEnum == ObjectCategory.HOUSE
}

@Keep
@IgnoreExtraProperties
data class GameMission(
    @DocumentId val id: String = "",
    val userId: String = "",
    val projectId: String = "",
    val title: String = "",
    val presetType: String = MissionPreset.BANK_ROBBERY.name,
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
    val vehicleConfirmed: Boolean = false,
    val npcMode: Boolean = false,
    val safeHouseEnabled: Boolean = false,
    val housePrice: Long = 10000L
)

object AssetCatalog {
    val presets: List<AssetPreset> = listOf(
        AssetPreset("spawn_point", "Spawn Point", ObjectCategory.SPAWN, "#00E676", 2.0f, 0.4f, 2.0f),
        AssetPreset("char_hero", "Hero Rig", ObjectCategory.CHARACTER, "#E2E8F0", 0.9f, 1.85f, 0.9f),
        AssetPreset("char_npc", "NPC Character", ObjectCategory.CHARACTER, "#F472B6", 0.9f, 1.85f, 0.9f, npcMode = true),
        AssetPreset("car_sports", "GT Coupe", ObjectCategory.VEHICLE, "#00E5FF", 2.1f, 1.3f, 4.2f, vehicleConfirmed = true),
        AssetPreset("npc_car_sedan", "NPC Car", ObjectCategory.VEHICLE, "#FBBF24", 2.1f, 1.4f, 4.3f, vehicleConfirmed = true, npcMode = true),
        AssetPreset("car_suv", "City SUV", ObjectCategory.VEHICLE, "#F59E0B", 2.3f, 1.7f, 4.6f, vehicleConfirmed = true),
        AssetPreset("bank_building", "City Bank", ObjectCategory.BANK, "#CBD5E1", 14f, 9.5f, 11f),
        AssetPreset("house_modern", "Safe House", ObjectCategory.HOUSE, "#38BDF8", 10f, 6.2f, 9f, safeHouseEnabled = true, housePrice = 15000L),
        AssetPreset("water_plane", "Water Pool", ObjectCategory.WATER, "#0EA5E9", 14f, 0.6f, 14f),
        AssetPreset("tower_glass", "Glass Tower", ObjectCategory.BUILDING, "#1E3A5F", 6f, 18f, 6f),
        AssetPreset("skyscraper_cyber", "Apex Tower", ObjectCategory.BUILDING, "#1B263B", 7f, 24f, 7f),
        AssetPreset("road_straight", "Road Tile", ObjectCategory.ROAD, "#1E293B", 10f, 0.2f, 10f),
        AssetPreset("road_cross", "Junction", ObjectCategory.ROAD, "#1E293B", 10f, 0.2f, 10f),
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

data class MapEntityDot(
    val x: Float,
    val z: Float,
    val kind: String, // BANK, HOUSE, MISSION, POLICE, NPC, VEHICLE
    val label: String
)

data class MissionWinInfo(
    val title: String,
    val reward: Int,
    val newBalance: Long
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
    val playerYawDeg: Float = 0f,
    val cameraYawDeg: Float = 0f,
    val timeOfDayHours: Float = 12.0f,
    val activeAnim: CharacterAnim = CharacterAnim.IDLE,
    val drivingVehicleName: String? = null,
    val vehicleSpeedKmh: Int = 0,
    val isSwimming: Boolean = false,
    val health: Int = 100,
    val maxHealth: Int = 100,
    val isDead: Boolean = false,
    val wantedStars: Int = 0,
    val activePoliceCount: Int = 0,
    val npcKills: Int = 0,
    val gpsTargetX: Float? = null,
    val gpsTargetZ: Float? = null,
    val gpsTargetLabel: String? = null,
    val mapEntities: List<MapEntityDot> = emptyList(),
    val activeMissionId: String? = null,
    val activeWaypointIdx: Int = 0,
    val completedMissionIds: Set<String> = emptySet(),
    val activeChunks: List<ChunkStatus> = emptyList()
)
