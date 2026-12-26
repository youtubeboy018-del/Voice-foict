package com.example.ui.editor

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddBox
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.DashboardCustomize
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LocalPolice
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
import androidx.compose.runtime.DisposableEffect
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
import com.example.data.HudLayout
import com.example.data.MissionWinInfo
import com.example.data.MobileControlSlot
import com.example.data.ObjectCategory
import com.example.data.SkyPhase
import com.example.data.SoundSlot
import com.example.data.StartUiPreset
import com.example.engine.GameSoundEngine
import com.example.engine.OpenWorldRenderer
import com.example.engine.OpenWorldViewport
import com.example.ui.theme.EngineAmber
import com.example.ui.theme.EngineCyan
import com.example.ui.theme.EngineEmerald
import com.example.ui.theme.EngineViolet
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
    val showHudEditor by viewModel.showHudEditor.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var pendingImportCategory by remember { mutableStateOf(ObjectCategory.CHARACTER) }
    var pendingSkyPhase by remember { mutableStateOf(SkyPhase.AFTERNOON) }
    var pendingControlSlot by remember { mutableStateOf(MobileControlSlot.JOYSTICK) }
    var pendingSoundSlot by remember { mutableStateOf(SoundSlot.PUNCH) }
    var showSmrPhone by remember { mutableStateOf(false) }
    var showStartupSplash by remember { mutableStateOf(false) }
    var showStartUiOverlay by remember { mutableStateOf(false) }
    var isStartUiPreviewOnly by remember { mutableStateOf(false) }
    var showFullMap by remember { mutableStateOf(false) }
    var missionWinInfo by remember { mutableStateOf<MissionWinInfo?>(null) }
    var draftHudLayout by remember { mutableStateOf(HudLayout()) }
    var selectedHudElement by remember { mutableStateOf("JOYSTICK") }

    val soundEngine = remember { GameSoundEngine() }

    val renderer = remember {
        OpenWorldRenderer(
            context = context.applicationContext,
            onTelemetry = { t -> viewModel.updateTelemetry(t) },
            onMissionBanner = { msg, done -> viewModel.showMissionBanner(msg, done) },
            onSoundEvent = { slot -> soundEngine.playOneShot(slot) },
            onEngineAudio = { driving, speedRatio -> soundEngine.updateEngineLoop(driving, speedRatio) },
            onMissionReward = { reward -> viewModel.addMissionCashReward(reward) },
            onMissionWin = { title, reward ->
                val curCash = (viewModel.sceneState.value as? EditorSceneState.Ready)?.project?.playerCash ?: 0L
                missionWinInfo = MissionWinInfo(title = title, reward = reward, newBalance = curCash + reward)
            }
        )
    }

    DisposableEffect(Unit) {
        onDispose { soundEngine.release() }
    }

    BackHandler {
        when {
            showFullMap -> showFullMap = false
            missionWinInfo != null -> missionWinInfo = null
            showStartUiOverlay -> {
                showStartUiOverlay = false
                if (!isStartUiPreviewOnly) {
                    soundEngine.stopLoops()
                    viewModel.setPlaytest(false)
                }
                isStartUiPreviewOnly = false
            }
            showHudEditor -> viewModel.setShowHudEditor(false)
            showStartupSplash -> showStartupSplash = false
            showSmrPhone -> showSmrPhone = false
            isPlaytest -> {
                soundEngine.stopLoops()
                viewModel.setPlaytest(false)
            }
            activePanel != EditorPanel.NONE -> viewModel.setPanel(EditorPanel.NONE)
            else -> onBack()
        }
    }

    // Zero-permission Photo Picker launchers
    val skyPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.uploadCustomSkyImage(context, uri, pendingSkyPhase)
    }

    val controlIconPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.uploadCustomControlIcon(context, uri, pendingControlSlot)
    }

    val housePhotoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val ready = sceneState as? EditorSceneState.Ready ?: return@rememberLauncherForActivityResult
        val target = ready.objects.firstOrNull { it.id == selectedObjectId }
        if (uri != null && target != null) {
            viewModel.uploadHouseImage(context, uri, target)
        }
    }

    val exportLogoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.uploadExportLogo(context, uri)
    }

    val startUiBgPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.uploadStartUiBackground(context, uri)
    }

    // Audio Picker (MP3 / WAV / OGG / M4A)
    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.uploadCustomSound(context, uri, pendingSoundSlot)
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

    val policeModelPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) viewModel.importPoliceModel(context, uri)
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
                modifier = Modifier.fillMaxSize().background(ObsidianVoid),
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
                modifier = Modifier.fillMaxSize().background(ObsidianVoid).padding(24.dp),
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
            val houses = remember(objects) { objects.filter { it.actsAsSafeHouse } }
            val selectedObj = objects.firstOrNull { it.id == selectedObjectId }
            val activeHud = if (showHudEditor) draftHudLayout else project.parsedHudLayout

            LaunchedEffect(project.customSounds) {
                soundEngine.updateCustomSounds(project.customSounds)
            }

            // Sync live Firestore scene into OpenGL ES 2.0 renderer
            LaunchedEffect(project, objects, missions, selectedObjectId, showRigOverlay, isPlaytest, previewAnim, showStartUiOverlay) {
                renderer.sceneObjects = objects
                renderer.missions = missions
                renderer.selectedObjectId = selectedObjectId
                renderer.skyPhase = project.skyPhaseEnum
                renderer.autoCycle = project.autoCycle
                renderer.cycleSpeed = project.cycleSpeed.toFloat()
                if (!project.autoCycle) {
                    renderer.timeOfDayHours = project.timeOfDayHours.toFloat().coerceIn(0f, 24f)
                }
                renderer.renderQuality = project.renderQualityEnum
                renderer.chunkLoadRadius = project.chunkLoadRadius.toInt().coerceIn(1, 3)
                renderer.showColliders = project.showColliders
                renderer.showRigOverlay = showRigOverlay && !isPlaytest && !showStartUiOverlay
                renderer.previewAnim = previewAnim
                renderer.isPlaytest = isPlaytest
                renderer.isLobbyPreview = showStartUiOverlay && project.startUiPresetEnum == StartUiPreset.CHAR_360
                renderer.lobbyBgPath = project.startUiBgPath
                renderer.maxPlayerHealth = project.maxHealth.toInt().coerceIn(50, 1000)
                renderer.policeEnabled = project.policeEnabled
                renderer.policeModelPath = project.policeModelPath
                renderer.customSkyPaths = buildMap {
                    project.customSkyDayUri?.let { put(SkyPhase.DAY, it) }
                    project.customSkyAfternoonUri?.let { put(SkyPhase.AFTERNOON, it) }
                    project.customSkyNightUri?.let { put(SkyPhase.NIGHT, it) }
                }
            }

            val clockHour = telemetry.timeOfDayHours.toInt().coerceIn(0, 23)
            val clockMin = ((telemetry.timeOfDayHours - clockHour) * 60f).toInt().coerceIn(0, 59)
            val clockStr = "%02d:%02d".format(clockHour, clockMin)

            Box(modifier = Modifier.fillMaxSize().background(ObsidianVoid)) {
                // Full-bleed Landscape OpenGL ES 2.0 3D Viewport
                OpenWorldViewport(
                    renderer = renderer,
                    modifier = Modifier.fillMaxSize(),
                    onTapPick = { pickedId ->
                        if (!isPlaytest) viewModel.selectObject(pickedId)
                    }
                )

                // Top Slim Landscape Telemetry & Mode Bar
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .windowInsetsPadding(WindowInsets.statusBars)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SlatePanelGlass,
                        border = BorderStroke(1.dp, SlateHairline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                IconButton(
                                    onClick = {
                                        if (isPlaytest) {
                                            soundEngine.stopLoops()
                                            showSmrPhone = false
                                            showFullMap = false
                                            missionWinInfo = null
                                            viewModel.setPlaytest(false)
                                        } else onBack()
                                    },
                                    modifier = Modifier.testTag("editor_back_btn")
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                                }
                                Column {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = project.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = Color.White,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = EngineEmerald.copy(alpha = 0.2f),
                                            border = BorderStroke(1.dp, EngineEmerald.copy(alpha = 0.55f))
                                        ) {
                                            Text(
                                                "LANDSCAPE • $clockStr • $${project.playerCash}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = EngineEmerald,
                                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                            )
                                        }
                                    }
                                    Text(
                                        text = "${telemetry.fps} FPS • CHUNKS ${telemetry.loadedChunks}/25 • CULLED ${telemetry.culledChunks} • ${telemetry.totalTriangles}△",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = InkSecondary,
                                        maxLines = 1
                                    )
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (isPlaytest && !showHudEditor) {
                                    Surface(
                                        shape = RoundedCornerShape(9.dp),
                                        color = SlatePanelGlass,
                                        border = BorderStroke(1.dp, EngineViolet.copy(alpha = 0.7f)),
                                        modifier = Modifier
                                            .clickable {
                                                draftHudLayout = project.parsedHudLayout
                                                showSmrPhone = true
                                                viewModel.setShowHudEditor(true)
                                            }
                                            .testTag("playtest_hud_edit_btn")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Default.DashboardCustomize, contentDescription = "Edit HUD", tint = EngineViolet, modifier = Modifier.size(15.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("HUD", style = MaterialTheme.typography.labelSmall, color = EngineViolet, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(9.dp),
                                    color = if (isPlaytest) EngineAmber else EngineCyan,
                                    modifier = Modifier
                                        .padding(end = 4.dp)
                                        .clickable {
                                            val next = !isPlaytest
                                            if (next) {
                                                val ok = renderer.resetPlaytestFromSpawn(project.activeHomeHouseId)
                                                if (!ok) {
                                                    viewModel.showToast("Place a Spawn Point first before pressing PLAY!")
                                                    viewModel.setPanel(EditorPanel.ASSETS)
                                                    return@clickable
                                                }
                                                showStartupSplash = true
                                                isStartUiPreviewOnly = false
                                                showFullMap = false
                                                missionWinInfo = null
                                                showStartUiOverlay = project.startUiEnabled
                                                soundEngine.startBgmIfPlaying()
                                            } else {
                                                showSmrPhone = false
                                                showStartupSplash = false
                                                showStartUiOverlay = false
                                                showFullMap = false
                                                missionWinInfo = null
                                                isStartUiPreviewOnly = false
                                                soundEngine.stopLoops()
                                            }
                                            viewModel.setPlaytest(next)
                                        }
                                        .testTag("toggle_playtest_btn")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = if (isPlaytest) Icons.Default.Edit else Icons.Default.PlayArrow,
                                            contentDescription = if (isPlaytest) "Edit" else "Play",
                                            tint = ObsidianVoid,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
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
                    }

                    if (showHudEditor) {
                        HudEditorBar(
                            selectedElement = selectedHudElement,
                            draftLayout = draftHudLayout,
                            onScaleChange = { nextScale ->
                                draftHudLayout = when (selectedHudElement) {
                                    "JOYSTICK" -> draftHudLayout.copy(joystick = draftHudLayout.joystick.copy(scale = nextScale))
                                    "ACTIONS" -> draftHudLayout.copy(actions = draftHudLayout.actions.copy(scale = nextScale))
                                    else -> draftHudLayout.copy(phone = draftHudLayout.phone.copy(scale = nextScale))
                                }
                            },
                            onReset = { draftHudLayout = HudLayout() },
                            onCancel = { viewModel.setShowHudEditor(false) },
                            onSave = {
                                viewModel.saveHudLayout(draftHudLayout)
                                viewModel.setShowHudEditor(false)
                            },
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        )
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            if (project.showCullingMap) {
                                ChunkCullingMinimap(
                                    telemetry = telemetry,
                                    missions = missions,
                                    onClick = if (isPlaytest) ({ showFullMap = true }) else null
                                )
                            } else {
                                Spacer(Modifier.width(1.dp))
                            }

                            if (!isPlaytest) {
                                RightSideAiActionRail(
                                    selectedObject = selectedObj,
                                    isAiBusy = isAiBusy,
                                    showRigOverlay = showRigOverlay,
                                    onAiAutoRig = { obj ->
                                        renderer.focusOnObject(obj)
                                        renderer.requestSnapshot { bmp -> viewModel.runAiAutoRig(obj, bmp) }
                                    },
                                    onAiEnhanceCar = { obj ->
                                        renderer.focusOnObject(obj)
                                        renderer.requestSnapshot { bmp -> viewModel.runAiEnhanceVehicle(obj, bmp) }
                                    },
                                    onPromptIsCar = { obj -> viewModel.promptIsThisACar(obj) },
                                    onToggleRigOverlay = { viewModel.toggleRigOverlay() }
                                )
                            } else {
                                Column(
                                    horizontalAlignment = Alignment.End,
                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    PlaytestStatusHud(
                                        telemetry = telemetry,
                                        playerCash = project.playerCash
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = SlatePanelGlass,
                                        border = BorderStroke(1.dp, SlateHairline)
                                    ) {
                                        Text(
                                            text = "${telemetry.activeAnim.label.uppercase()}${if (telemetry.isSwimming) " • SWIM" else ""}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = EngineCyan,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                        )
                                    }
                                }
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
                        .padding(top = 56.dp)
                )

                // Bottom Overlay: Playtest HUD vs Editor Dock
                if (isPlaytest) {
                    if (showSmrPhone) {
                        DraggableHudBox(
                            label = "SMR PHONE",
                            offsetX = activeHud.phone.offsetX,
                            offsetY = activeHud.phone.offsetY,
                            scale = activeHud.phone.scale,
                            editMode = showHudEditor,
                            isSelected = selectedHudElement == "PHONE",
                            onSelect = { selectedHudElement = "PHONE" },
                            onDragDelta = { dx, dy ->
                                draftHudLayout = draftHudLayout.copy(
                                    phone = draftHudLayout.phone.copy(
                                        offsetX = (draftHudLayout.phone.offsetX + dx).coerceIn(-520f, 120f),
                                        offsetY = (draftHudLayout.phone.offsetY + dy).coerceIn(-200f, 200f)
                                    )
                                )
                            },
                            modifier = Modifier
                                .align(Alignment.CenterEnd)
                                .padding(end = 18.dp)
                        ) {
                            SmrMobilePhoneOverlay(
                                project = project,
                                telemetry = telemetry,
                                missions = missions,
                                houses = houses,
                                onStartMission = { m -> renderer.startMissionFromPhone(m.id) },
                                onAbortMission = { renderer.abortActiveMission() },
                                onBuyOrSelectHouse = { house ->
                                    viewModel.buyOrSelectSafeHouse(house) { hx, hy, hz, yaw ->
                                        renderer.teleportToCoordinates(hx, hy, hz, yaw)
                                    }
                                },
                                onSelectSkyPhase = { phase -> viewModel.updateSkyPhase(phase) },
                                onEnterNearestCar = {
                                    val carName = renderer.summonAndEnterNearestCar()
                                    if (carName != null) viewModel.showMissionBanner("Entered $carName!", false)
                                    else viewModel.showMissionBanner("No vehicles in scene yet.", false)
                                },
                                onAddCustomApp = { title, msg, colorHex -> viewModel.addCustomPhoneApp(title, msg, colorHex) },
                                onDeleteCustomApp = { id -> viewModel.deleteCustomPhoneApp(id) },
                                onCustomAppLaunch = { app ->
                                    if (app.message.isNotBlank()) viewModel.showMissionBanner("${app.title}: ${app.message}", false)
                                },
                                onSavePhoneHtml = { html -> viewModel.saveCustomPhoneHtml(context, html) },
                                onResetPhoneHtml = { viewModel.resetCustomPhoneHtml() },
                                onClose = { showSmrPhone = false }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .padding(horizontal = 18.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        DraggableHudBox(
                            label = "JOYSTICK",
                            offsetX = activeHud.joystick.offsetX,
                            offsetY = activeHud.joystick.offsetY,
                            scale = activeHud.joystick.scale,
                            editMode = showHudEditor,
                            isSelected = selectedHudElement == "JOYSTICK",
                            onSelect = { selectedHudElement = "JOYSTICK" },
                            onDragDelta = { dx, dy ->
                                draftHudLayout = draftHudLayout.copy(
                                    joystick = draftHudLayout.joystick.copy(
                                        offsetX = (draftHudLayout.joystick.offsetX + dx).coerceIn(-60f, 520f),
                                        offsetY = (draftHudLayout.joystick.offsetY + dy).coerceIn(-280f, 40f)
                                    )
                                )
                            }
                        ) {
                            VirtualJoystick(
                                customKnobImagePath = project.customIconFor(MobileControlSlot.JOYSTICK),
                                enabled = !showHudEditor,
                                onVectorChange = { vx, vy ->
                                    renderer.joyX = vx
                                    renderer.joyY = vy
                                }
                            )
                        }

                        DraggableHudBox(
                            label = "ACTIONS",
                            offsetX = activeHud.actions.offsetX,
                            offsetY = activeHud.actions.offsetY,
                            scale = activeHud.actions.scale,
                            editMode = showHudEditor,
                            isSelected = selectedHudElement == "ACTIONS",
                            onSelect = { selectedHudElement = "ACTIONS" },
                            onDragDelta = { dx, dy ->
                                draftHudLayout = draftHudLayout.copy(
                                    actions = draftHudLayout.actions.copy(
                                        offsetX = (draftHudLayout.actions.offsetX + dx).coerceIn(-520f, 60f),
                                        offsetY = (draftHudLayout.actions.offsetY + dy).coerceIn(-280f, 40f)
                                    )
                                )
                            }
                        ) {
                            PlaytestActionCluster(
                                telemetry = telemetry,
                                customControlIcons = project.customControlIcons,
                                controlsEnabled = !showHudEditor,
                                onOpenPhone = { showSmrPhone = !showSmrPhone },
                                onJump = { renderer.wantsJump = true },
                                onPunch = { renderer.triggerPunch() },
                                onShoot = { renderer.triggerShoot() },
                                onBrakeChange = { br -> renderer.wantsBrake = br },
                                onToggleCrouch = { renderer.wantsCrouch = !renderer.wantsCrouch },
                                onToggleLookUp = { renderer.wantsLookUp = !renderer.wantsLookUp },
                                onToggleRun = { renderer.wantsRun = !renderer.wantsRun },
                                onToggleCar = {
                                    val entered = renderer.toggleEnterExitVehicle()
                                    if (entered != null) viewModel.showMissionBanner("Driving $entered", false)
                                },
                                onToggleTurbo = { renderer.wantsTurbo = !renderer.wantsTurbo }
                            )
                        }
                    }

                    // Animated "MADE WITH FAYSAL OWGE" Splash Overlay
                    if (showStartupSplash) {
                        MadeWithSplashOverlay(
                            gameName = project.exportGameName?.takeIf { it.isNotBlank() } ?: project.name,
                            logoPath = project.exportLogoPath,
                            onFinished = { showStartupSplash = false }
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .align(Alignment.BottomCenter)
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SnackbarHost(hostState = snackbarHostState)

                        AnimatedContent(targetState = activePanel, label = "editor_drawer") { panel ->
                            if (panel != EditorPanel.NONE) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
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
                                            cameraX = renderer.focusX,
                                            cameraZ = renderer.focusZ,
                                            previewAnim = previewAnim,
                                            onPreviewAnim = { viewModel.setPreviewAnim(it) },
                                            onRename = { nextName -> selectedObj?.let { viewModel.renameObject(it, nextName) } },
                                            onNudge = { dx, dy, dz, dRot, dScale -> viewModel.nudgeSelected(dx, dy, dz, dRot, dScale) },
                                            onSetScale = { nextScale -> selectedObj?.let { viewModel.setObjectScale(it, nextScale) } },
                                            onToggleWaterVolume = { enabled -> selectedObj?.let { viewModel.setObjectWaterVolume(it, enabled) } },
                                            onToggleNpcMode = { enabled -> selectedObj?.let { viewModel.setNpcMode(it, enabled) } },
                                            onAddNpcWaypointHere = { selectedObj?.let { viewModel.addNpcWaypoint(it, renderer.focusX, renderer.focusZ) } },
                                            onClearNpcWaypoints = { selectedObj?.let { viewModel.clearNpcWaypoints(it) } },
                                            onUpdateSafeHouse = { enabled, price, sx, sy, sz ->
                                                selectedObj?.let { viewModel.updateSafeHouse(it, enabled, price, sx, sy, sz) }
                                            },
                                            onUploadHouseImage = {
                                                housePhotoPickerLauncher.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                )
                                            },
                                            onColorChange = { hex -> selectedObj?.let { viewModel.updateObjectColor(it, hex) } },
                                            onToggleCollider = { selectedObj?.let { viewModel.toggleObjectCollider(it) } },
                                            onDuplicate = { viewModel.duplicateSelected() },
                                            onDelete = { viewModel.deleteSelected() },
                                            onFocusCamera = { selectedObj?.let { renderer.focusOnObject(it) } },
                                            onPromptIsCar = { selectedObj?.let { viewModel.promptIsThisACar(it) } }
                                        )
                                        EditorPanel.MISSIONS -> MissionsDrawerPanel(
                                            missions = missions,
                                            playerX = renderer.focusX,
                                            playerZ = renderer.focusZ,
                                            isAiBusy = isAiBusy,
                                            onAddBankRobberyPreset = { viewModel.addBankRobberyPreset(renderer.focusX, renderer.focusZ) },
                                            onGenerateAiMission = { preset -> viewModel.generateAiMission(preset, renderer.focusX, renderer.focusZ) },
                                            onSaveMission = { id, title, preset, sx, sz, sMsg, fMsg, wps, reward, limit, auto ->
                                                viewModel.saveMission(id, title, preset, sx, sz, sMsg, fMsg, wps, reward, limit, auto)
                                            },
                                            onDeleteMission = { viewModel.deleteMission(it) }
                                        )
                                        EditorPanel.CONTROLS -> ControlsDrawerPanel(
                                            project = project,
                                            onOpenHudEditor = {
                                                val ok = renderer.resetPlaytestFromSpawn(project.activeHomeHouseId)
                                                if (!ok) {
                                                    viewModel.showToast("Place a Spawn Point first to edit HUD in Play mode!")
                                                    viewModel.setPanel(EditorPanel.ASSETS)
                                                } else {
                                                    draftHudLayout = project.parsedHudLayout
                                                    showSmrPhone = true
                                                    viewModel.setPlaytest(true)
                                                    viewModel.setShowHudEditor(true)
                                                }
                                            },
                                            onPickControlImage = { slot ->
                                                pendingControlSlot = slot
                                                controlIconPickerLauncher.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                )
                                            },
                                            onResetControlImage = { slot -> viewModel.resetControlIcon(slot) }
                                        )
                                        EditorPanel.START_UI -> StartUiDrawerPanel(
                                            project = project,
                                            onToggleEnabled = { enabled ->
                                                viewModel.updateStartUiSettings(enabled, project.startUiPresetEnum)
                                            },
                                            onSelectPreset = { preset ->
                                                viewModel.updateStartUiSettings(true, preset)
                                            },
                                            onPickBackground = {
                                                startUiBgPickerLauncher.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                )
                                            },
                                            onClearBackground = { viewModel.clearStartUiBackground() },
                                            onPreview = {
                                                renderer.lobbyYawDeg = 0f
                                                isStartUiPreviewOnly = true
                                                showStartUiOverlay = true
                                            }
                                        )
                                        EditorPanel.SOUND -> SoundDrawerPanel(
                                            project = project,
                                            onPreviewSound = { slot ->
                                                soundEngine.playOneShot(slot)
                                                viewModel.showToast("Playing ${slot.label}...")
                                            },
                                            onUploadSound = { slot ->
                                                pendingSoundSlot = slot
                                                audioPickerLauncher.launch(arrayOf("audio/*"))
                                            },
                                            onResetSound = { slot -> viewModel.resetCustomSound(slot) }
                                        )
                                        EditorPanel.SKY_GFX -> SkyAndGraphicsDrawerPanel(
                                            project = project,
                                            currentHour = renderer.timeOfDayHours,
                                            onSelectSkyPhase = { viewModel.updateSkyPhase(it) },
                                            onSetTimeOfDay = { h ->
                                                renderer.timeOfDayHours = h
                                                viewModel.updateProjectFlag("timeOfDayHours", h.toDouble())
                                            },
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
                                        EditorPanel.GAMEPLAY -> GameplaySystemsDrawerPanel(
                                            project = project,
                                            onSaveSettings = { hp, pol, cash ->
                                                viewModel.updateGameplaySettings(hp, pol, cash)
                                            },
                                            onImportPoliceModel = {
                                                policeModelPickerLauncher.launch(arrayOf("*/*"))
                                            },
                                            onClearPoliceModel = {
                                                viewModel.clearPoliceModel()
                                            }
                                        )
                                        EditorPanel.EXPORT -> ExportDrawerPanel(
                                            project = project,
                                            objects = objects,
                                            missions = missions,
                                            onPickLogo = {
                                                exportLogoPickerLauncher.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                 )
                                            },
                                            onSaveConfig = { gName, pkg -> viewModel.saveExportSettings(gName, pkg) },
                                            onBundleExported = { msg -> viewModel.showToast(msg) }
                                        )
                                        EditorPanel.NONE -> Unit
                                    }
                                }
                            }
                        }

                        // Compact Landscape Bottom Tool Dock (7 tabs)
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = SlatePanelGlass,
                            border = BorderStroke(1.dp, SlateHairline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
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
                                DockTabBtn(Icons.Default.Layers, "UI", activePanel == EditorPanel.START_UI, EngineCyan, "dock_start_ui_btn") {
                                    viewModel.setPanel(EditorPanel.START_UI)
                                }
                                DockTabBtn(Icons.Default.GraphicEq, "Sound", activePanel == EditorPanel.SOUND, EngineAmber, "dock_sound_btn") {
                                    viewModel.setPanel(EditorPanel.SOUND)
                                }
                                DockTabBtn(Icons.Default.WbSunny, "Sky/GFX", activePanel == EditorPanel.SKY_GFX, EngineEmerald, "dock_sky_btn") {
                                    viewModel.setPanel(EditorPanel.SKY_GFX)
                                }
                                DockTabBtn(Icons.Default.LocalPolice, "Gameplay", activePanel == EditorPanel.GAMEPLAY, EngineEmerald, "dock_gameplay_btn") {
                                    viewModel.setPanel(EditorPanel.GAMEPLAY)
                                }
                                DockTabBtn(Icons.Default.Archive, "Export", activePanel == EditorPanel.EXPORT, EngineViolet, "dock_export_btn") {
                                    viewModel.setPanel(EditorPanel.EXPORT)
                                }
                            }
                        }
                    }
                }

                if (showStartUiOverlay && !showStartupSplash) {
                    GameStartUiOverlay(
                        gameName = project.exportGameName?.takeIf { it.isNotBlank() } ?: project.name,
                        preset = project.startUiPresetEnum,
                        bgPath = project.startUiBgPath,
                        isPreviewOnly = isStartUiPreviewOnly,
                        onRotate360 = { deltaDeg ->
                            renderer.lobbyYawDeg = (renderer.lobbyYawDeg + deltaDeg) % 360f
                        },
                        onStartClick = {
                            showStartUiOverlay = false
                            isStartUiPreviewOnly = false
                        },
                        onClosePreview = {
                            showStartUiOverlay = false
                            isStartUiPreviewOnly = false
                        }
                    )
                }

                if (isPlaytest && !showStartupSplash && !showStartUiOverlay) {
                    if (showFullMap) {
                        FullInteractiveMapOverlay(
                            telemetry = telemetry,
                            onSetGpsTarget = { x, z, lbl ->
                                renderer.setGpsTarget(x, z, lbl)
                                viewModel.showToast("GPS marked: $lbl")
                            },
                            onClearGps = { renderer.clearGpsTarget() },
                            onClose = { showFullMap = false }
                        )
                    }
                    missionWinInfo?.let { win ->
                        MissionPassedOverlay(
                            winInfo = win,
                            onContinue = { missionWinInfo = null }
                        )
                    }
                    if (telemetry.isDead) {
                        DeathScreenOverlay(
                            npcKills = telemetry.npcKills,
                            wantedStars = telemetry.wantedStars,
                            onRespawn = {
                                missionWinInfo = null
                                renderer.respawnPlayer(project.activeHomeHouseId)
                            }
                        )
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
        shape = RoundedCornerShape(10.dp),
        color = if (active) accent.copy(alpha = 0.22f) else Color.Transparent,
        border = if (active) BorderStroke(1.dp, accent.copy(alpha = 0.6f)) else null,
        modifier = Modifier
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) accent else InkSecondary,
                modifier = Modifier.size(18.dp)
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
