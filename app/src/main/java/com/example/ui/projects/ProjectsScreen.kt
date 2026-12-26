package com.example.ui.projects

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.GameProject
import com.example.data.SkyPhase
import com.example.ui.auth.signOutUser
import com.example.ui.theme.EngineAmber
import com.example.ui.theme.EngineCyan
import com.example.ui.theme.EngineEmerald
import com.example.ui.theme.InkSecondary
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SlateHairline
import com.example.ui.theme.SlatePanel
import com.example.ui.theme.SlatePanelRaised
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectsScreen(
    viewModel: ProjectsViewModel,
    onOpenProject: (String) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isCreating by viewModel.isCreating.collectAsStateWithLifecycle()
    val actionError by viewModel.actionError.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    var showCreateDialog by remember { mutableStateOf(false) }
    var deleteCandidate by remember { mutableStateOf<GameProject?>(null) }

    LaunchedEffect(actionError) {
        if (actionError != null) {
            snackbarHostState.showSnackbar(actionError.orEmpty())
            viewModel.clearError()
        }
    }

    val userEmail = Firebase.auth.currentUser?.displayName
        ?: Firebase.auth.currentUser?.email
        ?: "Creator"

    Scaffold(
        containerColor = ObsidianBg,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = ObsidianBg,
                    titleContentColor = Color.White
                ),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = EngineCyan.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, EngineCyan.copy(alpha = 0.55f))
                        ) {
                            Icon(
                                imageVector = Icons.Default.ViewInAr,
                                contentDescription = null,
                                tint = EngineCyan,
                                modifier = Modifier
                                    .padding(6.dp)
                                    .size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "FAYSAL OWGE",
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White,
                                maxLines = 1
                            )
                            Text(
                                text = userEmail,
                                style = MaterialTheme.typography.labelSmall,
                                color = InkSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = { signOutUser(credentialManager, scope) },
                        modifier = Modifier.testTag("sign_out_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Logout,
                            contentDescription = "Sign Out",
                            tint = InkSecondary
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                containerColor = EngineCyan,
                contentColor = ObsidianVoid,
                modifier = Modifier.testTag("create_project_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Create Project")
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            when (val state = uiState) {
                is ProjectsUiState.Loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = EngineCyan)
                    }
                }
                is ProjectsUiState.Error -> {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Text(
                            text = "Failed to load projects",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = state.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = InkSecondary
                        )
                    }
                }
                is ProjectsUiState.Success -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 720.dp),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        item {
                            EngineHeroBanner(onCreateClick = { showCreateDialog = true })
                        }

                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "YOUR OPEN WORLDS (${state.projects.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = InkSecondary
                                )
                                Text(
                                    text = "CLOUD SYNCED",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EngineEmerald
                                )
                            }
                        }

                        if (state.projects.isEmpty()) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = SlatePanel,
                                    border = BorderStroke(1.dp, SlateHairline),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(28.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.ViewInAr,
                                            contentDescription = null,
                                            tint = EngineCyan,
                                            modifier = Modifier.size(44.dp)
                                        )
                                        Text(
                                            text = "No worlds created yet",
                                            style = MaterialTheme.typography.titleLarge,
                                            color = Color.White
                                        )
                                        Text(
                                            text = "Tap Create Project to launch a clean open grass world. Import your 3D city, place a Spawn Point, NPCs, Houses, and Missions.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = InkSecondary
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        Button(
                                            onClick = { showCreateDialog = true },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = EngineCyan,
                                                contentColor = ObsidianVoid
                                            ),
                                            modifier = Modifier.testTag("empty_create_project_btn")
                                        ) {
                                            Icon(Icons.Default.Add, contentDescription = null)
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Create Project")
                                        }
                                    }
                                }
                            }
                        } else {
                            items(state.projects, key = { it.id }) { project ->
                                ProjectCard(
                                    project = project,
                                    onOpen = { onOpenProject(project.id) },
                                    onDelete = { deleteCandidate = project }
                                )
                            }
                        }
                        item { Spacer(modifier = Modifier.height(72.dp)) }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateProjectDialog(
            isCreating = isCreating,
            onDismiss = { if (!isCreating) showCreateDialog = false },
            onCreate = { name, desc, sky, starter ->
                viewModel.createProject(name, desc, sky, starter) { projectId ->
                    showCreateDialog = false
                    onOpenProject(projectId)
                }
            }
        )
    }

    deleteCandidate?.let { proj ->
        AlertDialog(
            onDismissRequest = { deleteCandidate = null },
            containerColor = SlatePanelRaised,
            title = { Text("Delete \"${proj.name}\"?", color = Color.White) },
            text = {
                Text(
                    "All placed 3D objects, rigs, vehicles, and missions in this project will be removed permanently.",
                    color = InkSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.deleteProject(proj.id)
                        deleteCandidate = null
                    },
                    modifier = Modifier.testTag("confirm_delete_project_btn")
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteCandidate = null }) {
                    Text("Cancel", color = InkSecondary)
                }
            }
        )
    }
}

