package com.example.ui.editor

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AttachMoney
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocalPolice
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.EngineTelemetry
import com.example.data.GameProject
import com.example.data.MissionWinInfo
import com.example.engine.OpenWorldRenderer
import com.example.ui.theme.EngineAmber
import com.example.ui.theme.EngineCyan
import com.example.ui.theme.EngineEmerald
import com.example.ui.theme.EngineViolet
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SlateHairline
import com.example.ui.theme.SlatePanelGlass
import com.example.ui.theme.SlatePanelRaised
import java.io.File
import kotlin.math.cos
import kotlin.math.sin

/**
 * Compact Landscape Playtest HUD showing Health Bar, Balance ($ Cash), and 1★–5★ Wanted Police Stars.
 */
@Composable
fun PlaytestStatusHud(
    telemetry: EngineTelemetry,
    playerCash: Long,
    modifier: Modifier = Modifier
) {
    val hpFrac = (telemetry.health.toFloat() / telemetry.maxHealth.coerceAtLeast(1).toFloat()).coerceIn(0f, 1f)
    val hpColor = when {
        hpFrac > 0.55f -> EngineEmerald
        hpFrac > 0.28f -> EngineAmber
        else -> Color(0xFFEF4444)
    }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        // Cash Balance Pill
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = ObsidianVoid.copy(alpha = 0.78f),
            border = BorderStroke(1.dp, EngineEmerald.copy(alpha = 0.7f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Icon(Icons.Default.AttachMoney, contentDescription = "Balance", tint = EngineEmerald, modifier = Modifier.size(15.dp))
                Text(
                    text = "%,d".format(playerCash),
                    style = MaterialTheme.typography.labelMedium,
                    color = EngineEmerald,
                    fontWeight = FontWeight.Black
                )
            }
        }

        // Player Health Bar
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = ObsidianVoid.copy(alpha = 0.78f),
            border = BorderStroke(1.dp, hpColor.copy(alpha = 0.7f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(Icons.Default.Favorite, contentDescription = "Health", tint = hpColor, modifier = Modifier.size(14.dp))
                Box(
                    modifier = Modifier
                        .width(84.dp)
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.White.copy(alpha = 0.16f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(hpFrac)
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(hpColor)
                    )
                }
                Text(
                    text = "${telemetry.health}/${telemetry.maxHealth}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Wanted Police Stars (1★ to 5★)
        if (telemetry.wantedStars > 0) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFF450A0A).copy(alpha = 0.85f),
                border = BorderStroke(1.dp, Color(0xFFEF4444))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Icon(Icons.Default.LocalPolice, contentDescription = "Wanted", tint = Color(0xFF60A5FA), modifier = Modifier.size(14.dp))
                    repeat(5) { idx ->
                        val lit = idx < telemetry.wantedStars
                        Icon(
                            Icons.Default.Star,
                            contentDescription = null,
                            tint = if (lit) Color(0xFFFACC15) else Color.White.copy(alpha = 0.22f),
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * GTA-style Death Screen reading "মারা গেছি" with Respawn action.
 */
@Composable
fun DeathScreenOverlay(
    npcKills: Int,
    wantedStars: Int,
    onRespawn: () -> Unit
) {
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(Unit) { alpha.animateTo(1f, tween(450)) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF2B0404).copy(alpha = 0.78f * alpha.value))
            .graphicsLayer { this.alpha = alpha.value }
            .testTag("death_screen_overlay"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.7f))
                    .padding(vertical = 18.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "মারা গেছি",
                        style = MaterialTheme.typography.displayMedium,
                        color = Color(0xFFEF4444),
                        fontWeight = FontWeight.Black
                    )
                    Text(
                        text = "WASTED • Wanted: ${wantedStars}★ • Kills: $npcKills",
                        style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 2.sp),
                        color = Color.White.copy(alpha = 0.8f)
                    )
                }
            }
            Button(
                onClick = onRespawn,
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444), contentColor = Color.White),
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(horizontal = 32.dp, vertical = 12.dp),
                modifier = Modifier.testTag("respawn_btn")
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text("RESPAWN", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black)
            }
        }
    }
}

/**
 * GTA-5-style Mission Passed / Win Screen overlay.
 */
