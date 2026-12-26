package com.example.ui.editor

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.EditorPanel
import com.example.data.MobileControlSlot
import com.example.data.ObjectCategory
import com.example.data.SkyPhase
import com.example.engine.OpenWorldRenderer
import com.example.engine.OpenWorldViewport
import com.example.ui.theme.EngineViolet
import com.example.ui.theme.EngineAmber
import com.example.ui.theme.EngineCyan
import com.example.ui.theme.EngineEmerald
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SlateHairline
import com.example.ui.theme.SlatePanelGlass
import kotlinx.coroutines.delay

@Composable
fun EditorScreen(
    viewModel: EngineViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val sceneState by viewModel.sceneState.collectAsStateWithLifecycle()
    val selectedObjectId by viewModel.selectedObjectId.collectAsStateWithLifecycle()
    val activePanel by viewModel.activePanel.collectAsStateWithLifecycle()
    val isPlaytest by viewModel.isPlaytest.collectAsStateWithLifecycle()
    val showRigOverlay by viewModel.showRigOverlay.collectAsStateWithLifecycle()
    val previewAnim by viewModel.previewAnim.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val isAiBusy by viewModel.isAiBusy.collectAsStateWithLifecycle()
    val aiDialog by viewModel.aiDialog.collectAsStateWithLifecycle()
    val carConfirmCandidate by viewModel.carConfirmCandidate.collectAsStateWithLifecycle()
    val toastMessage by viewModel.toastMessage.collectAsStateWithLifecycle()
    val missionBanner by viewModel.missionBanner.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var pendingImportCategory by remember { mutableStateOf(ObjectCategory.CHARACTER) }
    var pendingSkyPhase by remember { mutableStateOf(SkyPhase.AFTERNOON) }
    var pendingControlSlot by remember { mutableStateOf(MobileControlSlot.JOYSTICK) }
    var showSmrPhone by remember { mutableStateOf(false) }

    val renderer = remember {
        OpenWorldRenderer(
            context = context.applicationContext,
            onTelemetry = { t -> viewModel.updateTelemetry(t) },
            onMissionBanner = { msg, done -> viewModel.showMissionBanner(msg, done) }
        )
    }

    BackHandler {
        if (showSmrPhone) {
            showSmrPhone = false
        } else if (isPlaytest) {
            viewModel.setPlaytest(false)
        } else if (activePanel != EditorPanel.NONE) {
            viewModel.setPanel(EditorPanel.NONE)
        } else {
            onBack()
        }
    }

    // Zero-permission Photo Picker for custom Day/Afternoon/Night skybox images
    val skyPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.uploadCustomSkyImage(context, uri, pendingSkyPhase)
        }
    }

    // Zero-permission Photo Picker for custom mobile control button/joystick images
    val controlIconPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.uploadCustomControlIcon(context, uri, pendingControlSlot)
        }
    }

    // Zero-permission Storage Access Framework picker for .obj / .glb / .gltf 3D models
    val modelPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importCustom3DModel(
                context = context,
                uri = uri,
                importAsCategory = pendingImportCategory,
                spawnX = renderer.focusX,
                spawnZ = renderer.focusZ
            )
        }
    }

    LaunchedEffect(toastMessage) {
        toastMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearToast()
        }
    }

    LaunchedEffect(missionBanner) {
        if (missionBanner != null) {
            delay(3600L)
            viewModel.clearMissionBanner()
        }
    }

    when (val state = sceneState) {
        is EditorSceneState.Loading -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ObsidianVoid),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(color = EngineCyan)
                    Text("Loading 3D Open World...", style = MaterialTheme.typography.labelLarge, color = EngineCyan)
                }
            }
            return
        }
        is EditorSceneState.Error -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ObsidianVoid)
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(state.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.titleMedium)
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = SlatePanelGlass,
                        border = BorderStroke(1.dp, EngineCyan),
                        modifier = Modifier.clickable(onClick = onBack)
                    ) {
                        Text("Back to Projects", color = EngineCyan, modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp))
                    }
                }
            }
            return
        }
        is EditorSceneState.Ready -> {
            val project = state.project
            val objects = state.objects
            val missions = state.missions
            val selectedObj = objects.firstOrNull { it.id == selectedObjectId }

            // Sync live Firestore scene into OpenGL ES 2.0 renderer
            LaunchedEffect(project, objects, missions, selectedObjectId, showRigOverlay, isPlaytest, previewAnim) {
                renderer.sceneObjects = objects
                renderer.missions = missions
                renderer.selectedObjectId = selectedObjectId
                renderer.skyPhase = project.skyPhaseEnum
                renderer.autoCycle = project.autoCycle
                renderer.cycleSpeed = project.cycleSpeed.toFloat()
                renderer.renderQuality = project.renderQualityEnum
                renderer.chunkLoadRadius = project.chunkLoadRadius.toInt().coerceIn(1, 3)
                renderer.showColliders = project.showColliders
                renderer.showRigOverlay = showRigOverlay
                renderer.previewAnim = previewAnim
                renderer.isPlaytest = isPlaytest
                renderer.customSkyPaths = buildMap {
                    project.customSkyDayUri?.let { put(SkyPhase.DAY, it) }
                    project.customSkyAfternoonUri?.let { put(SkyPhase.AFTERNOON, it) }
                    project.customSkyNightUri?.let { put(SkyPhase.NIGHT, it) }
                }
            }

            Box(modifier = Modifier.fillMaxSize().background(ObsidianVoid)) {
                // Full-bleed OpenGL ES 2.0 3D Viewport
                OpenWorldViewport(
                    renderer = renderer,
                    modifier = Modifier.fillMaxSize(),
                    onTapPick = { pickedId ->
                        viewModel.selectObject(pickedId)
                    }
                )

                // Top Slim Telemetry & Mode Bar
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = SlatePanelGlass,
                        border = BorderStroke(1.dp, SlateHairline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                IconButton(
                                    onClick = {
                                        if (isPlaytest) viewModel.setPlaytest(false) else onBack()
                                    },
                                    modifier = Modifier.testTag("editor_back_btn")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                                }
                                Column {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = project.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = EngineEmerald.copy(alpha = 0.2f),
                                            border = BorderStroke(1.dp, EngineEmerald.copy(alpha = 0.55f))
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                                Icon(Icons.Default.Smartphone, contentDescription = null, tint = EngineEmerald, modifier = Modifier.size(10.dp))
                                                Text("MOBILE", style = MaterialTheme.typography.labelSmall, color = EngineEmerald)
                                            }
                                        }
                                    }
                                    Text(
                                        text = "${telemetry.fps} FPS • CHUNKS ${telemetry.loadedChunks}/25 • CULLED ${telemetry.culledChunks} • ${telemetry.totalTriangles}△",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = EngineEmerald,
                                        maxLines = 1
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isPlaytest) EngineAmber else EngineCyan,
                                modifier = Modifier
                                    .padding(end = 4.dp)
                                    .clickable {
                                        val next = !isPlaytest
                                        if (next) renderer.resetPlaytestFromScene()
                                        else showSmrPhone = false
                                        viewModel.setPlaytest(next)
                                    }
                                    .testTag("toggle_playtest_btn")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (isPlaytest) Icons.Default.Edit else Icons.Default.PlayArrow,
                                        contentDescription = if (isPlaytest) "Edit" else "Play",
                                        tint = ObsidianVoid,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (isPlaytest) "EDIT" else "PLAY",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = ObsidianVoid,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        if (project.showCullingMap) {
                            ChunkCullingMinimap(
                                telemetry = telemetry,
                                missions = missions
                            )
                        } else {
                            Spacer(modifier = Modifier.width(1.dp))
                        }

                        if (!isPlaytest) {
                            RightSideAiActionRail(
                                selectedObject = selectedObj,
                                isAiBusy = isAiBusy,
                                showRigOverlay = showRigOverlay,
                                onAiAutoRig = { obj ->
                                    renderer.focusOnObject(obj)
                                    renderer.requestSnapshot { bmp ->
                                        viewModel.runAiAutoRig(obj, bmp)
                                    }
                                },
                                onAiEnhanceCar = { obj ->
                                    renderer.focusOnObject(obj)
                                    renderer.requestSnapshot { bmp ->
                                        viewModel.runAiEnhanceVehicle(obj, bmp)
                                    }
                                },
                                onPromptIsCar = { obj -> viewModel.promptIsThisACar(obj) },
                                onToggleRigOverlay = { viewModel.toggleRigOverlay() }
                            )
                        } else {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = SlatePanelGlass,
                                border = BorderStroke(1.dp, SlateHairline)
                            ) {
                                Text(
                                    text = "ANIM: ${telemetry.activeAnim.label.uppercase()}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EngineCyan,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                // Dynamic Mission Banner
                MissionScreenBanner(
                    banner = missionBanner,
                    onDismiss = { viewModel.clearMissionBanner() },
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(top = 74.dp)
                )

                // Bottom Overlay: Playtest HUD vs Editor Dock
                if (isPlaytest) {
                    if (showSmrPhone) {
                        SmrMobilePhoneOverlay(
                            project = project,
                            telemetry = telemetry,
                            missions = missions,
                            onStartMission = { m ->
                                renderer.startMissionFromPhone(m.id)
                            },
                            onAbortMission = {
                                renderer.abortActiveMission()
                            },
                            onSelectSkyPhase = { phase ->
                                viewModel.updateSkyPhase(phase)
                            },
                            onEnterNearestCar = {
                                val carName = renderer.summonAndEnterNearestCar()
                                if (carName != null) {
                                    viewModel.showMissionBanner("Entered $carName!", false)
                                } else {
                                    viewModel.showMissionBanner("No vehicles in scene yet.", false)
                                }
                            },
                            onAddCustomApp = { title, message, colorHex ->
                                viewModel.addCustomPhoneApp(title, message, colorHex)
                            },
                            onDeleteCustomApp = { appId ->
                                viewModel.deleteCustomPhoneApp(appId)
                            },
                            onCustomAppLaunch = { app ->
                                if (app.message.isNotBlank()) {
                                    viewModel.showMissionBanner("${app.title}: ${app.message}", false)
                                }
                            },
                            onClose = { showSmrPhone = false },
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(end = 16.dp, bottom = 36.dp)
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        VirtualJoystick(
                            customKnobImagePath = project.customIconFor(MobileControlSlot.JOYSTICK),
                            onVectorChange = { vx, vy ->
                                renderer.joyX = vx
                                renderer.joyY = vy
                            }
                        )
                        PlaytestActionCluster(
                            telemetry = telemetry,
                            customControlIcons = project.customControlIcons,
                            onOpenPhone = { showSmrPhone = !showSmrPhone },
                            onJump = { renderer.wantsJump = true },
                            onToggleCrouch = { renderer.wantsCrouch = !renderer.wantsCrouch },
                            onToggleLookUp = { renderer.wantsLookUp = !renderer.wantsLookUp },
                            onToggleRun = { renderer.wantsRun = !renderer.wantsRun },
                            onToggleCar = {
                                val entered = renderer.toggleEnterExitVehicle()
                                if (entered != null) {
                                    viewModel.showMissionBanner("Driving $entered", false)
                                }
                            },
                            onToggleTurbo = { renderer.wantsTurbo = !renderer.wantsTurbo }
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SnackbarHost(hostState = snackbarHostState)

                        AnimatedContent(targetState = activePanel, label = "editor_drawer") { panel ->
                            if (panel != EditorPanel.NONE) {
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = SlatePanelGlass,
                                    border = BorderStroke(1.dp, SlateHairline),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    when (panel) {
                                        EditorPanel.ASSETS -> AssetsDrawerPanel(
                                            onSpawnPreset = { preset ->
                                                viewModel.spawnPreset(preset, renderer.focusX, renderer.focusZ)
                                            },
                                            onImportModel = { cat ->
                                                pendingImportCategory = cat
                                                modelPickerLauncher.launch(arrayOf("*/*"))
                                            }
                                        )
                                        EditorPanel.INSPECTOR -> InspectorDrawerPanel(
                                            obj = selectedObj,
                                            previewAnim = previewAnim,
                                            onPreviewAnim = { viewModel.setPreviewAnim(it) },
                                            onNudge = { dx, dy, dz, dRot, dScale ->
                                                viewModel.nudgeSelected(dx, dy, dz, dRot, dScale)
                                            },
                                            onSetScale = { nextScale ->
                                                selectedObj?.let { viewModel.setObjectScale(it, nextScale) }
                                            },
                                            onToggleWaterVolume = { enabled ->
                                                selectedObj?.let { viewModel.setObjectWaterVolume(it, enabled) }
                                            },
                                            onColorChange = { hex ->
                                                selectedObj?.let { viewModel.updateObjectColor(it, hex) }
                                            },
                                            onToggleCollider = {
                                                selectedObj?.let { viewModel.toggleObjectCollider(it) }
                                            },
                                            onDuplicate = { viewModel.duplicateSelected() },
                                            onDelete = { viewModel.deleteSelected() },
                                            onFocusCamera = { selectedObj?.let { renderer.focusOnObject(it) } },
                                            onPromptIsCar = { selectedObj?.let { viewModel.promptIsThisACar(it) } }
                                        )
                                        EditorPanel.MISSIONS -> MissionsDrawerPanel(
                                            missions = missions,
                                            playerX = renderer.focusX,
                                            playerZ = renderer.focusZ,
                                            onSaveMission = { id, title, preset, sx, sz, sMsg, fMsg, wps, reward, limit, auto ->
                                                viewModel.saveMission(id, title, preset, sx, sz, sMsg, fMsg, wps, reward, limit, auto)
                                            },
                                            onDeleteMission = { viewModel.deleteMission(it) }
                                        )
                                        EditorPanel.CONTROLS -> ControlsDrawerPanel(
                                            project = project,
                                            onPickControlImage = { slot ->
                                                pendingControlSlot = slot
                                                controlIconPickerLauncher.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                )
                                            },
                                            onResetControlImage = { slot ->
                                                viewModel.resetControlIcon(slot)
                                            }
                                        )
                                        EditorPanel.SKY_GFX -> SkyAndGraphicsDrawerPanel(
                                            project = project,
                                            onSelectSkyPhase = { viewModel.updateSkyPhase(it) },
                                            onUploadCustomSky = { phase ->
                                                pendingSkyPhase = phase
                                                skyPickerLauncher.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                )
                                            },
                                            onToggleAutoCycle = { viewModel.updateProjectFlag("autoCycle", it) },
                                            onSetQuality = { viewModel.updateProjectFlag("renderQuality", it.name) },
                                            onSetChunkRadius = { viewModel.updateProjectFlag("chunkLoadRadius", it.toLong()) },
                                            onToggleColliders = { viewModel.updateProjectFlag("showColliders", it) },
                                            onToggleCullingMap = { viewModel.updateProjectFlag("showCullingMap", it) }
                                        )
                                        EditorPanel.NONE -> Unit
                                    }
                                }
                            }
                        }

                        // Compact Bottom Tool Dock
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = SlatePanelGlass,
                            border = BorderStroke(1.dp, SlateHairline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 6.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                DockTabBtn(Icons.Default.AddBox, "Assets", activePanel == EditorPanel.ASSETS, EngineCyan, "dock_assets_btn") {
                                    viewModel.setPanel(EditorPanel.ASSETS)
                                }
                                DockTabBtn(Icons.Default.Tune, "Inspect", activePanel == EditorPanel.INSPECTOR, EngineCyan, "dock_inspect_btn") {
                                    viewModel.setPanel(EditorPanel.INSPECTOR)
                                }
                                DockTabBtn(Icons.Default.Flag, "Missions", activePanel == EditorPanel.MISSIONS, EngineAmber, "dock_missions_btn") {
                                    viewModel.setPanel(EditorPanel.MISSIONS)
                                }
                                DockTabBtn(Icons.Default.Gamepad, "Controls", activePanel == EditorPanel.CONTROLS, EngineViolet, "dock_controls_btn") {
                                    viewModel.setPanel(EditorPanel.CONTROLS)
                                }
                                DockTabBtn(Icons.Default.WbSunny, "Sky/GFX", activePanel == EditorPanel.SKY_GFX, EngineEmerald, "dock_sky_btn") {
                                    viewModel.setPanel(EditorPanel.SKY_GFX)
                                }
                            }
                        }
                    }
                }
            }

            carConfirmCandidate?.let { candidate ->
                IsThisACarDialog(
                    obj = candidate,
                    onConfirm = { viewModel.confirmIsCar(candidate) },
                    onDismiss = { viewModel.dismissCarPrompt() }
                )
            }

            aiDialog?.let { dialog ->
                AiResultModal(
                    dialog = dialog,
                    onDismiss = { viewModel.dismissAiDialog() }
                )
            }
        }
    }
}

@Composable
private fun DockTabBtn(
    icon: ImageVector,
    label: String,
    active: Boolean,
    accent: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (active) accent.copy(alpha = 0.22f) else Color.Transparent,
        border = if (active) BorderStroke(1.dp, accent.copy(alpha = 0.6f)) else null,
        modifier = Modifier
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) accent else InkSecondary,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (active) accent else InkSecondary,
                maxLines = 1
            )
        }
    }
}
