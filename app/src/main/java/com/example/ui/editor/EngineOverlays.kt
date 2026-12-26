package com.example.ui.editor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.DirectionsRun
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.SportsMma
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.EngineTelemetry
import com.example.data.GameMission
import com.example.data.MobileControlSlot
import com.example.data.ObjectCategory
import com.example.data.SceneObject
import com.example.engine.OpenWorldRenderer
import com.example.ui.theme.EngineAmber
import com.example.ui.theme.EngineCyan
import com.example.ui.theme.EngineEmerald
import com.example.ui.theme.EngineViolet
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SlateHairline
import com.example.ui.theme.SlatePanelGlass
import java.io.File
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/** Live overhead top-down radar showing chunks, Banks ($), Safe Houses (H), Police, Vehicles, GPS pin & tap-to-expand. */
@Composable
fun ChunkCullingMinimap(
    telemetry: EngineTelemetry,
    missions: List<GameMission>,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = SlatePanelGlass,
        border = BorderStroke(1.2.dp, EngineCyan.copy(alpha = 0.65f)),
        modifier = modifier
            .size(96.dp)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .testTag("minimap_radar")
    ) {
        Box(modifier = Modifier.fillMaxSize().padding(5.dp)) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cells = 5
                val cellW = size.width / cells
                val cellH = size.height / cells

                for (chunk in telemetry.activeChunks) {
                    val col = chunk.cx + OpenWorldRenderer.GRID_HALF
                    val row = OpenWorldRenderer.GRID_HALF - chunk.cz
                    if (col in 0 until cells && row in 0 until cells) {
                        val color = when {
                            chunk.visibleInFrustum -> EngineEmerald.copy(alpha = 0.34f)
                            chunk.loaded -> EngineAmber.copy(alpha = 0.16f)
                            else -> Color(0xFF1E293B).copy(alpha = 0.35f)
                        }
                        drawRect(
                            color = color,
                            topLeft = Offset(col * cellW + 1f, row * cellH + 1f),
                            size = Size(cellW - 2f, cellH - 2f)
                        )
                    }
                }

                val worldSpan = cells * OpenWorldRenderer.CHUNK_SIZE
                fun toPt(wx: Float, wz: Float): Offset = Offset(
                    ((wx + worldSpan * 0.5f) / worldSpan).coerceIn(0f, 1f) * size.width,
                    ((worldSpan * 0.5f - wz) / worldSpan).coerceIn(0f, 1f) * size.height
                )

                val pPt = toPt(telemetry.playerX, telemetry.playerZ)

                // GPS target route line
                val gx = telemetry.gpsTargetX
                val gz = telemetry.gpsTargetZ
                if (gx != null && gz != null) {
                    val gPt = toPt(gx, gz)
                    drawLine(Color(0xFFF472B6), pPt, gPt, strokeWidth = 2.5f)
                    drawCircle(Color(0xFFF472B6), radius = 4.5f, center = gPt)
                }

                // Live overhead landmarks (Bank, House, Police, Vehicle)
                for (e in telemetry.mapEntities) {
                    val pt = toPt(e.x, e.z)
                    when (e.kind) {
                        "BANK" -> drawCircle(Color(0xFFFACC15), radius = 5.5f, center = pt)
                        "HOUSE" -> drawCircle(EngineEmerald, radius = 4.5f, center = pt)
                        "POLICE" -> drawCircle(Color(0xFFEF4444), radius = 4.0f, center = pt)
                        "VEHICLE" -> drawCircle(EngineCyan, radius = 2.8f, center = pt)
                    }
                }

                for (m in missions) {
                    if (m.id in telemetry.completedMissionIds) continue
                    drawCircle(EngineAmber, radius = 3.5f, center = toPt(m.startX.toFloat(), m.startZ.toFloat()))
                }

                // View frustum cone
                val yawRad = Math.toRadians(telemetry.cameraYawDeg.toDouble()).toFloat()
                val dirX = -sin(yawRad)
                val dirY = cos(yawRad)
                val coneLen = size.width * 0.30f
                val spread = 0.50f
                val path = Path().apply {
                    moveTo(pPt.x, pPt.y)
                    lineTo(pPt.x - sin(yawRad - spread) * coneLen, pPt.y + cos(yawRad - spread) * coneLen)
                    lineTo(pPt.x + dirX * coneLen * 1.1f, pPt.y + dirY * coneLen * 1.1f)
                    lineTo(pPt.x - sin(yawRad + spread) * coneLen, pPt.y + cos(yawRad + spread) * coneLen)
                    close()
                }
                drawPath(path, color = EngineCyan.copy(alpha = 0.25f))

                drawCircle(Color.White, radius = 4.0f, center = pPt)
                drawCircle(EngineCyan, radius = 2.2f, center = pPt)
            }
            Text(
                text = if (onClick != null) "MAP" else "CULL ${telemetry.culledChunks}",
                style = MaterialTheme.typography.labelSmall,
                color = EngineCyan,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .background(ObsidianVoid.copy(alpha = 0.78f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 5.dp, vertical = 1.dp)
            )
        }
    }
}