@Composable
fun MissionPassedOverlay(
    winInfo: MissionWinInfo,
    onContinue: () -> Unit
) {
    val scale = remember { Animatable(0.8f) }
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(winInfo) {
        alpha.animateTo(1f, tween(350))
        scale.animateTo(1f, tween(450, easing = FastOutSlowInEasing))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.52f * alpha.value))
            .clickable(onClick = onContinue)
            .testTag("mission_passed_overlay"),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF0A1628).copy(alpha = 0.94f),
            border = BorderStroke(2.dp, EngineAmber),
            modifier = Modifier
                .width(420.dp)
                .graphicsLayer {
                    scaleX = scale.value
                    scaleY = scale.value
                    this.alpha = alpha.value
                }
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Default.EmojiEvents, contentDescription = null, tint = EngineAmber, modifier = Modifier.size(44.dp))
                Text(
                    text = "MISSION PASSED",
                    style = MaterialTheme.typography.headlineMedium.copy(letterSpacing = 2.sp),
                    color = EngineAmber,
                    fontWeight = FontWeight.Black
                )
                Text(
                    text = "মিশন জিতেছেন! • ${winInfo.title}",
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = EngineEmerald.copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, EngineEmerald)
                    ) {
                        Text(
                            text = "+$${"%,d".format(winInfo.reward)}",
                            style = MaterialTheme.typography.titleMedium,
                            color = EngineEmerald,
                            fontWeight = FontWeight.Black,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }
                    Text(
                        text = "Balance: $${"%,d".format(winInfo.newBalance)}",
                        style = MaterialTheme.typography.labelLarge,
                        color = EngineCyan,
                        fontWeight = FontWeight.Bold
                    )
                }
                Button(
                    onClick = onContinue,
                    colors = ButtonDefaults.buttonColors(containerColor = EngineEmerald, contentColor = ObsidianVoid),
                    contentPadding = PaddingValues(horizontal = 28.dp, vertical = 10.dp),
                    modifier = Modifier.testTag("mission_win_continue_btn")
                ) {
                    Text("CONTINUE", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Black)
                }
            }
        }
    }
}

/**
 * Full-Screen Live Overhead Top-Down Map opened by tapping the Minimap.
 * Shows Banks ($), Safe Houses (H), Missions (M), flashing Police, Vehicles, Player Arrow,
 * and allows tapping anywhere or using quick buttons to drop a 3D GPS beacon pin!
 */
