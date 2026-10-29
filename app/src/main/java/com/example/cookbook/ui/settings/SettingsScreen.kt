package com.example.cookbook.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.cookbook.domain.repository.AppSettings
import com.example.cookbook.ui.components.LoadingState
import com.example.cookbook.ui.components.rememberNotificationPermission

@Composable
fun SettingsScreen(viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) { viewModel.messages.collect { snackbar.showSnackbar(it) } }

    Scaffold(
        topBar = { TopAppBar(title = { Text("Settings") }) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Box(
            Modifier
                .padding(padding)
                .fillMaxSize(),
        ) {
            if (state.isLoading) {
                LoadingState()
            } else {
                SettingsContent(state.settings, viewModel)
            }
        }
    }
}

@Composable
private fun SettingsContent(settings: AppSettings, viewModel: SettingsViewModel) {
    Column(
        Modifier
            .fillMaxSize()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Heading("AI suggestions")
        Text(
            "AI features use the Anthropic API with your own key. The key is encrypted with the Android Keystore " +
                "and never leaves this device except to call api.anthropic.com. Everything else works offline.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ApiKeySection(settings, viewModel)
        ModelSection(settings, viewModel)
        PreferencesSection(settings, viewModel)
        HorizontalDivider()
        Heading("Reminders")
        ReminderSection(settings, viewModel)
    }
}

@Composable
private fun Heading(text: String) {
    Text(text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
}

@Composable
private fun ApiKeySection(settings: AppSettings, viewModel: SettingsViewModel) {
    var key by rememberSaveable { mutableStateOf("") }
    var visible by rememberSaveable { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    Text(
        if (settings.hasApiKey) "API key saved (ends in …${settings.apiKeyHint})" else "No API key set",
        style = MaterialTheme.typography.bodyLarge,
    )
    OutlinedTextField(
        value = key,
        onValueChange = {
            key = it
            error = null
        },
        label = { Text(if (settings.hasApiKey) "Replace API key" else "Anthropic API key") },
        placeholder = { Text("sk-ant-…") },
        singleLine = true,
        isError = error != null,
        supportingText = { Text(error ?: "Create a key at console.anthropic.com") },
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = if (visible) "Hide key" else "Show key",
                )
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = {
            error = viewModel.saveApiKey(key)
            if (error == null) {
                key = ""
                visible = false
            }
        }) { Text("Save key") }
        if (settings.hasApiKey) {
            OutlinedButton(onClick = viewModel::clearApiKey) { Text("Remove key") }
        }
    }
}

@Composable
private fun ModelSection(settings: AppSettings, viewModel: SettingsViewModel) {
    var model by rememberSaveable(settings.model) { mutableStateOf(settings.model) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    OutlinedTextField(
        value = model,
        onValueChange = {
            model = it
            error = null
        },
        label = { Text("Model") },
        singleLine = true,
        isError = error != null,
        supportingText = { Text(error ?: "Default: ${AppSettings.DEFAULT_MODEL}") },
        keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
        modifier = Modifier.fillMaxWidth(),
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = { error = viewModel.saveModel(model) }, enabled = model.trim() != settings.model) {
            Text("Save model")
        }
        if (settings.model != AppSettings.DEFAULT_MODEL) {
            TextButton(onClick = viewModel::resetModel) { Text("Reset to default") }
        }
    }
}

@Composable
private fun PreferencesSection(settings: AppSettings, viewModel: SettingsViewModel) {
    var prefs by rememberSaveable(settings.dietaryPreferences) { mutableStateOf(settings.dietaryPreferences) }
    OutlinedTextField(
        value = prefs,
        onValueChange = { prefs = it },
        label = { Text("Default dietary preferences") },
        placeholder = { Text("e.g. vegetarian, no nuts, low sodium") },
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedButton(onClick = { viewModel.saveDietaryPreferences(prefs) }, enabled = prefs.trim() != settings.dietaryPreferences) {
        Text("Save preferences")
    }
}

@Composable
private fun ReminderSection(settings: AppSettings, viewModel: SettingsViewModel) {
    var pickTime by rememberSaveable { mutableStateOf(false) }
    val requestPermission = rememberNotificationPermission { granted ->
        if (granted) {
            viewModel.setReminder(true, settings.reminderHour, settings.reminderMinute)
        } else {
            viewModel.notificationsDenied()
        }
    }
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(
                value = settings.reminderEnabled,
                role = Role.Switch,
                onValueChange = { enabled ->
                    if (enabled) requestPermission() else viewModel.setReminder(false, settings.reminderHour, settings.reminderMinute)
                },
            )
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("Daily meal reminder", style = MaterialTheme.typography.bodyLarge)
            Text(
                "Notifies you about your next planned meal",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = settings.reminderEnabled, onCheckedChange = null)
    }
    OutlinedButton(onClick = { pickTime = true }, enabled = settings.reminderEnabled) {
        Text("Reminder time: %02d:%02d".format(settings.reminderHour, settings.reminderMinute))
    }
    if (pickTime) {
        val timeState = rememberTimePickerState(settings.reminderHour, settings.reminderMinute)
        AlertDialog(
            onDismissRequest = { pickTime = false },
            title = { Text("Reminder time") },
            text = { TimePicker(state = timeState) },
            confirmButton = {
                TextButton(onClick = {
                    pickTime = false
                    viewModel.setReminder(true, timeState.hour, timeState.minute)
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickTime = false }) { Text("Cancel") } },
        )
    }
}
