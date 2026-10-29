package com.example.cookbook.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.cookbook.domain.repository.AppSettings
import com.example.cookbook.domain.repository.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

@Singleton
class SettingsRepositoryImpl @Inject constructor(
    @ApplicationContext context: Context,
    private val cipher: SecretCipher,
) : SettingsRepository {

    private val store = context.dataStore

    override val settings: Flow<AppSettings> = store.data.map { p ->
        val encrypted = p[API_KEY]
        AppSettings(
            hasApiKey = !encrypted.isNullOrEmpty(),
            apiKeyHint = p[API_KEY_HINT].orEmpty(),
            model = p[MODEL]?.takeIf { it.isNotBlank() } ?: AppSettings.DEFAULT_MODEL,
            dietaryPreferences = p[DIET].orEmpty(),
            reminderEnabled = p[REMINDER_ENABLED] ?: false,
            reminderHour = p[REMINDER_HOUR] ?: 9,
            reminderMinute = p[REMINDER_MINUTE] ?: 0,
        )
    }

    override suspend fun getApiKey(): String? {
        val encrypted = store.data.first()[API_KEY] ?: return null
        return cipher.decrypt(encrypted)?.takeIf { it.isNotBlank() }
    }

    override suspend fun setApiKey(key: String) {
        val trimmed = key.trim()
        val encrypted = cipher.encrypt(trimmed)
        store.edit {
            it[API_KEY] = encrypted
            // Only the last 4 characters are kept in clear text, so the UI can show which key is set.
            it[API_KEY_HINT] = trimmed.takeLast(4)
        }
    }

    override suspend fun clearApiKey() {
        store.edit {
            it.remove(API_KEY)
            it.remove(API_KEY_HINT)
        }
    }

    override suspend fun setModel(model: String) {
        store.edit { it[MODEL] = model.trim() }
    }

    override suspend fun setDietaryPreferences(prefs: String) {
        store.edit { it[DIET] = prefs.trim() }
    }

    override suspend fun setReminder(enabled: Boolean, hour: Int, minute: Int) {
        store.edit {
            it[REMINDER_ENABLED] = enabled
            it[REMINDER_HOUR] = hour
            it[REMINDER_MINUTE] = minute
        }
    }

    override suspend fun isSeeded(): Boolean = store.data.first()[SEEDED] ?: false

    override suspend fun markSeeded() {
        store.edit { it[SEEDED] = true }
    }

    private companion object {
        val API_KEY = stringPreferencesKey("api_key_enc")
        val API_KEY_HINT = stringPreferencesKey("api_key_hint")
        val MODEL = stringPreferencesKey("model")
        val DIET = stringPreferencesKey("diet")
        val REMINDER_ENABLED = booleanPreferencesKey("reminder_enabled")
        val REMINDER_HOUR = intPreferencesKey("reminder_hour")
        val REMINDER_MINUTE = intPreferencesKey("reminder_minute")
        val SEEDED = booleanPreferencesKey("seeded")
    }
}
