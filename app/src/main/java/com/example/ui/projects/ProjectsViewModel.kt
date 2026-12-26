package com.example.ui.projects

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.EngineRepository
import com.example.data.GameProject
import com.example.data.SkyPhase
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface ProjectsUiState {
    data object Loading : ProjectsUiState
    data class Success(val projects: List<GameProject>) : ProjectsUiState
    data class Error(val message: String) : ProjectsUiState
}

class ProjectsViewModel(
    private val repository: EngineRepository,
    private val currentUserId: String
) : ViewModel() {

    val uiState: StateFlow<ProjectsUiState> = repository.observeProjects(currentUserId)
        .map<List<GameProject>, ProjectsUiState> { ProjectsUiState.Success(it) }
        .catch { error ->
            val fsError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsError == null && error is CancellationException) throw error
            val root = fsError ?: error
            Log.w("ProjectsVM", "Error observing projects", root)
            emit(ProjectsUiState.Error(root.message ?: "Unable to load projects."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = ProjectsUiState.Loading
        )

    private val _isCreating = MutableStateFlow(false)
    val isCreating: StateFlow<Boolean> = _isCreating.asStateFlow()

    private val _actionError = MutableStateFlow<String?>(null)
    val actionError: StateFlow<String?> = _actionError.asStateFlow()

    fun clearError() {
        _actionError.value = null
    }

    fun createProject(
        name: String,
        description: String,
        skyPhase: SkyPhase,
        includeStarterCity: Boolean,
        onCreated: (String) -> Unit
    ) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) {
            _actionError.value = "Please enter a project name."
            return
        }
        viewModelScope.launch {
            _isCreating.value = true
            _actionError.value = null
            val res = repository.createProject(cleanName, description, skyPhase, includeStarterCity)
            _isCreating.value = false
            res.onSuccess { id -> onCreated(id) }
                .onFailure { e -> _actionError.value = e.localizedMessage ?: "Failed to create project." }
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            repository.deleteProject(projectId)
                .onFailure { e -> _actionError.value = e.localizedMessage ?: "Failed to delete project." }
        }
    }
}