@Composable
fun FullInteractiveMapOverlay(
    telemetry: EngineTelemetry,
    onSetGpsTarget: (Float, Float, String) -> Unit,
    onClearGps: () -> Unit,
    onClose: () -> Unit
) {
    val worldSpan = 5 * OpenWorldRenderer.CHUNK_SIZE
    val banks = remember(telemetry.mapEntities) { telemetry.mapEntities.filter { it.kind == "BANK" } }
    val houses = remember(telemetry.mapEntities) { telemetry.mapEntities.filter { it.kind == "HOUSE" } }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF060B16).copy(alpha = 0.94f))
            .padding(16.dp)
            .testTag("full_interactive_map_overlay")
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color(0xFF0D1B2A),
            border = BorderStroke(1.5.dp, EngineCyan),
            modifier = Modifier.fillMaxSize()
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.MyLocation, contentDescription = null, tint = EngineCyan, modifier = Modifier.size(20.dp))
                        Text("LIVE OVERHEAD GPS MAP", style = MaterialTheme.typography.titleMedium, color = EngineCyan, fontWeight = FontWeight.Black)
                        Text("• Tap anywhere to mark GPS location", style = MaterialTheme.typography.labelSmall, color = InkSecondary)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (telemetry.gpsTargetX != null) {
                            OutlinedButton(
                                onClick = onClearGps,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                border = BorderStroke(1.dp, EngineAmber)
                            ) {
                                Text("Clear Pin", style = MaterialTheme.typography.labelSmall, color = EngineAmber)
                            }
                        }
                        IconButton(onClick = onClose, modifier = Modifier.testTag("close_full_map_btn")) {
                            Icon(Icons.Default.Close, contentDescription = "Close Map", tint = Color.White)
                        }
                    }
                }

                // Overhead Interactive Canvas
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF0B2A1A))
                        .pointerInput(worldSpan) {
                            detectTapGestures { tap ->
                                val wx = ((tap.x / size.width) - 0.5f) * worldSpan
                                val wz = (0.5f - (tap.y / size.height)) * worldSpan
                                onSetGpsTarget(wx, wz, "Pinned (${wx.toInt()}, ${wz.toInt()})")
                            }
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val grid = 10
                        val stepX = size.width / grid
                        val stepY = size.height / grid
                        for (i in 0..grid) {
                            drawLine(Color.White.copy(alpha = 0.08f), Offset(i * stepX, 0f), Offset(i * stepX, size.height), 1f)
                            drawLine(Color.White.copy(alpha = 0.08f), Offset(0f, i * stepY), Offset(size.width, i * stepY), 1f)
                        }

                        fun toScreen(wx: Float, wz: Float): Offset = Offset(
                            ((wx + worldSpan * 0.5f) / worldSpan).coerceIn(0f, 1f) * size.width,
                            ((worldSpan * 0.5f - wz) / worldSpan).coerceIn(0f, 1f) * size.height
                        )

                        val playerPt = toScreen(telemetry.playerX, telemetry.playerZ)

                        // GPS Route Line
                        val gx = telemetry.gpsTargetX
                        val gz = telemetry.gpsTargetZ
                        if (gx != null && gz != null) {
                            val pinPt = toScreen(gx, gz)
                            drawLine(
                                color = Color(0xFFF472B6),
                                start = playerPt,
                                end = pinPt,
                                strokeWidth = 5f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(16f, 10f))
                            )
                            drawCircle(Color(0xFFF472B6).copy(alpha = 0.35f), 22f, pinPt)
                            drawCircle(Color(0xFFF472B6), 9f, pinPt)
                        }

                        // Live World Entities
                        for (e in telemetry.mapEntities) {
                            val pt = toScreen(e.x, e.z)
                            when (e.kind) {
                                "BANK" -> {
                                    drawCircle(Color(0xFFFACC15), 14f, pt)
                                    drawCircle(Color(0xFF0F172A), 9f, pt)
                                    drawCircle(Color(0xFFFACC15), 5f, pt)
                                }
                                "HOUSE" -> {
                                    drawCircle(EngineEmerald, 12f, pt)
                                    drawCircle(Color.White, 4f, pt)
                                }
                                "MISSION" -> {
                                    drawCircle(EngineAmber, 10f, pt)
                                }
                                "POLICE" -> {
                                    drawCircle(Color(0xFFEF4444), 9f, pt)
                                    drawCircle(Color(0xFF3B82F6), 4.5f, pt)
                                }
                                "VEHICLE" -> {
                                    drawCircle(EngineCyan, 6f, pt)
                                }
                                "NPC" -> {
                                    drawCircle(Color.White.copy(alpha = 0.65f), 4f, pt)
                                }
                            }
                        }

                        // Directional Player Arrow
                        val yawRad = Math.toRadians(telemetry.playerYawDeg.toDouble()).toFloat()
                        val fx = sin(yawRad)
                        val fy = -cos(yawRad)
                        val rx = -fy
                        val ry = fx
                        val arrow = Path().apply {
                            moveTo(playerPt.x + fx * 16f, playerPt.y + fy * 16f)
                            lineTo(playerPt.x - fx * 9f + rx * 9f, playerPt.y - fy * 9f + ry * 9f)
                            lineTo(playerPt.x - fx * 9f - rx * 9f, playerPt.y - fy * 9f - ry * 9f)
                            close()
                        }
                        drawPath(arrow, color = Color.White)
                    }
                }

                // Quick Landmark Buttons (Bank / Safe House) + Legend
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    banks.forEach { bank ->
                        Button(
                            onClick = { onSetGpsTarget(bank.x, bank.z, bank.label) },
                            colors = ButtonDefaults.buttonColors(containerColor = EngineAmber, contentColor = ObsidianVoid),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Default.AccountBalance, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Mark ${bank.label}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        }
                    }
                    houses.forEach { house ->
                        Button(
                            onClick = { onSetGpsTarget(house.x, house.z, house.label) },
                            colors = ButtonDefaults.buttonColors(containerColor = EngineEmerald, contentColor = ObsidianVoid),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Icon(Icons.Default.Home, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Mark ${house.label}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                        }
                    }
                    Text(
                        text = "● Gold: Bank  ● Green: House  ● Red/Blue: Police  ● Pink: GPS Pin",
                        style = MaterialTheme.typography.labelSmall,
                        color = InkSecondary
                    )
                }
            }
        }
    }
}

