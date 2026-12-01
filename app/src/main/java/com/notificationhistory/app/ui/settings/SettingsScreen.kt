package com.notificationhistory.app.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.notificationhistory.app.domain.model.AppFilterMode
import com.notificationhistory.app.domain.model.InstalledAppInfo
import com.notificationhistory.app.domain.model.RetentionPolicy
import com.notificationhistory.app.ui.history.AppIconBadge
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    biometricAvailable: Boolean,
    isIgnoringBatteryOptimizations: Boolean,
    onEvent: (SettingsEvent) -> Unit,
    onOpenBatterySettings: () -> Unit,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showAppFilterSheet by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    Scaffold(
        modifier = modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Noise Control & Privacy",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            SectionHeader("Noise Control")

            SettingsSwitchRow(
                title = "Ignore ongoing notifications",
                subtitle = "Don't record persistent notifications such as media players, VPNs, or download progress bars.",
                checked = state.settings.ignoreOngoingNotifications,
                onCheckedChange = { onEvent(SettingsEvent.IgnoreOngoingChanged(it)) }
            )

            SettingsSwitchRow(
                title = "Hide ongoing in timeline",
                subtitle = "Hide previously captured ongoing notifications from the history feed.",
                checked = state.settings.hideOngoingInFeed,
                onCheckedChange = { onEvent(SettingsEvent.HideOngoingInFeedChanged(it)) }
            )

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "App Filter Mode",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = if (state.settings.appFilterMode == AppFilterMode.BLOCKLIST) {
                        "Track all apps except the ones you block below."
                    } else {
                        "Track only the apps you explicitly allow below."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    val modes = listOf(
                        AppFilterMode.BLOCKLIST to "Blocklist",
                        AppFilterMode.ALLOWLIST to "Allowlist"
                    )
                    modes.forEachIndexed { index, (mode, label) ->
                        SegmentedButton(
                            selected = state.settings.appFilterMode == mode,
                            onClick = { onEvent(SettingsEvent.AppFilterModeChanged(mode)) },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = modes.size)
                        ) {
                            Text(label)
                        }
                    }
                }

                val selectedCount = state.settings.filteredPackages.size
                val filterButtonLabel = when (state.settings.appFilterMode) {
                    AppFilterMode.BLOCKLIST -> if (selectedCount == 0) "Manage Blocked Apps" else "Manage Blocked Apps ($selectedCount)"
                    AppFilterMode.ALLOWLIST -> if (selectedCount == 0) "Select Allowed Apps (0)" else "Manage Allowed Apps ($selectedCount)"
                }

                OutlinedButton(
                    onClick = {
                        onEvent(SettingsEvent.RefreshApps)
                        showAppFilterSheet = true
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(imageVector = Icons.Rounded.FilterList, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(filterButtonLabel)
                }
            }

            HorizontalDivider()

            SectionHeader("Privacy & Security")

            SettingsSwitchRow(
                title = "Biometric / Device Lock",
                subtitle = if (biometricAvailable) {
                    "Require fingerprint, face, or device PIN whenever you open or return to the app."
                } else {
                    "Unavailable: set a screen lock (PIN, pattern, or biometric) in Android Settings first."
                },
                checked = state.settings.biometricLockEnabled,
                onCheckedChange = { enabled ->
                    if (enabled && !biometricAvailable) {
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar("Configure a device screen lock or biometric first.")
                        }
                    } else {
                        onEvent(SettingsEvent.BiometricLockChanged(enabled))
                    }
                }
            )

            SettingsSwitchRow(
                title = "Screen Privacy (Hide Previews)",
                subtitle = "Block screenshots and hide notification history in the Android recent apps switcher.",
                checked = state.settings.screenPrivacyEnabled,
                onCheckedChange = { onEvent(SettingsEvent.ScreenPrivacyChanged(it)) }
            )

            HorizontalDivider()

            SectionHeader("Storage & Retention")

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Auto-delete unpinned notifications",
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "Pinned entries are always preserved during automatic cleanup.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val policies = RetentionPolicy.entries
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    policies.forEachIndexed { index, policy ->
                        val shortLabel = when (policy) {
                            RetentionPolicy.NEVER -> "Forever"
                            RetentionPolicy.DAYS_7 -> "7d"
                            RetentionPolicy.DAYS_30 -> "30d"
                            RetentionPolicy.DAYS_90 -> "90d"
                        }
                        SegmentedButton(
                            selected = state.settings.retentionPolicy == policy,
                            onClick = { onEvent(SettingsEvent.RetentionPolicyChanged(policy)) },
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = policies.size)
                        ) {
                            Text(shortLabel, maxLines = 1)
                        }
                    }
                }
            }

            HorizontalDivider()

            SectionHeader("Background Reliability")

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (isIgnoringBatteryOptimizations) {
                        "Unrestricted battery usage enabled"
                    } else {
                        "Battery optimization may stop tracking"
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = if (isIgnoringBatteryOptimizations) {
                        "Android will not aggressively throttle Notification History in the background."
                    } else {
                        "Some OEMs kill NotificationListenerService in the background. Set battery usage for Notification History to Unrestricted."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isIgnoringBatteryOptimizations) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
                OutlinedButton(
                    onClick = onOpenBatterySettings,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(imageVector = Icons.Rounded.BatteryChargingFull, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Open Battery Optimization Settings")
                }
            }
        }
    }

    if (showAppFilterSheet) {
        ManageFilteredAppsSheet(
            state = state,
            onEvent = onEvent,
            onDismiss = { showAppFilterSheet = false }
        )
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary
    )
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 16.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ManageFilteredAppsSheet(
    state: SettingsUiState,
    onEvent: (SettingsEvent) -> Unit,
    onDismiss: () -> Unit
) {
    val isBlocklist = state.settings.appFilterMode == AppFilterMode.BLOCKLIST
    val visibleApps = state.visibleApps

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isBlocklist) "Blocked Apps" else "Allowed Apps",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                if (state.settings.filteredPackages.isNotEmpty()) {
                    TextButton(onClick = { onEvent(SettingsEvent.ClearFilteredPackages) }) {
                        Text("Clear (${state.settings.filteredPackages.size})")
                    }
                }
            }

            OutlinedTextField(
                value = state.appSearchQuery,
                onValueChange = { onEvent(SettingsEvent.AppSearchQueryChanged(it)) },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Search installed apps...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (state.appSearchQuery.isNotEmpty()) {
                        IconButton(onClick = { onEvent(SettingsEvent.AppSearchQueryChanged("")) }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onEvent(SettingsEvent.ShowSystemAppsChanged(!state.showSystemApps)) },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Show system apps",
                    style = MaterialTheme.typography.bodyMedium
                )
                Switch(
                    checked = state.showSystemApps,
                    onCheckedChange = { onEvent(SettingsEvent.ShowSystemAppsChanged(it)) }
                )
            }

            HorizontalDivider()

            if (state.isLoadingApps) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(24.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator()
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(380.dp),
                    contentPadding = PaddingValues(vertical = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(visibleApps, key = { it.packageName }) { app ->
                        AppToggleRow(
                            app = app,
                            checked = app.packageName in state.settings.filteredPackages,
                            onToggle = { onEvent(SettingsEvent.ToggleFilteredPackage(app.packageName)) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AppToggleRow(
    app: InstalledAppInfo,
    checked: Boolean,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        AppIconBadge(
            packageName = app.packageName,
            appName = app.appName,
            sizeDp = 34
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = app.appName,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = app.packageName,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Checkbox(
            checked = checked,
            onCheckedChange = { onToggle() }
        )
    }
}
