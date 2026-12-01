package app.ubdialer.data.settings

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.ubdialer.core.AutoBlockMode
import app.ubdialer.core.ThemeMode
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.settingsStore by preferencesDataStore(name = "ub_settings")

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    /** Id of the SIM used for calls, or null to ask each time when there are several. */
    val defaultSimId: String? = null,
    val callerIdEnabled: Boolean = true,
    val spamWarnings: Boolean = true,
    val autoBlock: AutoBlockMode = AutoBlockMode.OFF,
    val priorityCountries: List<String> = listOf("BD", "IN", "US", "PH"),
    val autoUpdates: Boolean = true,
    val wifiOnly: Boolean = true
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val theme = stringPreferencesKey("theme")
        val sim = stringPreferencesKey("default_sim")
        val callerId = booleanPreferencesKey("caller_id")
        val spamWarnings = booleanPreferencesKey("spam_warnings")
        val autoBlock = stringPreferencesKey("auto_block")
        val countries = stringPreferencesKey("priority_countries")
        val autoUpdates = booleanPreferencesKey("auto_updates")
        val wifiOnly = booleanPreferencesKey("wifi_only")
    }

    val settings: Flow<AppSettings> = context.settingsStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { p -> p.toSettings() }

    private fun Preferences.toSettings(): AppSettings {
        val defaults = AppSettings()
        return AppSettings(
            themeMode = enumOr(this[Keys.theme], defaults.themeMode),
            defaultSimId = this[Keys.sim],
            callerIdEnabled = this[Keys.callerId] ?: defaults.callerIdEnabled,
            spamWarnings = this[Keys.spamWarnings] ?: defaults.spamWarnings,
            autoBlock = enumOr(this[Keys.autoBlock], defaults.autoBlock),
            priorityCountries = this[Keys.countries]?.split(',')?.filter { it.length == 2 }
                ?: defaults.priorityCountries,
            autoUpdates = this[Keys.autoUpdates] ?: defaults.autoUpdates,
            wifiOnly = this[Keys.wifiOnly] ?: defaults.wifiOnly
        )
    }

    private inline fun <reified E : Enum<E>> enumOr(value: String?, fallback: E): E =
        value?.let { v -> enumValues<E>().firstOrNull { it.name == v } } ?: fallback

    suspend fun setTheme(mode: ThemeMode) = context.settingsStore.edit { it[Keys.theme] = mode.name }

    suspend fun setDefaultSim(id: String?) = context.settingsStore.edit {
        if (id == null) it.remove(Keys.sim) else it[Keys.sim] = id
    }

    suspend fun setCallerId(enabled: Boolean) = context.settingsStore.edit { it[Keys.callerId] = enabled }
    suspend fun setSpamWarnings(enabled: Boolean) = context.settingsStore.edit { it[Keys.spamWarnings] = enabled }
    suspend fun setAutoBlock(mode: AutoBlockMode) = context.settingsStore.edit { it[Keys.autoBlock] = mode.name }
    suspend fun setPriorityCountries(codes: List<String>) =
        context.settingsStore.edit { it[Keys.countries] = codes.joinToString(",") }

    suspend fun setAutoUpdates(enabled: Boolean) = context.settingsStore.edit { it[Keys.autoUpdates] = enabled }
    suspend fun setWifiOnly(enabled: Boolean) = context.settingsStore.edit { it[Keys.wifiOnly] = enabled }
}
