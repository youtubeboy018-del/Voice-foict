package com.example.ui.editor

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.GameMission
import com.example.data.GameProject
import com.example.data.HudLayout
import com.example.data.SceneObject
import com.example.data.SoundSlot
import com.example.ui.theme.EngineAmber
import com.example.ui.theme.EngineCyan
import com.example.ui.theme.EngineEmerald
import com.example.ui.theme.EngineViolet
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SlateHairline
import com.example.ui.theme.SlatePanelGlass
import com.example.ui.theme.SlatePanelRaised
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Animated landscape startup splash displayed every time the creator presses PLAY.
 * Auto-dismisses after ~2.2 seconds or instantly on tap.
 */
@Composable
fun MadeWithSplashOverlay(
    gameName: String,
    logoPath: String?,
    onFinished: () -> Unit
) {
    val scale = remember { Animatable(0.76f) }
    val alpha = remember { Animatable(0f) }
    val infinite = rememberInfiniteTransition(label = "splash_glow")
    val sweep by infinite.animateFloat(
        initialValue = -0.3f,
        targetValue = 1.3f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "sweep"
    )

    LaunchedEffect(Unit) {
        launch { alpha.animateTo(1f, tween(380, easing = FastOutSlowInEasing)) }
        launch { scale.animateTo(1f, tween(520, easing = FastOutSlowInEasing)) }
        delay(2200L)
        alpha.animateTo(0f, tween(320))
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF0E223D), ObsidianVoid)
                )
            )
            .clickable { onFinished() }
            .graphicsLayer { this.alpha = alpha.value }
            .testTag("made_with_splash_overlay"),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
        ) {
            if (!logoPath.isNullOrBlank() && File(logoPath).exists()) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(2.dp, EngineCyan),
                    shadowElevation = 16.dp,
                    modifier = Modifier.size(72.dp)
                ) {
                    AsyncImage(
                        model = File(logoPath),
                        contentDescription = "Game Logo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            Text(
                text = "MADE WITH",
                style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 5.sp),
                color = InkSecondary,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = "FAYSAL OWGE",
                style = MaterialTheme.typography.displaySmall.copy(letterSpacing = 3.sp),
                color = EngineCyan,
                fontWeight = FontWeight.Black
            )
            Box(
                modifier = Modifier
                    .width(240.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(Color.White.copy(alpha = 0.14f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                0f to Color.Transparent,
                                (sweep - 0.15f).coerceIn(0f, 1f) to EngineCyan,
                                sweep.coerceIn(0f, 1f) to EngineAmber,
                                (sweep + 0.15f).coerceIn(0f, 1f) to Color.Transparent,
                                1f to Color.Transparent
                            )
                        )
                )
            }
            if (gameName.isNotBlank()) {
                Text(
                    text = gameName,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White.copy(alpha = 0.9f)
                )
            }
            Text(
                text = "Tap anywhere to skip",
                style = MaterialTheme.typography.labelSmall,
                color = InkSecondary.copy(alpha = 0.7f)
            )
        }
    }
}

