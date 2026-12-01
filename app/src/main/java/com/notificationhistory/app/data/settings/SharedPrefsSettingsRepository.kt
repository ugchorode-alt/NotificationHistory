package com.notificationhistory.app.data.settings

import android.content.Context
import android.content.SharedPreferences
import com.notificationhistory.app.domain.model.AppFilterMode
import com.notificationhistory.app.domain.model.RetentionPolicy
import com.notificationhistory.app.domain.model.TrackingSettings
import com.notificationhistory.app.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class SharedPrefsSettingsRepository(context: Context) : SettingsRepository {

    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    private val _settings = MutableStateFlow(readSnapshot())
    override val settings: StateFlow<TrackingSettings> = _settings.asStateFlow()

    override fun setAppFilterMode(mode: AppFilterMode) {
        updateState { current ->
            prefs.edit().putString(KEY_FILTER_MODE, mode.name).apply()
            current.copy(appFilterMode = mode)
        }
    }

    override fun toggleFilteredPackage(packageName: String) {
        updateState { current ->
            val updated = if (packageName in current.filteredPackages) {
                current.filteredPackages - packageName
            } else {
                current.filteredPackages + packageName
            }
            prefs.edit().putStringSet(KEY_FILTERED_PACKAGES, updated).apply()
            current.copy(filteredPackages = updated)
        }
    }

    override fun setFilteredPackages(packages: Set<String>) {
        updateState { current ->
            val copy = packages.toSet()
            prefs.edit().putStringSet(KEY_FILTERED_PACKAGES, copy).apply()
            current.copy(filteredPackages = copy)
        }
    }

    override fun setIgnoreOngoingNotifications(enabled: Boolean) {
        updateState { current ->
            prefs.edit().putBoolean(KEY_IGNORE_ONGOING, enabled).apply()
            current.copy(ignoreOngoingNotifications = enabled)
        }
    }

    override fun setHideOngoingInFeed(enabled: Boolean) {
        updateState { current ->
            prefs.edit().putBoolean(KEY_HIDE_ONGOING_FEED, enabled).apply()
            current.copy(hideOngoingInFeed = enabled)
        }
    }

    override fun setBiometricLockEnabled(enabled: Boolean) {
        updateState { current ->
            prefs.edit().putBoolean(KEY_BIOMETRIC_LOCK, enabled).apply()
            current.copy(biometricLockEnabled = enabled)
        }
    }

    override fun setScreenPrivacyEnabled(enabled: Boolean) {
        updateState { current ->
            prefs.edit().putBoolean(KEY_SCREEN_PRIVACY, enabled).apply()
            current.copy(screenPrivacyEnabled = enabled)
        }
    }

    override fun setRetentionPolicy(policy: RetentionPolicy) {
        updateState { current ->
            prefs.edit().putString(KEY_RETENTION_POLICY, policy.name).apply()
            current.copy(retentionPolicy = policy)
        }
    }

    @Synchronized
    private fun updateState(transform: (TrackingSettings) -> TrackingSettings) {
        _settings.update(transform)
    }

    private fun readSnapshot(): TrackingSettings {
        val rawMode = prefs.getString(KEY_FILTER_MODE, AppFilterMode.BLOCKLIST.name)
        val mode = runCatching { AppFilterMode.valueOf(rawMode ?: AppFilterMode.BLOCKLIST.name) }
            .getOrDefault(AppFilterMode.BLOCKLIST)
        val packages = prefs.getStringSet(KEY_FILTERED_PACKAGES, emptySet()).orEmpty().toSet()
        val rawRetention = prefs.getString(KEY_RETENTION_POLICY, RetentionPolicy.NEVER.name)
        val retention = runCatching { RetentionPolicy.valueOf(rawRetention ?: RetentionPolicy.NEVER.name) }
            .getOrDefault(RetentionPolicy.NEVER)

        return TrackingSettings(
            appFilterMode = mode,
            filteredPackages = packages,
            ignoreOngoingNotifications = prefs.getBoolean(KEY_IGNORE_ONGOING, false),
            hideOngoingInFeed = prefs.getBoolean(KEY_HIDE_ONGOING_FEED, false),
            biometricLockEnabled = prefs.getBoolean(KEY_BIOMETRIC_LOCK, false),
            screenPrivacyEnabled = prefs.getBoolean(KEY_SCREEN_PRIVACY, false),
            retentionPolicy = retention
        )
    }

    private companion object {
        const val PREFS_NAME = "tracking_settings"
        const val KEY_FILTER_MODE = "app_filter_mode"
        const val KEY_FILTERED_PACKAGES = "filtered_packages"
        const val KEY_IGNORE_ONGOING = "ignore_ongoing_notifications"
        const val KEY_HIDE_ONGOING_FEED = "hide_ongoing_in_feed"
        const val KEY_BIOMETRIC_LOCK = "biometric_lock_enabled"
        const val KEY_SCREEN_PRIVACY = "screen_privacy_enabled"
        const val KEY_RETENTION_POLICY = "retention_policy"
    }
}
