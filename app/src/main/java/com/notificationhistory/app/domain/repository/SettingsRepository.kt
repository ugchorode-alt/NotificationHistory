package com.notificationhistory.app.domain.repository

import com.notificationhistory.app.domain.model.AppFilterMode
import com.notificationhistory.app.domain.model.RetentionPolicy
import com.notificationhistory.app.domain.model.TrackingSettings
import kotlinx.coroutines.flow.StateFlow

interface SettingsRepository {
    val settings: StateFlow<TrackingSettings>

    fun setAppFilterMode(mode: AppFilterMode)
    fun toggleFilteredPackage(packageName: String)
    fun setFilteredPackages(packages: Set<String>)
    fun setIgnoreOngoingNotifications(enabled: Boolean)
    fun setHideOngoingInFeed(enabled: Boolean)
    fun setBiometricLockEnabled(enabled: Boolean)
    fun setScreenPrivacyEnabled(enabled: Boolean)
    fun setRetentionPolicy(policy: RetentionPolicy)
}
