package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.localization.AppLang
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "om_shiva_prefs")

class PreferencesManager(private val context: Context) {
    private object Keys {
        val LANGUAGE = stringPreferencesKey("language_code")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val FESTIVAL_REMINDERS = booleanPreferencesKey("festival_reminders")
        val MEETING_REMINDERS = booleanPreferencesKey("meeting_reminders")
    }

    val languageFlow: Flow<AppLang> = context.dataStore.data.map { prefs ->
        AppLang.fromCode(prefs[Keys.LANGUAGE] ?: AppLang.BN.code)
    }

    val notificationsEnabledFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.NOTIFICATIONS_ENABLED] ?: true
    }

    val festivalRemindersFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.FESTIVAL_REMINDERS] ?: true
    }

    val meetingRemindersFlow: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.MEETING_REMINDERS] ?: true
    }

    suspend fun setLanguage(lang: AppLang) {
        context.dataStore.edit { it[Keys.LANGUAGE] = lang.code }
    }

    suspend fun setNotificationsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
    }

    suspend fun setFestivalReminders(enabled: Boolean) {
        context.dataStore.edit { it[Keys.FESTIVAL_REMINDERS] = enabled }
    }

    suspend fun setMeetingReminders(enabled: Boolean) {
        context.dataStore.edit { it[Keys.MEETING_REMINDERS] = enabled }
    }
}
