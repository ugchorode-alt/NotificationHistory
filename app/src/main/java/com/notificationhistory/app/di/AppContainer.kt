package com.notificationhistory.app.di

import android.content.Context
import com.notificationhistory.app.data.apps.InstalledAppsProvider
import com.notificationhistory.app.data.local.AppDatabase
import com.notificationhistory.app.data.repository.NotificationRepositoryImpl
import com.notificationhistory.app.data.settings.SharedPrefsSettingsRepository
import com.notificationhistory.app.domain.repository.NotificationRepository
import com.notificationhistory.app.domain.repository.SettingsRepository
import com.notificationhistory.app.domain.usecase.ClassifyNotificationUpdateUseCase
import com.notificationhistory.app.domain.usecase.ClearNotificationHistoryUseCase
import com.notificationhistory.app.domain.usecase.ClearUnpinnedHistoryUseCase
import com.notificationhistory.app.domain.usecase.DeleteNotificationRecordUseCase
import com.notificationhistory.app.domain.usecase.ObserveAppSummariesUseCase
import com.notificationhistory.app.domain.usecase.ObserveNotificationAnalyticsUseCase
import com.notificationhistory.app.domain.usecase.ObserveNotificationDetailUseCase
import com.notificationhistory.app.domain.usecase.ObserveNotificationHistoryUseCase
import com.notificationhistory.app.domain.usecase.ObserveNotificationLifecycleUseCase
import com.notificationhistory.app.domain.usecase.RecordNotificationPostedUseCase
import com.notificationhistory.app.domain.usecase.RecordNotificationRemovedUseCase
import com.notificationhistory.app.domain.usecase.ShouldTrackNotificationUseCase
import com.notificationhistory.app.domain.usecase.TogglePinNotificationUseCase

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    private val database: AppDatabase by lazy {
        AppDatabase.getInstance(appContext)
    }

    val repository: NotificationRepository by lazy {
        NotificationRepositoryImpl(database.notificationDao())
    }

    val settingsRepository: SettingsRepository by lazy {
        SharedPrefsSettingsRepository(appContext)
    }

    val installedAppsProvider: InstalledAppsProvider by lazy {
        InstalledAppsProvider(appContext)
    }

    private val classifier: ClassifyNotificationUpdateUseCase by lazy {
        ClassifyNotificationUpdateUseCase()
    }

    private val shouldTrack: ShouldTrackNotificationUseCase by lazy {
        ShouldTrackNotificationUseCase()
    }

    val observeNotificationHistory: ObserveNotificationHistoryUseCase by lazy {
        ObserveNotificationHistoryUseCase(repository)
    }

    val observeAppSummaries: ObserveAppSummariesUseCase by lazy {
        ObserveAppSummariesUseCase(repository)
    }

    val observeNotificationDetail: ObserveNotificationDetailUseCase by lazy {
        ObserveNotificationDetailUseCase(repository)
    }

    val recordNotificationPosted: RecordNotificationPostedUseCase by lazy {
        RecordNotificationPostedUseCase(
            repository = repository,
            classifier = classifier,
            settingsProvider = { settingsRepository.settings.value },
            shouldTrack = shouldTrack
        )
    }

    val recordNotificationRemoved: RecordNotificationRemovedUseCase by lazy {
        RecordNotificationRemovedUseCase(
            repository = repository,
            classifier = classifier,
            settingsProvider = { settingsRepository.settings.value },
            shouldTrack = shouldTrack
        )
    }

    val deleteNotificationRecord: DeleteNotificationRecordUseCase by lazy {
        DeleteNotificationRecordUseCase(repository)
    }

    val clearNotificationHistory: ClearNotificationHistoryUseCase by lazy {
        ClearNotificationHistoryUseCase(repository)
    }

    val clearUnpinnedHistory: ClearUnpinnedHistoryUseCase by lazy {
        ClearUnpinnedHistoryUseCase(repository)
    }

    val togglePinNotification: TogglePinNotificationUseCase by lazy {
        TogglePinNotificationUseCase(repository)
    }

    val observeNotificationLifecycle: ObserveNotificationLifecycleUseCase by lazy {
        ObserveNotificationLifecycleUseCase(repository)
    }

    val observeNotificationAnalytics: ObserveNotificationAnalyticsUseCase by lazy {
        ObserveNotificationAnalyticsUseCase(repository)
    }
}
