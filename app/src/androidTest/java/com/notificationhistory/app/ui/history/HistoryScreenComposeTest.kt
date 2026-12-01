package com.notificationhistory.app.ui.history

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.notificationhistory.app.domain.model.NotificationEventType
import com.notificationhistory.app.domain.model.NotificationRecord
import com.notificationhistory.app.ui.theme.NotificationHistoryTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class HistoryScreenComposeTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun displaysHeadingGroupsAndDropdownFilters() {
        var pinnedToggled = false
        var groupExpanded = false
        val first = NotificationRecord(
            id = 1L,
            notificationKey = "k1",
            packageName = "com.example.chat",
            appName = "ChatApp",
            title = "Delivery Update",
            text = "Package arrives today",
            bigText = "",
            subText = "",
            channelId = "updates",
            category = null,
            groupKey = null,
            isOngoing = false,
            isGroupSummary = false,
            isPinned = true,
            eventType = NotificationEventType.POSTED,
            postedAt = 1_700_000_000_000L,
            eventAt = 1_700_000_000_000L,
            contentHash = "h1"
        )
        val second = first.copy(id = 2L, text = "Out for delivery", eventAt = 1_700_000_005_000L)
        val group = HeadingGroup(
            groupId = "2026-12-01|com.example.chat|Delivery Update",
            packageName = "com.example.chat",
            appName = "ChatApp",
            heading = "Delivery Update",
            latestRecord = second,
            records = listOf(second, first)
        )

        composeRule.setContent {
            NotificationHistoryTheme {
                HistoryScreen(
                    state = HistoryUiState(
                        hasNotificationAccess = false,
                        isLoading = false,
                        totalVisibleCount = 2,
                        sections = listOf(DaySection("Today", listOf(group)))
                    ),
                    onEvent = { event ->
                        when (event) {
                            HistoryEvent.PinnedOnlyToggled -> pinnedToggled = true
                            is HistoryEvent.ToggleHeadingGroup -> groupExpanded = true
                            else -> Unit
                        }
                    },
                    onOpenNotificationSettings = {},
                    onOpenAnalytics = {},
                    onOpenAppSettings = {},
                    onExportRequested = {}
                )
            }
        }

        composeRule.onNodeWithText("Enable Notification Access").assertIsDisplayed()
        composeRule.onNodeWithText("Delivery Update").assertIsDisplayed()
        composeRule.onNodeWithText("Delivery Update").performClick()
        assertTrue(groupExpanded)

        composeRule.onNodeWithText("All Events").performClick()
        composeRule.onNodeWithText("Pinned Only").performClick()
        assertTrue(pinnedToggled)
    }
}
