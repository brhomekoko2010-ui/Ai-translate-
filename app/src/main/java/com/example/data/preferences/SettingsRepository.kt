package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.ArabicStyle
import com.example.data.model.OpenRouterModelOption
import com.example.data.model.OverlayStyle
import com.example.data.model.TranslationEngineMode
import com.example.data.model.TranslatorSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "turjuman_settings")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val MODEL_ID = stringPreferencesKey("model_id")
        val ENGINE_MODE = stringPreferencesKey("engine_mode")
        val OVERLAY_STYLE = stringPreferencesKey("overlay_style")
        val ARABIC_STYLE = stringPreferencesKey("arabic_style")
        val AUTO_SCAN_ENABLED = booleanPreferencesKey("auto_scan_enabled")
        val SCAN_INTERVAL_MS = longPreferencesKey("scan_interval_ms")
        val OVERLAY_OPACITY = floatPreferencesKey("overlay_opacity")
        val DARK_THEME = booleanPreferencesKey("dark_theme")
    }

    val settingsFlow: Flow<TranslatorSettings> = context.dataStore.data.map { prefs ->
        TranslatorSettings(
            modelId = prefs[Keys.MODEL_ID] ?: OpenRouterModelOption.PRESETS.first().id,
            engineMode = prefs[Keys.ENGINE_MODE]?.let { name ->
                TranslationEngineMode.entries.find { it.name == name }
            } ?: TranslationEngineMode.HYBRID_OCR_STREAM,
            overlayStyle = prefs[Keys.OVERLAY_STYLE]?.let { name ->
                OverlayStyle.entries.find { it.name == name }
            } ?: OverlayStyle.IN_PLACE_BADGES,
            arabicStyle = prefs[Keys.ARABIC_STYLE]?.let { name ->
                ArabicStyle.entries.find { it.name == name }
            } ?: ArabicStyle.CLEAR_MODERN,
            autoScanEnabled = prefs[Keys.AUTO_SCAN_ENABLED] ?: true,
            scanIntervalMs = prefs[Keys.SCAN_INTERVAL_MS] ?: 650L,
            overlayOpacity = prefs[Keys.OVERLAY_OPACITY] ?: 0.88f,
            darkTheme = prefs[Keys.DARK_THEME] ?: true
        )
    }

    suspend fun updateModelId(modelId: String) {
        context.dataStore.edit { it[Keys.MODEL_ID] = modelId.trim() }
    }

    suspend fun updateEngineMode(mode: TranslationEngineMode) {
        context.dataStore.edit { it[Keys.ENGINE_MODE] = mode.name }
    }

    suspend fun updateOverlayStyle(style: OverlayStyle) {
        context.dataStore.edit { it[Keys.OVERLAY_STYLE] = style.name }
    }

    suspend fun updateArabicStyle(style: ArabicStyle) {
        context.dataStore.edit { it[Keys.ARABIC_STYLE] = style.name }
    }

    suspend fun updateAutoScanEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_SCAN_ENABLED] = enabled }
    }

    suspend fun updateScanIntervalMs(intervalMs: Long) {
        context.dataStore.edit { it[Keys.SCAN_INTERVAL_MS] = intervalMs.coerceIn(300L, 3000L) }
    }

    suspend fun updateOverlayOpacity(opacity: Float) {
        context.dataStore.edit { it[Keys.OVERLAY_OPACITY] = opacity.coerceIn(0.45f, 0.98f) }
    }

    suspend fun updateDarkTheme(darkTheme: Boolean) {
        context.dataStore.edit { it[Keys.DARK_THEME] = darkTheme }
    }
}
