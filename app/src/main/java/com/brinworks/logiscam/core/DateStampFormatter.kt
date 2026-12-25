package com.brinworks.logiscam.core

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** 날짜 모드 사진에 박는 고정 서식입니다. 예: 2026.12.21 15:14 */
object DateStampFormatter {
    private val formatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy.MM.dd HH:mm", Locale.KOREA)

    fun formatWithOffset(timestampMs: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val local = Instant.ofEpochMilli(timestampMs).atZone(zone)
        return "${formatter.format(local)} ${local.offset.id}"
    }

    fun format(timestampMs: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        return formatter.format(Instant.ofEpochMilli(timestampMs).atZone(zone))
    }
}
