package com.notificationhistory.app.ui.history

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.notificationhistory.app.domain.model.AppFilterMode
import com.notificationhistory.app.domain.model.AppSummary
import com.notificationhistory.app.domain.model.DateRangeFilter
import com.notificationhistory.app.domain.model.DateRangePreset
import com.notificationhistory.app.domain.model.NotificationEventType
import com.notificationhistory.app.domain.model.NotificationRecord
import com.notificationhistory.app.domain.model.RemovalReason
import com.notificationhistory.app.ui.theme.EventBadgeColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class ClearDialogMode {
    UNPINNED,
    ALL
}

private val TRACKED_EVENT_TYPES = listOf(
    NotificationEventType.POSTED,
    NotificationEventType.UPDATED,
    NotificationEventType.DELETED
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    state: HistoryUiState,
    onEvent: (HistoryEvent) -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onOpenAnalytics: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onExportRequested: (ExportFormat) -> Unit,
    modifier: Modifier = Modifier
) {
    var clearDialogMode by remember { mutableStateOf<ClearDialogMode?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showAppPickerSheet by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Notification History",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (state.hasNotificationAccess) {
                                "Tracking active • ${state.totalVisibleCount} shown"
                            } else {
                                "Notification access required"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (state.hasNotificationAccess) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.error
                            }
                        )
                    }
                },
                actions = {
                    IconButton(onClick = onOpenAnalytics) {
                        Icon(
                            imageVector = Icons.Rounded.BarChart,
                            contentDescription = "Notification analytics"
                        )
                    }
                    IconButton(onClick = onOpenAppSettings) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Noise control and privacy settings"
                        )
                    }
                    Box {
                        IconButton(onClick = { showOverflowMenu = true }) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "More options"
                            )
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Export as JSON") },
                                onClick = {
                                    showOverflowMenu = false
                                    onExportRequested(ExportFormat.JSON)
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Export as CSV") },
                                onClick = {
                                    showOverflowMenu = false
                                    onExportRequested(ExportFormat.CSV)
                                }
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("Clear unpinned history") },
                                onClick = {
                                    showOverflowMenu = false
                                    clearDialogMode = ClearDialogMode.UNPINNED
                                }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        "Clear all (including pinned)",
                                        color = MaterialTheme.colorScheme.error
                                    )
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    clearDialogMode = ClearDialogMode.ALL
                                }
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (!state.hasNotificationAccess) {
                PermissionBanner(
                    onEnableClick = onOpenNotificationSettings,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }

            SearchAndFilterSection(
                state = state,
                onEvent = onEvent,
                onOpenCustomDatePicker = { showDatePicker = true },
                onOpenAllAppsSheet = { showAppPickerSheet = true }
            )

            HorizontalDivider(thickness = 0.5.dp)

            when {
                state.sections.isEmpty() && !state.isLoading -> {
                    EmptyHistoryState(
                        hasAccess = state.hasNotificationAccess,
                        hasFilters = state.hasActiveFilters,
                        onOpenSettings = onOpenNotificationSettings,
                        onResetFilters = { onEvent(HistoryEvent.ResetFilters) },
                        modifier = Modifier.fillMaxSize()
                    )
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        state.sections.forEach { section ->
                            item(key = "header_${section.title}") {
                                DaySectionHeader(
                                    title = section.title,
                                    headingCount = section.groups.size,
                                    notificationCount = section.totalCount
                                )
                            }
                            items(
                                items = section.groups,
                                key = { it.groupId }
                            ) { group ->
                                HeadingGroupCard(
                                    group = group,
                                    expanded = group.groupId in state.expandedGroupIds,
                                    onToggleExpand = {
                                        onEvent(HistoryEvent.ToggleHeadingGroup(group.groupId))
                                    },
                                    onSelectRecord = { record ->
                                        onEvent(HistoryEvent.RecordSelected(record))
                                    }
                                )
                            }
                        }

                        if (state.canLoadMore) {
                            item(key = "load_more") {
                                OutlinedButton(
                                    onClick = { onEvent(HistoryEvent.LoadMore) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 8.dp)
                                ) {
                                    Text("Load older notifications")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    state.selectedRecord?.let { record ->
        val isInFilteredList = record.packageName in state.filteredPackages
        val muteButtonLabel = when (state.appFilterMode) {
            AppFilterMode.BLOCKLIST -> if (isInFilteredList) "Unblock App" else "Block App"
            AppFilterMode.ALLOWLIST -> if (isInFilteredList) "Remove Allowed" else "Allow App"
        }
        NotificationDetailSheet(
            record = record,
            lifecycle = state.selectedLifecycle,
            muteButtonLabel = muteButtonLabel,
            onTogglePin = { onEvent(HistoryEvent.TogglePin(record.id)) },
            onSelectLifecycleItem = { onEvent(HistoryEvent.RecordSelected(it)) },
            onToggleAppMute = { onEvent(HistoryEvent.ToggleAppMute(record.packageName)) },
            onDismiss = { onEvent(HistoryEvent.RecordSelected(null)) },
            onDelete = { onEvent(HistoryEvent.DeleteRecord(record.id)) }
        )
    }

    if (showAppPickerSheet) {
        AppPickerBottomSheet(
            apps = state.apps,
            selectedPackageName = state.selectedPackageName,
            onSelectPackage = { pkg ->
                onEvent(HistoryEvent.AppFilterSelected(pkg))
                showAppPickerSheet = false
            },
            onDismiss = { showAppPickerSheet = false }
        )
    }

    if (showDatePicker) {
        CustomDateRangeModal(
            onDismiss = { showDatePicker = false },
            onConfirm = { start, end ->
                onEvent(HistoryEvent.CustomDateRangeSelected(start, end))
                showDatePicker = false
            }
        )
    }

    clearDialogMode?.let { mode ->
        AlertDialog(
            onDismissRequest = { clearDialogMode = null },
            title = {
                Text(
                    if (mode == ClearDialogMode.UNPINNED) {
                        "Clear unpinned history?"
                    } else {
                        "Clear all history?"
                    }
                )
            },
            text = {
                Text(
                    if (mode == ClearDialogMode.UNPINNED) {
                        "Deletes all unpinned notification records while keeping your pinned entries."
                    } else {
                        "Permanently deletes all saved notification records, including pinned entries."
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (mode == ClearDialogMode.UNPINNED) {
                            onEvent(HistoryEvent.ClearUnpinnedHistory)
                        } else {
                            onEvent(HistoryEvent.ClearAllHistory)
                        }
                        clearDialogMode = null
                    }
                ) {
                    Text("Clear", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { clearDialogMode = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun PermissionBanner(
    onEnableClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    ElevatedCard(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.NotificationsOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = "Enable Notification Access",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
            Text(
                text = "Grant access in Android Settings so this app can log incoming, updated, and app-deleted notifications locally on your device.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Button(onClick = onEnableClick) {
                Text("Open Notification Access Settings")
            }
        }
    }
}

@Composable
private fun SearchAndFilterSection(
    state: HistoryUiState,
    onEvent: (HistoryEvent) -> Unit,
    onOpenCustomDatePicker: () -> Unit,
    onOpenAllAppsSheet: () -> Unit
) {
    var showEventMenu by remember { mutableStateOf(false) }
    var showDateMenu by remember { mutableStateOf(false) }
    var showAppMenu by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedTextField(
            value = state.searchQuery,
            onValueChange = { onEvent(HistoryEvent.SearchQueryChanged(it)) },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            placeholder = { Text("Search heading, message, or app...") },
            leadingIcon = {
                Icon(imageVector = Icons.Rounded.Search, contentDescription = null)
            },
            trailingIcon = {
                if (state.searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onEvent(HistoryEvent.SearchQueryChanged("")) }) {
                        Icon(imageVector = Icons.Rounded.Close, contentDescription = "Clear search")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Event + Flags Dropdown
            Box {
                val eventFiltersActive = state.selectedEventTypes.isNotEmpty() || state.pinnedOnly || state.hideOngoing
                val eventLabel = buildEventDropdownLabel(state)
                FilterChip(
                    selected = eventFiltersActive,
                    onClick = { showEventMenu = true },
                    label = { Text(eventLabel) },
                    trailingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.ArrowDropDown,
                            contentDescription = "Filter by event"
                        )
                    }
                )
                DropdownMenu(
                    expanded = showEventMenu,
                    onDismissRequest = { showEventMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("All Events") },
                        trailingIcon = if (state.selectedEventTypes.isEmpty()) {
                            { Icon(Icons.Rounded.Check, contentDescription = null) }
                        } else null,
                        onClick = {
                            onEvent(HistoryEvent.EventTypeToggled(null))
                            showEventMenu = false
                        }
                    )
                    TRACKED_EVENT_TYPES.forEach { type ->
                        val selected = type in state.selectedEventTypes
                        DropdownMenuItem(
                            text = { Text(type.displayLabel()) },
                            trailingIcon = if (selected) {
                                { Icon(Icons.Rounded.Check, contentDescription = null) }
                            } else null,
                            onClick = {
                                onEvent(HistoryEvent.EventTypeToggled(type))
                            }
                        )
                    }
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text("Pinned Only") },
                        trailingIcon = if (state.pinnedOnly) {
                            { Icon(Icons.Rounded.Check, contentDescription = null) }
                        } else null,
                        onClick = {
                            onEvent(HistoryEvent.PinnedOnlyToggled)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Hide Ongoing") },
                        trailingIcon = if (state.hideOngoing) {
                            { Icon(Icons.Rounded.Check, contentDescription = null) }
                        } else null,
                        onClick = {
                            onEvent(HistoryEvent.HideOngoingToggled)
                        }
                    )
                }
            }

            // Date Dropdown
            Box {
                val dateActive = state.dateRange.preset != DateRangePreset.ALL
                FilterChip(
                    selected = dateActive,
                    onClick = { showDateMenu = true },
                    label = { Text(dateDropdownLabel(state.dateRange)) },
                    trailingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.ArrowDropDown,
                            contentDescription = "Filter by date"
                        )
                    }
                )
                DropdownMenu(
                    expanded = showDateMenu,
                    onDismissRequest = { showDateMenu = false }
                ) {
                    val presets = listOf(
                        DateRangePreset.ALL to "All Dates",
                        DateRangePreset.TODAY to "Today",
                        DateRangePreset.LAST_7_DAYS to "Last 7 Days",
                        DateRangePreset.LAST_30_DAYS to "Last 30 Days"
                    )
                    presets.forEach { (preset, label) ->
                        DropdownMenuItem(
                            text = { Text(label) },
                            trailingIcon = if (state.dateRange.preset == preset) {
                                { Icon(Icons.Rounded.Check, contentDescription = null) }
                            } else null,
                            onClick = {
                                onEvent(HistoryEvent.DatePresetSelected(preset))
                                showDateMenu = false
                            }
                        )
                    }
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text("Custom Range...") },
                        trailingIcon = if (state.dateRange.preset == DateRangePreset.CUSTOM) {
                            { Icon(Icons.Rounded.Check, contentDescription = null) }
                        } else null,
                        onClick = {
                            showDateMenu = false
                            onOpenCustomDatePicker()
                        }
                    )
                }
            }

            // App Dropdown
            Box {
                val selectedAppName = state.apps
                    .firstOrNull { it.packageName == state.selectedPackageName }
                    ?.appName ?: "All Apps"
                FilterChip(
                    selected = state.selectedPackageName != null,
                    onClick = { showAppMenu = true },
                    label = {
                        Text(
                            text = selectedAppName,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    trailingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.ArrowDropDown,
                            contentDescription = "Filter by app"
                        )
                    }
                )
                DropdownMenu(
                    expanded = showAppMenu,
                    onDismissRequest = { showAppMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("All Apps") },
                        trailingIcon = if (state.selectedPackageName == null) {
                            { Icon(Icons.Rounded.Check, contentDescription = null) }
                        } else null,
                        onClick = {
                            onEvent(HistoryEvent.AppFilterSelected(null))
                            showAppMenu = false
                        }
                    )
                    state.apps.take(8).forEach { app ->
                        DropdownMenuItem(
                            leadingIcon = {
                                AppIconBadge(
                                    packageName = app.packageName,
                                    appName = app.appName,
                                    sizeDp = 22
                                )
                            },
                            text = { Text("${app.appName} (${app.totalCount})") },
                            trailingIcon = if (state.selectedPackageName == app.packageName) {
                                { Icon(Icons.Rounded.Check, contentDescription = null) }
                            } else null,
                            onClick = {
                                onEvent(HistoryEvent.AppFilterSelected(app.packageName))
                                showAppMenu = false
                            }
                        )
                    }
                    if (state.apps.size > 8) {
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text("Browse all apps (${state.apps.size})...") },
                            onClick = {
                                showAppMenu = false
                                onOpenAllAppsSheet()
                            }
                        )
                    }
                }
            }

            if (state.hasActiveFilters) {
                TextButton(
                    onClick = { onEvent(HistoryEvent.ResetFilters) },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                ) {
                    Text("Reset")
                }
            }
        }
    }
}

