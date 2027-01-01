package com.brinworks.logiscam.core

import android.content.SharedPreferences
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * v0.9.0: 드라이브 저장 폴더 아래 하위 정리 방식입니다.
 * - [SITE] 현장별: 현장명 폴더(현장명이 비면 날짜 폴더로 대신)
 * - [DATE] 날짜별: `YYYYMMDD` 폴더
 * - [SINGLE] 단일 폴더: 고른 폴더에 바로 저장
 */
enum class DriveSubfolderMode(val prefsValue: String) {
    SITE("site"),
    DATE("date"),
    SINGLE("single");

    companion object {
        fun fromValue(value: String?): DriveSubfolderMode =
            entries.firstOrNull { it.prefsValue == value } ?: SITE
    }
}

/** v0.9.0: 구글 드라이브에서 고른 저장 폴더 한 개입니다. */
data class DriveFolder(val id: String, val name: String)

/**
 * v0.9.0: 구글 드라이브 연동 설정 묶음(순수 데이터 — 저장은 [DriveSettingsStore]).
 *
 * - [folderId]/[folderName] 저장할 드라이브 폴더(기본 `root` = 내 드라이브)
 * - [subfolderMode] 하위 자동 정리(현장별 기본 · 날짜별 · 단일 폴더)
 * - [wifiOnly] Wi-Fi(요금 없는 연결)에서만 업로드(기본 켜짐)
 * - [autoBackup] 촬영 저장 직후 업로드 대기열에 넣고 자동 동기화(기본 켜짐)
 */
data class DriveSettings(
    val folderId: String = DriveFolderPolicy.ROOT_FOLDER_ID,
    val folderName: String = "",
    val subfolderMode: DriveSubfolderMode = DriveSubfolderMode.SITE,
    val wifiOnly: Boolean = true,
    val autoBackup: Boolean = true
) {
    fun withFolder(folder: DriveFolder): DriveSettings = copy(folderId = folder.id, folderName = folder.name)
}

/**
 * v0.9.0: 드라이브 폴더 이름·하위 경로를 계산하는 순수 정책입니다.
 * 파일 이름·폴더 이름은 경로 구분자·`..` 없이 한 토막만 만들고, 빈 이름은 쓰지 않습니다.
 */
object DriveFolderPolicy {

    const val ROOT_FOLDER_ID = "root"
    const val MAX_FOLDER_NAME_LENGTH = 48
    private const val MAX_SUBFOLDER_LENGTH = 24
    private val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd")

    private val INVALID_CHARS = charArrayOf('\\', '/', ':', '*', '?', '"', '<', '>', '|')

    /** 폴더 이름을 드라이브에 안전한 한 토막으로 다듬습니다. 쓸 수 없게 남는 값이 없으면 null입니다. */
    fun sanitizeFolderName(raw: String?, maxLength: Int = MAX_FOLDER_NAME_LENGTH): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val sb = StringBuilder(trimmed.length)
        var lastWasSpace = false
        for (ch in trimmed) {
            val c = if (ch.isISOControl() || ch in INVALID_CHARS) ' ' else ch
            if (c == ' ') {
                if (!lastWasSpace && sb.isNotEmpty()) sb.append(' ')
                lastWasSpace = true
            } else {
                sb.append(c)
                lastWasSpace = false
            }
        }
        val cleaned = sb.toString().trim().trim('.', ' ').take(maxLength).trim('.', ' ')
        if (cleaned.isEmpty() || cleaned == "." || cleaned == "..") return null
        return cleaned
    }

    /** 날짜 폴더 이름 `YYYYMMDD`([zone] 기준). */
    fun dateFolder(epochMs: Long, zone: ZoneId): String =
        DATE_FORMAT.format(Instant.ofEpochMilli(epochMs).atZone(zone))

    /**
     * 고른 폴더 아래에 만들 하위 폴더 이름 목록(0~1개)입니다.
     * - SITE: 현장명(정리한 이름), 비면 날짜 폴더
     * - DATE: `YYYYMMDD`
     * - SINGLE: 하위 폴더 없음(빈 목록)
     */
    fun subfolderNames(
        mode: DriveSubfolderMode,
        epochMs: Long,
        zone: ZoneId,
        siteName: String?
    ): List<String> = when (mode) {
        DriveSubfolderMode.SINGLE -> emptyList()
        DriveSubfolderMode.DATE -> listOf(dateFolder(epochMs, zone))
        DriveSubfolderMode.SITE -> {
            val site = sanitizeFolderName(siteName, MAX_SUBFOLDER_LENGTH)
            listOf(site ?: dateFolder(epochMs, zone))
        }
    }

    /** 화면에 보여 줄 드라이브 경로 요약. 예: `내 드라이브 / 도립리`, `내 드라이브 / 20270104`, `내 드라이브` */
    fun displayPath(
        rootLabel: String,
        settings: DriveSettings,
        epochMs: Long,
        zone: ZoneId,
        siteName: String?
    ): String {
        val root = when {
            settings.folderId == ROOT_FOLDER_ID && settings.folderName.isBlank() -> rootLabel
            settings.folderName.isNotBlank() -> settings.folderName
            else -> rootLabel
        }
        val parts = ArrayList<String>()
        parts.add(root)
        parts.addAll(subfolderNames(settings.subfolderMode, epochMs, zone, siteName))
        return parts.joinToString(" / ")
    }
}