@Composable
private fun EngineHeroBanner(onCreateClick: () -> Unit) {
    val previewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_engine_hero_1798279902211)
    } else null

    Card(
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, EngineCyan.copy(alpha = 0.35f)),
        colors = CardDefaults.cardColors(containerColor = SlatePanel),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 8.5f)
        ) {
            AsyncImage(
                model = R.drawable.img_engine_hero_1798279902211,
                contentDescription = "Open World Engine Studio Preview",
                placeholder = previewPainter,
                error = previewPainter,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colorStops = arrayOf(
                                0.0f to ObsidianVoid.copy(alpha = 0.92f),
                                0.58f to ObsidianVoid.copy(alpha = 0.65f),
                                1.0f to Color.Transparent
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(18.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = EngineCyan.copy(alpha = 0.2f)
                ) {
                    Text(
                        text = "NO-CODE OPEN WORLD STUDIO",
                        style = MaterialTheme.typography.labelSmall,
                        color = EngineCyan,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Create & Play\nYour 3D City",
                        style = MaterialTheme.typography.headlineSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                    Button(
                        onClick = onCreateClick,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = EngineCyan,
                            contentColor = ObsidianVoid
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("hero_create_project_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Create Project", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun ProjectCard(
    project: GameProject,
    onOpen: () -> Unit,
    onDelete: () -> Unit
) {
    val skyRes = when (project.skyPhaseEnum) {
        SkyPhase.DAY -> R.drawable.img_sky_day_1798279901949
        SkyPhase.AFTERNOON -> R.drawable.img_sky_afternoon_1798279903201
        SkyPhase.NIGHT -> R.drawable.img_sky_night_1798279903615
    }
    val previewPainter = if (LocalInspectionMode.current) painterResource(skyRes) else null

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = SlatePanel),
        border = BorderStroke(1.dp, SlateHairline),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .testTag("project_card_${project.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(width = 96.dp, height = 76.dp)
                    .clip(RoundedCornerShape(12.dp))
            ) {
                AsyncImage(
                    model = skyRes,
                    contentDescription = project.skyPhaseEnum.label,
                    placeholder = previewPainter,
                    error = previewPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(5.dp)
                        .background(ObsidianVoid.copy(alpha = 0.78f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = project.skyPhaseEnum.label.uppercase(),
                        style = MaterialTheme.typography.labelSmall,
                        color = EngineAmber
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = project.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (project.description.isNotBlank()) {
                    Text(
                        text = project.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = InkSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatMini(Icons.Default.Layers, "${project.objectCount} objs", EngineCyan)
                    StatMini(Icons.Default.Flag, "${project.missionCount} missions", EngineAmber)
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(onClick = onOpen) {
                    Surface(
                        shape = CircleShape,
                        color = EngineCyan.copy(alpha = 0.16f)
                    ) {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Open Editor",
                            tint = EngineCyan,
                            modifier = Modifier
                                .padding(6.dp)
                                .size(20.dp)
                        )
                    }
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "Delete Project",
                        tint = InkSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun StatMini(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    tint: Color
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(13.dp))
        Spacer(modifier = Modifier.width(3.dp))
        Text(text, style = MaterialTheme.typography.labelSmall, color = InkSecondary)
    }
}

@Composable
private fun CreateProjectDialog(
    isCreating: Boolean,
    onDismiss: () -> Unit,
    onCreate: (String, String, SkyPhase, Boolean) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var skyPhase by remember { mutableStateOf(SkyPhase.DAY) }
    val includeStarterCity = false

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SlatePanelRaised,
        title = {
            Text(
                "Create Open World Project",
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(60) },
                    label = { Text("Project Name") },
                    placeholder = { Text("e.g. Dhaka Drift City") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("project_name_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it.take(200) },
                    label = { Text("Short Note (Optional)") },
                    placeholder = { Text("Open world racing & stunts") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    "Default Day / Night Sky",
                    style = MaterialTheme.typography.labelMedium,
                    color = InkSecondary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SkyPhase.entries.forEach { phase ->
                        FilterChip(
                            selected = skyPhase == phase,
                            onClick = { skyPhase = phase },
                            label = { Text(phase.label, style = MaterialTheme.typography.labelSmall) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = EngineCyan.copy(alpha = 0.22f),
                                selectedLabelColor = EngineCyan
                            )
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = EngineEmerald.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, EngineEmerald.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Clean Grass Open World", style = MaterialTheme.typography.labelMedium, color = EngineEmerald, fontWeight = FontWeight.Bold)
                        Text("Starts blank with green grass only. Import your 3D city and place a Spawn Point before pressing PLAY.", style = MaterialTheme.typography.labelSmall, color = InkSecondary)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(name, description, skyPhase, includeStarterCity) },
                enabled = !isCreating && name.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = EngineCyan,
                    contentColor = ObsidianVoid
                ),
                modifier = Modifier.testTag("confirm_create_project_btn")
            ) {
                if (isCreating) {
                    CircularProgressIndicator(Modifier.size(16.dp), color = ObsidianVoid, strokeWidth = 2.dp)
                } else {
                    Text("Create")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isCreating) {
                Text("Cancel", color = InkSecondary)
            }
        }
    )
}