/** Floating top bar inside Playtest while the user drags & resizes Joystick, Actions & SMR Phone. */
@Composable
fun HudEditorBar(
    selectedElement: String,
    draftLayout: HudLayout,
    onScaleChange: (Float) -> Unit,
    onReset: () -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeScale = when (selectedElement) {
        "JOYSTICK" -> draftLayout.joystick.scale
        "ACTIONS" -> draftLayout.actions.scale
        else -> draftLayout.phone.scale
    }
    val maxScale = if (selectedElement == "PHONE") 1.5f else 1.8f

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = SlatePanelGlass,
        border = BorderStroke(1.5.dp, EngineCyan),
        modifier = modifier.padding(horizontal = 12.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "HUD EDIT • $selectedElement",
                style = MaterialTheme.typography.labelMedium,
                color = EngineCyan,
                fontWeight = FontWeight.Bold
            )
            Slider(
                value = activeScale,
                onValueChange = onScaleChange,
                valueRange = 0.6f..maxScale,
                modifier = Modifier.width(130.dp)
            )
            Text(
                text = "${"%.1f".format(activeScale)}x",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White
            )
            IconButton(onClick = onReset, modifier = Modifier.testTag("hud_reset_btn")) {
                Icon(Icons.Default.Refresh, contentDescription = "Reset HUD", tint = EngineAmber)
            }
            IconButton(onClick = onCancel, modifier = Modifier.testTag("hud_cancel_btn")) {
                Icon(Icons.Default.Close, contentDescription = "Cancel HUD Edit", tint = InkSecondary)
            }
            Button(
                onClick = onSave,
                colors = ButtonDefaults.buttonColors(containerColor = EngineEmerald, contentColor = ObsidianVoid),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                modifier = Modifier.testTag("hud_save_btn")
            ) {
                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Save", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** Complete A-to-Z Sound System drawer panel for uploading & previewing custom game audio. */
@Composable
fun SoundDrawerPanel(
    project: GameProject,
    onPreviewSound: (SoundSlot) -> Unit,
    onUploadSound: (SoundSlot) -> Unit,
    onResetSound: (SoundSlot) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 200.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Default.GraphicEq, contentDescription = null, tint = EngineAmber, modifier = Modifier.size(18.dp))
                Text("A-TO-Z SOUND SYSTEM", style = MaterialTheme.typography.labelLarge, color = EngineAmber)
            }
            Text(
                "Upload MP3/WAV/OGG or use built-in Synth",
                style = MaterialTheme.typography.labelSmall,
                color = InkSecondary
            )
        }

        SoundSlot.entries.forEach { slot ->
            val customPath = project.customSoundFor(slot)
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = SlatePanelRaised,
                border = BorderStroke(1.dp, if (customPath != null) EngineEmerald.copy(alpha = 0.6f) else SlateHairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(
                            Icons.Default.AudioFile,
                            contentDescription = null,
                            tint = if (customPath != null) EngineEmerald else EngineCyan,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column {
                            Text(slot.label, style = MaterialTheme.typography.labelMedium, color = Color.White)
                            Text(
                                text = if (customPath != null) "Custom audio: ${File(customPath).name}" else "Built-in Synth • ${slot.description}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (customPath != null) EngineEmerald else InkSecondary,
                                maxLines = 1
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(
                            onClick = { onPreviewSound(slot) },
                            modifier = Modifier.testTag("preview_sound_${slot.key}")
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = "Preview ${slot.label}", tint = EngineAmber)
                        }
                        OutlinedButton(
                            onClick = { onUploadSound(slot) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            border = BorderStroke(1.dp, EngineCyan.copy(alpha = 0.6f)),
                            modifier = Modifier.testTag("upload_sound_${slot.key}")
                        ) {
                            Text("Upload", style = MaterialTheme.typography.labelSmall, color = EngineCyan)
                        }
                        if (customPath != null) {
                            IconButton(
                                onClick = { onResetSound(slot) },
                                modifier = Modifier.testTag("reset_sound_${slot.key}")
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = "Reset ${slot.label}", tint = InkSecondary)
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Game Exporter panel: custom Game Name, Package Name, Logo with live Launcher Icon Preview & real bundle export. */
@Composable
fun ExportDrawerPanel(
    project: GameProject,
    objects: List<SceneObject>,
    missions: List<GameMission>,
    onPickLogo: () -> Unit,
    onSaveConfig: (String, String) -> Unit,
    onBundleExported: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var gameName by remember(project.id, project.exportGameName, project.name) {
        mutableStateOf(project.exportGameName?.takeIf { it.isNotBlank() } ?: project.name)
    }
    var packageName by remember(project.id, project.exportPackageName) {
        mutableStateOf(
            project.exportPackageName?.takeIf { it.isNotBlank() }
                ?: "com.creator.${project.name.lowercase().replace(Regex("[^a-z0-9]"), "").ifBlank { "owgegame" }}"
        )
    }
    var lastExportPath by remember { mutableStateOf<String?>(null) }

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
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Default.Archive, contentDescription = null, tint = EngineViolet, modifier = Modifier.size(18.dp))
                Text("GAME EXPORTER & LAUNCHER ICON", style = MaterialTheme.typography.labelLarge, color = EngineViolet)
            }
            Text("Landscape Android Game", style = MaterialTheme.typography.labelSmall, color = EngineEmerald)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Live Launcher Icon Preview
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = SlatePanelRaised,
                    border = BorderStroke(2.dp, EngineCyan),
                    modifier = Modifier
                        .size(64.dp)
                        .clickable(onClick = onPickLogo)
                        .testTag("export_logo_preview")
                ) {
                    val logoFile = project.exportLogoPath?.let { File(it) }?.takeIf { it.exists() }
                    if (logoFile != null) {
                        AsyncImage(
                            model = logoFile,
                            contentDescription = "Launcher Logo Preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                            Icon(Icons.Default.Smartphone, contentDescription = "Default Logo", tint = EngineCyan, modifier = Modifier.size(28.dp))
                        }
                    }
                }
                Text(
                    text = gameName.take(12).ifBlank { "My Game" },
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    maxLines = 1
                )
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = gameName,
                    onValueChange = { gameName = it.take(40) },
                    label = { Text("Game Name", style = MaterialTheme.typography.labelSmall) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("export_game_name_input")
                )
                OutlinedTextField(
                    value = packageName,
                    onValueChange = { packageName = it.filter { ch -> ch.isLetterOrDigit() || ch == '.' || ch == '_' }.take(80) },
                    label = { Text("Package Name (e.g. com.studio.game)", style = MaterialTheme.typography.labelSmall) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("export_package_name_input")
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onPickLogo,
                border = BorderStroke(1.dp, EngineAmber),
                modifier = Modifier.weight(1f).testTag("export_upload_logo_btn")
            ) {
                Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, tint = EngineAmber, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Upload Logo", style = MaterialTheme.typography.labelSmall, color = EngineAmber)
            }
            OutlinedButton(
                onClick = { onSaveConfig(gameName, packageName) },
                border = BorderStroke(1.dp, EngineCyan),
                modifier = Modifier.weight(1f).testTag("export_save_cfg_btn")
            ) {
                Icon(Icons.Default.Save, contentDescription = null, tint = EngineCyan, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Save Config", style = MaterialTheme.typography.labelSmall, color = EngineCyan)
            }
            Button(
                onClick = {
                    onSaveConfig(gameName, packageName)
                    scope.launch {
                        val path = withContext(Dispatchers.IO) {
                            exportGameBundleZip(context, project, gameName, packageName, objects, missions)
                        }
                        lastExportPath = path
                        if (path != null) {
                            onBundleExported("Exported game bundle to ${File(path).name}!")
                        } else {
                            onBundleExported("Could not write export bundle.")
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = EngineEmerald, contentColor = ObsidianVoid),
                modifier = Modifier.weight(1.2f).testTag("export_bundle_btn")
            ) {
                Icon(Icons.Default.Archive, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Export Bundle", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            }
        }

        if (lastExportPath != null) {
            Text(
                text = "Saved: $lastExportPath",
                style = MaterialTheme.typography.labelSmall,
                color = EngineEmerald
            )
        }
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = EngineAmber.copy(alpha = 0.12f),
            border = BorderStroke(1.dp, EngineAmber.copy(alpha = 0.45f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = "Note: Android devices cannot run Gradle/javac on-device to compile a standalone signed APK/AAB for a new package name. \"Export Bundle\" packages your full scene, missions, HTML phone, HUD layout & logo (.zip) ready for Android Studio / Play Console, and ready builds of FAYSAL OWGE live in the project's /apk/ folder.",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFFE2E8F0),
                textAlign = TextAlign.Start,
                modifier = Modifier.padding(8.dp)
            )
        }
    }
}

private fun exportGameBundleZip(
    context: Context,
    project: GameProject,
    gameName: String,
    packageName: String,
    objects: List<SceneObject>,
    missions: List<GameMission>
): String? = runCatching {
    val exportDir = File(context.filesDir, "exports").apply { mkdirs() }
    val safeSlug = gameName.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').ifBlank { "owge_game" }
    val outFile = File(exportDir, "${safeSlug}_bundle.zip")

    val manifestJson = JSONObject().apply {
        put("engine", "FAYSAL OWGE")
        put("orientation", "sensorLandscape")
        put("gameName", gameName.ifBlank { project.name })
        put("packageName", packageName)
        put("skyPhase", project.skyPhase)
        put("timeOfDayHours", project.timeOfDayHours)
        put("playerCash", project.playerCash)
        put("hudLayout", JSONObject(project.parsedHudLayout.toMap()))
        put("objects", JSONArray().apply {
            objects.forEach { o ->
                put(JSONObject().apply {
                    put("name", o.name)
                    put("category", o.category)
                    put("meshPreset", o.meshPreset)
                    put("x", o.posX)
                    put("y", o.posY)
                    put("z", o.posZ)
                    put("rotY", o.rotY)
                    put("scale", o.scale)
                    put("colorHex", o.colorHex)
                    put("npcMode", o.npcMode)
                    put("safeHouseEnabled", o.safeHouseEnabled)
                    put("housePrice", o.housePrice)
                })
            }
        })
        put("missions", JSONArray().apply {
            missions.forEach { m ->
                put(JSONObject().apply {
                    put("title", m.title)
                    put("presetType", m.presetType)
                    put("startX", m.startX)
                    put("startZ", m.startZ)
                    put("rewardPoints", m.rewardPoints)
                })
            }
        })
    }.toString(2)

    ZipOutputStream(FileOutputStream(outFile)).use { zos ->
        zos.putNextEntry(ZipEntry("game_manifest.json"))
        zos.write(manifestJson.toByteArray(Charsets.UTF_8))
        zos.closeEntry()

        val logoFile = project.exportLogoPath?.let { File(it) }?.takeIf { it.exists() }
        if (logoFile != null) {
            zos.putNextEntry(ZipEntry("res/launcher_logo.png"))
            FileInputStream(logoFile).use { it.copyTo(zos) }
            zos.closeEntry()
        }

        val htmlFile = project.customPhoneHtmlPath?.let { File(it) }?.takeIf { it.exists() }
        val phoneHtml = htmlFile?.readText(Charsets.UTF_8) ?: DefaultSmrPhoneHtml.TEMPLATE
        zos.putNextEntry(ZipEntry("assets/smr_phone.html"))
        zos.write(phoneHtml.toByteArray(Charsets.UTF_8))
        zos.closeEntry()
    }
    outFile.absolutePath
}.getOrNull()

/** Default HTML/CSS/JS source code for the SMR Mobile Phone so users can copy, redesign with AI & paste back. */
object DefaultSmrPhoneHtml {
    val TEMPLATE: String = """
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8" />
<meta name="viewport" content="width=device-width,initial-scale=1.0,user-scalable=no" />
<title>SMR Mobile</title>
<style>
  * { box-sizing: border-box; font-family: system-ui, sans-serif; }
  body { margin: 0; padding: 10px; background: linear-gradient(180deg,#0f172a,#020617); color: #f8fafc; }
  .bar { display:flex; justify-content:space-between; align-items:center; font-size:11px; color:#38bdf8; margin-bottom:8px; }
  .cash { background:#064e3b; color:#6ee7b7; padding:2px 8px; border-radius:999px; font-weight:700; }
  .grid { display:grid; grid-template-columns:1fr 1fr; gap:6px; margin-bottom:8px; }
  .card { background:rgba(30,41,59,0.92); border:1px solid #334155; border-radius:12px; padding:8px; }
  button { width:100%; border:none; border-radius:8px; padding:6px 8px; font-size:11px; font-weight:700; cursor:pointer; }
  .btn-cyan { background:#00e5ff; color:#020617; }
  .btn-amber { background:#ffb300; color:#020617; }
  .btn-green { background:#00e676; color:#020617; }
  .btn-dark { background:#1e293b; color:#e2e8f0; border:1px solid #475569; }
  .item { display:flex; justify-content:space-between; align-items:center; gap:6px; margin-top:6px; font-size:11px; }
  h4 { margin:0 0 6px 0; font-size:11px; color:#94a3b8; text-transform:uppercase; letter-spacing:0.6px; }
</style>
</head>
<body>
  <div class="bar">
    <span id="clock">SMR 12:00</span>
    <span class="cash" id="cash">$0</span>
  </div>
  <div class="grid">
    <button class="btn-cyan" onclick="SmrBridge.setSky('DAY')">Day</button>
    <button class="btn-amber" onclick="SmrBridge.setSky('AFTERNOON')">Afternoon</button>
    <button class="btn-dark" onclick="SmrBridge.setSky('NIGHT')">Night</button>
    <button class="btn-green" onclick="SmrBridge.enterCar()">Garage Car</button>
  </div>
  <div class="card">
    <h4>Missions</h4>
    <div id="missions">Loading...</div>
  </div>
  <div class="card" style="margin-top:8px;">
    <h4>Safe Houses</h4>
    <div id="houses">Loading...</div>
  </div>
<script>
  (function() {
    var d = window.SMR_DATA || { clock:'12:00', cash:0, missions:[], houses:[] };
    document.getElementById('clock').textContent = 'SMR ' + d.clock;
    document.getElementById('cash').textContent = '$' + d.cash;
    var mEl = document.getElementById('missions');
    mEl.innerHTML = d.missions.length ? '' : '<div style="font-size:11px;color:#64748b">No missions yet</div>';
    d.missions.forEach(function(m) {
      var row = document.createElement('div');
      row.className = 'item';
      var lbl = document.createElement('span');
      lbl.textContent = m.title + ' (+$' + m.reward + ')';
      row.appendChild(lbl);
      var b = document.createElement('button');
      b.className = 'btn-amber';
      b.style.width = 'auto';
      b.textContent = m.active ? 'Abort' : 'Start';
      b.onclick = function() {
        if (m.active) SmrBridge.abortMission();
        else SmrBridge.startMission(m.id);
      };
      row.appendChild(b);
      mEl.appendChild(row);
    });
    var hEl = document.getElementById('houses');
    hEl.textContent = '';
    if (!d.houses.length) {
      var nh = document.createElement('div');
      nh.style.fontSize = '11px';
      nh.style.color = '#64748b';
      nh.textContent = 'No safe houses yet';
      hEl.appendChild(nh);
    }
    d.houses.forEach(function(h) {
      var row = document.createElement('div');
      row.className = 'item';
      var lbl = document.createElement('span');
      lbl.textContent = h.name + ' ($' + h.price + ')';
      row.appendChild(lbl);
      var b = document.createElement('button');
      b.className = h.owned ? 'btn-green' : 'btn-cyan';
      b.style.width = 'auto';
      b.textContent = h.owned ? 'Spawn' : 'Buy';
      b.onclick = function() { SmrBridge.buyHouse(h.id); };
      row.appendChild(b);
      hEl.appendChild(row);
    });
  })();
</script>
</body>
</html>
    """.trimIndent()
}