/** Right-side prominent AI Feature button rail in Editor mode only. */
@Composable
fun RightSideAiActionRail(
    selectedObject: SceneObject?,
    isAiBusy: Boolean,
    showRigOverlay: Boolean,
    onAiAutoRig: (SceneObject) -> Unit,
    onAiEnhanceCar: (SceneObject) -> Unit,
    onPromptIsCar: (SceneObject) -> Unit,
    onToggleRigOverlay: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (selectedObject == null) return@Column

        when {
            selectedObject.categoryEnum == ObjectCategory.CHARACTER -> {
                AiActionButton(
                    title = "AI Feature",
                    subtitle = if (selectedObject.aiRigReady) "Re-Rig" else "Auto-Rig",
                    icon = Icons.Default.AutoAwesome,
                    brush = Brush.verticalGradient(listOf(EngineViolet, EngineCyan)),
                    busy = isAiBusy,
                    testTag = "ai_auto_rig_button",
                    onClick = { onAiAutoRig(selectedObject) }
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (showRigOverlay) EngineCyan.copy(alpha = 0.22f) else SlatePanelGlass,
                    border = BorderStroke(1.dp, if (showRigOverlay) EngineCyan else SlateHairline),
                    modifier = Modifier
                        .clickable(onClick = onToggleRigOverlay)
                        .testTag("toggle_rig_overlay_btn")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Default.AccessibilityNew,
                            contentDescription = "Skeleton Overlay",
                            tint = if (showRigOverlay) EngineCyan else Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (showRigOverlay) "Hide Rig" else "Show Rig",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (showRigOverlay) EngineCyan else Color.White
                        )
                    }
                }
            }
            selectedObject.vehicleConfirmed || selectedObject.categoryEnum == ObjectCategory.VEHICLE -> {
                AiActionButton(
                    title = "AI Button",
                    subtitle = if (selectedObject.aiCarReady) "Tuned" else "Enhance Car",
                    icon = Icons.Default.DirectionsCar,
                    brush = Brush.verticalGradient(listOf(EngineCyan, EngineEmerald)),
                    busy = isAiBusy,
                    testTag = "ai_car_enhance_button",
                    onClick = { onAiEnhanceCar(selectedObject) }
                )
            }
            selectedObject.categoryEnum != ObjectCategory.SPAWN &&
                selectedObject.categoryEnum != ObjectCategory.BANK &&
                selectedObject.categoryEnum != ObjectCategory.HOUSE &&
                selectedObject.categoryEnum != ObjectCategory.WATER &&
                selectedObject.categoryEnum != ObjectCategory.ROAD -> {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SlatePanelGlass,
                    border = BorderStroke(1.dp, EngineAmber.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .clickable { onPromptIsCar(selectedObject) }
                        .testTag("mark_as_car_button")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Default.HelpOutline,
                            contentDescription = "Is this a car?",
                            tint = EngineAmber,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Car?",
                            style = MaterialTheme.typography.labelSmall,
                            color = EngineAmber
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AiActionButton(
    title: String,
    subtitle: String,
    icon: ImageVector,
    brush: Brush,
    busy: Boolean,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        shadowElevation = 8.dp,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.45f)),
        modifier = Modifier
            .width(82.dp)
            .clickable(enabled = !busy, onClick = onClick)
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier
                .background(brush)
                .padding(horizontal = 8.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = ObsidianVoid,
                        strokeWidth = 2.5.dp
                    )
                } else {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = ObsidianVoid,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall,
                    color = ObsidianVoid,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = ObsidianVoid.copy(alpha = 0.85f),
                    textAlign = TextAlign.Center,
                    maxLines = 1
                )
            }
        }
    }
}