/**
 * Editor tab for Health System, Balance/Cash, and 1★–5★ Police System + Custom Police 3D Model Import.
 */
@Composable
fun GameplaySystemsDrawerPanel(
    project: GameProject,
    onSaveSettings: (Long, Boolean, Long) -> Unit,
    onImportPoliceModel: () -> Unit,
    onClearPoliceModel: () -> Unit
) {
    var maxHp by remember(project.id, project.maxHealth) { mutableFloatStateOf(project.maxHealth.toFloat().coerceIn(50f, 1000f)) }
    var policeOn by remember(project.id, project.policeEnabled) { mutableStateOf(project.policeEnabled) }
    var cashText by remember(project.id, project.playerCash) { mutableStateOf(project.playerCash.toString()) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 205.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("HEALTH, BALANCE & POLICE SYSTEM", style = MaterialTheme.typography.labelLarge, color = EngineEmerald)
            Button(
                onClick = {
                    val cash = cashText.toLongOrNull() ?: project.playerCash
                    onSaveSettings(maxHp.toLong(), policeOn, cash)
                },
                colors = ButtonDefaults.buttonColors(containerColor = EngineEmerald, contentColor = ObsidianVoid),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                modifier = Modifier.testTag("save_gameplay_systems_btn")
            ) {
                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Save", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            }
        }

        // Health slider + starting cash
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Player Max Health: ${maxHp.toInt()} HP", style = MaterialTheme.typography.labelSmall, color = Color.White)
                Slider(
                    value = maxHp,
                    onValueChange = { maxHp = it },
                    valueRange = 50f..1000f,
                    modifier = Modifier.testTag("gameplay_max_hp_slider")
                )
            }
            OutlinedTextField(
                value = cashText,
                onValueChange = { raw -> cashText = raw.filter { it.isDigit() }.take(9) },
                label = { Text("Balance ($)", style = MaterialTheme.typography.labelSmall) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.width(136.dp).testTag("gameplay_cash_input")
            )
        }

        // Police Wanted System toggle + Custom 3D Police Model import
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = SlatePanelRaised,
            border = BorderStroke(1.dp, if (policeOn) Color(0xFF3B82F6) else SlateHairline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.LocalPolice, contentDescription = null, tint = Color(0xFF60A5FA), modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text("Police Wanted System (1★ → 5★)", style = MaterialTheme.typography.labelMedium, color = Color.White)
                            Text(
                                text = "Killing NPCs adds +1 star • Up to 14 police swarm at 5★",
                                style = MaterialTheme.typography.labelSmall,
                                color = InkSecondary
                            )
                        }
                    }
                    Switch(
                        checked = policeOn,
                        onCheckedChange = { policeOn = it },
                        modifier = Modifier.testTag("gameplay_police_toggle")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onImportPoliceModel,
                        border = BorderStroke(1.dp, EngineCyan),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.weight(1f).testTag("import_police_model_btn")
                    ) {
                        Icon(Icons.Default.FileUpload, contentDescription = null, tint = EngineCyan, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        val modelName = project.policeModelPath?.takeIf { it.isNotBlank() }?.let { File(it).name }
                        Text(
                            text = if (modelName != null) "Police 3D: $modelName" else "Import Police 3D Model (.obj/.glb)",
                            style = MaterialTheme.typography.labelSmall,
                            color = EngineCyan,
                            maxLines = 1
                        )
                    }
                    if (!project.policeModelPath.isNullOrBlank()) {
                        IconButton(onClick = onClearPoliceModel) {
                            Icon(Icons.Default.Refresh, contentDescription = "Reset Police Model", tint = InkSecondary)
                        }
                    }
                }
            }
        }
    }
}
