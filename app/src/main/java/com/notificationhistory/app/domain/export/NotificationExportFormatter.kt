package com.notificationhistory.app.domain.export

import com.notificationhistory.app.domain.model.NotificationRecord
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object NotificationExportFormatter {

    fun toCsv(
        records: List<NotificationRecord>,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val formatter = DateTimeFormatter.ISO_OFFSET_DATE_TIME.withZone(zoneId)
        val sb = StringBuilder()
        sb.appendLine(
            "id,eventType,removalReason,appName,packageName,title,body,subText,conversationTitle,actions,channelId,category,isOngoing,isPinned,postedAt,eventAt,notificationKey"
        )
        for (record in records) {
            val fields = listOf(
                record.id.toString(),
                record.eventType.name,
                record.removalReason?.name.orEmpty(),
                record.appName,
                record.packageName,
                record.title,
                record.displayBody,
                record.subText,
                record.conversationTitle.orEmpty(),
                record.actionTitles.joinToString(" | "),
                record.channelId.orEmpty(),
                record.category.orEmpty(),
                record.isOngoing.toString(),
                record.isPinned.toString(),
                formatter.format(Instant.ofEpochMilli(record.postedAt)),
                formatter.format(Instant.ofEpochMilli(record.eventAt)),
                record.notificationKey
            )
            sb.appendLine(fields.joinToString(",") { escapeCsv(it) })
        }
        return sb.toString()
    }

    fun toJson(
        records: List<NotificationRecord>,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): String {
        val formatter = DateTimeFormatter.ISO_OFFSET_DATE_TIME.withZone(zoneId)
        val sb = StringBuilder()
        sb.append("[\n")
        records.forEachIndexed { index, record ->
            sb.append("  {\n")
            appendJsonField(sb, "id", record.id.toString(), isRaw = true, trailingComma = true)
            appendJsonField(sb, "eventType", record.eventType.name, trailingComma = true)
            appendJsonNullableField(sb, "removalReason", record.removalReason?.name, trailingComma = true)
            appendJsonField(sb, "appName", record.appName, trailingComma = true)
            appendJsonField(sb, "packageName", record.packageName, trailingComma = true)
            appendJsonField(sb, "title", record.title, trailingComma = true)
            appendJsonField(sb, "text", record.text, trailingComma = true)
            appendJsonField(sb, "bigText", record.bigText, trailingComma = true)
            appendJsonField(sb, "subText", record.subText, trailingComma = true)
            appendJsonNullableField(sb, "conversationTitle", record.conversationTitle, trailingComma = true)
            val actionsJson = record.actionTitles.joinToString(
                prefix = "[",
                postfix = "]",
                separator = ", "
            ) { "\"${escapeJson(it)}\"" }
            appendJsonField(sb, "actionTitles", actionsJson, isRaw = true, trailingComma = true)
            appendJsonNullableField(sb, "channelId", record.channelId, trailingComma = true)
            appendJsonNullableField(sb, "category", record.category, trailingComma = true)
            appendJsonField(sb, "isOngoing", record.isOngoing.toString(), isRaw = true, trailingComma = true)
            appendJsonField(sb, "isPinned", record.isPinned.toString(), isRaw = true, trailingComma = true)
            appendJsonField(sb, "postedAt", formatter.format(Instant.ofEpochMilli(record.postedAt)), trailingComma = true)
            appendJsonField(sb, "eventAt", formatter.format(Instant.ofEpochMilli(record.eventAt)), trailingComma = true)
            appendJsonField(sb, "notificationKey", record.notificationKey, trailingComma = false)
            sb.append(if (index < records.lastIndex) "  },\n" else "  }\n")
        }
        sb.append("]\n")
        return sb.toString()
    }

    private fun escapeCsv(value: String): String {
        val needsQuotes = value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        if (!needsQuotes) return value
        return "\"${value.replace("\"", "\"\"")}\""
    }

    private fun appendJsonField(
        sb: StringBuilder,
        key: String,
        value: String,
        isRaw: Boolean = false,
        trailingComma: Boolean
    ) {
        val rendered = if (isRaw) value else "\"${escapeJson(value)}\""
        val comma = if (trailingComma) "," else ""
        sb.append("    \"${escapeJson(key)}\": $rendered$comma\n")
    }

    private fun appendJsonNullableField(
        sb: StringBuilder,
        key: String,
        value: String?,
        trailingComma: Boolean
    ) {
        if (value == null) {
            appendJsonField(sb, key, "null", isRaw = true, trailingComma = trailingComma)
        } else {
            appendJsonField(sb, key, value, isRaw = false, trailingComma = trailingComma)
        }
    }

    private fun escapeJson(value: String): String = buildString(value.length) {
        for (ch in value) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (ch.code < 0x20) {
                    append("\\u%04x".format(ch.code))
                } else {
                    append(ch)
                }
            }
        }
    }
}
