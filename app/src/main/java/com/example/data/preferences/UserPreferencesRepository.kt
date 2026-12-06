package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "mishkah_prefs")

data class UserPreferences(
    // Appearance
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    // Mushaf
    val lastPage: Int = 1,
    val lastSurahId: Int = 1,
    val lastAyahNumber: Int = 1,
    val keepScreenOn: Boolean = false,
    val showReadingIndicators: Boolean = true,
    // Reading
    val continuousAutoAdvanceAudio: Boolean = false,
    // Recitation (Tasmie)
    val silenceTimeoutMs: Int = 3500,
    val vadSensitivity: Float = 0.55f,
    val recitationHideTextByDefault: Boolean = false,
    val modelDownloadWifiOnly: Boolean = true,
    val autoDownloadModelOnInstall: Boolean = true,
    // Audio
    val selectedReciterId: Int = 7,
    val selectedTafsirId: Int = 16,
    val defaultRepeatCount: Int = 1,
    val moveToNextAfterRepeat: Boolean = false,
    val playbackSpeed: Float = 1.0f,
    val audioVolume: Float = 1.0f,
    val lastAudioSurahId: Int = 1,
    val lastAudioAyahNumber: Int = 1,
    // Memorization
    val dailyMemorizationTarget: Int = 5
)

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val LAST_PAGE = intPreferencesKey("last_page")
        val LAST_SURAH_ID = intPreferencesKey("last_surah_id")
        val LAST_AYAH_NUMBER = intPreferencesKey("last_ayah_number")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val SHOW_READING_INDICATORS = booleanPreferencesKey("show_reading_indicators")
        val CONTINUOUS_AUTO_ADVANCE = booleanPreferencesKey("continuous_auto_advance")

        val SILENCE_TIMEOUT_MS = intPreferencesKey("silence_timeout_ms")
        val VAD_SENSITIVITY = floatPreferencesKey("vad_sensitivity")
        val RECITATION_HIDE_TEXT = booleanPreferencesKey("recitation_hide_text")
        val MODEL_WIFI_ONLY = booleanPreferencesKey("model_wifi_only")
        val AUTO_DOWNLOAD_MODEL = booleanPreferencesKey("auto_download_model")

        val RECITER_ID = intPreferencesKey("selected_reciter_id")
        val TAFSIR_ID = intPreferencesKey("selected_tafsir_id")
        val DEFAULT_REPEAT = intPreferencesKey("default_repeat")
        val MOVE_NEXT_AFTER_REPEAT = booleanPreferencesKey("move_next_after_repeat")
        val PLAYBACK_SPEED = floatPreferencesKey("playback_speed")
        val AUDIO_VOLUME = floatPreferencesKey("audio_volume")
        val LAST_AUDIO_SURAH = intPreferencesKey("last_audio_surah")
        val LAST_AUDIO_AYAH = intPreferencesKey("last_audio_ayah")

        val DAILY_MEM_TARGET = intPreferencesKey("daily_mem_target")
    }

    val preferencesFlow: Flow<UserPreferences> = context.dataStore.data.map { prefs ->
        val themeStr = prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name
        val theme = runCatching { ThemeMode.valueOf(themeStr) }.getOrDefault(ThemeMode.SYSTEM)
        UserPreferences(
            themeMode = theme,
            lastPage = (prefs[Keys.LAST_PAGE] ?: 1).coerceIn(1, 604),
            lastSurahId = (prefs[Keys.LAST_SURAH_ID] ?: 1).coerceIn(1, 114),
            lastAyahNumber = (prefs[Keys.LAST_AYAH_NUMBER] ?: 1).coerceAtLeast(1),
            keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: false,
            showReadingIndicators = prefs[Keys.SHOW_READING_INDICATORS] ?: true,
            continuousAutoAdvanceAudio = prefs[Keys.CONTINUOUS_AUTO_ADVANCE] ?: false,
            silenceTimeoutMs = (prefs[Keys.SILENCE_TIMEOUT_MS] ?: 3500).coerceIn(1500, 7000),
            vadSensitivity = (prefs[Keys.VAD_SENSITIVITY] ?: 0.55f).coerceIn(0.2f, 0.9f),
            recitationHideTextByDefault = prefs[Keys.RECITATION_HIDE_TEXT] ?: false,
            modelDownloadWifiOnly = prefs[Keys.MODEL_WIFI_ONLY] ?: true,
            autoDownloadModelOnInstall = prefs[Keys.AUTO_DOWNLOAD_MODEL] ?: true,
            selectedReciterId = prefs[Keys.RECITER_ID] ?: 7,
            selectedTafsirId = prefs[Keys.TAFSIR_ID] ?: 16,
            defaultRepeatCount = (prefs[Keys.DEFAULT_REPEAT] ?: 1).coerceAtLeast(1),
            moveToNextAfterRepeat = prefs[Keys.MOVE_NEXT_AFTER_REPEAT] ?: false,
            playbackSpeed = (prefs[Keys.PLAYBACK_SPEED] ?: 1.0f).coerceIn(0.5f, 2.0f),
            audioVolume = (prefs[Keys.AUDIO_VOLUME] ?: 1.0f).coerceIn(0f, 1.0f),
            lastAudioSurahId = (prefs[Keys.LAST_AUDIO_SURAH] ?: 1).coerceIn(1, 114),
            lastAudioAyahNumber = (prefs[Keys.LAST_AUDIO_AYAH] ?: 1).coerceAtLeast(1),
            dailyMemorizationTarget = (prefs[Keys.DAILY_MEM_TARGET] ?: 5).coerceIn(1, 50)
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setLastPosition(pageNumber: Int, surahId: Int? = null, ayahNumber: Int? = null) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_PAGE] = pageNumber.coerceIn(1, 604)
            if (surahId != null) prefs[Keys.LAST_SURAH_ID] = surahId.coerceIn(1, 114)
            if (ayahNumber != null) prefs[Keys.LAST_AYAH_NUMBER] = ayahNumber.coerceAtLeast(1)
        }
    }

    suspend fun setLastPage(pageNumber: Int) {
        setLastPosition(pageNumber = pageNumber)
    }

    suspend fun setKeepScreenOn(enabled: Boolean) {
        context.dataStore.edit { it[Keys.KEEP_SCREEN_ON] = enabled }
    }

    suspend fun setShowReadingIndicators(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SHOW_READING_INDICATORS] = enabled }
    }

    suspend fun setContinuousAutoAdvanceAudio(enabled: Boolean) {
        context.dataStore.edit { it[Keys.CONTINUOUS_AUTO_ADVANCE] = enabled }
    }

    suspend fun setSilenceTimeoutMs(timeoutMs: Int) {
        context.dataStore.edit { it[Keys.SILENCE_TIMEOUT_MS] = timeoutMs.coerceIn(1500, 7000) }
    }

    suspend fun setVadSensitivity(value: Float) {
        context.dataStore.edit { it[Keys.VAD_SENSITIVITY] = value.coerceIn(0.2f, 0.9f) }
    }

    suspend fun setRecitationHideText(hide: Boolean) {
        context.dataStore.edit { it[Keys.RECITATION_HIDE_TEXT] = hide }
    }

    suspend fun setModelDownloadWifiOnly(wifiOnly: Boolean) {
        context.dataStore.edit { it[Keys.MODEL_WIFI_ONLY] = wifiOnly }
    }

    suspend fun setAutoDownloadModelOnInstall(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_DOWNLOAD_MODEL] = enabled }
    }

    suspend fun setSelectedReciterId(reciterId: Int) {
        context.dataStore.edit { it[Keys.RECITER_ID] = reciterId }
    }

    suspend fun setSelectedTafsirId(tafsirId: Int) {
        context.dataStore.edit { it[Keys.TAFSIR_ID] = tafsirId }
    }

    suspend fun setRepeatSettings(count: Int, moveToNext: Boolean) {
        context.dataStore.edit {
            it[Keys.DEFAULT_REPEAT] = count.coerceAtLeast(1)
            it[Keys.MOVE_NEXT_AFTER_REPEAT] = moveToNext
        }
    }

    suspend fun setPlaybackSpeed(speed: Float) {
        context.dataStore.edit { it[Keys.PLAYBACK_SPEED] = speed.coerceIn(0.5f, 2.0f) }
    }

    suspend fun setAudioVolume(volume: Float) {
        context.dataStore.edit { it[Keys.AUDIO_VOLUME] = volume.coerceIn(0f, 1.0f) }
    }

    suspend fun setLastAudioPosition(surahId: Int, ayahNumber: Int) {
        context.dataStore.edit {
            it[Keys.LAST_AUDIO_SURAH] = surahId.coerceIn(1, 114)
            it[Keys.LAST_AUDIO_AYAH] = ayahNumber.coerceAtLeast(1)
        }
    }

    suspend fun setDailyMemorizationTarget(target: Int) {
        context.dataStore.edit { it[Keys.DAILY_MEM_TARGET] = target.coerceIn(1, 50) }
    }

    suspend fun resetAllPreferences() {
        context.dataStore.edit { it.clear() }
    }
}
