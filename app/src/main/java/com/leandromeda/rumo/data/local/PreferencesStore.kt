package com.leandromeda.rumo.data.local

import android.content.Context
import com.leandromeda.rumo.domain.model.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

data class AppPreferences(
    val deviceId: String = "",
    val userDisplayName: String = "Eu",
    val onboardingCompleted: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val relayServerUrl: String = DEFAULT_RELAY_URL,
    val autoInternetSync: Boolean = true,
    val syncReceiptImages: Boolean = false,
    val groupExpensesByDay: Boolean = false
) {
    companion object {
        const val DEFAULT_RELAY_URL = "https://ntfy.sh"
    }
}

class PreferencesStore(context: Context) {
    private val prefs = context.getSharedPreferences("rumo_prefs", Context.MODE_PRIVATE)

    private val _state = MutableStateFlow(load())
    val state: StateFlow<AppPreferences> = _state.asStateFlow()

    private fun load(): AppPreferences {
        val deviceId = prefs.getString(KEY_DEVICE_ID, null)?.takeIf { it.isNotBlank() }
            ?: UUID.randomUUID().toString().also { generated ->
                prefs.edit().putString(KEY_DEVICE_ID, generated).apply()
            }
        val storedName = prefs.getString(KEY_USER_NAME, "Eu").orEmpty().ifBlank { "Eu" }
        val completed = if (prefs.contains(KEY_ONBOARDING_COMPLETED)) {
            prefs.getBoolean(KEY_ONBOARDING_COMPLETED, false)
        } else {
            // Users upgrading who already customized their profile name skip onboarding
            storedName != "Eu"
        }
        return AppPreferences(
            deviceId = deviceId,
            userDisplayName = storedName,
            onboardingCompleted = completed,
            themeMode = ThemeMode.fromNameOrDefault(prefs.getString(KEY_THEME_MODE, ThemeMode.SYSTEM.name).orEmpty()),
            relayServerUrl = prefs.getString(KEY_RELAY_URL, AppPreferences.DEFAULT_RELAY_URL)
                .orEmpty()
                .trim()
                .trimEnd('/')
                .ifBlank { AppPreferences.DEFAULT_RELAY_URL },
            autoInternetSync = prefs.getBoolean(KEY_AUTO_SYNC, true),
            syncReceiptImages = prefs.getBoolean(KEY_SYNC_RECEIPT_IMAGES, false),
            groupExpensesByDay = prefs.getBoolean(KEY_GROUP_BY_DAY, false)
        )
    }

    fun completeOnboarding(name: String) {
        val clean = name.trim().ifBlank { "Eu" }
        prefs.edit()
            .putString(KEY_USER_NAME, clean)
            .putBoolean(KEY_ONBOARDING_COMPLETED, true)
            .apply()
        _state.value = _state.value.copy(
            userDisplayName = clean,
            onboardingCompleted = true
        )
    }

    fun setUserDisplayName(name: String) {
        val clean = name.trim().ifBlank { "Eu" }
        prefs.edit()
            .putString(KEY_USER_NAME, clean)
            .putBoolean(KEY_ONBOARDING_COMPLETED, true)
            .apply()
        _state.value = _state.value.copy(
            userDisplayName = clean,
            onboardingCompleted = true
        )
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME_MODE, mode.name).apply()
        _state.value = _state.value.copy(themeMode = mode)
    }

    fun setRelayServerUrl(url: String) {
        val clean = url.trim().trimEnd('/').ifBlank { AppPreferences.DEFAULT_RELAY_URL }
        prefs.edit().putString(KEY_RELAY_URL, clean).apply()
        _state.value = _state.value.copy(relayServerUrl = clean)
    }

    fun setAutoInternetSync(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_SYNC, enabled).apply()
        _state.value = _state.value.copy(autoInternetSync = enabled)
    }

    fun setSyncReceiptImages(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SYNC_RECEIPT_IMAGES, enabled).apply()
        _state.value = _state.value.copy(syncReceiptImages = enabled)
    }

    fun setGroupExpensesByDay(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_GROUP_BY_DAY, enabled).apply()
        _state.value = _state.value.copy(groupExpensesByDay = enabled)
    }

    companion object {
        private const val KEY_DEVICE_ID = "local_device_id"
        private const val KEY_USER_NAME = "user_display_name"
        private const val KEY_ONBOARDING_COMPLETED = "onboarding_completed"
        private const val KEY_THEME_MODE = "theme_mode"
        private const val KEY_RELAY_URL = "relay_server_url"
        private const val KEY_AUTO_SYNC = "auto_internet_sync"
        private const val KEY_SYNC_RECEIPT_IMAGES = "sync_receipt_images"
        private const val KEY_GROUP_BY_DAY = "group_expenses_by_day"
    }
}
