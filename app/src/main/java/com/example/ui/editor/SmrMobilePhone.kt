package com.example.ui.editor

import android.annotation.SuppressLint
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Home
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.example.data.CustomPhoneApp
import com.example.data.EngineTelemetry
import com.example.data.GameMission
import com.example.data.GameProject
import com.example.data.SceneObject
import com.example.data.SkyPhase
import com.example.engine.ObjMeshParser
import com.example.ui.theme.EngineAmber
import com.example.ui.theme.EngineCyan
import com.example.ui.theme.EngineEmerald
import com.example.ui.theme.EngineViolet
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SlateHairline
import com.example.ui.theme.SlatePanelRaised
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

private enum class SmrAppRoute {
    HOME, MISSIONS, HOUSES, GPS, SKY, GARAGE, CUSTOM
}

private class SmrJsBridge(
    private val onStartMission: (String) -> Unit,
    private val onAbortMission: () -> Unit,
    private val onBuyHouse: (String) -> Unit,
    private val onSetSky: (String) -> Unit,
    private val onEnterCar: () -> Unit,
    private val onClosePhone: () -> Unit
) {
    private val main = Handler(Looper.getMainLooper())

    @JavascriptInterface
    fun startMission(id: String) {
        main.post { onStartMission(id.take(80)) }
    }

    @JavascriptInterface
    fun abortMission() {
        main.post { onAbortMission() }
    }

    @JavascriptInterface
    fun buyHouse(houseId: String) {
        main.post { onBuyHouse(houseId.take(80)) }
    }

    @JavascriptInterface
    fun setSky(phaseName: String) {
        main.post { onSetSky(phaseName.take(20)) }
    }

    @JavascriptInterface
    fun enterCar() {
        main.post { onEnterCar() }
    }

    @JavascriptInterface
    fun closePhone() {
        main.post { onClosePhone() }
    }
}

/**
 * In-game GTA-style "SMR Mobile" smartphone overlay for Playtest Mode.
 * Supports:
 * - Built-in Missions, Safe Houses (with uploaded gallery photo & Buy/Spawn), GPS, Sky, Garage & + App
 * - Full HTML/CSS/JS customization ("Edit Code") rendered inside a strictly sandboxed Android WebView.
 */
