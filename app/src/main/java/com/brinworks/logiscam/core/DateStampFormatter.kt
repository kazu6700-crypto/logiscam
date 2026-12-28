package com.brinworks.logiscam.core

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** 날짜 모드 사진에 박는 고정 서식입니다. v0.4.4부터 요일 포함·초 없음: 예 `2026.12.28 (월) 10:28` */
object DateStampFormatter {
    private val formatter: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy.MM.dd (E) HH:mm", Locale.KOREA)

    fun formatWithOffset(timestampMs: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val local = Instant.ofEpochMilli(timestampMs).atZone(zone)
        return "${formatter.format(local)} ${local.offset.id}"
    }

    fun format(timestampMs: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        return formatter.format(Instant.ofEpochMilli(timestampMs).atZone(zone))
    }
}
