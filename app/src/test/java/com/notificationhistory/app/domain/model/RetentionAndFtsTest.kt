package com.notificationhistory.app.domain.model

import com.notificationhistory.app.data.repository.NotificationRepositoryImpl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class RetentionAndFtsTest {

    private val utc = ZoneId.of("UTC")
    private val nowMillis = LocalDate.of(2026, 12, 10)
        .atTime(15, 0)
        .atZone(utc)
        .toInstant()
        .toEpochMilli()

    @Test
    fun `NEVER retention returns null cutoff`() {
        assertNull(RetentionPolicy.NEVER.cutoffMillis(nowMillis, utc))
    }

    @Test
    fun `DAYS_7 retention computes midnight 7 days earlier`() {
        val expected = LocalDate.of(2026, 12, 3).atStartOfDay(utc).toInstant().toEpochMilli()
        assertEquals(expected, RetentionPolicy.DAYS_7.cutoffMillis(nowMillis, utc))
    }

    @Test
    fun `buildFtsPrefixQuery sanitizes punctuation and formats prefix tokens`() {
        assertEquals("flight* ticket*", NotificationRepositoryImpl.buildFtsPrefixQuery("flight ticket"))
        assertEquals("otp* 1234*", NotificationRepositoryImpl.buildFtsPrefixQuery("  otp: (1234)! "))
        assertEquals("", NotificationRepositoryImpl.buildFtsPrefixQuery("--- ***"))
    }
}
