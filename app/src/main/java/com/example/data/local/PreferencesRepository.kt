package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.AppPreferences
import com.example.data.model.EngineMode
import com.example.data.model.TaskFocus
import com.example.data.model.ThemePreference
import com.example.data.model.ThinkingDepth
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "astra_opus_settings"
)

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val DEFAULT_MODE = stringPreferencesKey("default_mode")
        val THINKING_DEPTH = stringPreferencesKey("thinking_depth")
        val TASK_FOCUS = stringPreferencesKey("task_focus")
        val THEME_PREFERENCE = stringPreferencesKey("theme_preference")
        val SHOW_REASONING = booleanPreferencesKey("show_reasoning_by_default")
        val WEB_SEARCH = booleanPreferencesKey("web_search_enabled")
        val AUTO_FIX_CODE = booleanPreferencesKey("auto_fix_code_enabled")
        val OFFLINE_MODE_ONLY = booleanPreferencesKey("offline_mode_only")
    }

    val preferencesFlow: Flow<AppPreferences> = context.settingsDataStore.data.map { prefs ->
        AppPreferences(
            defaultMode = EngineMode.fromId(prefs[Keys.DEFAULT_MODE]),
            thinkingDepth = prefs[Keys.THINKING_DEPTH]?.let { ThinkingDepth.fromId(it) }
                ?: ThinkingDepth.FAST,
            taskFocus = TaskFocus.fromId(prefs[Keys.TASK_FOCUS]),
            themePreference = ThemePreference.fromId(prefs[Keys.THEME_PREFERENCE]),
            showReasoningByDefault = prefs[Keys.SHOW_REASONING] ?: false,
            webSearchEnabled = prefs[Keys.WEB_SEARCH] ?: false,
            autoFixCodeEnabled = prefs[Keys.AUTO_FIX_CODE] ?: true,
            offlineModeOnly = prefs[Keys.OFFLINE_MODE_ONLY] ?: false
        )
    }

    suspend fun setDefaultMode(mode: EngineMode) {
        context.settingsDataStore.edit { it[Keys.DEFAULT_MODE] = mode.id }
    }

    suspend fun setThinkingDepth(depth: ThinkingDepth) {
        context.settingsDataStore.edit { it[Keys.THINKING_DEPTH] = depth.id }
    }

    suspend fun setTaskFocus(focus: TaskFocus) {
        context.settingsDataStore.edit { it[Keys.TASK_FOCUS] = focus.id }
    }

    suspend fun setThemePreference(theme: ThemePreference) {
        context.settingsDataStore.edit { it[Keys.THEME_PREFERENCE] = theme.id }
    }

    suspend fun setShowReasoningByDefault(show: Boolean) {
        context.settingsDataStore.edit { it[Keys.SHOW_REASONING] = show }
    }

    suspend fun setWebSearchEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.WEB_SEARCH] = enabled }
    }

    suspend fun setAutoFixCodeEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.AUTO_FIX_CODE] = enabled }
    }

    suspend fun setOfflineModeOnly(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.OFFLINE_MODE_ONLY] = enabled }
    }
}
