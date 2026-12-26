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
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Smartphone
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.offset
import coil.compose.AsyncImage
import com.example.data.CharacterAnim
import com.example.data.EngineTelemetry
import com.example.data.GameMission
import com.example.data.MobileControlSlot
import com.example.data.ObjectCategory
import com.example.data.SceneObject
import com.example.engine.OpenWorldRenderer
import java.io.File
import kotlin.math.roundToInt
import com.example.ui.theme.EngineAmber
import com.example.ui.theme.EngineCyan
import com.example.ui.theme.EngineEmerald
import com.example.ui.theme.EngineViolet
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SlateHairline
import com.example.ui.theme.SlatePanelGlass
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** Live GTA-style top-left radar showing 5x5 streaming chunks, frustum view cone & mission markers. */
@Composable
fun ChunkCullingMinimap(
    telemetry: EngineTelemetry,
    missions: List<GameMission>,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = SlatePanelGlass,
        border = BorderStroke(1.dp, SlateHairline),
        modifier = modifier.size(106.dp)
    ) {
        Box(modifier = Modifier.fillMaxSize().padding(6.dp)) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cells = 5
                val cellW = size.width / cells
                val cellH = size.height / cells

                for (chunk in telemetry.activeChunks) {
                    val col = chunk.cx + OpenWorldRenderer.GRID_HALF
                    val row = OpenWorldRenderer.GRID_HALF - chunk.cz
                    if (col in 0 until cells && row in 0 until cells) {
                        val color = when {
                            chunk.visibleInFrustum -> EngineEmerald.copy(alpha = 0.42f)
                            chunk.loaded -> EngineAmber.copy(alpha = 0.22f)
                            else -> Color(0xFF1E293B).copy(alpha = 0.4f)
                        }
                        drawRect(
                            color = color,
                            topLeft = Offset(col * cellW + 1f, row * cellH + 1f),
                            size = Size(cellW - 2f, cellH - 2f)
                        )
                    }
                }

                // Player position & frustum cone
                val worldSpan = cells * OpenWorldRenderer.CHUNK_SIZE
                val px = ((telemetry.playerX + worldSpan * 0.5f) / worldSpan).coerceIn(0f, 1f) * size.width
                val py = ((worldSpan * 0.5f - telemetry.playerZ) / worldSpan).coerceIn(0f, 1f) * size.height

                val yawRad = Math.toRadians(telemetry.cameraYawDeg.toDouble()).toFloat()
                val dirX = -sin(yawRad)
                val dirY = cos(yawRad)
                val coneLen = size.width * 0.36f
                val spread = 0.52f
                val leftAngle = yawRad - spread
                val rightAngle = yawRad + spread
                val path = Path().apply {
                    moveTo(px, py)
                    lineTo(px - sin(leftAngle) * coneLen, py + cos(leftAngle) * coneLen)
                    lineTo(px + dirX * coneLen * 1.1f, py + dirY * coneLen * 1.1f)
                    lineTo(px - sin(rightAngle) * coneLen, py + cos(rightAngle) * coneLen)
                    close()
                }
                drawPath(path, color = EngineCyan.copy(alpha = 0.28f))

                // Mission markers
                for (m in missions) {
                    val mx = ((m.startX.toFloat() + worldSpan * 0.5f) / worldSpan).coerceIn(0f, 1f) * size.width
                    val my = ((worldSpan * 0.5f - m.startZ.toFloat()) / worldSpan).coerceIn(0f, 1f) * size.height
                    drawCircle(EngineAmber, radius = 3.5f, center = Offset(mx, my))
                }

                drawCircle(Color.White, radius = 4f, center = Offset(px, py))
                drawCircle(EngineCyan, radius = 2.4f, center = Offset(px, py))
            }
            Text(
                text = "CULL ${telemetry.culledChunks}",
                style = MaterialTheme.typography.labelSmall,
                color = EngineEmerald,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .background(ObsidianVoid.copy(alpha = 0.72f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.dp, vertical = 1.dp)
            )
        }
    }
}

