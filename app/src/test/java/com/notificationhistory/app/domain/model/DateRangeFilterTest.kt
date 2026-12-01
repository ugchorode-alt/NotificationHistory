package com.notificationhistory.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class DateRangeFilterTest {

    private val utc = ZoneId.of("UTC")
    private val nowMillis = LocalDate.of(2026, 12, 10)
        .atTime(15, 30)
        .atZone(utc)
        .toInstant()
        .toEpochMilli()

    @Test
    fun `ALL preset returns unbounded nulls`() {
        val (start, end) = DateRangeFilter(DateRangePreset.ALL).resolveBounds(nowMillis, utc)
        assertNull(start)
        assertNull(end)
    }

    @Test
    fun `TODAY preset starts at midnight of current day`() {
        val expectedStart = LocalDate.of(2026, 12, 10).atStartOfDay(utc).toInstant().toEpochMilli()
        val (start, end) = DateRangeFilter(DateRangePreset.TODAY).resolveBounds(nowMillis, utc)
        assertEquals(expectedStart, start)
        assertEquals(nowMillis, end)
    }

    @Test
    fun `LAST_7_DAYS preset covers today and previous 6 days`() {
        val expectedStart = LocalDate.of(2026, 12, 4).atStartOfDay(utc).toInstant().toEpochMilli()
        val (start, end) = DateRangeFilter(DateRangePreset.LAST_7_DAYS).resolveBounds(nowMillis, utc)
        assertEquals(expectedStart, start)
        assertEquals(nowMillis, end)
    }

    @Test
    fun `CUSTOM preset expands end to end of selected day`() {
        val dec1Noon = LocalDate.of(2026, 12, 1).atTime(12, 0).atZone(utc).toInstant().toEpochMilli()
        val dec3Morning = LocalDate.of(2026, 12, 3).atTime(8, 0).atZone(utc).toInstant().toEpochMilli()

        val expectedStart = LocalDate.of(2026, 12, 1).atStartOfDay(utc).toInstant().toEpochMilli()
        val expectedEnd = LocalDate.of(2026, 12, 4).atStartOfDay(utc).toInstant().toEpochMilli() - 1L

        val (start, end) = DateRangeFilter(
            preset = DateRangePreset.CUSTOM,
            customStartMillis = dec1Noon,
            customEndMillis = dec3Morning
        ).resolveBounds(nowMillis, utc)

        assertEquals(expectedStart, start)
        assertEquals(expectedEnd, end)
    }
}