/** v0.9.0: [DriveSettings]를 SharedPreferences("logiscam")에 읽고 쓰는 도우미입니다. */
object DriveSettingsStore {

    const val KEY_FOLDER_ID = "drive_folder_id"
    const val KEY_FOLDER_NAME = "drive_folder_name"
    const val KEY_SUBFOLDER_MODE = "drive_subfolder_mode"
    const val KEY_WIFI_ONLY = "drive_wifi_only"
    const val KEY_AUTO_BACKUP = "drive_auto_backup"

    fun load(prefs: SharedPreferences): DriveSettings {
        val d = DriveSettings()
        return DriveSettings(
            folderId = prefs.getString(KEY_FOLDER_ID, null)?.takeIf { it.isNotBlank() } ?: d.folderId,
            folderName = prefs.getString(KEY_FOLDER_NAME, null) ?: d.folderName,
            subfolderMode = DriveSubfolderMode.fromValue(prefs.getString(KEY_SUBFOLDER_MODE, null)),
            wifiOnly = prefs.getBoolean(KEY_WIFI_ONLY, d.wifiOnly),
            autoBackup = prefs.getBoolean(KEY_AUTO_BACKUP, d.autoBackup)
        )
    }

    fun save(prefs: SharedPreferences, settings: DriveSettings) {
        prefs.edit()
            .putString(KEY_FOLDER_ID, settings.folderId)
            .putString(KEY_FOLDER_NAME, settings.folderName)
            .putString(KEY_SUBFOLDER_MODE, settings.subfolderMode.prefsValue)
            .putBoolean(KEY_WIFI_ONLY, settings.wifiOnly)
            .putBoolean(KEY_AUTO_BACKUP, settings.autoBackup)
            .apply()
    }
}

/**
 * v0.9.0: 하위 폴더를 한 번 만들면 그 ID를 기억해 다음 업로드부터는 새로 만들지 않습니다.
 * 키는 `부모폴더ID/하위폴더이름`이고 값은 드라이브 폴더 ID입니다.
 */
object DriveSubfolderCache {

    const val PREFS_KEY = "drive_subfolder_cache_v1"

    private fun key(parentId: String, name: String): String = "$parentId/$name"

    fun get(prefs: SharedPreferences, parentId: String, name: String): String? {
        val raw = prefs.getString(PREFS_KEY, null) ?: return null
        return try {
            val json = org.json.JSONObject(raw)
            json.optString(key(parentId, name), "").takeIf { it.isNotBlank() }
        } catch (_: Throwable) {
            null
        }
    }

    fun put(prefs: SharedPreferences, parentId: String, name: String, folderId: String) {
        val json = try {
            val raw = prefs.getString(PREFS_KEY, null)
            if (raw.isNullOrBlank()) org.json.JSONObject() else org.json.JSONObject(raw)
        } catch (_: Throwable) {
            org.json.JSONObject()
        }
        json.put(key(parentId, name), folderId)
        prefs.edit().putString(PREFS_KEY, json.toString()).apply()
    }

    fun clear(prefs: SharedPreferences) {
        prefs.edit().remove(PREFS_KEY).apply()
    }
}
