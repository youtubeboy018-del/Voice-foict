package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.EngineAiService
import com.example.core.configureAppCheck
import com.example.data.EngineRepository
import com.example.ui.auth.AuthScreen
import com.example.ui.editor.EditorScreen
import com.example.ui.editor.EngineViewModel
import com.example.ui.projects.ProjectsScreen
import com.example.ui.projects.ProjectsViewModel
import com.example.ui.theme.FaysalOwgeTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure App Check with launch intent before UI or Firebase operations
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            FaysalOwgeTheme {
                FaysalOwgeApp()
            }
        }
    }
}

@Composable
fun FaysalOwgeApp() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            AuthenticatedEngineHost(currentUserId = user.uid)
        }
    }
}

@Composable
private fun AuthenticatedEngineHost(currentUserId: String) {
    var activeProjectId by remember { mutableStateOf<String?>(null) }

    val projectId = activeProjectId
    if (projectId == null) {
        val projectsVm: ProjectsViewModel = viewModel(
            key = "projects_$currentUserId",
            factory = viewModelFactory {
                initializer {
                    val app = checkNotNull(this[APPLICATION_KEY])
                    val dbId = app.getString(R.string.firestore_database_id)
                    val db = FirebaseFirestore.getInstance(dbId)
                    ProjectsViewModel(EngineRepository(db), currentUserId)
                }
            }
        )
        ProjectsScreen(
            viewModel = projectsVm,
            onOpenProject = { id -> activeProjectId = id }
        )
    } else {
        val engineVm: EngineViewModel = viewModel(
            key = "engine_${currentUserId}_$projectId",
            factory = viewModelFactory {
                initializer {
                    val app = checkNotNull(this[APPLICATION_KEY])
                    val dbId = app.getString(R.string.firestore_database_id)
                    val db = FirebaseFirestore.getInstance(dbId)
                    EngineViewModel(
                        repository = EngineRepository(db),
                        aiService = EngineAiService(),
                        currentUserId = currentUserId,
                        projectId = projectId
                    )
                }
            }
        )
        EditorScreen(
            viewModel = engineVm,
            onBack = { activeProjectId = null }
        )
    }
}