/**
 * Wrapper that applies saved HUD offset & scale, and when [editMode] is true lets
 * the user drag the element anywhere across the landscape screen.
 */
@Composable
fun DraggableHudBox(
    label: String,
    offsetX: Float,
    offsetY: Float,
    scale: Float,
    editMode: Boolean,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onDragDelta: (Float, Float) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Box(
        modifier = modifier
            .offset { IntOffset(offsetX.roundToInt(), offsetY.roundToInt()) }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(
                if (editMode) {
                    Modifier
                        .background(
                            if (isSelected) EngineCyan.copy(alpha = 0.14f) else ObsidianVoid.copy(alpha = 0.25f),
                            RoundedCornerShape(16.dp)
                        )
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { onSelect() }
                            ) { change, dragAmount ->
                                change.consume()
                                onDragDelta(dragAmount.x, dragAmount.y)
                            }
                        }
                        .clickable { onSelect() }
                } else {
                    Modifier
                }
            )
    ) {
        content()
        if (editMode) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (isSelected) EngineCyan else EngineAmber,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = (-14).dp)
            ) {
                Text(
                    text = "DRAG: $label (${"%.1f".format(scale)}x)",
                    style = MaterialTheme.typography.labelSmall,
                    color = ObsidianVoid,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}

/**
 * True MULTI-TOUCH virtual thumb joystick.
 * Tracks only the exact [down.id] pointer that touched inside the joystick circle,
 * allowing simultaneous action button presses & camera drags with additional fingers.
 */
@Composable
fun VirtualJoystick(
    customKnobImagePath: String? = null,
    enabled: Boolean = true,
    onVectorChange: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    var knobOffset by remember { mutableStateOf(Offset.Zero) }
    val maxRadiusPx = 92f

    Box(
        modifier = modifier
            .size(124.dp)
            .clip(CircleShape)
            .background(SlatePanelGlass.copy(alpha = 0.72f))
            .then(
                if (enabled) {
                    Modifier.pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            val activeId = down.id
                            val center = Offset(size.width / 2f, size.height / 2f)

                            fun applyPosition(pos: Offset) {
                                val delta = pos - center
                                val len = hypot(delta.x, delta.y)
                                knobOffset = if (len > maxRadiusPx) {
                                    Offset(delta.x / len * maxRadiusPx, delta.y / len * maxRadiusPx)
                                } else {
                                    delta
                                }
                                onVectorChange(
                                    (knobOffset.x / maxRadiusPx).coerceIn(-1f, 1f),
                                    (-knobOffset.y / maxRadiusPx).coerceIn(-1f, 1f)
                                )
                            }

                            applyPosition(down.position)

                            while (true) {
                                val event = awaitPointerEvent()
                                val match = event.changes.firstOrNull { it.id == activeId }
                                if (match == null || match.changedToUpIgnoreConsumed()) {
                                    match?.consume()
                                    break
                                }
                                if (match.positionChange() != Offset.Zero) {
                                    match.consume()
                                    applyPosition(match.position)
                                }
                            }
                            knobOffset = Offset.Zero
                            onVectorChange(0f, 0f)
                        }
                    }
                } else Modifier
            )
            .testTag("virtual_joystick"),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                color = EngineCyan.copy(alpha = 0.35f),
                radius = size.minDimension * 0.48f,
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 3f)
            )
            if (customKnobImagePath.isNullOrBlank()) {
                drawCircle(
                    color = EngineCyan.copy(alpha = 0.85f),
                    radius = size.minDimension * 0.21f,
                    center = center + knobOffset
                )
            }
        }
        if (!customKnobImagePath.isNullOrBlank()) {
            AsyncImage(
                model = File(customKnobImagePath),
                contentDescription = "Custom Joystick Knob",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .offset { IntOffset(knobOffset.x.roundToInt(), knobOffset.y.roundToInt()) }
                    .size(54.dp)
                    .clip(CircleShape)
            )
        }
    }
}

