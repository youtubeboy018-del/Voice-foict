package com.example.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Gamepad
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RotateLeft
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Water
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.AssetCatalog
import com.example.data.AssetPreset
import com.example.data.CharacterAnim
import com.example.data.GameMission
import com.example.data.GameProject
import com.example.data.MissionPreset
import com.example.data.MissionWaypoint
import com.example.data.MobileControlSlot
import com.example.data.ObjectCategory
import com.example.data.RenderQuality
import com.example.data.SceneObject
import com.example.data.SkyPhase
import com.example.ui.theme.EngineAmber
import com.example.ui.theme.EngineCyan
import com.example.ui.theme.EngineEmerald
import com.example.ui.theme.EngineViolet
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SlateHairline
import com.example.ui.theme.SlatePanelRaised
import java.io.File

@Composable
fun AssetsDrawerPanel(
    onSpawnPreset: (AssetPreset) -> Unit,
    onImportModel: (ObjectCategory) -> Unit
) {
    var selectedCat by remember { mutableStateOf<ObjectCategory?>(null) }
    val filtered = remember(selectedCat) {
        if (selectedCat == null) AssetCatalog.presets
        else AssetCatalog.presets.filter { it.category == selectedCat }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Import custom 3D model row (.obj / .glb)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ImportActionChip(
                label = "Import Character",
                icon = Icons.Default.Person,
                tint = EngineViolet,
                testTag = "import_char_btn",
                onClick = { onImportModel(ObjectCategory.CHARACTER) }
            )
            ImportActionChip(
                label = "Import Car",
                icon = Icons.Default.DirectionsCar,
                tint = EngineCyan,
                testTag = "import_car_btn",
                onClick = { onImportModel(ObjectCategory.VEHICLE) }
            )
            ImportActionChip(
                label = "Import City/Prop",
                icon = Icons.Default.FileUpload,
                tint = EngineAmber,
                testTag = "import_city_btn",
                onClick = { onImportModel(ObjectCategory.BUILDING) }
            )
        }

        // Category filter chips
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = selectedCat == null,
                onClick = { selectedCat = null },
                label = { Text("All", style = MaterialTheme.typography.labelSmall) }
            )
            ObjectCategory.entries.forEach { cat ->
                FilterChip(
                    selected = selectedCat == cat,
                    onClick = { selectedCat = cat },
                    label = { Text(cat.label, style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = EngineCyan.copy(alpha = 0.22f),
                        selectedLabelColor = EngineCyan
                    )
                )
            }
        }

        // Craftland-style 1-tap spawn cards
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(filtered, key = { it.id }) { preset ->
                val accent = runCatching { Color(android.graphics.Color.parseColor(preset.colorHex)) }.getOrDefault(EngineCyan)
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SlatePanelRaised,
                    border = BorderStroke(1.dp, SlateHairline),
                    modifier = Modifier
                        .width(104.dp)
                        .clickable { onSpawnPreset(preset) }
                        .testTag("spawn_preset_${preset.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .background(accent.copy(alpha = 0.25f), RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = when (preset.category) {
                                    ObjectCategory.CHARACTER -> Icons.Default.Person
                                    ObjectCategory.VEHICLE -> Icons.Default.DirectionsCar
                                    else -> Icons.Default.Layers
                                },
                                contentDescription = preset.name,
                                tint = accent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Text(
                            text = preset.name,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            maxLines = 1
                        )
                        Text(
                            text = preset.category.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = InkSecondary,
                            maxLines = 1
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ImportActionChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = tint.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, tint.copy(alpha = 0.55f)),
        modifier = Modifier
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = Color.White)
        }
    }
}

