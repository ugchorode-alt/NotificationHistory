package com.notificationhistory.app.domain.model

import java.time.Instant
import java.time.ZoneId

enum class AppFilterMode {
    BLOCKLIST,
    ALLOWLIST
}

enum class RetentionPolicy(val days: Int, val label: String) {
    NEVER(0, "Keep Forever"),
    DAYS_7(7, "7 Days"),
    DAYS_30(30, "30 Days"),
    DAYS_90(90, "90 Days");

    fun cutoffMillis(
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long? {
        if (days <= 0) return null
        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        return today.minusDays(days.toLong()).atStartOfDay(zoneId).toInstant().toEpochMilli()
    }
}

data class TrackingSettings(
    val appFilterMode: AppFilterMode = AppFilterMode.BLOCKLIST,
    val filteredPackages: Set<String> = emptySet(),
    val ignoreOngoingNotifications: Boolean = false,
    val hideOngoingInFeed: Boolean = false,
    val biometricLockEnabled: Boolean = false,
    val screenPrivacyEnabled: Boolean = false,
    val retentionPolicy: RetentionPolicy = RetentionPolicy.NEVER
)

data class InstalledAppInfo(
    val packageName: String,
    val appName: String,
    val isSystemApp: Boolean
)