/**
 * Playtest controls cluster tailored for Landscape Mobile gameplay.
 * Supports true multi-touch simultaneous pressing via independent pointer targets.
 */
@Composable
fun PlaytestActionCluster(
    telemetry: EngineTelemetry,
    customControlIcons: Map<String, String> = emptyMap(),
    controlsEnabled: Boolean = true,
    onOpenPhone: () -> Unit,
    onJump: () -> Unit,
    onPunch: () -> Unit,
    onShoot: () -> Unit,
    onBrakeChange: (Boolean) -> Unit,
    onToggleCrouch: () -> Unit,
    onToggleLookUp: () -> Unit,
    onToggleRun: () -> Unit,
    onToggleCar: () -> Unit,
    onToggleTurbo: () -> Unit,
    modifier: Modifier = Modifier
) {
    val inCar = telemetry.drivingVehicleName != null
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        if (inCar) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = SlatePanelGlass,
                border = BorderStroke(1.dp, EngineCyan.copy(alpha = 0.6f))
            ) {
                Text(
                    text = "${telemetry.vehicleSpeedKmh} KM/H",
                    style = MaterialTheme.typography.labelLarge,
                    color = EngineCyan,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            PlayBtn(
                icon = Icons.Default.Smartphone,
                label = "SMR",
                tint = EngineCyan,
                customImagePath = customControlIcons[MobileControlSlot.PHONE.key],
                enabled = controlsEnabled,
                onClick = onOpenPhone,
                testTag = "play_smr_phone_btn"
            )
            PlayBtn(
                icon = Icons.Default.DirectionsCar,
                label = if (inCar) "EXIT" else "CAR",
                tint = EngineAmber,
                customImagePath = customControlIcons[MobileControlSlot.CAR.key],
                enabled = controlsEnabled,
                onClick = onToggleCar,
                testTag = "play_car_btn"
            )
            PlayBtn(
                icon = if (inCar) Icons.Default.Bolt else Icons.Default.DirectionsRun,
                label = if (inCar) "NITRO" else "RUN",
                tint = if (inCar) EngineViolet else EngineEmerald,
                customImagePath = customControlIcons[MobileControlSlot.RUN.key],
                enabled = controlsEnabled,
                onClick = if (inCar) onToggleTurbo else onToggleRun,
                testTag = "play_run_btn"
            )
            if (inCar) {
                HoldPlayBtn(
                    icon = Icons.Default.PanTool,
                    label = "BRAKE",
                    tint = Color(0xFFEF4444),
                    enabled = controlsEnabled,
                    onHoldChange = onBrakeChange,
                    testTag = "play_brake_btn"
                )
            } else {
                PlayBtn(
                    icon = Icons.Default.SportsMma,
                    label = "PUNCH",
                    tint = Color(0xFFF97316),
                    customImagePath = customControlIcons[MobileControlSlot.PUNCH.key],
                    enabled = controlsEnabled,
                    onClick = onPunch,
                    testTag = "play_punch_btn"
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            if (!inCar) {
                PlayBtn(
                    icon = Icons.Default.GpsFixed,
                    label = "SHOOT",
                    tint = Color(0xFFEF4444),
                    customImagePath = customControlIcons[MobileControlSlot.SHOOT.key],
                    enabled = controlsEnabled,
                    onClick = onShoot,
                    testTag = "play_shoot_btn"
                )
            }
            PlayBtn(
                icon = Icons.Default.Visibility,
                label = "UP",
                tint = Color(0xFF94A3B8),
                customImagePath = customControlIcons[MobileControlSlot.LOOKUP.key],
                enabled = controlsEnabled,
                onClick = onToggleLookUp,
                testTag = "play_lookup_btn"
            )
            PlayBtn(
                icon = Icons.Default.AccessibilityNew,
                label = "SIT",
                tint = Color(0xFF94A3B8),
                customImagePath = customControlIcons[MobileControlSlot.CROUCH.key],
                enabled = controlsEnabled,
                onClick = onToggleCrouch,
                testTag = "play_crouch_btn"
            )
            PlayBtn(
                icon = Icons.Default.ArrowUpward,
                label = if (telemetry.isSwimming) "SWIM" else "JUMP",
                tint = EngineCyan,
                customImagePath = customControlIcons[MobileControlSlot.JUMP.key],
                enabled = controlsEnabled,
                onClick = onJump,
                testTag = "play_jump_btn"
            )
        }
    }
}

@Composable
private fun PlayBtn(
    icon: ImageVector,
    label: String,
    tint: Color,
    customImagePath: String? = null,
    enabled: Boolean = true,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        shape = CircleShape,
        color = SlatePanelGlass,
        border = BorderStroke(1.5.dp, tint.copy(alpha = 0.72f)),
        modifier = Modifier
            .size(50.dp)
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag)
    ) {
        if (!customImagePath.isNullOrBlank()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                AsyncImage(
                    model = File(customImagePath),
                    contentDescription = label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().clip(CircleShape)
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(ObsidianVoid.copy(alpha = 0.65f))
                        .padding(vertical = 1.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White, maxLines = 1)
                }
            }
        } else {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(18.dp))
                Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White, maxLines = 1)
            }
        }
    }
}

