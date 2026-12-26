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
import com.example.data.EditorPanel
import com.example.data.EngineRepository
import com.example.data.EngineTelemetry
import com.example.data.GameMission
import com.example.data.GameProject
import com.example.data.MissionPreset
import com.example.data.MissionWaypoint
import com.example.data.ObjectCategory
import com.example.data.RenderQuality
import com.example.data.SceneObject
import com.example.data.SkyPhase
import com.example.data.TransformTool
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

    private val _transformTool = MutableStateFlow(TransformTool.MOVE)
    val transformTool: StateFlow<TransformTool> = _transformTool.asStateFlow()

    private val _isPlaytest = MutableStateFlow(false)
    val isPlaytest: StateFlow<Boolean> = _isPlaytest.asStateFlow()

    private val _showRigOverlay = MutableStateFlow(true)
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

    fun selectObject(objectId: String?) {
        _selectedObjectId.value = objectId
        if (objectId != null) {
            val ready = sceneState.value as? EditorSceneState.Ready
            val obj = ready?.objects?.firstOrNull { it.id == objectId }
            if (obj != null && obj.categoryEnum == ObjectCategory.CHARACTER) {
                _showRigOverlay.value = true
            }
            if (_activePanel.value == EditorPanel.NONE) {
                _activePanel.value = EditorPanel.INSPECTOR
            }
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
                projectId,
                obj.id,
                mapOf(
                    "vehicleConfirmed" to true,
                    "category" to ObjectCategory.VEHICLE.name
                )
            ).onSuccess {
                _toastMessage.value = "Vehicle confirmed! Tap AI Enhance on the right to detect wheels."
            }.onFailure {
                _toastMessage.value = it.localizedMessage ?: "Could not mark object as vehicle."
            }
        }
    }

    fun setPanel(panel: EditorPanel) {
        _activePanel.value = if (_activePanel.value == panel) EditorPanel.NONE else panel
    }

    fun setTransformTool(tool: TransformTool) {
        _transformTool.value = tool
    }

    fun setPlaytest(enabled: Boolean) {
        _isPlaytest.value = enabled
        if (enabled) {
            _activePanel.value = EditorPanel.NONE
            _selectedObjectId.value = null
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

    fun dismissAiDialog() {
        _aiDialog.value = null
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
                aiRigConfig = if (preset.category == ObjectCategory.CHARACTER) AiRigProfile() else null,
                aiVehicleConfig = if (preset.vehicleConfirmed) AiVehicleProfile() else null
            ).onSuccess { newId ->
                _selectedObjectId.value = newId
                _toastMessage.value = "${preset.name} added to scene."
                if (preset.category == ObjectCategory.VEHICLE) {
                    _toastMessage.value = "${preset.name} spawned! Tap AI Enhance on the right to tune wheels."
                }
            }.onFailure {
                _toastMessage.value = it.localizedMessage ?: "Failed to add object."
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
                val w = parsedMesh?.width?.coerceIn(0.6f, 24f) ?: when (importAsCategory) {
                    ObjectCategory.CHARACTER -> 1.0f
                    ObjectCategory.VEHICLE -> 2.2f
                    ObjectCategory.BUILDING -> 8.0f
                    else -> 2.8f
                }
                val h = parsedMesh?.height?.coerceIn(0.6f, 28f) ?: when (importAsCategory) {
                    ObjectCategory.CHARACTER -> 1.9f
                    ObjectCategory.VEHICLE -> 1.5f
                    ObjectCategory.BUILDING -> 12.0f
                    else -> 2.4f
                }
                val d = parsedMesh?.depth?.coerceIn(0.6f, 24f) ?: when (importAsCategory) {
                    ObjectCategory.CHARACTER -> 1.0f
                    ObjectCategory.VEHICLE -> 4.3f
                    ObjectCategory.BUILDING -> 8.0f
                    else -> 2.8f
                }

                repository.addSceneObject(
                    projectId = projectId,
                    name = cleanTitle,
                    category = importAsCategory,
                    meshPreset = when (importAsCategory) {
                        ObjectCategory.CHARACTER -> "char_hero"
                        ObjectCategory.VEHICLE -> "car_sports"
                        ObjectCategory.BUILDING -> "tower_glass"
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
                    aiRigConfig = if (importAsCategory == ObjectCategory.CHARACTER) AiRigProfile() else null
                ).onSuccess { newId ->
                    _selectedObjectId.value = newId
                    _activePanel.value = EditorPanel.INSPECTOR
                    if (importAsCategory == ObjectCategory.CHARACTER) {
                        _showRigOverlay.value = true
                        _toastMessage.value = "$cleanTitle auto-rigged! Tap AI Feature on the right to refine."
                    } else if (importAsCategory == ObjectCategory.PROP || importAsCategory == ObjectCategory.VEHICLE) {
                        val ready = sceneState.value as? EditorSceneState.Ready
                        val proxy = ready?.objects?.firstOrNull { it.id == newId } ?: SceneObject(
                            id = newId,
                            name = cleanTitle,
                            category = importAsCategory.name,
                            colliderW = w.toDouble(),
                            colliderH = h.toDouble(),
                            colliderD = d.toDouble()
                        )
                        _carConfirmCandidate.value = proxy
                    } else {
                        _toastMessage.value = "$cleanTitle imported with Box Collider!"
                    }
                }.onFailure {
                    _toastMessage.value = it.localizedMessage ?: "Failed to save imported model."
                }
            }.onFailure {
                _toastMessage.value = it.localizedMessage ?: "Failed to parse 3D file."
            }
        }
    }

    fun nudgeSelected(dx: Float, dy: Float, dz: Float, dRot: Float, dScale: Float) {
        val ready = sceneState.value as? EditorSceneState.Ready ?: return
        val obj = ready.objects.firstOrNull { it.id == _selectedObjectId.value } ?: return
        val updates = mapOf<String, Any>(
            "posX" to (obj.posX + dx).coerceIn(-58.0, 58.0),
            "posY" to (obj.posY + dy).coerceIn(0.0, 40.0),
            "posZ" to (obj.posZ + dz).coerceIn(-58.0, 58.0),
            "rotY" to (((obj.rotY + dRot) + 360.0) % 360.0),
            "scale" to (obj.scale + dScale).coerceIn(0.3, 6.0)
        )
        viewModelScope.launch {
            repository.updateSceneObject(projectId, obj.id, updates)
        }
    }

    fun updateObjectColor(obj: SceneObject, colorHex: String) {
        viewModelScope.launch {
            repository.updateSceneObject(projectId, obj.id, mapOf("colorHex" to colorHex))
        }
    }

    fun toggleObjectCollider(obj: SceneObject) {
        viewModelScope.launch {
            repository.updateSceneObject(projectId, obj.id, mapOf("colliderEnabled" to !obj.colliderEnabled))
        }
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
                .onFailure { _toastMessage.value = it.localizedMessage ?: "Delete failed." }
        }
    }

    fun runAiAutoRig(obj: SceneObject, snapshot: Bitmap?) {
        if (_isAiBusy.value) return
        viewModelScope.launch {
            _isAiBusy.value = true
            _showRigOverlay.value = true
            val res = aiService.autoRigCharacter(
                modelName = obj.name,
                colliderW = obj.colliderW.toFloat(),
                colliderH = obj.colliderH.toFloat(),
                colliderD = obj.colliderD.toFloat(),
                viewportSnapshot = snapshot
            )
            snapshot?.recycle()
            _isAiBusy.value = false

            res.onSuccess { rig ->
                repository.updateSceneObject(
                    projectId,
                    obj.id,
                    mapOf(
                        "aiRigReady" to true,
                        "aiRigConfig" to rig.toMap()
                    )
                )
                _aiDialog.value = AiFeedbackDialog(
                    title = "AI Auto-Rig Complete",
                    badge = "${(rig.confidence * 100).toInt()}% MATCH",
                    summary = rig.rigSummary,
                    metrics = listOf(
                        "Head / Shoulder" to "${"%.2f".format(rig.headY)}m / ${"%.2f".format(rig.shoulderY)}m",
                        "Hip / Knee" to "${"%.2f".format(rig.hipY)}m / ${"%.2f".format(rig.kneeY)}m",
                        "Shoulder Span" to "${"%.2f".format(rig.shoulderWidth)}m",
                        "Stride Scale" to "${"%.2f".format(rig.strideScale)}x"
                    )
                )
            }.onFailure { err ->
                _aiDialog.value = AiFeedbackDialog(
                    title = "AI Auto-Rig Error",
                    badge = "RETRY",
                    summary = err.localizedMessage ?: "AI rigging could not complete.",
                    metrics = emptyList(),
                    isError = true
                )
            }
        }
    }

    fun runAiEnhanceVehicle(obj: SceneObject, snapshot: Bitmap?) {
        if (_isAiBusy.value) return
        viewModelScope.launch {
            _isAiBusy.value = true
            val res = aiService.enhanceVehicle(
                modelName = obj.name,
                colliderW = obj.colliderW.toFloat(),
                colliderH = obj.colliderH.toFloat(),
                colliderD = obj.colliderD.toFloat(),
                viewportSnapshot = snapshot
            )
            snapshot?.recycle()
            _isAiBusy.value = false

            res.onSuccess { vp ->
                repository.updateSceneObject(
                    projectId,
                    obj.id,
                    mapOf(
                        "vehicleConfirmed" to true,
                        "category" to ObjectCategory.VEHICLE.name,
                        "aiCarReady" to true,
                        "aiVehicleConfig" to vp.toMap()
                    )
                )
                _aiDialog.value = AiFeedbackDialog(
                    title = "AI Vehicle Enhanced",
                    badge = vp.driveType,
                    summary = vp.bodySummary,
                    metrics = listOf(
                        "Wheel Radius" to "${"%.2f".format(vp.wheelRadius)}m",
                        "Max Steering" to "${vp.steeringMaxDeg.toInt()}°",
                        "Top Speed" to "${(vp.maxSpeed * 3.6f).toInt()} km/h",
                        "Suspension" to "${"%.2f".format(vp.suspensionHeight)}m"
                    )
                )
            }.onFailure { err ->
                _aiDialog.value = AiFeedbackDialog(
                    title = "AI Car Enhance Error",
                    badge = "RETRY",
                    summary = err.localizedMessage ?: "AI vehicle enhancement failed.",
                    metrics = emptyList(),
                    isError = true
                )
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
            ).onSuccess {
                _toastMessage.value = "Mission \"$title\" saved!"
            }.onFailure {
                _toastMessage.value = it.localizedMessage ?: "Failed to save mission."
            }
        }
    }

    fun deleteMission(missionId: String) {
        viewModelScope.launch {
            repository.deleteMission(projectId, missionId)
                .onSuccess { _toastMessage.value = "Mission removed." }
        }
    }

    fun updateSkyPhase(phase: SkyPhase) {
        viewModelScope.launch {
            repository.updateProjectSettings(projectId, mapOf("skyPhase" to phase.name))
        }
    }

    fun uploadCustomSkyImage(context: Context, uri: Uri, phase: SkyPhase) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                ObjMeshParser.copySkyImageToInternal(context, uri, phase.name.lowercase())
            }
            res.onSuccess { localPath ->
                val field = when (phase) {
                    SkyPhase.DAY -> "customSkyDayUri"
                    SkyPhase.AFTERNOON -> "customSkyAfternoonUri"
                    SkyPhase.NIGHT -> "customSkyNightUri"
                }
                repository.updateProjectSettings(
                    projectId,
                    mapOf(field to localPath, "skyPhase" to phase.name)
                ).onSuccess {
                    _toastMessage.value = "Custom ${phase.label} skybox applied!"
                }
            }.onFailure {
                _toastMessage.value = it.localizedMessage ?: "Could not load skybox image."
            }
        }
    }

    fun updateProjectFlag(key: String, value: Any) {
        viewModelScope.launch {
            repository.updateProjectSettings(projectId, mapOf(key to value))
        }
    }
}
