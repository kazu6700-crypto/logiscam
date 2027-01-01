package com.brinworks.logiscam.core

/** v0.8.0: 현장보드(표 오버레이)의 한 줄입니다. 예: `현장명` — `도립리 창고` */
data class FieldBoardRow(val label: String, val value: String)

/**
 * v0.8.0: 현장보드(표 오버레이) 데이터입니다. (오토코인 `현장카메라` 벤치마킹)
 *
 * 사진 위에 `현장명 · 위치 · 내용 · 일자` 4줄 표를 반투명 카드로 그립니다.
 * 값은 기존 촬영 값에서 자동으로 채웁니다.
 * - 현장명 ← 현장명([WatermarkData.siteName])
 * - 위치 ← 주소(짧은 주소), 주소가 없으면 위경도, 둘 다 없으면 `-`
 * - 내용 ← 메모, 메모가 비어 있으면 기록 종류(템플릿) 이름
 * - 일자 ← 촬영 날짜와 요일. 예: `2027.01.01 (금)`
 *
 * 표의 라벨·값은 모두 앱 언어(ko/en/zh/mn)를 따릅니다. 그리기는 [com.brinworks.logiscam.util.WatermarkRenderer]가
 * 원본 보정 뒤 마지막 단계에서 기존 스탬프와 함께 합성합니다(신뢰성 원칙 유지).
 */
object FieldBoard {

    enum class Row(
        private val labelKo: String,
        private val labelEn: String,
        private val labelZh: String,
        private val labelMn: String
    ) {
        SITE("현장명", "Site", "现场名称", "Талбайн нэр"),
        LOCATION("위치", "Location", "位置", "Байршил"),
        CONTENT("내용", "Details", "内容", "Агуулга"),
        DATE("일자", "Date", "日期", "Огноо");

        fun label(language: AppLanguage): String = when (language) {
            AppLanguage.KOREAN -> labelKo
            AppLanguage.ENGLISH -> labelEn
            AppLanguage.CHINESE -> labelZh
            AppLanguage.MONGOLIAN -> labelMn
        }
    }

    /** 값이 비었을 때 표에 찍는 자리 표시입니다. */
    const val EMPTY_VALUE = "-"

    /** 현장보드 4줄(현장명 → 위치 → 내용 → 일자)을 만듭니다. */
    fun rows(data: WatermarkData, language: AppLanguage): List<FieldBoardRow> {
        val site = data.siteName?.trim().orEmpty().ifEmpty { EMPTY_VALUE }
        val location = AddressFormat.locationLine(data.address, data.latitude, data.longitude, language)
            ?.trim().orEmpty().ifEmpty { EMPTY_VALUE }
        val content = data.memo?.trim().orEmpty().ifEmpty { data.template.title(language) }
        val date = WatermarkComposer.dateText(data.capturedAtMillis, data.zone) + " (" +
            WatermarkComposer.weekdayShortText(data.capturedAtMillis, data.zone, language) + ")"
        return listOf(
            FieldBoardRow(Row.SITE.label(language), site),
            FieldBoardRow(Row.LOCATION.label(language), location),
            FieldBoardRow(Row.CONTENT.label(language), content),
            FieldBoardRow(Row.DATE.label(language), date)
        )
    }
}
