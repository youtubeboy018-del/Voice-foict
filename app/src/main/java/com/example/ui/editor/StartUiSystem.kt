package com.example.ui.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RotateRight
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.GameProject
import com.example.data.StartUiPreset
import com.example.ui.theme.EngineAmber
import com.example.ui.theme.EngineCyan
import com.example.ui.theme.EngineEmerald
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SlateHairline
import com.example.ui.theme.SlatePanelRaised
import java.io.File

/**
 * Editor panel for the game's Start UI System:
 * - Toggle Start UI on/off for the game
 * - Pick Preset: Character 360° (Free Fire style) or Simple Start (Background + START button)
 * - Upload/remove custom background image used in BOTH presets
 * - Live Preview button
 */
@Composable
fun StartUiDrawerPanel(
    project: GameProject,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectPreset: (StartUiPreset) -> Unit,
    onPickBackground: () -> Unit,
    onClearBackground: () -> Unit,
    onPreview: () -> Unit
) {
    val activePreset = project.startUiPresetEnum
    val bgFile = project.startUiBgPath?.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() }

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
                Icon(Icons.Default.Layers, contentDescription = null, tint = EngineCyan, modifier = Modifier.size(18.dp))
                Text("UI SYSTEM • START SCREEN", style = MaterialTheme.typography.labelLarge, color = EngineCyan)
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (project.startUiEnabled) "Active" else "Off",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (project.startUiEnabled) EngineEmerald else InkSecondary
                )
                Switch(
                    checked = project.startUiEnabled,
                    onCheckedChange = onToggleEnabled,
                    modifier = Modifier.testTag("start_ui_enable_switch")
                )
            }
        }

        // Preset selector cards
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StartUiPreset.entries.forEach { preset ->
                val selected = activePreset == preset
                val icon = if (preset == StartUiPreset.CHAR_360) Icons.Default.RotateRight else Icons.Default.Image
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (selected) EngineCyan.copy(alpha = 0.18f) else SlatePanelRaised,
                    border = BorderStroke(if (selected) 2.dp else 1.dp, if (selected) EngineCyan else SlateHairline),
                    modifier = Modifier
                        .weight(1f)
                        .clickable { onSelectPreset(preset) }
                        .testTag("start_ui_preset_${preset.name}")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = preset.label,
                            tint = if (selected) EngineCyan else InkSecondary,
                            modifier = Modifier.size(24.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = preset.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = preset.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = InkSecondary,
                                maxLines = 1
                            )
                        }
                        if (selected) {
                            Icon(Icons.Default.CheckCircle, contentDescription = "Selected", tint = EngineCyan, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }

        // Background Image + Preview Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = SlatePanelRaised,
                border = BorderStroke(1.dp, if (bgFile != null) EngineEmerald else SlateHairline),
                modifier = Modifier
                    .width(74.dp)
                    .height(44.dp)
                    .clickable(onClick = onPickBackground)
            ) {
                if (bgFile != null) {
                    AsyncImage(
                        model = bgFile,
                        contentDescription = "Start UI Background",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                        Icon(Icons.Default.Image, contentDescription = "No Background", tint = InkSecondary, modifier = Modifier.size(20.dp))
                    }
                }
            }

            OutlinedButton(
                onClick = onPickBackground,
                border = BorderStroke(1.dp, EngineAmber),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                modifier = Modifier.weight(1f).testTag("start_ui_pick_bg_btn")
            ) {
                Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, tint = EngineAmber, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text(
                    text = if (bgFile != null) "Change BG Image" else "Add BG Image",
                    style = MaterialTheme.typography.labelSmall,
                    color = EngineAmber
                )
            }

            if (bgFile != null) {
                IconButton(
                    onClick = onClearBackground,
                    modifier = Modifier.testTag("start_ui_clear_bg_btn")
                ) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = "Remove BG", tint = InkSecondary)
                }
            }

            Button(
                onClick = onPreview,
                colors = ButtonDefaults.buttonColors(containerColor = EngineEmerald, contentColor = ObsidianVoid),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.testTag("start_ui_preview_btn")
            ) {
                Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Preview", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/**
 * Minimal full-screen Landscape Start UI Overlay displayed right before gameplay starts.
 * - CHAR_360: Transparent drag-left/right layer over live rotating 3D Character on background image + START button
 * - SIMPLE: Full-screen background image + single START button
 */
@Composable
fun GameStartUiOverlay(
    gameName: String,
    preset: StartUiPreset,
    bgPath: String?,
    isPreviewOnly: Boolean,
    onRotate360: (Float) -> Unit,
    onStartClick: () -> Unit,
    onClosePreview: () -> Unit
) {
    val bgFile = bgPath?.takeIf { it.isNotBlank() }?.let { File(it) }?.takeIf { it.exists() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(
                if (preset == StartUiPreset.CHAR_360) {
                    Modifier.pointerInput(Unit) {
                        detectHorizontalDragGestures { change, dragAmount ->
                            change.consume()
                            onRotate360(dragAmount * 0.65f)
                        }
                    }
                } else {
                    Modifier.background(
                        Brush.verticalGradient(
                            colors = listOf(Color(0xFF0C1830), ObsidianVoid)
                        )
                    )
                }
            )
            .testTag("game_start_ui_overlay")
    ) {
        // SIMPLE preset renders background image full-bleed inside Compose
        if (preset == StartUiPreset.SIMPLE && bgFile != null) {
            AsyncImage(
                model = bgFile,
                contentDescription = "Start Screen Background",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.28f))
            )
        }

        // Subtle close button when previewing from Editor
        if (isPreviewOnly) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = ObsidianVoid.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, SlateHairline),
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(16.dp)
                    .clickable(onClick = onClosePreview)
                    .testTag("start_ui_close_preview_btn")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close Preview", tint = Color.White, modifier = Modifier.size(16.dp))
                    Text("Close Preview", style = MaterialTheme.typography.labelSmall, color = Color.White)
                }
            }
        }

        // Minimal Game Title
        Text(
            text = gameName.ifBlank { "FAYSAL OWGE" },
            style = MaterialTheme.typography.headlineMedium.copy(letterSpacing = 2.sp),
            color = Color.White,
            fontWeight = FontWeight.Black,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 20.dp)
                .background(ObsidianVoid.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                .padding(horizontal = 14.dp, vertical = 4.dp)
        )

        // Subtle 360° drag hint only on Character 360° preset
        if (preset == StartUiPreset.CHAR_360) {
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = ObsidianVoid.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, EngineCyan.copy(alpha = 0.5f)),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 22.dp, bottom = 24.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Default.RotateRight, contentDescription = null, tint = EngineCyan, modifier = Modifier.size(16.dp))
                    Text("Drag left / right", style = MaterialTheme.typography.labelSmall, color = Color.White)
                }
            }
        }

        // Clean START button (the only primary control requested!)
        Button(
            onClick = onStartClick,
            colors = ButtonDefaults.buttonColors(containerColor = EngineAmber, contentColor = ObsidianVoid),
            shape = RoundedCornerShape(16.dp),
            contentPadding = PaddingValues(horizontal = 36.dp, vertical = 14.dp),
            modifier = Modifier
                .align(if (preset == StartUiPreset.CHAR_360) Alignment.BottomEnd else Alignment.BottomCenter)
                .padding(
                    end = if (preset == StartUiPreset.CHAR_360) 28.dp else 0.dp,
                    bottom = if (preset == StartUiPreset.CHAR_360) 24.dp else 36.dp
                )
                .clip(RoundedCornerShape(16.dp))
                .testTag("start_ui_start_btn")
        ) {
            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                text = "START",
                style = MaterialTheme.typography.titleMedium.copy(letterSpacing = 2.sp),
                fontWeight = FontWeight.Black
            )
        }
    }
}