/** Right-side prominent AI Feature button rail requested by user for Auto-Rigging & Car Wheel Enhancement. */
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
                            text = "Bones",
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
            else -> {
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
            .width(78.dp)
            .clickable(enabled = !busy, onClick = onClick)
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier
                .background(brush)
                .padding(horizontal = 8.dp, vertical = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                if (busy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = ObsidianVoid,
                        strokeWidth = 2.5.dp
                    )
                } else {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = ObsidianVoid,
                        modifier = Modifier.size(22.dp)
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

/** Smooth virtual thumb joystick for mobile playtest movement & car steering. Supports custom uploaded knob image. */
@Composable
fun VirtualJoystick(
    customKnobImagePath: String? = null,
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
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragEnd = {
                        knobOffset = Offset.Zero
                        onVectorChange(0f, 0f)
                    },
                    onDragCancel = {
                        knobOffset = Offset.Zero
                        onVectorChange(0f, 0f)
                    }
                ) { change, dragAmount ->
                    change.consume()
                    val candidate = knobOffset + dragAmount
                    val len = hypot(candidate.x, candidate.y)
                    knobOffset = if (len > maxRadiusPx) {
                        Offset(candidate.x / len * maxRadiusPx, candidate.y / len * maxRadiusPx)
                    } else candidate
                    onVectorChange(
                        (knobOffset.x / maxRadiusPx).coerceIn(-1f, 1f),
                        (-knobOffset.y / maxRadiusPx).coerceIn(-1f, 1f)
                    )
                }
            }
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

/** Playtest controls on the right: SMR Phone, Jump, Crouch/Sit, Look Up, Run, Enter/Exit Car, Nitro. */
@Composable
fun PlaytestActionCluster(
    telemetry: EngineTelemetry,
    customControlIcons: Map<String, String> = emptyMap(),
    onOpenPhone: () -> Unit,
    onJump: () -> Unit,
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
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (inCar) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = SlatePanelGlass,
                border = BorderStroke(1.dp, EngineCyan.copy(alpha = 0.6f))
            ) {
                Text(
                    text = "${telemetry.vehicleSpeedKmh} KM/H",
                    style = MaterialTheme.typography.titleMedium,
                    color = EngineCyan,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PlayBtn(
                icon = Icons.Default.Smartphone,
                label = "SMR",
                tint = EngineCyan,
                customImagePath = customControlIcons[MobileControlSlot.PHONE.key],
                onClick = onOpenPhone,
                testTag = "play_smr_phone_btn"
            )
            PlayBtn(
                icon = Icons.Default.DirectionsCar,
                label = if (inCar) "EXIT" else "CAR",
                tint = EngineAmber,
                customImagePath = customControlIcons[MobileControlSlot.CAR.key],
                onClick = onToggleCar,
                testTag = "play_car_btn"
            )
            PlayBtn(
                icon = if (inCar) Icons.Default.Bolt else Icons.Default.DirectionsRun,
                label = if (inCar) "NITRO" else "RUN",
                tint = if (inCar) EngineViolet else EngineEmerald,
                customImagePath = customControlIcons[MobileControlSlot.RUN.key],
                onClick = if (inCar) onToggleTurbo else onToggleRun,
                testTag = "play_run_btn"
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PlayBtn(
                icon = Icons.Default.Visibility,
                label = "UP",
                tint = Color(0xFF94A3B8),
                customImagePath = customControlIcons[MobileControlSlot.LOOKUP.key],
                onClick = onToggleLookUp,
                testTag = "play_lookup_btn"
            )
            PlayBtn(
                icon = Icons.Default.AccessibilityNew,
                label = "SIT",
                tint = Color(0xFF94A3B8),
                customImagePath = customControlIcons[MobileControlSlot.CROUCH.key],
                onClick = onToggleCrouch,
                testTag = "play_crouch_btn"
            )
            PlayBtn(
                icon = Icons.Default.ArrowUpward,
                label = if (telemetry.isSwimming) "SWIM" else "JUMP",
                tint = EngineCyan,
                customImagePath = customControlIcons[MobileControlSlot.JUMP.key],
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
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        shape = CircleShape,
        color = SlatePanelGlass,
        border = BorderStroke(1.5.dp, tint.copy(alpha = 0.7f)),
        modifier = Modifier
            .size(54.dp)
            .clickable(onClick = onClick)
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
                Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(19.dp))
                Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White)
            }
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
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Flag, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = msg,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White
                )
            }
        }
    }
}
