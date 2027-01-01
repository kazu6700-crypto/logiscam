package com.brinworks.logiscam.core

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * v0.9.0: 구글 드라이브 업로드 대기열의 한 건입니다.
 *
 * - [uri] 방금 로컬(갤러리 MediaStore)에 저장한 파일의 주소 문자열
 * - [fileName] 드라이브에 올릴 파일 이름, [mimeType] 예: `image/jpeg`, `video/mp4`
 * - [attempts] 실패 횟수(0이면 아직 시도 안 함), [lastError] 마지막 오류 메시지
 * - [nextAttemptAtMs] 다음 재시도 가능 시각(실패할수록 점점 뒤로 밀림)
 */
data class DriveQueueItem(
    val id: String,
    val uri: String,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val createdAtMs: Long,
    val siteName: String? = null,
    val attempts: Int = 0,
    val lastError: String? = null,
    val nextAttemptAtMs: Long = 0L
) {
    /** 한 번이라도 실패한 건은 '실패'로 셉니다(성공하면 대기열에서 빠집니다). */
    val isFailed: Boolean get() = attempts > 0

    /** 최대 시도 횟수를 넘겨 더 이상 자동 재시도하지 않습니다. */
    val hasGivenUp: Boolean get() = attempts >= DriveSyncQueue.MAX_ATTEMPTS
}

/**
 * v0.9.0: 오프라인 안전 업로드 큐입니다(SharedPreferences `logiscam`의 [PREFS_KEY]에 JSON으로 영속 저장).
 *
 * - 로컬 저장이 끝난 직후 [enqueue]로 기록하므로, 그때 인터넷이 없거나 로그인 전이어도 목록이 남습니다.
 * - 업로드는 [readyItems]가 돌려준 준비된 건만 시도합니다(실패한 건은 [backoffMs]만큼 기다렸다가 다시).
 * - 성공하면 [remove], 실패하면 [recordFailure]로 시도 횟수·오류 메시지·다음 시도 시각을 보존합니다.
 */
object DriveSyncQueue {

    const val PREFS_KEY = "drive_queue_v1"
    const val MAX_ATTEMPTS = 5
    const val BASE_BACKOFF_MS = 60_000L
    const val MAX_BACKOFF_MS = 30 * 60_000L
    const val MAX_ERROR_LENGTH = 200
    const val MAX_ITEMS = 500

