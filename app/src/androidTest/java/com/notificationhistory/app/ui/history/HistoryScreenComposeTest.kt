package com.notificationhistory.app.ui.history

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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
    fun displaysPermissionBannerAndNotificationCardsAndFilterChips() {
        var pinnedToggled = false
        val record = NotificationRecord(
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

        composeRule.setContent {
            NotificationHistoryTheme {
                HistoryScreen(
                    state = HistoryUiState(
                        hasNotificationAccess = false,
                        isLoading = false,
                        totalVisibleCount = 1,
                        sections = listOf(DaySection("Today", listOf(record)))
                    ),
                    onEvent = { event ->
                        if (event is HistoryEvent.PinnedOnlyToggled) {
                            pinnedToggled = true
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
        composeRule.onNodeWithText("Pinned").performScrollTo().performClick()
        assertTrue(pinnedToggled)
    }
}
