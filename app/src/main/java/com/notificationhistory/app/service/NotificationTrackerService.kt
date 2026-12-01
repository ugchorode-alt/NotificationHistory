package com.notificationhistory.app.service

import android.app.Notification
import android.app.Person
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.notificationhistory.app.NotificationHistoryApp
import com.notificationhistory.app.domain.model.RemovalReason
import com.notificationhistory.app.domain.usecase.IncomingNotificationPayload
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

class NotificationTrackerService : NotificationListenerService() {

    @OptIn(ExperimentalCoroutinesApi::class)
    private val serialIoDispatcher = Dispatchers.IO.limitedParallelism(1)
    private val serviceScope = CoroutineScope(SupervisorJob() + serialIoDispatcher)
    private val appNameCache = ConcurrentHashMap<String, String>()

    private val appContainer
        get() = (application as NotificationHistoryApp).container

    override fun onListenerConnected() {
        super.onListenerConnected()
        val snapshots = runCatching { activeNotifications?.toList().orEmpty() }.getOrDefault(emptyList())
        if (snapshots.isEmpty()) return

        val now = System.currentTimeMillis()
        val payloads = snapshots.mapNotNull { sbn ->
            if (sbn.packageName == packageName) null else extractPayload(sbn, eventAt = sbn.postTime.takeIf { it > 0 } ?: now)
        }
        serviceScope.launch {
            payloads.forEach { payload ->
                runCatching { appContainer.recordNotificationPosted(payload) }
            }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null || sbn.packageName == packageName) return
        val payload = extractPayload(sbn, eventAt = System.currentTimeMillis()) ?: return

        serviceScope.launch {
            runCatching { appContainer.recordNotificationPosted(payload) }
        }
    }

    override fun onNotificationRemoved(
        sbn: StatusBarNotification?,
        rankingMap: RankingMap?,
        reason: Int
    ) {
        if (sbn == null || sbn.packageName == packageName) return
        val payload = extractPayload(sbn, eventAt = System.currentTimeMillis()) ?: return
        val mappedReason = mapRemovalReason(reason)

        serviceScope.launch {
            runCatching { appContainer.recordNotificationRemoved(payload, mappedReason) }
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun extractPayload(
        sbn: StatusBarNotification,
        eventAt: Long
    ): IncomingNotificationPayload? {
        val notification = sbn.notification ?: return null
        val extras = notification.extras

        val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty().trim()
        val text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty().trim()
        val rawBigText = extras?.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty().trim()
        val textLines = extras?.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)
            ?.mapNotNull { it?.toString()?.trim()?.takeIf(String::isNotEmpty) }
            ?.joinToString(separator = "\n")
            .orEmpty()
        val messagingLines = extractMessagingLines(extras)
        val bigText = rawBigText
            .ifBlank { textLines }
            .ifBlank { messagingLines }
        val subText = extras?.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString().orEmpty().trim()
        val conversationTitle = extras?.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)
            ?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        val actionTitles = notification.actions
            ?.mapNotNull { it?.title?.toString()?.trim()?.takeIf(String::isNotEmpty) }
            .orEmpty()

        val flags = notification.flags
        val isOngoing = (flags and Notification.FLAG_ONGOING_EVENT) != 0 ||
            (flags and Notification.FLAG_FOREGROUND_SERVICE) != 0
        val isGroupSummary = (flags and Notification.FLAG_GROUP_SUMMARY) != 0

        val channelId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            notification.channelId
        } else {
            null
        }

        return IncomingNotificationPayload(
            notificationKey = sbn.key,
            packageName = sbn.packageName,
            appName = resolveAppName(sbn.packageName),
            title = title,
            text = text,
            bigText = bigText,
            subText = subText,
            channelId = channelId,
            category = notification.category,
            groupKey = sbn.groupKey,
            conversationTitle = conversationTitle,
            actionTitles = actionTitles,
            isOngoing = isOngoing,
            isGroupSummary = isGroupSummary,
            postedAt = sbn.postTime,
            eventAt = eventAt
        )
    }

    private fun extractMessagingLines(extras: Bundle?): String {
        if (extras == null) return ""
        val rawMessages = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            extras.getParcelableArray(Notification.EXTRA_MESSAGES, Bundle::class.java)
        } else {
            @Suppress("DEPRECATION")
            extras.getParcelableArray(Notification.EXTRA_MESSAGES)
                ?.mapNotNull { it as? Bundle }
                ?.toTypedArray()
        } ?: return ""

        return rawMessages.takeLast(6).mapNotNull { bundle ->
            val msgText = bundle.getCharSequence("text")?.toString()?.trim().orEmpty()
            if (msgText.isEmpty()) return@mapNotNull null

            val sender = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val person = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    bundle.getParcelable("sender_person", Person::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    bundle.getParcelable("sender_person") as? Person
                }
                person?.name?.toString()?.trim()
            } else {
                null
            } ?: bundle.getCharSequence("sender")?.toString()?.trim()

            if (!sender.isNullOrEmpty()) "$sender: $msgText" else msgText
        }.joinToString(separator = "\n")
    }

    private fun resolveAppName(pkg: String): String {
        appNameCache[pkg]?.let { return it }
        val resolved = runCatching {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getApplicationInfo(pkg, PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                packageManager.getApplicationInfo(pkg, 0)
            }
            packageManager.getApplicationLabel(info).toString().ifBlank { pkg }
        }.getOrDefault(pkg)
        appNameCache[pkg] = resolved
        return resolved
    }

    private fun mapRemovalReason(reason: Int): RemovalReason = when (reason) {
        REASON_CLICK -> RemovalReason.CLICKED
        REASON_CANCEL,
        REASON_CANCEL_ALL -> RemovalReason.SWIPED_OR_CLEARED
        REASON_APP_CANCEL,
        REASON_APP_CANCEL_ALL -> RemovalReason.CANCELLED_BY_APP
        REASON_GROUP_SUMMARY_CANCELED,
        REASON_GROUP_OPTIMIZATION -> RemovalReason.GROUP_SUMMARY
        REASON_PACKAGE_BANNED,
        REASON_CHANNEL_BANNED,
        REASON_PACKAGE_SUSPENDED,
        REASON_PACKAGE_CHANGED,
        REASON_USER_STOPPED -> RemovalReason.CHANNEL_OR_APP_DISABLED
        REASON_TIMEOUT -> RemovalReason.TIMEOUT
        REASON_LISTENER_CANCEL,
        REASON_LISTENER_CANCEL_ALL -> RemovalReason.LISTENER_CANCEL
        else -> RemovalReason.OTHER
    }
}
