package com.notificationhistory.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.notificationhistory.app.data.apps.InstalledAppsProvider
import com.notificationhistory.app.domain.model.AppFilterMode
import com.notificationhistory.app.domain.model.InstalledAppInfo
import com.notificationhistory.app.domain.model.RetentionPolicy
import com.notificationhistory.app.domain.model.TrackingSettings
import com.notificationhistory.app.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class SettingsUiState(
    val settings: TrackingSettings = TrackingSettings(),
    val installedApps: List<InstalledAppInfo> = emptyList(),
    val appSearchQuery: String = "",
    val showSystemApps: Boolean = false,
    val isLoadingApps: Boolean = true
) {
    val visibleApps: List<InstalledAppInfo>
        get() {
            val q = appSearchQuery.trim().lowercase()
            return installedApps.filter { app ->
                val matchesSystem = showSystemApps || !app.isSystemApp || app.packageName in settings.filteredPackages
                val matchesQuery = q.isEmpty() ||
                    app.appName.lowercase().contains(q) ||
                    app.packageName.lowercase().contains(q)
                matchesSystem && matchesQuery
            }
        }
}

sealed interface SettingsEvent {
    data class AppFilterModeChanged(val mode: AppFilterMode) : SettingsEvent
    data class ToggleFilteredPackage(val packageName: String) : SettingsEvent
    data object ClearFilteredPackages : SettingsEvent
    data class AppSearchQueryChanged(val query: String) : SettingsEvent
    data class ShowSystemAppsChanged(val show: Boolean) : SettingsEvent
    data class IgnoreOngoingChanged(val enabled: Boolean) : SettingsEvent
    data class HideOngoingInFeedChanged(val enabled: Boolean) : SettingsEvent
    data class BiometricLockChanged(val enabled: Boolean) : SettingsEvent
    data class ScreenPrivacyChanged(val enabled: Boolean) : SettingsEvent
    data class RetentionPolicyChanged(val policy: RetentionPolicy) : SettingsEvent
    data object RefreshApps : SettingsEvent
}

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val installedAppsProvider: InstalledAppsProvider
) : ViewModel() {

    private val installedApps = MutableStateFlow<List<InstalledAppInfo>>(emptyList())
    private val appSearchQuery = MutableStateFlow("")
    private val showSystemApps = MutableStateFlow(false)
    private val isLoadingApps = MutableStateFlow(true)

    val uiState: StateFlow<SettingsUiState> = combine(
        settingsRepository.settings,
        installedApps,
        appSearchQuery,
        showSystemApps,
        isLoadingApps
    ) { settings, apps, query, showSystem, loading ->
        SettingsUiState(
            settings = settings,
            installedApps = apps,
            appSearchQuery = query,
            showSystemApps = showSystem,
            isLoadingApps = loading
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState(settings = settingsRepository.settings.value)
    )

    init {
        loadApps()
    }

    fun onEvent(event: SettingsEvent) {
        when (event) {
            is SettingsEvent.AppFilterModeChanged -> settingsRepository.setAppFilterMode(event.mode)
            is SettingsEvent.ToggleFilteredPackage -> settingsRepository.toggleFilteredPackage(event.packageName)
            SettingsEvent.ClearFilteredPackages -> settingsRepository.setFilteredPackages(emptySet())
            is SettingsEvent.AppSearchQueryChanged -> appSearchQuery.value = event.query
            is SettingsEvent.ShowSystemAppsChanged -> showSystemApps.value = event.show
            is SettingsEvent.IgnoreOngoingChanged -> settingsRepository.setIgnoreOngoingNotifications(event.enabled)
            is SettingsEvent.HideOngoingInFeedChanged -> settingsRepository.setHideOngoingInFeed(event.enabled)
            is SettingsEvent.BiometricLockChanged -> settingsRepository.setBiometricLockEnabled(event.enabled)
            is SettingsEvent.ScreenPrivacyChanged -> settingsRepository.setScreenPrivacyEnabled(event.enabled)
            is SettingsEvent.RetentionPolicyChanged -> settingsRepository.setRetentionPolicy(event.policy)
            SettingsEvent.RefreshApps -> loadApps()
        }
    }

    private fun loadApps() {
        viewModelScope.launch {
            isLoadingApps.value = true
            installedApps.value = installedAppsProvider.loadInstalledApps(
                extraPackages = settingsRepository.settings.value.filteredPackages
            )
            isLoadingApps.value = false
        }
    }

    class Factory(
        private val settingsRepository: SettingsRepository,
        private val installedAppsProvider: InstalledAppsProvider
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(
                settingsRepository = settingsRepository,
                installedAppsProvider = installedAppsProvider
            ) as T
        }
    }
}