    fun load(prefs: SharedPreferences): List<DriveQueueItem> {
        val raw = prefs.getString(PREFS_KEY, null) ?: return emptyList()
        if (raw.isBlank()) return emptyList()
        return try {
            val array = JSONArray(raw)
            val out = ArrayList<DriveQueueItem>(array.length())
            for (i in 0 until array.length()) {
                val o = array.optJSONObject(i) ?: continue
                val id = o.optString("id", "").takeIf { it.isNotBlank() } ?: continue
                val uri = o.optString("uri", "").takeIf { it.isNotBlank() } ?: continue
                val fileName = o.optString("fileName", "").takeIf { it.isNotBlank() } ?: continue
                out.add(
                    DriveQueueItem(
                        id = id,
                        uri = uri,
                        fileName = fileName,
                        mimeType = o.optString("mimeType", "application/octet-stream"),
                        sizeBytes = o.optLong("sizeBytes", 0L),
                        createdAtMs = o.optLong("createdAtMs", 0L),
                        siteName = o.optString("siteName", "").takeIf { it.isNotBlank() },
                        attempts = o.optInt("attempts", 0).coerceAtLeast(0),
                        lastError = o.optString("lastError", "").takeIf { it.isNotBlank() },
                        nextAttemptAtMs = o.optLong("nextAttemptAtMs", 0L)
                    )
                )
            }
            out
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun save(prefs: SharedPreferences, items: List<DriveQueueItem>) {
        val array = JSONArray()
        for (item in items) {
            val o = JSONObject()
            o.put("id", item.id)
            o.put("uri", item.uri)
            o.put("fileName", item.fileName)
            o.put("mimeType", item.mimeType)
            o.put("sizeBytes", item.sizeBytes)
            o.put("createdAtMs", item.createdAtMs)
            o.put("siteName", item.siteName ?: "")
            o.put("attempts", item.attempts)
            o.put("lastError", item.lastError ?: "")
            o.put("nextAttemptAtMs", item.nextAttemptAtMs)
            array.put(o)
        }
        prefs.edit().putString(PREFS_KEY, array.toString()).apply()
    }

    /**
     * 대기열 끝에 한 건을 더합니다. 같은 [DriveQueueItem.uri]가 이미 있으면 다시 넣지 않습니다.
     * 너무 많이 쌓였으면([MAX_ITEMS]) 더 넣지 않고 false를 돌려줍니다.
     */
    fun enqueue(prefs: SharedPreferences, item: DriveQueueItem): Boolean {
        val items = load(prefs)
        if (items.any { it.uri == item.uri }) return false
        if (items.size >= MAX_ITEMS) return false
        save(prefs, items + item)
        return true
    }

    /** 저장 직후 부르는 도우미 — 새 id를 붙여 대기열에 넣고 넣은 항목을 돌려줍니다(중복·가득 참이면 null). */
    fun add(
        prefs: SharedPreferences,
        uri: String,
        fileName: String,
        mimeType: String,
        sizeBytes: Long,
        createdAtMs: Long,
        siteName: String?,
        id: String = UUID.randomUUID().toString()
    ): DriveQueueItem? {
        val item = DriveQueueItem(
            id = id,
            uri = uri,
            fileName = fileName,
            mimeType = mimeType,
            sizeBytes = sizeBytes.coerceAtLeast(0L),
            createdAtMs = createdAtMs,
            siteName = siteName?.trim()?.takeIf { it.isNotEmpty() }
        )
        return if (enqueue(prefs, item)) item else null
    }

    /** 업로드 성공: 대기열에서 뺍니다. */
    fun remove(prefs: SharedPreferences, id: String): List<DriveQueueItem> {
        val next = load(prefs).filterNot { it.id == id }
        save(prefs, next)
        return next
    }

    /** 업로드 실패: 시도 횟수 +1, 오류 메시지 보존, 다음 시도 시각을 뒤로 밀어 둡니다. */
    fun recordFailure(prefs: SharedPreferences, id: String, error: String, nowMs: Long): List<DriveQueueItem> {
        val current = load(prefs)
        val next = current.map { item ->
            if (item.id != id) item else {
                val attempts = (item.attempts + 1).coerceAtMost(99)
                item.copy(
                    attempts = attempts,
                    lastError = error.trim().take(MAX_ERROR_LENGTH).ifEmpty { "upload_failed" },
                    nextAttemptAtMs = nowMs + backoffMs(attempts)
                )
            }
        }
        save(prefs, next)
        return next
    }

    /** 실패 횟수에 따른 재시도 간격: 1분 → 2분 → 4분 → 8분 → 16분(최대 30분). */
    fun backoffMs(attempts: Int): Long {
        if (attempts <= 0) return 0L
        var delay = BASE_BACKOFF_MS
        repeat((attempts - 1).coerceAtMost(10)) {
            delay *= 2
            if (delay >= MAX_BACKOFF_MS) return MAX_BACKOFF_MS
        }
        return delay.coerceAtMost(MAX_BACKOFF_MS)
    }

    /** 아직 한 번도 시도하지 않은(대기 중) 건수. */
    fun waitingCount(items: List<DriveQueueItem>): Int = items.count { it.attempts == 0 }

    /** 한 번이라도 실패해 오류가 남아 있는 건수. */
    fun failedCount(items: List<DriveQueueItem>): Int = items.count { it.isFailed }

    fun totalCount(items: List<DriveQueueItem>): Int = items.size

    /** 지금 업로드를 시도해도 되는 건: 아직 포기하지 않았고, 첫 시도이거나 재시도 시각이 지났습니다. */
    fun isReady(item: DriveQueueItem, nowMs: Long): Boolean =
        !item.hasGivenUp && (item.attempts == 0 || item.nextAttemptAtMs <= nowMs)

    fun readyItems(items: List<DriveQueueItem>, nowMs: Long): List<DriveQueueItem> =
        items.filter { isReady(it, nowMs) }
}