@Composable
fun InspectorDrawerPanel(
    obj: SceneObject?,
    cameraX: Float,
    cameraZ: Float,
    previewAnim: CharacterAnim,
    onPreviewAnim: (CharacterAnim) -> Unit,
    onRename: (String) -> Unit,
    onNudge: (Float, Float, Float, Float, Float) -> Unit,
    onSetScale: (Double) -> Unit,
    onToggleWaterVolume: (Boolean) -> Unit,
    onToggleNpcMode: (Boolean) -> Unit,
    onAddNpcWaypointHere: () -> Unit,
    onClearNpcWaypoints: () -> Unit,
    onUpdateSafeHouse: (Boolean, Long, Float, Float, Float) -> Unit,
    onUploadHouseImage: () -> Unit,
    onColorChange: (String) -> Unit,
    onToggleCollider: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
    onFocusCamera: () -> Unit,
    onPromptIsCar: () -> Unit
) {
    if (obj == null) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Tap any 3D object, car, or character in the viewport to inspect & customize.",
                style = MaterialTheme.typography.bodyMedium,
                color = InkSecondary
            )
        }
        return
    }

    val swatches = listOf("#00E5FF", "#FFB300", "#A855F7", "#00E676", "#EF4444", "#E2E8F0", "#1E3A5F", "#1B263B")

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 260.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(obj.name, style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 1)
                Text(
                    text = "${obj.categoryEnum.label} • (${"%.1f".format(obj.posX)}, ${"%.1f".format(obj.posZ)}) • Rot ${obj.rotY.toInt()}°",
                    style = MaterialTheme.typography.labelSmall,
                    color = InkSecondary
                )
            }
            Row {
                IconButton(onClick = onFocusCamera) {
                    Icon(Icons.Default.Place, contentDescription = "Focus", tint = EngineCyan)
                }
                IconButton(onClick = onDuplicate) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Duplicate", tint = Color.White)
                }
                IconButton(onClick = onDelete, modifier = Modifier.testTag("inspector_delete_btn")) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", tint = MaterialTheme.colorScheme.error)
                }
            }
        }

        // Inline Object Rename Field
        var nameInput by remember(obj.id, obj.name) { mutableStateOf(obj.name) }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = nameInput,
                onValueChange = { nameInput = it.take(60) },
                label = { Text("Object Name", style = MaterialTheme.typography.labelSmall) },
                singleLine = true,
                modifier = Modifier.weight(1f).testTag("inspector_rename_input")
            )
            Button(
                onClick = { onRename(nameInput) },
                colors = ButtonDefaults.buttonColors(containerColor = EngineCyan, contentColor = ObsidianVoid),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                modifier = Modifier.testTag("inspector_rename_btn")
            ) {
                Text("Rename", style = MaterialTheme.typography.labelSmall)
            }
        }

        // NPC Mode & Waypoint Routing for Characters and Vehicles
        if (obj.categoryEnum == ObjectCategory.CHARACTER || obj.categoryEnum == ObjectCategory.VEHICLE || obj.vehicleConfirmed) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (obj.npcMode) EngineAmber.copy(alpha = 0.16f) else SlatePanelRaised,
                border = BorderStroke(1.dp, if (obj.npcMode) EngineAmber else SlateHairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Route, contentDescription = null, tint = EngineAmber, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Column {
                                Text(
                                    text = if (obj.categoryEnum == ObjectCategory.CHARACTER) "AI NPC Pedestrian Mode" else "AI NPC Traffic Car Mode",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White
                                )
                                Text(
                                    text = "${obj.parsedNpcWaypoints.size} waypoint(s) • Stops for player automatically",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = InkSecondary
                                )
                            }
                        }
                        Switch(
                            checked = obj.npcMode,
                            onCheckedChange = onToggleNpcMode,
                            modifier = Modifier.testTag("inspector_npc_toggle")
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onAddNpcWaypointHere,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            border = BorderStroke(1.dp, EngineCyan),
                            modifier = Modifier.weight(1f).testTag("inspector_add_wp_btn")
                        ) {
                            Text("+ Waypoint Here (${"%.0f".format(cameraX)}, ${"%.0f".format(cameraZ)})", style = MaterialTheme.typography.labelSmall, color = EngineCyan, maxLines = 1)
                        }
                        if (obj.parsedNpcWaypoints.isNotEmpty()) {
                            OutlinedButton(
                                onClick = onClearNpcWaypoints,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error)
                            ) {
                                Text("Clear", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }

        // Character Animation Previewer (All 8 animations!)
        if (obj.categoryEnum == ObjectCategory.CHARACTER) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CharacterAnim.entries.forEach { anim ->
                    FilterChip(
                        selected = previewAnim == anim,
                        onClick = { onPreviewAnim(anim) },
                        label = { Text(anim.label, style = MaterialTheme.typography.labelSmall) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = EngineViolet.copy(alpha = 0.28f),
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }
            if (obj.aiRigReady) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = EngineEmerald.copy(alpha = 0.14f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "AI Rig Ready: ${obj.rigProfile.rigSummary}",
                        style = MaterialTheme.typography.labelSmall,
                        color = EngineEmerald,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            }
        }

        // Vehicle AI Status
        if (obj.vehicleConfirmed || obj.categoryEnum == ObjectCategory.VEHICLE) {
            val vp = obj.vehicleProfile
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = EngineCyan.copy(alpha = 0.14f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = if (obj.aiCarReady) {
                        "AI Car Tuned (${vp.driveType}): ${vp.bodySummary} • ${(vp.maxSpeed * 3.6f).toInt()} km/h"
                    } else {
                        "Vehicle confirmed — tap \"AI Button\" on the right side to detect wheels & tune suspension."
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = EngineCyan,
                    modifier = Modifier.padding(8.dp)
                )
            }
        } else if (obj.categoryEnum != ObjectCategory.CHARACTER && obj.categoryEnum != ObjectCategory.ROAD) {
            OutlinedButton(
                onClick = onPromptIsCar,
                modifier = Modifier.fillMaxWidth(),
                border = BorderStroke(1.dp, EngineAmber.copy(alpha = 0.6f))
            ) {
                Icon(Icons.Default.DirectionsCar, contentDescription = null, tint = EngineAmber, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Is this a car? Convert to Drivable Vehicle", style = MaterialTheme.typography.labelSmall, color = EngineAmber)
            }
        }

        // Unlimited Scale Section (Tiny 0.001x to Giant 100,000x)
        var scaleInput by remember(obj.id, obj.scale) {
            mutableStateOf(
                if (obj.scale >= 100) "%.0f".format(obj.scale)
                else if (obj.scale >= 1) "%.2f".format(obj.scale)
                else "%.3f".format(obj.scale)
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "UNLIMITED SCALE (${scaleInput}x)",
                style = MaterialTheme.typography.labelSmall,
                color = EngineCyan,
                fontWeight = FontWeight.Bold
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = scaleInput,
                    onValueChange = { raw -> scaleInput = raw.filter { it.isDigit() || it == '.' }.take(9) },
                    label = { Text("Exact Scale", style = MaterialTheme.typography.labelSmall) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.weight(1f).testTag("inspector_scale_input")
                )
                Button(
                    onClick = {
                        val parsed = scaleInput.toDoubleOrNull()
                        if (parsed != null && parsed > 0.0) onSetScale(parsed)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = EngineCyan, contentColor = ObsidianVoid),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("inspector_scale_apply_btn")
                ) {
                    Text("Set", style = MaterialTheme.typography.labelSmall)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                QuickScaleChip("÷2", Modifier.weight(1f)) { onSetScale((obj.scale * 0.5).coerceAtLeast(0.001)) }
                QuickScaleChip("×2", Modifier.weight(1f)) { onSetScale(obj.scale * 2.0) }
                QuickScaleChip("×10", Modifier.weight(1f)) { onSetScale(obj.scale * 10.0) }
                QuickScaleChip("1×", Modifier.weight(1f)) { onSetScale(1.0) }
            }
        }

        // Transform Controls (Move / Rotate / Scale)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NudgeBtn(Icons.Default.KeyboardArrowLeft, "X-") { onNudge(-2f, 0f, 0f, 0f, 0f) }
            NudgeBtn(Icons.Default.KeyboardArrowRight, "X+") { onNudge(2f, 0f, 0f, 0f, 0f) }
            NudgeBtn(Icons.Default.KeyboardArrowUp, "Z-") { onNudge(0f, 0f, -2f, 0f, 0f) }
            NudgeBtn(Icons.Default.KeyboardArrowDown, "Z+") { onNudge(0f, 0f, 2f, 0f, 0f) }
            NudgeBtn(Icons.Default.RotateLeft, "L") { onNudge(0f, 0f, 0f, -15f, 0f) }
            NudgeBtn(Icons.Default.RotateRight, "R") { onNudge(0f, 0f, 0f, 15f, 0f) }
            NudgeBtn(Icons.Default.ZoomOut, "-") { onNudge(0f, 0f, 0f, 0f, -0.25f) }
            NudgeBtn(Icons.Default.ZoomIn, "+") { onNudge(0f, 0f, 0f, 0f, 0.25f) }
        }

        // Safe House Builder (Turn ANY House/Building into a purchasable SMR Safe House!)
        if (obj.categoryEnum != ObjectCategory.CHARACTER && obj.categoryEnum != ObjectCategory.VEHICLE && obj.categoryEnum != ObjectCategory.SPAWN && obj.categoryEnum != ObjectCategory.WATER && obj.categoryEnum != ObjectCategory.ROAD) {
            var priceText by remember(obj.id, obj.housePrice) { mutableStateOf(obj.housePrice.toString()) }
            var spawnX by remember(obj.id, obj.houseSpawnX) { mutableStateOf(obj.houseSpawnX.toFloat()) }
            var spawnY by remember(obj.id, obj.houseSpawnY) { mutableStateOf(obj.houseSpawnY.toFloat()) }
            var spawnZ by remember(obj.id, obj.houseSpawnZ) { mutableStateOf(obj.houseSpawnZ.toFloat()) }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (obj.actsAsSafeHouse) EngineEmerald.copy(alpha = 0.14f) else SlatePanelRaised,
                border = BorderStroke(1.dp, if (obj.actsAsSafeHouse) EngineEmerald else SlateHairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.Home, contentDescription = null, tint = EngineEmerald, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Column {
                                Text("Safe House (Buy in SMR Phone)", style = MaterialTheme.typography.labelMedium, color = Color.White)
                                Text(
                                    text = if (obj.houseOwned) "Status: OWNED" else "Price: $${obj.housePrice} • Spawn (${"%.0f".format(spawnX)}, ${"%.0f".format(spawnZ)})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = InkSecondary
                                )
                            }
                        }
                        Switch(
                            checked = obj.safeHouseEnabled,
                            onCheckedChange = { enabled ->
                                onUpdateSafeHouse(enabled, priceText.toLongOrNull() ?: obj.housePrice, spawnX, spawnY, spawnZ)
                            },
                            modifier = Modifier.testTag("inspector_safehouse_toggle")
                        )
                    }
                    if (obj.actsAsSafeHouse) {
                        val imgFile = obj.houseImagePath?.let { File(it) }?.takeIf { it.exists() }
                        if (imgFile != null) {
                            AsyncImage(
                                model = imgFile,
                                contentDescription = "Safe House Photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxWidth().height(72.dp).clip(RoundedCornerShape(8.dp))
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = priceText,
                                onValueChange = { raw -> priceText = raw.filter { it.isDigit() }.take(8) },
                                label = { Text("Price ($)", style = MaterialTheme.typography.labelSmall) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    onUpdateSafeHouse(true, priceText.toLongOrNull() ?: 10000L, spawnX, spawnY, spawnZ)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = EngineEmerald, contentColor = ObsidianVoid),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text("Save", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            OutlinedButton(
                                onClick = onUploadHouseImage,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                border = BorderStroke(1.dp, EngineAmber),
                                modifier = Modifier.weight(1f).testTag("inspector_house_photo_btn")
                            ) {
                                Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, tint = EngineAmber, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Gallery Photo", style = MaterialTheme.typography.labelSmall, color = EngineAmber)
                            }
                            OutlinedButton(
                                onClick = {
                                    spawnX = cameraX
                                    spawnY = 0f
                                    spawnZ = cameraZ
                                    onUpdateSafeHouse(true, priceText.toLongOrNull() ?: obj.housePrice, cameraX, 0f, cameraZ)
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                border = BorderStroke(1.dp, EngineCyan),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Set Spawn Here", style = MaterialTheme.typography.labelSmall, color = EngineCyan)
                            }
                        }
                    }
                }
            }
        }

        // Water Volume Toggle (turn ANY imported/placed model into swimmable water!)
        if (obj.categoryEnum != ObjectCategory.CHARACTER && obj.categoryEnum != ObjectCategory.VEHICLE && obj.categoryEnum != ObjectCategory.SPAWN) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (obj.actsAsWater) Color(0xFF0EA5E9).copy(alpha = 0.20f) else SlatePanelRaised,
                border = BorderStroke(1.dp, if (obj.actsAsWater) Color(0xFF0EA5E9) else SlateHairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Water, contentDescription = null, tint = Color(0xFF38BDF8), modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text("Water Volume (Swim Zone)", style = MaterialTheme.typography.labelMedium, color = Color.White)
                            Text("Enter in Play mode to swim automatically", style = MaterialTheme.typography.labelSmall, color = InkSecondary)
                        }
                    }
                    Switch(
                        checked = obj.actsAsWater,
                        onCheckedChange = onToggleWaterVolume,
                        modifier = Modifier.testTag("inspector_water_toggle")
                    )
                }
            }
        }

        // Color swatches + Collider toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                swatches.forEach { hex ->
                    val c = runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(EngineCyan)
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(c)
                            .clickable { onColorChange(hex) }
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Collider", style = MaterialTheme.typography.labelSmall, color = InkSecondary)
                Spacer(modifier = Modifier.width(6.dp))
                Switch(checked = obj.colliderEnabled, onCheckedChange = { onToggleCollider() })
            }
        }
    }
}