@Composable
private fun HoldPlayBtn(
    icon: ImageVector,
    label: String,
    tint: Color,
    enabled: Boolean,
    onHoldChange: (Boolean) -> Unit,
    testTag: String
) {
    var pressed by remember { mutableStateOf(false) }
    Surface(
        shape = CircleShape,
        color = if (pressed) tint.copy(alpha = 0.35f) else SlatePanelGlass,
        border = BorderStroke(1.5.dp, tint),
        modifier = Modifier
            .size(50.dp)
            .then(
                if (enabled) {
                    Modifier.pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            val activeId = down.id
                            pressed = true
                            onHoldChange(true)
                            while (true) {
                                val event = awaitPointerEvent()
                                val match = event.changes.firstOrNull { it.id == activeId }
                                if (match == null || match.changedToUpIgnoreConsumed()) {
                                    match?.consume()
                                    break
                                }
                            }
                            pressed = false
                            onHoldChange(false)
                        }
                    }
                } else Modifier
            )
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(18.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White, maxLines = 1)
        }
    }
}

@Composable
fun MissionScreenBanner(
    banner: Pair<String, Boolean>?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = banner != null,
        enter = slideInVertically { -it } + fadeIn(),
        exit = slideOutVertically { -it } + fadeOut(),
        modifier = modifier
    ) {
        val (msg, completed) = banner ?: return@AnimatedVisibility
        val accent = if (completed) EngineEmerald else EngineAmber
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = ObsidianVoid.copy(alpha = 0.90f),
            border = BorderStroke(1.5.dp, accent),
            modifier = Modifier
                .padding(horizontal = 20.dp)
                .clickable(onClick = onDismiss)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Flag, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = msg,
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White
                )
            }
        }
    }
}