@Composable
fun SmrMobilePhoneOverlay(
    project: GameProject,
    telemetry: EngineTelemetry,
    missions: List<GameMission>,
    houses: List<SceneObject>,
    onStartMission: (GameMission) -> Unit,
    onAbortMission: () -> Unit,
    onBuyOrSelectHouse: (SceneObject) -> Unit,
    onSelectSkyPhase: (SkyPhase) -> Unit,
    onEnterNearestCar: () -> Unit,
    onAddCustomApp: (String, String, String) -> Unit,
    onDeleteCustomApp: (String) -> Unit,
    onCustomAppLaunch: (CustomPhoneApp) -> Unit,
    onSavePhoneHtml: (String) -> Unit,
    onResetPhoneHtml: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var activeRoute by remember { mutableStateOf(SmrAppRoute.HOME) }
    var activeCustomApp by remember { mutableStateOf<CustomPhoneApp?>(null) }
    var showAddAppDialog by remember { mutableStateOf(false) }
    var showHtmlEditorDialog by remember { mutableStateOf(false) }

    val customHtml = remember(project.customPhoneHtmlPath) {
        project.customPhoneHtmlPath
            ?.takeIf { it.isNotBlank() }
            ?.let { ObjMeshParser.loadCustomPhoneHtml(it) }
            ?.takeIf { it.isNotBlank() }
    }

    val hourInt = telemetry.timeOfDayHours.toInt().coerceIn(0, 23)
    val minInt = ((telemetry.timeOfDayHours - hourInt) * 60f).toInt().coerceIn(0, 59)
    val clockText = "%02d:%02d".format(hourInt, minInt)
    val customApps = project.parsedPhoneApps

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = Color(0xFF0A1120),
        border = BorderStroke(2.dp, Color(0xFF334155)),
        shadowElevation = 18.dp,
        modifier = modifier
            .width(244.dp)
            .height(312.dp)
            .testTag("smr_mobile_phone")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Smartphone Status Bar with HTML Code Editor button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF060B16))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "SMR $clockText • $${project.playerCash}",
                    style = MaterialTheme.typography.labelSmall,
                    color = EngineEmerald,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .clickable { showHtmlEditorDialog = true }
                            .testTag("smr_edit_html_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Default.Code,
                            contentDescription = "Edit Phone HTML",
                            tint = EngineCyan,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    Icon(Icons.Default.SignalCellularAlt, contentDescription = null, tint = EngineEmerald, modifier = Modifier.size(12.dp))
                    Icon(Icons.Default.BatteryFull, contentDescription = null, tint = EngineCyan, modifier = Modifier.size(12.dp))
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onClose)
                            .testTag("smr_phone_close_btn"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close Phone", tint = Color.White, modifier = Modifier.size(15.dp))
                    }
                }
            }

            if (customHtml != null) {
                SandboxedSmrWebView(
                    htmlTemplate = customHtml,
                    clockText = clockText,
                    playerCash = project.playerCash,
                    missions = missions,
                    activeMissionId = telemetry.activeMissionId,
                    houses = houses,
                    onStartMissionId = { id ->
                        missions.firstOrNull { it.id == id }?.let {
                            onStartMission(it)
                            onClose()
                        }
                    },
                    onAbortMission = onAbortMission,
                    onBuyHouseId = { id ->
                        houses.firstOrNull { it.id == id }?.let {
                            onBuyOrSelectHouse(it)
                        }
                    },
                    onSetSkyName = { name -> onSelectSkyPhase(SkyPhase.fromRaw(name)) },
                    onEnterCar = {
                        onEnterNearestCar()
                        onClose()
                    },
                    onClosePhone = onClose,
                    modifier = Modifier.weight(1f).fillMaxWidth()
                )
            } else {
                // Active app header when not on home screen
                if (activeRoute != SmrAppRoute.HOME) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(SlatePanelRaised)
                            .padding(horizontal = 4.dp, vertical = 1.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { activeRoute = SmrAppRoute.HOME },
                            modifier = Modifier.testTag("smr_phone_back_btn")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Home", tint = EngineCyan, modifier = Modifier.size(17.dp))
                        }
                        Text(
                            text = when (activeRoute) {
                                SmrAppRoute.MISSIONS -> "Missions"
                                SmrAppRoute.HOUSES -> "Safe Houses"
                                SmrAppRoute.GPS -> "GPS Radar"
                                SmrAppRoute.SKY -> "Sky Control"
                                SmrAppRoute.GARAGE -> "Garage"
                                SmrAppRoute.CUSTOM -> activeCustomApp?.title ?: "App"
                                SmrAppRoute.HOME -> ""
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color(0xFF0E1B33), Color(0xFF091022))))
                        .padding(8.dp)
                ) {
                    when (activeRoute) {
                        SmrAppRoute.HOME -> {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceEvenly
                                ) {
                                    PhoneAppTile("Missions", Icons.Default.Flag, EngineAmber, "smr_app_missions") {
                                        activeRoute = SmrAppRoute.MISSIONS
                                    }
                                    PhoneAppTile("Houses", Icons.Default.Home, EngineEmerald, "smr_app_houses") {
                                        activeRoute = SmrAppRoute.HOUSES
                                    }
                                    PhoneAppTile("Sky", Icons.Default.WbSunny, EngineCyan, "smr_app_sky") {
                                        activeRoute = SmrAppRoute.SKY
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceEvenly
                                ) {
                                    PhoneAppTile("GPS", Icons.Default.Map, Color(0xFF38BDF8), "smr_app_gps") {
                                        activeRoute = SmrAppRoute.GPS
                                    }
                                    PhoneAppTile("Garage", Icons.Default.DirectionsCar, EngineViolet, "smr_app_garage") {
                                        activeRoute = SmrAppRoute.GARAGE
                                    }
                                    PhoneAppTile("+ App", Icons.Default.Add, Color(0xFFF43F5E), "smr_app_add") {
                                        if (customApps.size < 8) showAddAppDialog = true
                                    }
                                }

                                if (customApps.isNotEmpty()) {
                                    LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        items(customApps, key = { it.id }) { app ->
                                            val c = parseHexColor(app.colorHex, EngineCyan)
                                            Surface(
                                                shape = RoundedCornerShape(9.dp),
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
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                                        Icon(Icons.Default.Apps, contentDescription = null, tint = c, modifier = Modifier.size(14.dp))
                                                        Spacer(Modifier.width(6.dp))
                                                        Text(app.title, style = MaterialTheme.typography.labelSmall, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                    }
                                                    Icon(
                                                        Icons.Default.DeleteOutline,
                                                        contentDescription = "Delete",
                                                        tint = InkSecondary,
                                                        modifier = Modifier
                                                            .size(16.dp)
                                                            .clickable { onDeleteCustomApp(app.id) }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    Spacer(Modifier.weight(1f))
                                    Text(
                                        text = "${missions.size} missions • ${houses.size} houses • Tap </> for HTML",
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
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text(
                                        "No missions yet.\nAdd Bank Robbery or Race in Edit mode.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = InkSecondary,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            } else {
                                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(missions, key = { it.id }) { m ->
                                        val isActive = telemetry.activeMissionId == m.id
                                        val isDone = m.id in telemetry.completedMissionIds
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (isActive) EngineAmber.copy(alpha = 0.16f) else SlatePanelRaised,
                                            border = BorderStroke(1.dp, if (isActive) EngineAmber else if (isDone) EngineEmerald else SlateHairline),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(Modifier.padding(7.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                                    Text(m.title, style = MaterialTheme.typography.labelMedium, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                                    if (isDone) Icon(Icons.Default.CheckCircle, contentDescription = "Done", tint = EngineEmerald, modifier = Modifier.size(14.dp))
                                                }
                                                Text("${m.presetEnum.label} • +$${m.rewardPoints}", style = MaterialTheme.typography.labelSmall, color = InkSecondary)
                                                if (isActive) {
                                                    OutlinedButton(
                                                        onClick = onAbortMission,
                                                        contentPadding = PaddingValues(vertical = 2.dp),
                                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                                                        modifier = Modifier.fillMaxWidth().testTag("smr_abort_mission_btn")
                                                    ) {
                                                        Icon(Icons.Default.Stop, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(14.dp))
                                                        Spacer(Modifier.width(4.dp))
                                                        Text("Abort", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                                                    }
                                                } else {
                                                    Button(
                                                        onClick = {
                                                            onStartMission(m)
                                                            onClose()
                                                        },
                                                        contentPadding = PaddingValues(vertical = 2.dp),
                                                        colors = ButtonDefaults.buttonColors(containerColor = EngineAmber, contentColor = ObsidianVoid),
                                                        modifier = Modifier.fillMaxWidth().testTag("smr_start_mission_${m.id}")
                                                    ) {
                                                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(14.dp))
                                                        Spacer(Modifier.width(4.dp))
                                                        Text(if (isDone) "Replay" else "Start", style = MaterialTheme.typography.labelSmall)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        SmrAppRoute.HOUSES -> {
                            if (houses.isEmpty()) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Text(
                                        "No Safe Houses yet.\nPlace a Safe House or toggle Safe House in Inspect tab.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = InkSecondary,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            } else {
                                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(houses, key = { it.id }) { house ->
                                        val isHome = project.activeHomeHouseId == house.id
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = SlatePanelRaised,
                                            border = BorderStroke(1.dp, if (house.houseOwned) EngineEmerald else SlateHairline),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(Modifier.padding(7.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                                val imgFile = house.houseImagePath?.let { File(it) }?.takeIf { it.exists() }
                                                if (imgFile != null) {
                                                    AsyncImage(
                                                        model = imgFile,
                                                        contentDescription = house.name,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .height(74.dp)
                                                            .clip(RoundedCornerShape(8.dp))
                                                    )
                                                }
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(house.name, style = MaterialTheme.typography.labelMedium, color = Color.White, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                                    Text(
                                                        text = if (house.houseOwned) (if (isHome) "HOME" else "OWNED") else "$${house.housePrice}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = if (house.houseOwned) EngineEmerald else EngineAmber,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                                Button(
                                                    onClick = {
                                                        onBuyOrSelectHouse(house)
                                                        if (house.houseOwned || project.playerCash >= house.housePrice) onClose()
                                                    },
                                                    contentPadding = PaddingValues(vertical = 3.dp),
                                                    colors = ButtonDefaults.buttonColors(
                                                        containerColor = if (house.houseOwned) EngineEmerald else EngineCyan,
                                                        contentColor = ObsidianVoid
                                                    ),
                                                    modifier = Modifier.fillMaxWidth().testTag("smr_house_action_${house.id}")
                                                ) {
                                                    Text(
                                                        text = if (house.houseOwned) "Spawn Inside" else "Buy House",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold
                                                    )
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
                                    modifier = Modifier.size(164.dp)
                                )
                                Text(
                                    text = "Pos (${"%.0f".format(telemetry.playerX)}, ${"%.0f".format(telemetry.playerZ)}) • ${telemetry.loadedChunks}/25",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EngineEmerald
                                )
                            }
                        }

                        SmrAppRoute.SKY -> {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("Sky Preset ($clockText)", style = MaterialTheme.typography.labelMedium, color = EngineCyan)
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
                                        Text("${phase.label} (${phase.bnLabel})", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }

                        SmrAppRoute.GARAGE -> {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(Icons.Default.DirectionsCar, contentDescription = null, tint = EngineViolet, modifier = Modifier.size(38.dp))
                                Text(
                                    text = if (telemetry.drivingVehicleName != null) "Driving:\n${telemetry.drivingVehicleName}" else "Enter nearest vehicle (including NPC cars!).",
                                    style = MaterialTheme.typography.labelSmall,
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
                                    Text("Enter Nearest Car", style = MaterialTheme.typography.labelSmall)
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
                                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Surface(
                                            shape = RoundedCornerShape(14.dp),
                                            color = c.copy(alpha = 0.22f),
                                            border = BorderStroke(1.5.dp, c),
                                            modifier = Modifier.size(46.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(Icons.Default.Apps, contentDescription = null, tint = c, modifier = Modifier.size(26.dp))
                                            }
                                        }
                                        Text(app.title, style = MaterialTheme.typography.titleSmall, color = Color.White)
                                        Text(app.message.ifBlank { "Custom app ready." }, style = MaterialTheme.typography.labelSmall, color = InkSecondary, textAlign = TextAlign.Center)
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
                                        Text("Uninstall", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                                    }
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
                    .padding(vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(56.dp)
                        .height(3.5.dp)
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

    if (showHtmlEditorDialog) {
        HtmlCodeEditorDialog(
            initialHtml = customHtml ?: DefaultSmrPhoneHtml.TEMPLATE,
            isCustomActive = customHtml != null,
            onDismiss = { showHtmlEditorDialog = false },
            onSave = { html ->
                onSavePhoneHtml(html)
                showHtmlEditorDialog = false
            },
            onReset = {
                onResetPhoneHtml()
                showHtmlEditorDialog = false
            }
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun SandboxedSmrWebView(
    htmlTemplate: String,
    clockText: String,
    playerCash: Long,
    missions: List<GameMission>,
    activeMissionId: String?,
    houses: List<SceneObject>,
    onStartMissionId: (String) -> Unit,
    onAbortMission: () -> Unit,
    onBuyHouseId: (String) -> Unit,
    onSetSkyName: (String) -> Unit,
    onEnterCar: () -> Unit,
    onClosePhone: () -> Unit,
    modifier: Modifier = Modifier
) {
    val payloadJson = remember(clockText, playerCash, missions, activeMissionId, houses) {
        JSONObject().apply {
            put("clock", clockText)
            put("cash", playerCash)
            put("missions", JSONArray().apply {
                missions.forEach { m ->
                    put(JSONObject().apply {
                        put("id", m.id)
                        put("title", m.title)
                        put("reward", m.rewardPoints)
                        put("active", m.id == activeMissionId)
                    })
                }
            })
            put("houses", JSONArray().apply {
                houses.forEach { h ->
                    put(JSONObject().apply {
                        put("id", h.id)
                        put("name", h.name)
                        put("price", h.housePrice)
                        put("owned", h.houseOwned)
                    })
                }
            })
        }.toString()
    }

    val injectedHtml = remember(htmlTemplate, payloadJson) {
        val safeScript = "<script>window.SMR_DATA = $payloadJson;</script>"
        if (htmlTemplate.contains("</head>", ignoreCase = true)) {
            htmlTemplate.replaceFirst(Regex("</head>", RegexOption.IGNORE_CASE), "$safeScript</head>")
        } else {
            safeScript + htmlTemplate
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                setBackgroundColor(android.graphics.Color.parseColor("#0A1120"))
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = false
                    allowFileAccess = false
                    allowContentAccess = false
                    @Suppress("DEPRECATION")
                    allowFileAccessFromFileURLs = false
                    @Suppress("DEPRECATION")
                    allowUniversalAccessFromFileURLs = false
                }
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = true
                }
                addJavascriptInterface(
                    SmrJsBridge(
                        onStartMission = onStartMissionId,
                        onAbortMission = onAbortMission,
                        onBuyHouse = onBuyHouseId,
                        onSetSky = onSetSkyName,
                        onEnterCar = onEnterCar,
                        onClosePhone = onClosePhone
                    ),
                    "SmrBridge"
                )
            }
        },
        update = { wv ->
            wv.loadDataWithBaseURL(null, injectedHtml, "text/html", "UTF-8", null)
        }
    )
}

@Composable
private fun HtmlCodeEditorDialog(
    initialHtml: String,
    isCustomActive: Boolean,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
    onReset: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var code by remember { mutableStateOf(initialHtml) }
    var copied by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SlatePanelRaised,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("SMR Phone HTML Code", color = Color.White, style = MaterialTheme.typography.titleMedium)
                OutlinedButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(code))
                        copied = true
                    },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    border = BorderStroke(1.dp, EngineCyan)
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, tint = EngineCyan, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (copied) "Copied!" else "Copy", style = MaterialTheme.typography.labelSmall, color = EngineCyan)
                }
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "Copy this HTML, ask any AI to redesign your SMR Mobile Phone, then paste it back here.",
                    style = MaterialTheme.typography.labelSmall,
                    color = InkSecondary
                )
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = Color.White),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                        .testTag("smr_html_code_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { if (code.isNotBlank()) onSave(code) },
                colors = ButtonDefaults.buttonColors(containerColor = EngineCyan, contentColor = ObsidianVoid),
                modifier = Modifier.testTag("smr_save_html_btn")
            ) {
                Text("Save HTML")
            }
        },
        dismissButton = {
            Row {
                if (isCustomActive) {
                    TextButton(onClick = onReset) { Text("Reset Default", color = EngineAmber) }
                }
                TextButton(onClick = onDismiss) { Text("Cancel", color = InkSecondary) }
            }
        }
    )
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
            .width(62.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 2.dp)
            .testTag(testTag)
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = accent.copy(alpha = 0.22f),
            border = BorderStroke(1.dp, accent.copy(alpha = 0.65f)),
            modifier = Modifier.size(44.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
                            modifier = Modifier.size(30.dp).clickable { selectedColor = hex }
                        ) {}
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val clean = title.trim()
                    if (clean.isNotEmpty()) onAdd(clean, message.trim(), selectedColor)
                },
                colors = ButtonDefaults.buttonColors(containerColor = EngineCyan, contentColor = ObsidianVoid),
                enabled = title.isNotBlank()
            ) {
                Text("Add App")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = InkSecondary) }
        }
    )
}

private fun parseHexColor(hex: String, fallback: Color): Color {
    return runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(fallback)
}