@Composable
private fun DaySectionHeader(
    title: String,
    headingCount: Int,
    notificationCount: Int
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = if (headingCount == notificationCount) {
                "$notificationCount"
            } else {
                "$headingCount headings • $notificationCount total"
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun HeadingGroupCard(
    group: HeadingGroup,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onSelectRecord: (NotificationRecord) -> Unit
) {
    val latest = group.latestRecord
    val isMulti = group.records.size > 1

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        if (isMulti) onToggleExpand() else onSelectRecord(latest)
                    }
                    .padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                AppIconBadge(
                    packageName = group.packageName,
                    appName = group.appName
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = buildString {
                                append(group.appName)
                                val convo = latest.conversationTitle
                                if (!convo.isNullOrBlank() && convo != group.heading) {
                                    append(" • $convo")
                                }
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (group.hasPinned) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                imageVector = Icons.Rounded.PushPin,
                                contentDescription = "Pinned",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        if (isMulti) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "${group.records.size}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        } else {
                            Spacer(modifier = Modifier.width(6.dp))
                            EventTypeBadge(eventType = latest.eventType)
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = formatTime(latest.eventAt),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (isMulti) {
                            Spacer(modifier = Modifier.width(2.dp))
                            Icon(
                                imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = if (expanded) "Collapse group" else "Expand group",
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Text(
                        text = group.heading,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    if (!expanded && latest.displayBody.isNotBlank()) {
                        Text(
                            text = latest.displayBody,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            AnimatedVisibility(visible = isMulti && expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 12.dp, bottom = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HorizontalDivider(thickness = 0.5.dp)
                    group.records.forEach { item ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelectRecord(item) },
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                EventTypeBadge(eventType = item.eventType)
                                Text(
                                    text = item.displayBody.ifBlank { item.title },
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (item.isPinned) {
                                    Icon(
                                        imageVector = Icons.Rounded.PushPin,
                                        contentDescription = "Pinned",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                                Text(
                                    text = formatTime(item.eventAt),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EventTypeBadge(eventType: NotificationEventType) {
    val (bg, fg) = when (eventType) {
        NotificationEventType.POSTED -> EventBadgeColors.postedContainer to EventBadgeColors.postedText
        NotificationEventType.UPDATED -> EventBadgeColors.updatedContainer to EventBadgeColors.updatedText
        NotificationEventType.DISMISSED -> EventBadgeColors.dismissedContainer to EventBadgeColors.dismissedText
        NotificationEventType.DELETED -> EventBadgeColors.deletedContainer to EventBadgeColors.deletedText
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(6.dp)
    ) {
        Text(
            text = eventType.displayLabel(),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = fg,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun NotificationDetailSheet(
    record: NotificationRecord,
    lifecycle: List<NotificationRecord>,
    muteButtonLabel: String,
    onTogglePin: () -> Unit,
    onSelectLifecycleItem: (NotificationRecord) -> Unit,
    onToggleAppMute: () -> Unit,
    onDismiss: () -> Unit,
    onDelete: () -> Unit
) {
    val context = LocalContext.current

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AppIconBadge(
                    packageName = record.packageName,
                    appName = record.appName,
                    sizeDp = 44
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = record.appName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = record.packageName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onTogglePin) {
                    Icon(
                        imageVector = Icons.Rounded.PushPin,
                        contentDescription = if (record.isPinned) "Unpin notification" else "Pin notification",
                        tint = if (record.isPinned) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
                EventTypeBadge(eventType = record.eventType)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { copyNotificationText(context, record) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Copy Text")
                }
                OutlinedButton(
                    onClick = { launchSourceApp(context, record.packageName) },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Open App")
                }
            }

            HorizontalDivider()

            record.conversationTitle?.let { convo ->
                DetailRow("Conversation", convo)
            }

            if (record.title.isNotBlank()) {
                Text(
                    text = record.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }

            if (record.displayBody.isNotBlank()) {
                Text(
                    text = record.displayBody,
                    style = MaterialTheme.typography.bodyMedium
                )
            }

            if (record.subText.isNotBlank()) {
                DetailRow("Subtext", record.subText)
            }

            if (record.actionTitles.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Notification Actions",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        record.actionTitles.forEach { action ->
                            AssistChip(
                                onClick = {},
                                label = { Text(action) }
                            )
                        }
                    }
                }
            }

            HorizontalDivider()

            DetailRow("Event Time", formatFullDateTime(record.eventAt))
            DetailRow("Posted Time", formatFullDateTime(record.postedAt))
            record.removalReason?.let { reason ->
                DetailRow("Removal Reason", reason.displayLabel())
            }
            record.channelId?.let { channel ->
                DetailRow("Channel", channel)
            }
            record.category?.let { category ->
                DetailRow("Category", category)
            }
            if (record.isOngoing) {
                DetailRow("Type", "Ongoing notification")
            }

            if (lifecycle.size > 1) {
                HorizontalDivider()
                Text(
                    text = "Lifecycle Timeline (${lifecycle.size} events)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    lifecycle.forEach { step ->
                        val isCurrent = step.id == record.id
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onSelectLifecycleItem(step) },
                            color = if (isCurrent) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                            }
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (isCurrent) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                        )
                                )
                                EventTypeBadge(eventType = step.eventType)
                                Text(
                                    text = step.displayBody.ifBlank { step.title },
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = formatTime(step.eventAt),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onToggleAppMute,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Block,
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(muteButtonLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                OutlinedButton(
                    onClick = onDelete,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Delete Entry", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.width(16.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppPickerBottomSheet(
    apps: List<AppSummary>,
    selectedPackageName: String?,
    onSelectPackage: (String?) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Filter by App",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                item(key = "sheet_all_apps") {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectPackage(null) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (selectedPackageName == null) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            Color.Transparent
                        }
                    ) {
                        Text(
                            text = "All Apps",
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
                items(apps, key = { it.packageName }) { app ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectPackage(app.packageName) },
                        shape = RoundedCornerShape(10.dp),
                        color = if (selectedPackageName == app.packageName) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            Color.Transparent
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            AppIconBadge(
                                packageName = app.packageName,
                                appName = app.appName,
                                sizeDp = 32
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = app.appName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = app.packageName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = "${app.totalCount}",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomDateRangeModal(
    onDismiss: () -> Unit,
    onConfirm: (Long, Long) -> Unit
) {
    val pickerState = rememberDateRangePickerState()
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = pickerState.selectedStartDateMillis != null,
                onClick = {
                    val start = pickerState.selectedStartDateMillis ?: return@TextButton
                    val end = pickerState.selectedEndDateMillis ?: start
                    onConfirm(start, end)
                }
            ) {
                Text("Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    ) {
        DateRangePicker(
            state = pickerState,
            modifier = Modifier.height(460.dp)
        )
    }
}

@Composable
private fun EmptyHistoryState(
    hasAccess: Boolean,
    hasFilters: Boolean,
    onOpenSettings: () -> Unit,
    onResetFilters: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (hasAccess) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsOff,
                contentDescription = null,
                modifier = Modifier.size(48.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Text(
                text = when {
                    hasFilters -> "No matching notifications"
                    hasAccess -> "Listening for notifications"
                    else -> "Waiting for permission"
                },
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = when {
                    hasFilters -> "Try adjusting your search query or dropdown filters."
                    hasAccess -> "New, updated, and app-deleted notifications will appear here grouped by heading."
                    else -> "Enable Notification Access to start capturing your notification history."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            if (hasFilters) {
                OutlinedButton(onClick = onResetFilters) {
                    Text("Reset filters")
                }
            } else if (!hasAccess) {
                Button(onClick = onOpenSettings) {
                    Text("Grant Access")
                }
            }
        }
    }
}

private fun buildEventDropdownLabel(state: HistoryUiState): String {
    val parts = mutableListOf<String>()
    if (state.selectedEventTypes.size == 1) {
        parts += state.selectedEventTypes.first().displayLabel()
    } else if (state.selectedEventTypes.size > 1) {
        parts += "${state.selectedEventTypes.size} Events"
    }
    if (state.pinnedOnly) parts += "Pinned"
    if (state.hideOngoing) parts += "No Ongoing"
    return if (parts.isEmpty()) "All Events" else parts.joinToString(" • ")
}

private fun dateDropdownLabel(dateRange: DateRangeFilter): String = when (dateRange.preset) {
    DateRangePreset.ALL -> "All Dates"
    DateRangePreset.TODAY -> "Today"
    DateRangePreset.LAST_7_DAYS -> "Last 7 Days"
    DateRangePreset.LAST_30_DAYS -> "Last 30 Days"
    DateRangePreset.CUSTOM -> formatCustomDateLabel(dateRange)
}

private fun copyNotificationText(context: Context, record: NotificationRecord) {
    val content = buildString {
        if (record.title.isNotBlank()) appendLine(record.title)
        if (record.displayBody.isNotBlank()) append(record.displayBody)
    }.trim()
    if (content.isEmpty()) {
        Toast.makeText(context, "No text to copy", Toast.LENGTH_SHORT).show()
        return
    }
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText(record.appName, content))
    Toast.makeText(context, "Copied to clipboard", Toast.LENGTH_SHORT).show()
}

private fun launchSourceApp(context: Context, packageName: String) {
    val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)?.apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    if (launchIntent != null) {
        runCatching { context.startActivity(launchIntent) }
            .onFailure {
                Toast.makeText(context, "Unable to open app", Toast.LENGTH_SHORT).show()
            }
    } else {
        Toast.makeText(context, "No launchable screen for $packageName", Toast.LENGTH_SHORT).show()
    }
}

private fun NotificationEventType.displayLabel(): String = when (this) {
    NotificationEventType.POSTED -> "Posted"
    NotificationEventType.UPDATED -> "Updated"
    NotificationEventType.DISMISSED -> "Dismissed"
    NotificationEventType.DELETED -> "Deleted"
}

private fun RemovalReason.displayLabel(): String = when (this) {
    RemovalReason.CLICKED -> "Opened / Clicked by user"
    RemovalReason.SWIPED_OR_CLEARED -> "Swiped or cleared by user"
    RemovalReason.CANCELLED_BY_APP -> "Recalled / deleted by app"
    RemovalReason.GROUP_SUMMARY -> "Group summary collapsed"
    RemovalReason.CHANNEL_OR_APP_DISABLED -> "Channel or app disabled"
    RemovalReason.TIMEOUT -> "Notification timed out"
    RemovalReason.LISTENER_CANCEL -> "Cancelled by listener"
    RemovalReason.OTHER -> "Other removal"
}

private fun formatTime(epochMillis: Long): String {
    val formatter = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
    return Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).format(formatter)
}

private fun formatFullDateTime(epochMillis: Long): String {
    val formatter = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm:ss", Locale.getDefault())
    return Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()).format(formatter)
}

private fun formatCustomDateLabel(dateRange: DateRangeFilter): String {
    if (dateRange.preset != DateRangePreset.CUSTOM || dateRange.customStartMillis == null) {
        return "Custom"
    }
    val formatter = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())
    val zone = ZoneId.systemDefault()
    val start = Instant.ofEpochMilli(dateRange.customStartMillis).atZone(zone).format(formatter)
    val end = dateRange.customEndMillis?.let {
        Instant.ofEpochMilli(it).atZone(zone).format(formatter)
    } ?: start
    return if (start == end) start else "$start - $end"
}
