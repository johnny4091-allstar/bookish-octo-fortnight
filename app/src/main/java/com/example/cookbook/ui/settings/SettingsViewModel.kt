package com.example.cookbook.ui.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.cookbook.domain.repository.AppSettings
import com.example.cookbook.domain.repository.SettingsRepository
import com.example.cookbook.work.MealReminderWorker
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(val isLoading: Boolean = true, val settings: AppSettings = AppSettings())

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repository: SettingsRepository,
    @ApplicationContext private val context: Context,
) : ViewModel() {

    val state: StateFlow<SettingsUiState> = repository.settings
        .map { SettingsUiState(isLoading = false, settings = it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    private val events = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = events.receiveAsFlow()

    /** Returns an error message if the key is obviously invalid, otherwise saves it. */
    fun saveApiKey(key: String): String? {
        val trimmed = key.trim()
        if (trimmed.isEmpty()) return "Enter your API key"
        if (trimmed.any { it.isWhitespace() }) return "API keys don't contain spaces"
        if (trimmed.length < 20) return "That key looks too short"
        viewModelScope.launch {
            repository.setApiKey(trimmed)
            events.send("API key saved securely")
        }
        return null
    }

    fun clearApiKey() = viewModelScope.launch {
        repository.clearApiKey()
        events.send("API key removed")
    }

    fun saveModel(model: String): String? {
        val trimmed = model.trim()
        if (trimmed.isEmpty()) return "Enter a model name"
        if (trimmed.any { it.isWhitespace() }) return "Model names don't contain spaces"
        viewModelScope.launch {
            repository.setModel(trimmed)
            events.send("Model set to $trimmed")
        }
        return null
    }

    fun resetModel() = viewModelScope.launch { repository.setModel(AppSettings.DEFAULT_MODEL) }

    fun saveDietaryPreferences(prefs: String) = viewModelScope.launch {
        repository.setDietaryPreferences(prefs)
        events.send("Preferences saved")
    }

    fun setReminder(enabled: Boolean, hour: Int, minute: Int) = viewModelScope.launch {
        repository.setReminder(enabled, hour, minute)
        if (enabled) MealReminderWorker.schedule(context, hour, minute) else MealReminderWorker.cancel(context)
    }

    fun notificationsDenied() = viewModelScope.launch {
        events.send("Notifications are blocked. Enable them in system settings to get reminders.")
    }
}
