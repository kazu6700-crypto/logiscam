package com.brinworks.logiscam.core

import java.util.Locale

/**
 * 스탬프 워터마크의 위치 줄(v0.4.2)에 쓰는 순수 서식 로직입니다.
 *
 * - GPS 좌표 → 역지오코딩 주소를 짧게(예: "경기도 + 이천시 + 백사면" → "경기 이천시 백사면") 만듭니다.
 * - 주소를 못 받으면 좌표("37.27, 127.49")로, 위치를 아직 못 받으면 "위치 확인 중"으로,
 *   위치 권한이 없으면 "위치 권한 필요"로 대신합니다.
 */
object LocationFormatter {

    private val SHORT_ADMIN_KO = mapOf(
        "서울특별시" to "서울",
        "부산광역시" to "부산",
        "대구광역시" to "대구",
        "인천광역시" to "인천",
        "광주광역시" to "광주",
        "대전광역시" to "대전",
        "울산광역시" to "울산",
        "세종특별자치시" to "세종",
        "경기도" to "경기",
        "강원도" to "강원",
        "강원특별자치도" to "강원",
        "충청북도" to "충북",
        "충청남도" to "충남",
        "전라북도" to "전북",
        "전북특별자치도" to "전북",
        "전라남도" to "전남",
        "경상북도" to "경북",
        "경상남도" to "경남",
        "제주특별자치도" to "제주"
    )

    /** 시·도 이름을 짧게 줄입니다. 모르는 이름은 그대로 둡니다. */
    fun shortAdmin(area: String): String {
        val trimmed = area.trim()
        if (trimmed.isEmpty()) return ""
        SHORT_ADMIN_KO[trimmed]?.let { return it }
        return when {
            trimmed.endsWith("특별자치도") && trimmed.length > 5 -> trimmed.removeSuffix("특별자치도")
            trimmed.endsWith("특별자치시") && trimmed.length > 5 -> trimmed.removeSuffix("특별자치시")
            trimmed.endsWith("특별시") && trimmed.length > 3 -> trimmed.removeSuffix("특별시")
            trimmed.endsWith("광역시") && trimmed.length > 3 -> trimmed.removeSuffix("광역시")
            trimmed.endsWith("도") && trimmed.length > 2 -> trimmed.removeSuffix("도")
            else -> trimmed
        }
    }

    /**
     * 역지오코딩 Address 필드들을 짧은 행정구역 주소로 합칩니다.
     * 첫 조각(시·도)은 [shortAdmin]으로 줄이고, 빈 값·중복은 건너뛰며 최대 3조각까지 씁니다.
     */
    fun shortAddress(vararg parts: String?): String? {
        val cleaned = parts.mapNotNull { it?.trim()?.takeIf { p -> p.isNotEmpty() } }
        if (cleaned.isEmpty()) return null
        val out = ArrayList<String>(3)
        cleaned.forEachIndexed { index, raw ->
            if (out.size >= 3) return@forEachIndexed
            val piece = if (index == 0) shortAdmin(raw) else raw
            if (piece.isNotEmpty() && out.none { it == piece }) out += piece
        }
        return out.joinToString(" ").takeIf { it.isNotEmpty() }
    }

    /** 좌표 폴백 문자열입니다. 예: "37.27, 127.49". 쓸 수 없는 좌표면 null. */
    fun coordinatesText(latitude: Double, longitude: Double): String? {
        val coords = Coordinates(latitude, longitude)
        if (!coords.isUsable) return null
        return String.format(Locale.ROOT, "%.2f, %.2f", latitude, longitude)
    }

    /**
     * 워터마크 위치 줄에 들어갈 값(접두어 `위치 ` 제외)입니다.
     * 주소가 있으면 주소, 없으면 좌표, 좌표도 없으면 "위치 확인 중"입니다. 권한이 없으면 "위치 권한 필요"입니다.
     */
    fun displayText(
        permissionGranted: Boolean,
        address: String?,
        coordinates: Coordinates?,
        language: AppLanguage = AppLanguage.KOREAN
    ): String {
        val ko = language == AppLanguage.KOREAN
        if (!permissionGranted) return if (ko) "위치 권한 필요" else "Location permission needed"
        val addr = address?.trim().orEmpty()
        if (addr.isNotEmpty()) return addr
        val coordsText = coordinates?.takeIf { it.isUsable }?.let { coordinatesText(it.latitude, it.longitude) }
        if (coordsText != null) return coordsText
        return if (ko) "위치 확인 중" else "Locating…"
    }
}
