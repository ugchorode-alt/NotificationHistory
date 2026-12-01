package com.notificationhistory.app.ui.analytics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.notificationhistory.app.domain.model.NotificationAnalytics
import com.notificationhistory.app.domain.usecase.ObserveNotificationAnalyticsUseCase
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class AnalyticsViewModel(
    observeAnalytics: ObserveNotificationAnalyticsUseCase
) : ViewModel() {

    val analytics: StateFlow<NotificationAnalytics> = observeAnalytics()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = NotificationAnalytics()
        )

    class Factory(
        private val observeAnalytics: ObserveNotificationAnalyticsUseCase
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return AnalyticsViewModel(observeAnalytics) as T
        }
    }
}
