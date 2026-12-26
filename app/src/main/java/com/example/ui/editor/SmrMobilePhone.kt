package com.example.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BatteryFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.CustomPhoneApp
import com.example.data.EngineTelemetry
import com.example.data.GameMission
import com.example.data.GameProject
import com.example.data.SkyPhase
import com.example.ui.theme.EngineAmber
import com.example.ui.theme.EngineCyan
import com.example.ui.theme.EngineEmerald
import com.example.ui.theme.EngineViolet
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SlateHairline
import com.example.ui.theme.SlatePanelRaised

private enum class SmrAppRoute {
    HOME, MISSIONS, GPS, SKY, GARAGE, CUSTOM
}

/**
 * In-game GTA-style "SMR Mobile" smartphone overlay for Playtest Mode.
 * Includes the Missions app, GPS/Culling Radar, Sky switcher, Garage locator,
 * and a creator "+ App" builder saved directly on the GameProject.
 */
@Composable
fun SmrMobilePhoneOverlay(
    project: GameProject,
    telemetry: EngineTelemetry,
    missions: List<GameMission>,
    onStartMission: (GameMission) -> Unit,
    onAbortMission: () -> Unit,
    onSelectSkyPhase: (SkyPhase) -> Unit,
    onEnterNearestCar: () -> Unit,
    onAddCustomApp: (String, String, String) -> Unit,
    onDeleteCustomApp: (String) -> Unit,
    onCustomAppLaunch: (CustomPhoneApp) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var activeRoute by remember { mutableStateOf(SmrAppRoute.HOME) }
    var activeCustomApp by remember { mutableStateOf<CustomPhoneApp?>(null) }
    var showAddAppDialog by remember { mutableStateOf(false) }

    val clockText = when (project.skyPhaseEnum) {
        SkyPhase.DAY -> "12:30"
        SkyPhase.AFTERNOON -> "17:45"
        SkyPhase.NIGHT -> "23:15"
    }

    val customApps = project.parsedPhoneApps

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = Color(0xFF0A1120),
        border = BorderStroke(2.5.dp, Color(0xFF334155)),
        shadowElevation = 18.dp,
        modifier = modifier
            .width(248.dp)
            .height(386.dp)
            .testTag("smr_mobile_phone")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Smartphone Status Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF060B16))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "SMR • $clockText",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        Icons.Default.SignalCellularAlt,
                        contentDescription = "Signal",
                        tint = EngineEmerald,
                        modifier = Modifier.size(13.dp)
                    )
                    Icon(
                        Icons.Default.BatteryFull,
                        contentDescription = "Battery",
                        tint = EngineCyan,
                        modifier = Modifier.size(13.dp)
                    )
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onClose)
                            .testTag("smr_phone_close_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Close Phone",
                            tint = Color.White,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }

            // Active app header when not on home screen
            if (activeRoute != SmrAppRoute.HOME) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(SlatePanelRaised)
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { activeRoute = SmrAppRoute.HOME },
                        modifier = Modifier.testTag("smr_phone_back_btn")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Home",
                            tint = EngineCyan,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Text(
                        text = when (activeRoute) {
                            SmrAppRoute.MISSIONS -> "Missions"
                            SmrAppRoute.GPS -> "GPS Radar"
                            SmrAppRoute.SKY -> "Sky Control"
                            SmrAppRoute.GARAGE -> "Garage"
                            SmrAppRoute.CUSTOM -> activeCustomApp?.title ?: "App"
                            SmrAppRoute.HOME -> ""
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Screen Body
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0xFF0E1B33), Color(0xFF091022))
                        )
                    )
                    .padding(10.dp)
            ) {
                when (activeRoute) {
                    SmrAppRoute.HOME -> {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // Built-in core apps row 1
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                PhoneAppTile("Missions", Icons.Default.Flag, EngineAmber, "smr_app_missions") {
                                    activeRoute = SmrAppRoute.MISSIONS
                                }
                                PhoneAppTile("GPS", Icons.Default.Map, EngineEmerald, "smr_app_gps") {
                                    activeRoute = SmrAppRoute.GPS
                                }
                                PhoneAppTile("Sky", Icons.Default.WbSunny, EngineCyan, "smr_app_sky") {
                                    activeRoute = SmrAppRoute.SKY
                                }
                            }
                            // Built-in core apps row 2 + Add Custom App
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                PhoneAppTile("Garage", Icons.Default.DirectionsCar, EngineViolet, "smr_app_garage") {
                                    activeRoute = SmrAppRoute.GARAGE
                                }
                                PhoneAppTile(
                                    label = "+ App",
                                    icon = Icons.Default.Add,
                                    accent = Color(0xFFF43F5E),
                                    testTag = "smr_app_add"
                                ) {
                                    if (customApps.size < 8) {
                                        showAddAppDialog = true
                                    }
                                }
                                if (customApps.isNotEmpty()) {
                                    val first = customApps.first()
                                    val c = parseHexColor(first.colorHex, EngineCyan)
                                    PhoneAppTile(first.title.take(8), Icons.Default.Apps, c, "smr_custom_0") {
                                        activeCustomApp = first
                                        activeRoute = SmrAppRoute.CUSTOM
                                        onCustomAppLaunch(first)
                                    }
                                } else {
                                    Spacer(modifier = Modifier.width(62.dp))
                                }
                            }

                            // Additional custom apps grid
                            if (customApps.size > 1) {
                                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(customApps.drop(1), key = { it.id }) { app ->
                                        val c = parseHexColor(app.colorHex, EngineCyan)
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = SlatePanelRaised,
                                            border = BorderStroke(1.dp, c.copy(alpha = 0.45f)),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    activeCustomApp = app
                                                    activeRoute = SmrAppRoute.CUSTOM
                                                    onCustomAppLaunch(app)
                                                }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                                    Icon(Icons.Default.Apps, contentDescription = null, tint = c, modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(app.title, style = MaterialTheme.typography.labelSmall, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .size(26.dp)
                                                        .clip(CircleShape)
                                                        .clickable { onDeleteCustomApp(app.id) },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete App", tint = InkSecondary, modifier = Modifier.size(14.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                Spacer(modifier = Modifier.weight(1f))
                                Text(
                                    text = "${missions.size} mission(s) ready • Tap Missions to start",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = InkSecondary,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }

                    SmrAppRoute.MISSIONS -> {
                        if (missions.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text(
                                    "No missions added yet.\nCreate missions in Edit mode.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = InkSecondary,
                                    textAlign = TextAlign.Center
                                )
                            }
                        } else {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(missions, key = { it.id }) { m ->
                                    val isActive = telemetry.activeMissionId == m.id
                                    val isDone = m.id in telemetry.completedMissionIds
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (isActive) EngineAmber.copy(alpha = 0.16f) else SlatePanelRaised,
                                        border = BorderStroke(1.dp, if (isActive) EngineAmber else if (isDone) EngineEmerald else SlateHairline),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                                Text(
                                                    text = m.title,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = Color.White,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                if (isDone) {
                                                    Icon(Icons.Default.CheckCircle, contentDescription = "Done", tint = EngineEmerald, modifier = Modifier.size(16.dp))
                                                }
                                            }
                                            Text(
                                                text = "${m.presetEnum.label} • +${m.rewardPoints} pts • ${m.parsedWaypoints.size} WP",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = InkSecondary
                                            )
                                            if (isActive) {
                                                OutlinedButton(
                                                    onClick = onAbortMission,
                                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                                                    modifier = Modifier.fillMaxWidth().testTag("smr_abort_mission_btn")
                                                ) {
                                                    Icon(Icons.Default.Stop, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(15.dp))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text("Abort Mission", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                                                }
                                            } else {
                                                Button(
                                                    onClick = {
                                                        onStartMission(m)
                                                        onClose()
                                                    },
                                                    colors = ButtonDefaults.buttonColors(containerColor = EngineAmber, contentColor = ObsidianVoid),
                                                    modifier = Modifier.fillMaxWidth().testTag("smr_start_mission_${m.id}")
                                                ) {
                                                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(15.dp))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(if (isDone) "Replay" else "Start Mission", style = MaterialTheme.typography.labelSmall)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    SmrAppRoute.GPS -> {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            ChunkCullingMinimap(
                                telemetry = telemetry,
                                missions = missions,
                                modifier = Modifier.size(196.dp)
                            )
                            Text(
                                text = "Pos (${"%.0f".format(telemetry.playerX)}, ${"%.0f".format(telemetry.playerZ)}) • ${telemetry.loadedChunks}/25 loaded",
                                style = MaterialTheme.typography.labelSmall,
                                color = EngineEmerald
                            )
                        }
                    }

                    SmrAppRoute.SKY -> {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Quick Atmosphere", style = MaterialTheme.typography.labelMedium, color = EngineCyan)
                            SkyPhase.entries.forEach { phase ->
                                val selected = project.skyPhaseEnum == phase
                                Button(
                                    onClick = { onSelectSkyPhase(phase) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (selected) EngineCyan else SlatePanelRaised,
                                        contentColor = if (selected) ObsidianVoid else Color.White
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("${phase.label} (${phase.bnLabel})", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }

                    SmrAppRoute.GARAGE -> {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Default.DirectionsCar, contentDescription = null, tint = EngineViolet, modifier = Modifier.size(44.dp))
                            Text(
                                text = if (telemetry.drivingVehicleName != null) {
                                    "Currently driving:\n${telemetry.drivingVehicleName}"
                                } else {
                                    "Teleport straight into the nearest drivable vehicle."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White,
                                textAlign = TextAlign.Center
                            )
                            Button(
                                onClick = {
                                    onEnterNearestCar()
                                    onClose()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = EngineViolet, contentColor = Color.White),
                                modifier = Modifier.fillMaxWidth().testTag("smr_summon_car_btn")
                            ) {
                                Text("Enter Nearest Car", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }

                    SmrAppRoute.CUSTOM -> {
                        val app = activeCustomApp
                        if (app != null) {
                            val c = parseHexColor(app.colorHex, EngineCyan)
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.SpaceBetween,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = c.copy(alpha = 0.22f),
                                        border = BorderStroke(1.5.dp, c),
                                        modifier = Modifier.size(56.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(Icons.Default.Apps, contentDescription = null, tint = c, modifier = Modifier.size(30.dp))
                                        }
                                    }
                                    Text(app.title, style = MaterialTheme.typography.titleMedium, color = Color.White)
                                    Text(
                                        text = app.message.ifBlank { "Custom SMR Mobile app ready." },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = InkSecondary,
                                        textAlign = TextAlign.Center
                                    )
                                }
                                OutlinedButton(
                                    onClick = {
                                        onDeleteCustomApp(app.id)
                                        activeCustomApp = null
                                        activeRoute = SmrAppRoute.HOME
                                    },
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Uninstall App", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }

            // Home Indicator Pill
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF060B16))
                    .clickable { activeRoute = SmrAppRoute.HOME }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(64.dp)
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color(0xFF64748B))
                )
            }
        }
    }

    if (showAddAppDialog) {
        AddPhoneAppDialog(
            onDismiss = { showAddAppDialog = false },
            onAdd = { title, message, colorHex ->
                onAddCustomApp(title, message, colorHex)
                showAddAppDialog = false
            }
        )
    }
}

@Composable
private fun PhoneAppTile(
    label: String,
    icon: ImageVector,
    accent: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(64.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp)
            .testTag(testTag)
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = accent.copy(alpha = 0.22f),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
            modifier = Modifier.size(48.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(22.dp))
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AddPhoneAppDialog(
    onDismiss: () -> Unit,
    onAdd: (String, String, String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    val palette = listOf("#00E5FF", "#FFB300", "#00E676", "#A855F7", "#F43F5E")
    var selectedColor by remember { mutableStateOf(palette.first()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SlatePanelRaised,
        title = { Text("Add SMR Phone App", color = Color.White) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(24) },
                    label = { Text("App Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("smr_new_app_name")
                )
                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it.take(160) },
                    label = { Text("On-Screen Message / Action Text") },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    palette.forEach { hex ->
                        val c = parseHexColor(hex, EngineCyan)
                        Surface(
                            shape = CircleShape,
                            color = c,
                            border = if (selectedColor == hex) BorderStroke(2.dp, Color.White) else null,
                            modifier = Modifier
                                .size(32.dp)
                                .clickable { selectedColor = hex }
                        ) {}
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val clean = title.trim()
                    if (clean.isNotEmpty()) {
                        onAdd(clean, message.trim(), selectedColor)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = EngineCyan, contentColor = ObsidianVoid),
                enabled = title.isNotBlank()
            ) {
                Text("Add App")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = InkSecondary)
            }
        }
    )
}

private fun parseHexColor(hex: String, fallback: Color): Color {
    return runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(fallback)
}
