package com.example.ui.viewmodel

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.local.ModelConfigEntity
import com.example.data.local.SkillEntity
import com.example.data.local.ThemeMode
import com.example.data.local.UserPreferenceEntity
import com.example.data.repository.ChatRepository
import com.example.data.util.SkillImporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class SettingsViewModel(
    private val repository: ChatRepository,
    private val skillImporter: SkillImporter = SkillImporter()
) : ViewModel() {

    val preferences: StateFlow<UserPreferenceEntity> = repository.observePreferences()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserPreferenceEntity())

    init {
        viewModelScope.launch {
            repository.ensureInitialized()
        }
    }

    val allModels: StateFlow<List<ModelConfigEntity>> = repository.observeAllModels()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val skills: StateFlow<List<SkillEntity>> = repository.observeAllSkills()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _skillFeedback = MutableStateFlow<String?>(null)
    val skillFeedback: StateFlow<String?> = _skillFeedback.asStateFlow()

    private val _isImportingSkills = MutableStateFlow(false)
    val isImportingSkills: StateFlow<Boolean> = _isImportingSkills.asStateFlow()

    fun isModelConfigured(model: ModelConfigEntity): Boolean =
        repository.router.isProviderConfigured(model)

    fun setPrimaryModel(modelId: String) {
        viewModelScope.launch {
            repository.setActiveModel(modelId, null)
        }
    }

    fun setFallbackModel(modelId: String?) {
        viewModelScope.launch {
            repository.setFallbackModel(modelId)
        }
    }

    fun setReasoningModeEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setReasoningModeEnabled(enabled)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            repository.setThemeMode(mode)
        }
    }

    fun setOnboardingCompleted(completed: Boolean) {
        viewModelScope.launch {
            repository.setOnboardingCompleted(completed)
        }
    }

    fun updatePreferences(updated: UserPreferenceEntity) {
        viewModelScope.launch {
            repository.savePreferences(updated)
        }
    }

    fun importSkills(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            _isImportingSkills.value = true
            val result = withContext(Dispatchers.IO) {
                skillImporter.importFromUris(uris)
            }
            if (result.imported.isNotEmpty()) {
                repository.saveImportedSkills(result.imported)
            }
            _skillFeedback.value = buildString {
                if (result.imported.isNotEmpty()) {
                    append("${result.imported.size} skill berhasil diimpor.")
                }
                if (result.errors.isNotEmpty()) {
                    if (isNotEmpty()) append(" ")
                    append(result.errors.joinToString("; "))
                }
            }.ifBlank { "Tidak ada file skill yang diimpor." }
            _isImportingSkills.value = false
        }
    }

    fun addOrUpdateSkill(skill: SkillEntity) {
        viewModelScope.launch {
            repository.saveSkill(skill)
            _skillFeedback.value = "Skill \"${skill.name}\" disimpan."
        }
    }

    fun setSkillEnabled(skillId: String, enabled: Boolean) {
        viewModelScope.launch {
            repository.setSkillEnabled(skillId, enabled)
        }
    }

    fun deleteSkill(skillId: String) {
        viewModelScope.launch {
            repository.deleteSkill(skillId)
            _skillFeedback.value = "Skill dihapus."
        }
    }

    fun clearSkillFeedback() {
        _skillFeedback.value = null
    }

    fun clearAllConversations() {
        viewModelScope.launch {
            repository.clearAllConversations()
        }
    }

    companion object {
        fun provideFactory(
            repository: ChatRepository,
            skillImporter: SkillImporter = SkillImporter()
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer { SettingsViewModel(repository, skillImporter) }
        }
    }
}
