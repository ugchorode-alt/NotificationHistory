package com.notificationhistory.app

import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.notificationhistory.app.data.retention.RetentionWorker
import com.notificationhistory.app.domain.model.RetentionPolicy
import com.notificationhistory.app.service.NotificationAccessHelper
import com.notificationhistory.app.ui.analytics.AnalyticsScreen
import com.notificationhistory.app.ui.analytics.AnalyticsViewModel
import com.notificationhistory.app.ui.history.ExportFormat
import com.notificationhistory.app.ui.history.HistoryEvent
import com.notificationhistory.app.ui.history.HistoryScreen
import com.notificationhistory.app.ui.history.HistoryViewModel
import com.notificationhistory.app.ui.privacy.BiometricAuthHelper
import com.notificationhistory.app.ui.privacy.LockScreen
import com.notificationhistory.app.ui.settings.SettingsEvent
import com.notificationhistory.app.ui.settings.SettingsScreen
import com.notificationhistory.app.ui.settings.SettingsViewModel
import com.notificationhistory.app.ui.theme.NotificationHistoryTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private enum class AppDestination {
    HISTORY,
    ANALYTICS,
    SETTINGS
}

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val container = (application as NotificationHistoryApp).container
        val initialSettings = container.settingsRepository.settings.value
        applyScreenPrivacyFlag(initialSettings.screenPrivacyEnabled)

        val historyFactory = HistoryViewModel.Factory(
            observeHistory = container.observeNotificationHistory,
            observeAppSummaries = container.observeAppSummaries,
            observeDetail = container.observeNotificationDetail,
            observeLifecycle = container.observeNotificationLifecycle,
            togglePinUseCase = container.togglePinNotification,
            deleteRecordUseCase = container.deleteNotificationRecord,
            clearUnpinnedUseCase = container.clearUnpinnedHistory,
            clearHistoryUseCase = container.clearNotificationHistory,
            settingsRepository = container.settingsRepository
        )
        val settingsFactory = SettingsViewModel.Factory(
            settingsRepository = container.settingsRepository,
            installedAppsProvider = container.installedAppsProvider
        )
        val analyticsFactory = AnalyticsViewModel.Factory(
            observeAnalytics = container.observeNotificationAnalytics
        )

        setContent {
            NotificationHistoryTheme {
                val historyViewModel: HistoryViewModel = viewModel(factory = historyFactory)
                val settingsViewModel: SettingsViewModel = viewModel(factory = settingsFactory)
                val analyticsViewModel: AnalyticsViewModel = viewModel(factory = analyticsFactory)

                val historyState by historyViewModel.uiState.collectAsStateWithLifecycle()
                val settingsState by settingsViewModel.uiState.collectAsStateWithLifecycle()
                val analyticsState by analyticsViewModel.analytics.collectAsStateWithLifecycle()

                val lifecycleOwner = LocalLifecycleOwner.current
                val coroutineScope = rememberCoroutineScope()

                var destination by rememberSaveable { mutableStateOf(AppDestination.HISTORY) }
                var pendingExportFormat by rememberSaveable { mutableStateOf(ExportFormat.JSON) }
                var ignoringBatteryOpt by rememberSaveable {
                    mutableStateOf(NotificationAccessHelper.isIgnoringBatteryOptimizations(this@MainActivity))
                }
                var isLocked by rememberSaveable {
                    mutableStateOf(
                        initialSettings.biometricLockEnabled &&
                            BiometricAuthHelper.canAuthenticate(this@MainActivity)
                    )
                }
                var lockErrorMessage by rememberSaveable { mutableStateOf<String?>(null) }
                var biometricPromptActive by rememberSaveable { mutableStateOf(false) }

                val exportJsonLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.CreateDocument("application/json")
                ) { uri ->
                    if (uri != null) {
                        coroutineScope.launch {
                            writeExportToUri(uri, historyViewModel.buildExportContent(ExportFormat.JSON))
                        }
                    }
                }

                val exportCsvLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.CreateDocument("text/csv")
                ) { uri ->
                    if (uri != null) {
                        coroutineScope.launch {
                            writeExportToUri(uri, historyViewModel.buildExportContent(ExportFormat.CSV))
                        }
                    }
                }

                LaunchedEffect(settingsState.settings.screenPrivacyEnabled) {
                    applyScreenPrivacyFlag(settingsState.settings.screenPrivacyEnabled)
                }

                fun triggerBiometricUnlock() {
                    if (biometricPromptActive) return
                    if (!BiometricAuthHelper.canAuthenticate(this@MainActivity)) {
                        isLocked = false
                        return
                    }
                    biometricPromptActive = true
                    lockErrorMessage = null
                    BiometricAuthHelper.authenticate(
                        activity = this@MainActivity,
                        onSuccess = {
                            biometricPromptActive = false
                            isLocked = false
                            lockErrorMessage = null
                        },
                        onError = { err ->
                            biometricPromptActive = false
                            lockErrorMessage = err
                        }
                    )
                }

                DisposableEffect(lifecycleOwner, settingsState.settings.biometricLockEnabled) {
                    val observer = LifecycleEventObserver { _, event ->
                        when (event) {
                            Lifecycle.Event.ON_RESUME -> {
                                val enabled = NotificationAccessHelper.isNotificationAccessEnabled(this@MainActivity)
                                historyViewModel.onEvent(HistoryEvent.NotificationAccessUpdated(enabled))
                                if (enabled) {
                                    NotificationAccessHelper.requestServiceRebindIfEnabled(this@MainActivity)
                                }
                                ignoringBatteryOpt =
                                    NotificationAccessHelper.isIgnoringBatteryOptimizations(this@MainActivity)
                                if (isLocked) {
                                    triggerBiometricUnlock()
                                }
                            }
                            Lifecycle.Event.ON_STOP -> {
                                if (settingsState.settings.biometricLockEnabled &&
                                    !isChangingConfigurations &&
                                    BiometricAuthHelper.canAuthenticate(this@MainActivity)
                                ) {
                                    isLocked = true
                                    lockErrorMessage = null
                                }
                            }
                            else -> Unit
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose {
                        lifecycleOwner.lifecycle.removeObserver(observer)
                    }
                }

                if (isLocked) {
                    LockScreen(
                        errorMessage = lockErrorMessage,
                        onUnlockClick = { triggerBiometricUnlock() }
                    )
                } else {
                    when (destination) {
                        AppDestination.HISTORY -> {
                            HistoryScreen(
                                state = historyState,
                                onEvent = historyViewModel::onEvent,
                                onOpenNotificationSettings = {
                                    NotificationAccessHelper.openNotificationAccessSettings(this@MainActivity)
                                },
                                onOpenAnalytics = {
                                    destination = AppDestination.ANALYTICS
                                },
                                onOpenAppSettings = {
                                    destination = AppDestination.SETTINGS
                                },
                                onExportRequested = { format ->
                                    pendingExportFormat = format
                                    val stamp = LocalDateTime.now()
                                        .format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmm"))
                                    when (format) {
                                        ExportFormat.JSON -> exportJsonLauncher.launch("notifications_$stamp.json")
                                        ExportFormat.CSV -> exportCsvLauncher.launch("notifications_$stamp.csv")
                                    }
                                }
                            )
                        }
                        AppDestination.ANALYTICS -> {
                            BackHandler { destination = AppDestination.HISTORY }
                            AnalyticsScreen(
                                analytics = analyticsState,
                                onSelectAppFilter = { pkg ->
                                    historyViewModel.onEvent(HistoryEvent.AppFilterSelected(pkg))
                                    destination = AppDestination.HISTORY
                                },
                                onNavigateBack = { destination = AppDestination.HISTORY }
                            )
                        }
                        AppDestination.SETTINGS -> {
                            BackHandler { destination = AppDestination.HISTORY }
                            SettingsScreen(
                                state = settingsState,
                                biometricAvailable = BiometricAuthHelper.canAuthenticate(this@MainActivity),
                                isIgnoringBatteryOptimizations = ignoringBatteryOpt,
                                onEvent = { event ->
                                    settingsViewModel.onEvent(event)
                                    if (event is SettingsEvent.RetentionPolicyChanged &&
                                        event.policy != RetentionPolicy.NEVER
                                    ) {
                                        RetentionWorker.runImmediate(this@MainActivity)
                                    }
                                },
                                onOpenBatterySettings = {
                                    NotificationAccessHelper.openBatteryOptimizationSettings(this@MainActivity)
                                },
                                onNavigateBack = { destination = AppDestination.HISTORY }
                            )
                        }
                    }
                }
            }
        }
    }

    private suspend fun writeExportToUri(uri: Uri, content: String) {
        val result = withContext(Dispatchers.IO) {
            runCatching {
                contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { writer ->
                    writer.write(content)
                } ?: error("Unable to open output stream")
            }
        }
        val message = if (result.isSuccess) {
            "History exported successfully"
        } else {
            "Export failed: ${result.exceptionOrNull()?.localizedMessage ?: "unknown error"}"
        }
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private fun applyScreenPrivacyFlag(enabled: Boolean) {
        if (enabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }
}
