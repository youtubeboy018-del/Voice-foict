package com.example.ui.editor

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.EngineAiService
import com.example.data.AiRigProfile
import com.example.data.AiVehicleProfile
import com.example.data.AssetPreset
import com.example.data.CharacterAnim
import com.example.data.CustomPhoneApp
import com.example.data.EditorPanel
import com.example.data.EngineRepository
import com.example.data.EngineTelemetry
import com.example.data.GameMission
import com.example.data.GameProject
import com.example.data.HudLayout
import com.example.data.MissionPreset
import com.example.data.MissionWaypoint
import com.example.data.MobileControlSlot
import com.example.data.NpcWaypoint
import com.example.data.ObjectCategory
import com.example.data.SceneObject
import com.example.data.SkyPhase
import com.example.data.SoundSlot
import com.example.engine.ObjMeshParser
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface EditorSceneState {
    data object Loading : EditorSceneState
    data class Ready(
        val project: GameProject,
        val objects: List<SceneObject>,
        val missions: List<GameMission>
    ) : EditorSceneState
    data class Error(val message: String) : EditorSceneState
}

data class AiFeedbackDialog(
    val title: String,
    val badge: String,
    val summary: String,
    val metrics: List<Pair<String, String>>,
    val isError: Boolean = false
)

class EngineViewModel(
    private val repository: EngineRepository,
    private val aiService: EngineAiService,
    private val currentUserId: String,
    val projectId: String
) : ViewModel() {

    val sceneState: StateFlow<EditorSceneState> = combine(
        repository.observeProject(currentUserId, projectId),
        repository.observeObjects(currentUserId, projectId),
        repository.observeMissions(currentUserId, projectId)
    ) { project, objects, missions ->
        if (project == null) {
            EditorSceneState.Error("Project not found or deleted.")
        } else {
            EditorSceneState.Ready(project, objects, missions)
        }
    }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            val root = fsError ?: error
            Log.w("EngineVM", "Error observing scene", root)
            emit(EditorSceneState.Error(root.message ?: "Failed to sync scene."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = EditorSceneState.Loading
        )

    private val _selectedObjectId = MutableStateFlow<String?>(null)
    val selectedObjectId: StateFlow<String?> = _selectedObjectId.asStateFlow()

    private val _activePanel = MutableStateFlow(EditorPanel.NONE)
    val activePanel: StateFlow<EditorPanel> = _activePanel.asStateFlow()

    private val _isPlaytest = MutableStateFlow(false)
    val isPlaytest: StateFlow<Boolean> = _isPlaytest.asStateFlow()

    // Skeleton bones overlay defaults to OFF so viewport stays clean and user-friendly!
    private val _showRigOverlay = MutableStateFlow(false)
    val showRigOverlay: StateFlow<Boolean> = _showRigOverlay.asStateFlow()

    private val _previewAnim = MutableStateFlow(CharacterAnim.IDLE)
    val previewAnim: StateFlow<CharacterAnim> = _previewAnim.asStateFlow()

    private val _telemetry = MutableStateFlow(EngineTelemetry())
    val telemetry: StateFlow<EngineTelemetry> = _telemetry.asStateFlow()

    private val _isAiBusy = MutableStateFlow(false)
    val isAiBusy: StateFlow<Boolean> = _isAiBusy.asStateFlow()

    private val _aiDialog = MutableStateFlow<AiFeedbackDialog?>(null)
    val aiDialog: StateFlow<AiFeedbackDialog?> = _aiDialog.asStateFlow()

    private val _carConfirmCandidate = MutableStateFlow<SceneObject?>(null)
    val carConfirmCandidate: StateFlow<SceneObject?> = _carConfirmCandidate.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    private val _missionBanner = MutableStateFlow<Pair<String, Boolean>?>(null)
    val missionBanner: StateFlow<Pair<String, Boolean>?> = _missionBanner.asStateFlow()

    private val _showHudEditor = MutableStateFlow(false)
    val showHudEditor: StateFlow<Boolean> = _showHudEditor.asStateFlow()

    fun setShowHudEditor(enabled: Boolean) {
        _showHudEditor.value = enabled
    }

    fun selectObject(objectId: String?) {
        _selectedObjectId.value = objectId
        if (objectId != null && _activePanel.value == EditorPanel.NONE) {
            _activePanel.value = EditorPanel.INSPECTOR
        }
    }

    fun promptIsThisACar(obj: SceneObject) {
        _carConfirmCandidate.value = obj
    }

    fun dismissCarPrompt() {
        _carConfirmCandidate.value = null
    }

    fun confirmIsCar(obj: SceneObject) {
        _carConfirmCandidate.value = null
        viewModelScope.launch {
            repository.updateSceneObject(
                projectId, obj.id,
                mapOf("vehicleConfirmed" to true, "category" to ObjectCategory.VEHICLE.name)
            ).onSuccess {
                _toastMessage.value = "Vehicle confirmed! Tap AI Button on the right to tune wheels."
            }.onFailure {
                _toastMessage.value = it.localizedMessage ?: "Could not mark object as vehicle."
            }
        }
    }

    fun setPanel(panel: EditorPanel) {
        _activePanel.value = if (_activePanel.value == panel) EditorPanel.NONE else panel
    }

    fun setPlaytest(enabled: Boolean) {
        _isPlaytest.value = enabled
        if (enabled) {
            _activePanel.value = EditorPanel.NONE
            _selectedObjectId.value = null
            _showRigOverlay.value = false
        } else {
            _showHudEditor.value = false
        }
    }

    fun toggleRigOverlay() {
        _showRigOverlay.value = !_showRigOverlay.value
    }

    fun setPreviewAnim(anim: CharacterAnim) {
        _previewAnim.value = anim
    }

    fun updateTelemetry(t: EngineTelemetry) {
        _telemetry.value = t
    }

    fun showMissionBanner(text: String, completed: Boolean) {
        _missionBanner.value = text to completed
    }

    fun clearMissionBanner() {
        _missionBanner.value = null
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun showToast(msg: String) {
        _toastMessage.value = msg
    }

    fun dismissAiDialog() {
        _aiDialog.value = null
    }

    fun addMissionCashReward(amount: Int) {
        val ready = sceneState.value as? EditorSceneState.Ready ?: return
        val nextCash = (ready.project.playerCash + amount).coerceIn(0L, 1_000_000_000L)
        viewModelScope.launch {
            repository.updateProjectSettings(projectId, mapOf("playerCash" to nextCash))
        }
    }

    fun spawnPreset(preset: AssetPreset, x: Float, z: Float) {
        viewModelScope.launch {
            repository.addSceneObject(
                projectId = projectId,
                name = preset.name,
                category = preset.category,
                meshPreset = preset.id,
                posX = x,
                posY = 0f,
                posZ = z,
                rotY = 0f,
                scale = preset.defaultScale,
                colorHex = preset.colorHex,
                colliderW = preset.colliderW,
                colliderH = preset.colliderH,
                colliderD = preset.colliderD,
                vehicleConfirmed = preset.vehicleConfirmed,
                waterVolume = (preset.category == ObjectCategory.WATER),
                npcMode = preset.npcMode,
                safeHouseEnabled = preset.safeHouseEnabled,
                housePrice = preset.housePrice,
                houseSpawnX = x,
                houseSpawnY = 0f,
                houseSpawnZ = z,
                aiRigConfig = if (preset.category == ObjectCategory.CHARACTER) AiRigProfile() else null,
                aiVehicleConfig = if (preset.vehicleConfirmed) AiVehicleProfile() else null
            ).onSuccess { newId ->
                _selectedObjectId.value = newId
                _toastMessage.value = when {
                    preset.category == ObjectCategory.SPAWN -> "Spawn Point placed! Visible in Editor only."
                    preset.npcMode && preset.category == ObjectCategory.VEHICLE -> "NPC Car added! Add waypoints in Inspect tab."
                    preset.npcMode -> "NPC Character added! Add patrol waypoints in Inspect tab."
                    preset.category == ObjectCategory.BANK -> "City Bank placed! Add a Bank Robbery mission."
                    preset.category == ObjectCategory.HOUSE -> "Safe House added! Set photo & price in Inspect tab."
                    preset.category == ObjectCategory.WATER -> "Water Pool added! Enter in Play mode to swim."
                    preset.category == ObjectCategory.VEHICLE -> "${preset.name} added! Tap AI Button to tune wheels."
                    else -> "${preset.name} added."
                }
            }.onFailure {
                _toastMessage.value = it.localizedMessage ?: "Failed to add object."
            }
        }
    }

    /** Adds a complete Bank Robbery mission + spawns a 3D City Bank right where the camera is pointing! */
    fun addBankRobberyPreset(x: Float, z: Float) {
        viewModelScope.launch {
            val bankRes = repository.addSceneObject(
                projectId = projectId,
                name = "City Reserve Bank",
                category = ObjectCategory.BANK,
                meshPreset = "bank_building",
                posX = x,
                posY = 0f,
                posZ = z,
                colorHex = "#CBD5E1",
                colliderW = 14f,
                colliderH = 9.5f,
                colliderD = 11f
            )
            bankRes.onSuccess { bankId ->
                _selectedObjectId.value = bankId
                repository.saveMission(
                    projectId = projectId,
                    missionId = null,
                    title = "City Bank Heist",
                    presetType = MissionPreset.BANK_ROBBERY,
                    startX = x,
                    startZ = z + 4f,
                    startMessage = "HEIST LIVE! Enter the bank, crack the steel vault, and escape!",
                    finishMessage = "BANK ROBBERY COMPLETE! +$15,000 wired to SMR Mobile.",
                    waypoints = listOf(
                        MissionWaypoint(x, z - 2.5f, "Cracking the gold vault!", 4.0f),
                        MissionWaypoint(x + 2.2f, z - 2.5f, "Gold grabbed! Run to the exit!", 4.0f),
                        MissionWaypoint(x, z + 18f, "Escape zone reached!", 5.5f)
                    ),
                    rewardPoints = 15000,
                    timeLimitSec = 180,
                    autoTrigger = true
                ).onSuccess {
                    _toastMessage.value = "3D Bank & Bank Robbery mission placed! Move anywhere on map."
                }
            }.onFailure {
                _toastMessage.value = it.localizedMessage ?: "Could not spawn Bank Robbery preset."
            }
        }
    }

    fun generateAiMission(preset: MissionPreset, x: Float, z: Float) {
        if (_isAiBusy.value) return
        viewModelScope.launch {
            _isAiBusy.value = true
            val res = aiService.generateMissionPlan(preset.label, "Open-world mobile city map at ($x, $z)")
            _isAiBusy.value = false
            res.onSuccess { plan ->
                repository.saveMission(
                    projectId = projectId,
                    missionId = null,
                    title = plan.title,
                    presetType = preset,
                    startX = x,
                    startZ = z + 4f,
                    startMessage = plan.startMessage,
                    finishMessage = plan.finishMessage,
                    waypoints = listOf(
                        MissionWaypoint(x, z - 3f, plan.step1Msg, 4.2f),
                        MissionWaypoint(x + 10f, z + 8f, plan.step2Msg, 4.5f),
                        MissionWaypoint(x, z + 20f, plan.step3Msg, 5.2f)
                    ),
                    rewardPoints = plan.rewardPoints,
                    timeLimitSec = plan.timeLimitSec,
                    autoTrigger = true
                ).onSuccess {
                    _toastMessage.value = "AI created mission \"${plan.title}\"!"
                }
            }.onFailure { err ->
                _toastMessage.value = err.localizedMessage ?: "AI mission generation failed."
            }
        }
    }

    fun importCustom3DModel(
        context: Context,
        uri: Uri,
        importAsCategory: ObjectCategory,
        spawnX: Float,
        spawnZ: Float
    ) {
        viewModelScope.launch {
            _toastMessage.value = "Importing 3D model..."
            val result = withContext(Dispatchers.IO) {
                ObjMeshParser.importModelFile(context, uri)
            }
            result.onSuccess { (displayName, parsedMesh) ->
                val cleanTitle = displayName.substringBeforeLast('.').take(40).ifBlank { "Custom 3D" }
                val w = parsedMesh?.width?.coerceIn(0.6f, 24f) ?: 4.0f
                val h = parsedMesh?.height?.coerceIn(0.6f, 28f) ?: 3.2f
                val d = parsedMesh?.depth?.coerceIn(0.6f, 24f) ?: 4.0f

                repository.addSceneObject(
                    projectId = projectId,
                    name = cleanTitle,
                    category = importAsCategory,
                    meshPreset = when (importAsCategory) {
                        ObjectCategory.CHARACTER -> "char_hero"
                        ObjectCategory.VEHICLE -> "car_sports"
                        ObjectCategory.HOUSE -> "house_modern"
                        ObjectCategory.BANK -> "bank_building"
                        else -> "custom_prop"
                    },
                    customObjPath = parsedMesh?.localFilePath,
                    posX = spawnX,
                    posZ = spawnZ,
                    colorHex = if (importAsCategory == ObjectCategory.VEHICLE) "#00E5FF" else "#CBD5E1",
                    colliderW = w,
                    colliderH = h,
                    colliderD = d,
                    vehicleConfirmed = false,
                    waterVolume = (importAsCategory == ObjectCategory.WATER),
                    safeHouseEnabled = (importAsCategory == ObjectCategory.HOUSE),
                    houseSpawnX = spawnX,
                    houseSpawnY = 0f,
                    houseSpawnZ = spawnZ,
                    aiRigConfig = if (importAsCategory == ObjectCategory.CHARACTER) AiRigProfile() else null
                ).onSuccess { newId ->
                    _selectedObjectId.value = newId
                    _activePanel.value = EditorPanel.INSPECTOR
                    if (importAsCategory == ObjectCategory.CHARACTER) {
                        _toastMessage.value = "$cleanTitle auto-rigged! Tap AI Feature on the right to refine."
                    } else if (importAsCategory == ObjectCategory.PROP || importAsCategory == ObjectCategory.VEHICLE) {
                        _carConfirmCandidate.value = SceneObject(
                            id = newId, name = cleanTitle, category = importAsCategory.name,
                            colliderW = w.toDouble(), colliderH = h.toDouble(), colliderD = d.toDouble()
                        )
                    } else {
                        _toastMessage.value = "$cleanTitle imported!"
                    }
                }
            }.onFailure {
                _toastMessage.value = it.localizedMessage ?: "Failed to import 3D file."
            }
        }
    }

    fun nudgeSelected(dx: Float, dy: Float, dz: Float, dRot: Float, dScale: Float) {
        val ready = sceneState.value as? EditorSceneState.Ready ?: return
        val obj = ready.objects.firstOrNull { it.id == _selectedObjectId.value } ?: return
        val nextScale = (obj.scale + dScale).coerceIn(0.001, 100000.0)
        viewModelScope.launch {
            repository.updateSceneObject(
                projectId, obj.id,
                mapOf(
                    "posX" to (obj.posX + dx).coerceIn(-100000.0, 100000.0),
                    "posY" to (obj.posY + dy).coerceIn(-10000.0, 100000.0),
                    "posZ" to (obj.posZ + dz).coerceIn(-100000.0, 100000.0),
                    "rotY" to (((obj.rotY + dRot) + 360.0) % 360.0),
                    "scale" to nextScale
                )
            )
        }
    }

    fun setObjectScale(obj: SceneObject, newScale: Double) {
        if (!newScale.isFinite() || newScale <= 0.0) return
        val safeScale = newScale.coerceIn(0.001, 100000.0)
        viewModelScope.launch {
            repository.updateSceneObject(projectId, obj.id, mapOf("scale" to safeScale))
        }
    }

    fun renameObject(obj: SceneObject, newName: String) {
        val clean = newName.trim().take(60)
        if (clean.isEmpty()) return
        viewModelScope.launch {
            repository.updateSceneObject(projectId, obj.id, mapOf("name" to clean))
        }
    }

    fun setObjectWaterVolume(obj: SceneObject, enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSceneObject(projectId, obj.id, mapOf("waterVolume" to enabled, "colliderEnabled" to !enabled))
        }
    }

    fun setNpcMode(obj: SceneObject, enabled: Boolean) {
        viewModelScope.launch {
            repository.updateSceneObject(projectId, obj.id, mapOf("npcMode" to enabled))
        }
    }

    fun addNpcWaypoint(obj: SceneObject, x: Float, z: Float) {
        val current = obj.parsedNpcWaypoints
        if (current.size >= 24) {
            _toastMessage.value = "Max 24 waypoints per NPC."
            return
        }
        val next = current + NpcWaypoint(x, z)
        viewModelScope.launch {
            repository.updateSceneObject(projectId, obj.id, mapOf("npcMode" to true, "npcWaypoints" to next.map { it.toMap() }))
                .onSuccess { _toastMessage.value = "NPC waypoint #${next.size} added!" }
        }
    }

    fun clearNpcWaypoints(obj: SceneObject) {
        viewModelScope.launch {
            repository.updateSceneObject(projectId, obj.id, mapOf("npcWaypoints" to emptyList<Map<String, Any>>()))
        }
    }

    fun updateSafeHouse(
        obj: SceneObject,
        enabled: Boolean,
        price: Long,
        spawnX: Float,
        spawnY: Float,
        spawnZ: Float
    ) {
        viewModelScope.launch {
            repository.updateSceneObject(
                projectId, obj.id,
                mapOf(
                    "safeHouseEnabled" to enabled,
                    "housePrice" to price.coerceIn(0L, 100_000_000L),
                    "houseSpawnX" to spawnX.toDouble(),
                    "houseSpawnY" to spawnY.toDouble(),
                    "houseSpawnZ" to spawnZ.toDouble()
                )
            ).onSuccess {
                _toastMessage.value = if (enabled) "Added \"${obj.name}\" to Safe Houses!" else "Safe House disabled."
            }
        }
    }

    fun uploadHouseImage(context: Context, uri: Uri, obj: SceneObject) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) { ObjMeshParser.copyHouseImageToInternal(context, uri) }
            res.onSuccess { path ->
                repository.updateSceneObject(projectId, obj.id, mapOf("houseImagePath" to path, "safeHouseEnabled" to true))
                    .onSuccess { _toastMessage.value = "Safe House photo updated!" }
            }
        }
    }

    fun buyOrSelectSafeHouse(house: SceneObject, onTeleport: (Float, Float, Float, Float) -> Unit) {
        val ready = sceneState.value as? EditorSceneState.Ready ?: return
        if (house.houseOwned) {
            viewModelScope.launch {
                repository.updateProjectSettings(projectId, mapOf("activeHomeHouseId" to house.id))
            }
            onTeleport(house.houseSpawnX.toFloat(), house.houseSpawnY.toFloat(), house.houseSpawnZ.toFloat(), house.rotY.toFloat())
            showMissionBanner("Home Spawn: ${house.name}", true)
            return
        }
        val cash = ready.project.playerCash
        if (cash < house.housePrice) {
            showMissionBanner("Need $${house.housePrice} (Balance: $${cash})", false)
            return
        }
        viewModelScope.launch {
            repository.updateSceneObject(projectId, house.id, mapOf("houseOwned" to true))
            repository.updateProjectSettings(
                projectId,
                mapOf("playerCash" to (cash - house.housePrice), "activeHomeHouseId" to house.id)
            )
            onTeleport(house.houseSpawnX.toFloat(), house.houseSpawnY.toFloat(), house.houseSpawnZ.toFloat(), house.rotY.toFloat())
            showMissionBanner("Purchased ${house.name}! Now your Safe House.", true)
        }
    }

    fun updateObjectColor(obj: SceneObject, colorHex: String) {
        viewModelScope.launch { repository.updateSceneObject(projectId, obj.id, mapOf("colorHex" to colorHex)) }
    }

    fun toggleObjectCollider(obj: SceneObject) {
        viewModelScope.launch { repository.updateSceneObject(projectId, obj.id, mapOf("colliderEnabled" to !obj.colliderEnabled)) }
    }

    fun duplicateSelected() {
        val ready = sceneState.value as? EditorSceneState.Ready ?: return
        val obj = ready.objects.firstOrNull { it.id == _selectedObjectId.value } ?: return
        viewModelScope.launch {
            repository.addSceneObject(
                projectId = projectId,
                name = "${obj.name} Copy".take(60),
                category = obj.categoryEnum,
                meshPreset = obj.meshPreset,
                customObjPath = obj.customObjPath,
                posX = obj.posX.toFloat() + 4.5f,
                posY = obj.posY.toFloat(),
                posZ = obj.posZ.toFloat() + 2f,
                rotY = obj.rotY.toFloat(),
                scale = obj.scale.toFloat(),
                colorHex = obj.colorHex,
                colliderW = obj.colliderW.toFloat(),
                colliderH = obj.colliderH.toFloat(),
                colliderD = obj.colliderD.toFloat(),
                vehicleConfirmed = obj.vehicleConfirmed,
                waterVolume = obj.waterVolume,
                npcMode = obj.npcMode,
                npcWaypoints = obj.parsedNpcWaypoints,
                safeHouseEnabled = obj.safeHouseEnabled,
                housePrice = obj.housePrice,
                houseSpawnX = obj.houseSpawnX.toFloat() + 4.5f,
                houseSpawnY = obj.houseSpawnY.toFloat(),
                houseSpawnZ = obj.houseSpawnZ.toFloat() + 2f,
                houseImagePath = obj.houseImagePath,
                aiRigConfig = if (obj.aiRigConfig != null) obj.rigProfile else null,
                aiVehicleConfig = if (obj.aiVehicleConfig != null) obj.vehicleProfile else null
            ).onSuccess { newId ->
                _selectedObjectId.value = newId
                _toastMessage.value = "Duplicated ${obj.name}"
            }
        }
    }

    fun deleteSelected() {
        val id = _selectedObjectId.value ?: return
        _selectedObjectId.value = null
        viewModelScope.launch {
            repository.deleteSceneObject(projectId, id)
                .onSuccess { _toastMessage.value = "Object removed." }
        }
    }

    fun runAiAutoRig(obj: SceneObject, snapshot: Bitmap?) {
        if (_isAiBusy.value) return
        viewModelScope.launch {
            _isAiBusy.value = true
            _showRigOverlay.value = true
            val res = aiService.autoRigCharacter(obj.name, obj.colliderW.toFloat(), obj.colliderH.toFloat(), obj.colliderD.toFloat(), snapshot)
            snapshot?.recycle()
            _isAiBusy.value = false
            res.onSuccess { rig ->
                repository.updateSceneObject(projectId, obj.id, mapOf("aiRigReady" to true, "aiRigConfig" to rig.toMap()))
                _aiDialog.value = AiFeedbackDialog(
                    title = "AI Auto-Rig Complete",
                    badge = "${(rig.confidence * 100).toInt()}% MATCH",
                    summary = rig.rigSummary,
                    metrics = listOf("Head / Shoulder" to "${"%.2f".format(rig.headY)}m / ${"%.2f".format(rig.shoulderY)}m", "Stride Scale" to "${"%.2f".format(rig.strideScale)}x")
                )
            }.onFailure { err ->
                _aiDialog.value = AiFeedbackDialog("AI Auto-Rig Error", "RETRY", err.localizedMessage ?: "Failed.", emptyList(), isError = true)
            }
        }
    }

    fun runAiEnhanceVehicle(obj: SceneObject, snapshot: Bitmap?) {
        if (_isAiBusy.value) return
        viewModelScope.launch {
            _isAiBusy.value = true
            val res = aiService.enhanceVehicle(obj.name, obj.colliderW.toFloat(), obj.colliderH.toFloat(), obj.colliderD.toFloat(), snapshot)
            snapshot?.recycle()
            _isAiBusy.value = false
            res.onSuccess { vp ->
                repository.updateSceneObject(
                    projectId, obj.id,
                    mapOf("vehicleConfirmed" to true, "category" to ObjectCategory.VEHICLE.name, "aiCarReady" to true, "aiVehicleConfig" to vp.toMap())
                )
                _aiDialog.value = AiFeedbackDialog(
                    title = "AI Vehicle Enhanced",
                    badge = vp.driveType,
                    summary = vp.bodySummary,
                    metrics = listOf("Wheel Radius" to "${"%.2f".format(vp.wheelRadius)}m", "Top Speed" to "${(vp.maxSpeed * 3.6f).toInt()} km/h")
                )
            }.onFailure { err ->
                _aiDialog.value = AiFeedbackDialog("AI Car Enhance Error", "RETRY", err.localizedMessage ?: "Failed.", emptyList(), isError = true)
            }
        }
    }

    fun saveMission(
        missionId: String? = null,
        title: String,
        preset: MissionPreset,
        startX: Float,
        startZ: Float,
        startMessage: String,
        finishMessage: String,
        waypoints: List<MissionWaypoint>,
        rewardPoints: Int,
        timeLimitSec: Int,
        autoTrigger: Boolean
    ) {
        viewModelScope.launch {
            repository.saveMission(
                projectId, missionId, title, preset, startX, startZ,
                startMessage, finishMessage, waypoints, rewardPoints, timeLimitSec, autoTrigger
            ).onSuccess { _toastMessage.value = "Mission \"$title\" saved!" }
        }
    }

    fun deleteMission(missionId: String) {
        viewModelScope.launch { repository.deleteMission(projectId, missionId) }
    }

    fun updateSkyPhase(phase: SkyPhase) {
        viewModelScope.launch {
            repository.updateProjectSettings(projectId, mapOf("skyPhase" to phase.name, "timeOfDayHours" to phase.defaultHour.toDouble()))
        }
    }

    fun uploadCustomSkyImage(context: Context, uri: Uri, phase: SkyPhase) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) { ObjMeshParser.copySkyImageToInternal(context, uri, phase.name.lowercase()) }
            res.onSuccess { localPath ->
                val field = when (phase) {
                    SkyPhase.DAY -> "customSkyDayUri"
                    SkyPhase.AFTERNOON -> "customSkyAfternoonUri"
                    SkyPhase.NIGHT -> "customSkyNightUri"
                }
                repository.updateProjectSettings(projectId, mapOf(field to localPath, "skyPhase" to phase.name))
                    .onSuccess { _toastMessage.value = "Custom ${phase.label} skybox applied!" }
            }
        }
    }

    fun uploadCustomControlIcon(context: Context, uri: Uri, slot: MobileControlSlot) {
        val ready = sceneState.value as? EditorSceneState.Ready ?: return
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) { ObjMeshParser.copyControlImageToInternal(context, uri, slot.key) }
            res.onSuccess { localPath ->
                val updated = ready.project.customControlIcons.toMutableMap().apply { put(slot.key, localPath) }
                repository.updateProjectSettings(projectId, mapOf("customControlIcons" to updated))
                    .onSuccess { _toastMessage.value = "${slot.label} image updated!" }
            }
        }
    }

    fun resetControlIcon(slot: MobileControlSlot) {
        val ready = sceneState.value as? EditorSceneState.Ready ?: return
        val updated = ready.project.customControlIcons.toMutableMap().apply { remove(slot.key) }
        viewModelScope.launch { repository.updateProjectSettings(projectId, mapOf("customControlIcons" to updated)) }
    }

    fun uploadCustomSound(context: Context, uri: Uri, slot: SoundSlot) {
        val ready = sceneState.value as? EditorSceneState.Ready ?: return
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) { ObjMeshParser.copyAudioToInternal(context, uri, slot.key) }
            res.onSuccess { localPath ->
                val updated = ready.project.customSounds.toMutableMap().apply { put(slot.key, localPath) }
                repository.updateProjectSettings(projectId, mapOf("customSounds" to updated))
                    .onSuccess { _toastMessage.value = "${slot.label} audio loaded!" }
            }
        }
    }

    fun resetCustomSound(slot: SoundSlot) {
        val ready = sceneState.value as? EditorSceneState.Ready ?: return
        val updated = ready.project.customSounds.toMutableMap().apply { remove(slot.key) }
        viewModelScope.launch { repository.updateProjectSettings(projectId, mapOf("customSounds" to updated)) }
    }

    fun saveHudLayout(layout: HudLayout) {
        viewModelScope.launch {
            repository.updateProjectSettings(projectId, mapOf("hudLayout" to layout.toMap()))
                .onSuccess { _toastMessage.value = "HUD layout saved!" }
        }
    }

    fun saveCustomPhoneHtml(context: Context, html: String) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) { ObjMeshParser.saveCustomPhoneHtml(context, projectId, html) }
            res.onSuccess { path ->
                repository.updateProjectSettings(projectId, mapOf("customPhoneHtmlPath" to path))
                    .onSuccess { _toastMessage.value = "Custom SMR Phone HTML saved!" }
            }
        }
    }

    fun resetCustomPhoneHtml() {
        viewModelScope.launch {
            repository.updateProjectSettings(projectId, mapOf("customPhoneHtmlPath" to ""))
                .onSuccess { _toastMessage.value = "SMR Phone restored to default HTML." }
        }
    }

    fun uploadExportLogo(context: Context, uri: Uri) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) { ObjMeshParser.copyExportLogoToInternal(context, uri) }
            res.onSuccess { path ->
                repository.updateProjectSettings(projectId, mapOf("exportLogoPath" to path))
                    .onSuccess { _toastMessage.value = "Game logo uploaded & active!" }
            }
        }
    }

    fun saveExportSettings(gameName: String, packageName: String) {
        viewModelScope.launch {
            repository.updateProjectSettings(
                projectId,
                mapOf(
                    "exportGameName" to gameName.trim().take(60),
                    "exportPackageName" to packageName.trim().take(120)
                )
            ).onSuccess { _toastMessage.value = "Export package settings saved!" }
        }
    }

    fun updateStartUiSettings(enabled: Boolean, preset: com.example.data.StartUiPreset) {
        viewModelScope.launch {
            repository.updateProjectSettings(
                projectId,
                mapOf(
                    "startUiEnabled" to enabled,
                    "startUiPreset" to preset.name
                )
            ).onSuccess {
                _toastMessage.value = if (enabled) "Start UI (${preset.label}) enabled!" else "Start UI turned off."
            }
        }
    }

    fun uploadStartUiBackground(context: Context, uri: Uri) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) { ObjMeshParser.copyStartUiBgToInternal(context, uri) }
            res.onSuccess { path ->
                repository.updateProjectSettings(
                    projectId,
                    mapOf("startUiBgPath" to path, "startUiEnabled" to true)
                ).onSuccess {
                    _toastMessage.value = "Start UI background updated!"
                }
            }.onFailure {
                _toastMessage.value = "Could not load selected background image."
            }
        }
    }

    fun clearStartUiBackground() {
        viewModelScope.launch {
            repository.updateProjectSettings(projectId, mapOf("startUiBgPath" to ""))
                .onSuccess { _toastMessage.value = "Background image removed." }
        }
    }

    fun updateGameplaySettings(maxHealth: Long, policeEnabled: Boolean, startingCash: Long) {
        viewModelScope.launch {
            repository.updateProjectSettings(
                projectId,
                mapOf(
                    "maxHealth" to maxHealth.coerceIn(50L, 1000L),
                    "policeEnabled" to policeEnabled,
                    "playerCash" to startingCash.coerceIn(0L, 1_000_000_000L)
                )
            ).onSuccess {
                _toastMessage.value = "Health, balance & police settings saved!"
            }
        }
    }

    fun importPoliceModel(context: Context, uri: Uri) {
        viewModelScope.launch {
            _toastMessage.value = "Importing Police 3D model..."
            val result = withContext(Dispatchers.IO) { ObjMeshParser.importModelFile(context, uri) }
            result.onSuccess { (displayName, parsedMesh) ->
                val path = parsedMesh?.localFilePath
                if (path != null) {
                    repository.updateProjectSettings(
                        projectId,
                        mapOf("policeModelPath" to path, "policeEnabled" to true)
                    ).onSuccess {
                        _toastMessage.value = "Custom Police model \"$displayName\" ready!"
                    }
                } else {
                    _toastMessage.value = "Model parsed without geometry file."
                }
            }.onFailure {
                _toastMessage.value = it.localizedMessage ?: "Failed to import Police 3D model."
            }
        }
    }

    fun clearPoliceModel() {
        viewModelScope.launch {
            repository.updateProjectSettings(projectId, mapOf("policeModelPath" to ""))
                .onSuccess { _toastMessage.value = "Police model reset to default uniform." }
        }
    }

    fun addCustomPhoneApp(title: String, message: String, colorHex: String) {
        val ready = sceneState.value as? EditorSceneState.Ready ?: return
        val current = ready.project.parsedPhoneApps
        if (current.size >= 8) return
        val next = current + CustomPhoneApp("app_${System.currentTimeMillis()}", title.trim().take(24), message.trim().take(160), colorHex)
        viewModelScope.launch {
            repository.updateProjectSettings(projectId, mapOf("customPhoneApps" to next.map { it.toMap() }))
        }
    }

    fun deleteCustomPhoneApp(appId: String) {
        val ready = sceneState.value as? EditorSceneState.Ready ?: return
        val next = ready.project.parsedPhoneApps.filterNot { it.id == appId }
        viewModelScope.launch {
            repository.updateProjectSettings(projectId, mapOf("customPhoneApps" to next.map { it.toMap() }))
        }
    }

    fun updateProjectFlag(key: String, value: Any) {
        viewModelScope.launch { repository.updateProjectSettings(projectId, mapOf(key to value)) }
    }
}
