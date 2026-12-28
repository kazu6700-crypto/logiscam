package com.brinworks.logiscam.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class DateStampFormatterTest {

    @Test
    fun format_matchesFixedKoreanPattern() {
        val zone = ZoneId.of("Asia/Seoul")
        val millis = ZonedDateTime.of(2026, 12, 21, 15, 14, 33, 0, zone).toInstant().toEpochMilli()
        assertEquals("2026.12.21 (월) 15:14", DateStampFormatter.format(millis, zone))
    }

    @Test
    fun format_padsMonthDayHourAndMinute() {
        val zone = ZoneId.of("Asia/Seoul")
        val millis = ZonedDateTime.of(2027, 1, 2, 3, 4, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals("2027.01.02 (토) 03:04", DateStampFormatter.format(millis, zone))
    }
}