@Composable
private fun QuickScaleChip(
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = SlatePanelRaised,
        border = BorderStroke(1.dp, EngineCyan.copy(alpha = 0.45f)),
        modifier = modifier
            .height(36.dp)
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = EngineCyan, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun NudgeBtn(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    cd: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = SlatePanelRaised,
        border = BorderStroke(1.dp, SlateHairline),
        modifier = Modifier
            .size(38.dp)
            .clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = cd, tint = Color.White, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
fun MissionsDrawerPanel(
    missions: List<GameMission>,
    playerX: Float,
    playerZ: Float,
    isAiBusy: Boolean = false,
    onAddBankRobberyPreset: () -> Unit = {},
    onGenerateAiMission: (MissionPreset) -> Unit = {},
    onSaveMission: (String?, String, MissionPreset, Float, Float, String, String, List<MissionWaypoint>, Int, Int, Boolean) -> Unit,
    onDeleteMission: (String) -> Unit
) {
    var editing by remember { mutableStateOf<GameMission?>(null) }
    var showEditor by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 210.dp)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("MISSIONS (${missions.size})", style = MaterialTheme.typography.labelLarge, color = EngineAmber)
            Spacer(Modifier.width(4.dp))
            Button(
                onClick = onAddBankRobberyPreset,
                colors = ButtonDefaults.buttonColors(containerColor = EngineEmerald, contentColor = ObsidianVoid),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.testTag("add_bank_robbery_btn")
            ) {
                Icon(Icons.Default.Flag, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("Bank Robbery (+3D Bank)", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            }
            OutlinedButton(
                onClick = { onGenerateAiMission(MissionPreset.BANK_ROBBERY) },
                enabled = !isAiBusy,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                border = BorderStroke(1.dp, EngineViolet),
                modifier = Modifier.testTag("generate_ai_mission_btn")
            ) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = EngineViolet, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (isAiBusy) "Thinking..." else "AI Mission", style = MaterialTheme.typography.labelSmall, color = EngineViolet)
            }
            Button(
                onClick = {
                    editing = null
                    showEditor = true
                },
                colors = ButtonDefaults.buttonColors(containerColor = EngineAmber, contentColor = ObsidianVoid),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.testTag("add_mission_btn")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Custom", style = MaterialTheme.typography.labelSmall)
            }
        }

        if (missions.isEmpty()) {
            Text(
                "Add a Race, Checkpoint Run, VIP Delivery, or Zone Trigger with custom on-screen messages.",
                style = MaterialTheme.typography.bodyMedium,
                color = InkSecondary
            )
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(missions, key = { it.id }) { m ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = SlatePanelRaised,
                        border = BorderStroke(1.dp, SlateHairline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                editing = m
                                showEditor = true
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Flag, contentDescription = null, tint = EngineAmber, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(m.title, style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 1)
                                Text(
                                    "${m.presetEnum.label} • ${m.parsedWaypoints.size} waypoints • +${m.rewardPoints} pts",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = InkSecondary
                                )
                            }
                            IconButton(onClick = { onDeleteMission(m.id) }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", tint = InkSecondary)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditor) {
        MissionEditorDialog(
            initial = editing,
            defaultX = playerX,
            defaultZ = playerZ,
            onDismiss = { showEditor = false },
            onSave = { title, preset, sx, sz, sMsg, fMsg, wps, reward, limit, auto ->
                onSaveMission(editing?.id, title, preset, sx, sz, sMsg, fMsg, wps, reward, limit, auto)
                showEditor = false
            }
        )
    }
}

@Composable
private fun MissionEditorDialog(
    initial: GameMission?,
    defaultX: Float,
    defaultZ: Float,
    onDismiss: () -> Unit,
    onSave: (String, MissionPreset, Float, Float, String, String, List<MissionWaypoint>, Int, Int, Boolean) -> Unit
) {
    var preset by remember { mutableStateOf(initial?.presetEnum ?: MissionPreset.RACE) }
    var title by remember { mutableStateOf(initial?.title ?: preset.label) }
    var startMsg by remember { mutableStateOf(initial?.startMessage ?: preset.defaultStartMsg) }
    var finishMsg by remember { mutableStateOf(initial?.finishMessage ?: preset.defaultFinishMsg) }
    val startX = initial?.startX?.toFloat() ?: defaultX
    val startZ = initial?.startZ?.toFloat() ?: defaultZ
    val waypoints = remember {
        mutableStateListOf<MissionWaypoint>().apply {
            if (initial != null && initial.parsedWaypoints.isNotEmpty()) {
                addAll(initial.parsedWaypoints)
            } else {
                add(MissionWaypoint(startX, startZ + 14f, "Checkpoint 1 reached!", 4.5f))
                add(MissionWaypoint(startX + 12f, startZ + 22f, "Almost at finish!", 4.5f))
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SlatePanelRaised,
        title = { Text("Mission Preset Editor", color = Color.White) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MissionPreset.entries.forEach { p ->
                        FilterChip(
                            selected = preset == p,
                            onClick = {
                                preset = p
                                if (initial == null) {
                                    title = p.label
                                    startMsg = p.defaultStartMsg
                                    finishMsg = p.defaultFinishMsg
                                }
                            },
                            label = { Text(p.label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(60) },
                    label = { Text("Mission Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = startMsg,
                    onValueChange = { startMsg = it.take(180) },
                    label = { Text("On-Screen Start Message") },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = finishMsg,
                    onValueChange = { finishMsg = it.take(180) },
                    label = { Text("On-Screen Finish Message") },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Waypoints (${waypoints.size}/8)", style = MaterialTheme.typography.labelMedium, color = EngineAmber)
                    TextButton(
                        onClick = {
                            if (waypoints.size < 8) {
                                val last = waypoints.lastOrNull()
                                waypoints.add(
                                    MissionWaypoint(
                                        x = (last?.x ?: startX) + 8f,
                                        z = (last?.z ?: startZ) + 8f,
                                        message = "Checkpoint ${waypoints.size + 1}!"
                                    )
                                )
                            }
                        }
                    ) {
                        Text("+ Add Point", color = EngineCyan)
                    }
                }
                waypoints.forEachIndexed { idx, wp ->
                    Text(
                        text = "#${idx + 1} (${"%.0f".format(wp.x)}, ${"%.0f".format(wp.z)}) — ${wp.message}",
                        style = MaterialTheme.typography.labelSmall,
                        color = InkSecondary
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        title, preset, startX, startZ, startMsg, finishMsg,
                        waypoints.toList(), preset.defaultReward, preset.defaultTimeSec, true
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = EngineAmber, contentColor = ObsidianVoid)
            ) {
                Text("Save Mission")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = InkSecondary) }
        }
    )
}

@Composable
fun ControlsDrawerPanel(
    project: GameProject,
    onOpenHudEditor: () -> Unit,
    onPickControlImage: (MobileControlSlot) -> Unit,
    onResetControlImage: (MobileControlSlot) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 210.dp)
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
                Icon(Icons.Default.Gamepad, contentDescription = null, tint = EngineViolet, modifier = Modifier.size(18.dp))
                Text("MOBILE CONTROLS & HUD", style = MaterialTheme.typography.labelLarge, color = EngineViolet)
            }
            Button(
                onClick = onOpenHudEditor,
                colors = ButtonDefaults.buttonColors(containerColor = EngineCyan, contentColor = ObsidianVoid),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                modifier = Modifier.testTag("open_hud_editor_btn")
            ) {
                Text("Edit HUD Layout", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            }
        }

        Text(
            text = "Drag & resize Joystick, Action Buttons & SMR Phone via \"Edit HUD Layout\", or replace icons below.",
            style = MaterialTheme.typography.labelSmall,
            color = InkSecondary
        )

        MobileControlSlot.entries.forEach { slot ->
            val customPath = project.customIconFor(slot)
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = SlatePanelRaised,
                border = BorderStroke(1.dp, if (customPath != null) EngineCyan.copy(alpha = 0.55f) else SlateHairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(EngineCyan.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            if (customPath != null) {
                                AsyncImage(
                                    model = File(customPath),
                                    contentDescription = slot.label,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.size(38.dp).clip(CircleShape)
                                )
                            } else {
                                Icon(
                                    imageVector = if (slot == MobileControlSlot.PHONE) Icons.Default.Smartphone else Icons.Default.Gamepad,
                                    contentDescription = slot.label,
                                    tint = EngineCyan,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(slot.label, style = MaterialTheme.typography.labelMedium, color = Color.White)
                            Text(
                                text = if (customPath != null) "Custom image active" else "Default engine icon",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (customPath != null) EngineEmerald else InkSecondary
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedButton(
                            onClick = { onPickControlImage(slot) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            border = BorderStroke(1.dp, EngineCyan.copy(alpha = 0.65f)),
                            modifier = Modifier.testTag("pick_control_icon_${slot.key}")
                        ) {
                            Text("Change", style = MaterialTheme.typography.labelSmall, color = EngineCyan)
                        }
                        if (customPath != null) {
                            IconButton(
                                onClick = { onResetControlImage(slot) },
                                modifier = Modifier.testTag("reset_control_icon_${slot.key}")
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

@Composable
fun SkyAndGraphicsDrawerPanel(
    project: GameProject,
    currentHour: Float,
    onSelectSkyPhase: (SkyPhase) -> Unit,
    onSetTimeOfDay: (Float) -> Unit,
    onUploadCustomSky: (SkyPhase) -> Unit,
    onToggleAutoCycle: (Boolean) -> Unit,
    onSetQuality: (RenderQuality) -> Unit,
    onSetChunkRadius: (Int) -> Unit,
    onToggleColliders: (Boolean) -> Unit,
    onToggleCullingMap: (Boolean) -> Unit
) {
    val hr = currentHour.toInt().coerceIn(0, 23)
    val mn = ((currentHour - hr) * 60f).toInt().coerceIn(0, 59)
    val clockLabel = "%02d:%02d".format(hr, mn)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 210.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("24-HOUR REALISTIC SKY CYCLE ($clockLabel)", style = MaterialTheme.typography.labelLarge, color = EngineCyan)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SkyPhase.entries.forEach { phase ->
                val res = when (phase) {
                    SkyPhase.DAY -> R.drawable.img_sky_day_1798279901949
                    SkyPhase.AFTERNOON -> R.drawable.img_sky_afternoon_1798279903201
                    SkyPhase.NIGHT -> R.drawable.img_sky_night_1798279903615
                }
                val selected = project.skyPhaseEnum == phase
                val preview = if (LocalInspectionMode.current) painterResource(res) else null
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) EngineCyan else SlateHairline),
                    color = SlatePanelRaised,
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onSelectSkyPhase(phase) }
                        .testTag("sky_phase_${phase.name}")
                ) {
                    Column {
                        Box(modifier = Modifier.fillMaxWidth().height(46.dp)) {
                            AsyncImage(
                                model = project.customSkyFor(phase) ?: res,
                                contentDescription = phase.label,
                                placeholder = preview,
                                error = preview,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxWidth().height(46.dp)
                            )
                            if (selected) {
                                Icon(
                                    Icons.Default.CheckCircle,
                                    contentDescription = "Selected",
                                    tint = EngineCyan,
                                    modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(15.dp)
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 3.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${phase.label} (${phase.bnLabel})", style = MaterialTheme.typography.labelSmall, color = Color.White, maxLines = 1)
                        }
                    }
                }
            }
        }

        // Start-hour slider + 24 min = 24h indicator
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("Start Hour: $clockLabel", style = MaterialTheme.typography.labelSmall, color = EngineAmber)
            Slider(
                value = currentHour.coerceIn(0f, 24f),
                onValueChange = onSetTimeOfDay,
                valueRange = 0f..24f,
                modifier = Modifier.weight(1f).testTag("sky_hour_slider")
            )
        }

        OutlinedButton(
            onClick = { onUploadCustomSky(project.skyPhaseEnum) },
            border = BorderStroke(1.dp, EngineAmber.copy(alpha = 0.7f)),
            modifier = Modifier.fillMaxWidth().testTag("upload_custom_sky_btn")
        ) {
            Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, tint = EngineAmber, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("Upload Custom ${project.skyPhaseEnum.label} Sky Image", style = MaterialTheme.typography.labelSmall, color = EngineAmber)
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("Auto Day-Night Cycle", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                Text("24 min real time = 24h game cycle (1 min = 1h)", style = MaterialTheme.typography.labelSmall, color = InkSecondary)
            }
            Switch(checked = project.autoCycle, onCheckedChange = onToggleAutoCycle)
        }

        // Graphics Quality & Chunk Streaming Radius
        Text("GRAPHICS & CHUNK STREAMING", style = MaterialTheme.typography.labelLarge, color = EngineEmerald)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            RenderQuality.entries.forEach { q ->
                FilterChip(
                    selected = project.renderQualityEnum == q,
                    onClick = { onSetQuality(q) },
                    label = { Text(q.label, style = MaterialTheme.typography.labelSmall) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = EngineEmerald.copy(alpha = 0.22f),
                        selectedLabelColor = EngineEmerald
                    )
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("Chunk Stream Radius: ${project.chunkLoadRadius}", style = MaterialTheme.typography.labelMedium, color = InkSecondary)
            Slider(
                value = project.chunkLoadRadius.toFloat(),
                onValueChange = { onSetChunkRadius(it.toInt().coerceIn(1, 3)) },
                valueRange = 1f..3f,
                steps = 1,
                modifier = Modifier.width(150.dp)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Colliders", style = MaterialTheme.typography.labelSmall, color = InkSecondary)
                Spacer(modifier = Modifier.width(6.dp))
                Switch(checked = project.showColliders, onCheckedChange = onToggleColliders)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Cull Map", style = MaterialTheme.typography.labelSmall, color = InkSecondary)
                Spacer(modifier = Modifier.width(6.dp))
                Switch(checked = project.showCullingMap, onCheckedChange = onToggleCullingMap)
            }
        }
    }
}

@Composable
fun IsThisACarDialog(
    obj: SceneObject,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SlatePanelRaised,
        icon = { Icon(Icons.Default.DirectionsCar, contentDescription = null, tint = EngineCyan, modifier = Modifier.size(32.dp)) },
        title = { Text("Is this a car?", color = Color.White, style = MaterialTheme.typography.headlineSmall) },
        text = {
            Text(
                "Mark \"${obj.name}\" as a drivable vehicle? After tapping OK, press the AI Button on the right side so AI detects the 4 wheels, suspension, and driving physics.",
                color = InkSecondary
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = EngineCyan, contentColor = ObsidianVoid),
                modifier = Modifier.testTag("confirm_is_car_btn")
            ) {
                Text("OK")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel", color = InkSecondary) }
        }
    )
}

@Composable
fun AiResultModal(
    dialog: AiFeedbackDialog,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SlatePanelRaised,
        icon = {
            Icon(
                Icons.Default.AutoAwesome,
                contentDescription = null,
                tint = if (dialog.isError) MaterialTheme.colorScheme.error else EngineCyan,
                modifier = Modifier.size(30.dp)
            )
        },
        title = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = (if (dialog.isError) MaterialTheme.colorScheme.error else EngineEmerald).copy(alpha = 0.2f)
                ) {
                    Text(
                        dialog.badge,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (dialog.isError) MaterialTheme.colorScheme.error else EngineEmerald,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(dialog.title, color = Color.White, style = MaterialTheme.typography.titleLarge)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(dialog.summary, color = Color(0xFFCBD5E1), style = MaterialTheme.typography.bodyMedium)
                dialog.metrics.forEach { (k, v) ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(k, style = MaterialTheme.typography.labelSmall, color = InkSecondary)
                        Text(v, style = MaterialTheme.typography.labelMedium, color = EngineCyan, fontWeight = FontWeight.Bold)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = EngineCyan, contentColor = ObsidianVoid)
            ) {
                Text("Done")
            }
        }
    )
}
