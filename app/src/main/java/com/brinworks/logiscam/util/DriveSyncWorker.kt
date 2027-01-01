package com.brinworks.logiscam.util

import android.content.Context
import android.content.SharedPreferences
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import com.brinworks.logiscam.core.DriveConfig
import com.brinworks.logiscam.core.DriveConnection
import com.brinworks.logiscam.core.DriveConnectionStore
import com.brinworks.logiscam.core.DriveFolderPolicy
import com.brinworks.logiscam.core.DriveQueueItem
import com.brinworks.logiscam.core.DriveSettings
import com.brinworks.logiscam.core.DriveSettingsStore
import com.brinworks.logiscam.core.DriveSubfolderCache
import com.brinworks.logiscam.core.DriveSyncQueue
import java.io.File
import java.time.ZoneId

/** v0.9.0: 지금 네트워크 상태(연결 여부·요금 없는 연결인지)를 알려 주는 어댑터입니다(테스트에서 가짜로 바꿔 끼웁니다). */
interface NetworkInfo {
    fun isConnected(): Boolean

    /** Wi-Fi 처럼 요금이 들지 않는 연결인지(NET_CAPABILITY_NOT_METERED). */
    fun isUnmetered(): Boolean
}

/** 안드로이드 ConnectivityManager 로 네트워크 상태를 읽습니다(권한 추가 없음 — ACCESS_NETWORK_STATE 는 이미 있음). */
class AndroidNetworkInfo(context: Context) : NetworkInfo {

    private val manager: ConnectivityManager? =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private fun capabilities(): NetworkCapabilities? {
        val cm = manager ?: return null
        val network = cm.activeNetwork ?: return null
        return cm.getNetworkCapabilities(network)
    }

    override fun isConnected(): Boolean {
        val caps = capabilities() ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    override fun isUnmetered(): Boolean {
        val caps = capabilities() ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }
}

/** 동기화를 시작하지 못한 이유입니다. */
enum class DriveSyncSkip {
    /** OAuth 클라이언트 ID 미등록 — 로그인 전 단계라 아무 것도 하지 않습니다. */
    NOT_CONFIGURED,
    /** Google 로그인 전(연결 없음) */
    DISCONNECTED,
    /** 인터넷 연결 없음 */
    OFFLINE,
    /** Wi-Fi에서만 업로드 설정인데 지금은 요금이 드는 연결(모바일 데이터 등) */
    WIFI_ONLY,
    /** 로그인이 만료되어 다시 로그인이 필요합니다. */
    AUTH_EXPIRED
}

/** 한 번의 동기화 결과입니다. [remaining]은 대기열에 남은 전체 건수입니다. */
data class DriveSyncOutcome(
    val uploaded: Int = 0,
    val failed: Int = 0,
    val remaining: Int = 0,
    val skipped: DriveSyncSkip? = null,
    val authExpired: Boolean = false
)

/**
 * v0.9.0: 오프라인 안전 업로드 큐([DriveSyncQueue])를 실제로 드라이브에 올리는 작업자입니다.
 *
 * 조건: 클라이언트 ID 등록 → 로그인 연결 → 인터넷 연결 → (설정이 켜져 있으면) Wi-Fi.
 * 이 중 하나라도 맞지 않으면 큐를 건드리지 않고 [DriveSyncOutcome.skipped]로 이유만 돌려줍니다.
 * 준비된 항목마다 하위 폴더를 확보(캐시)하고 업로드하며, 성공하면 큐에서 빼고 실패하면 오류·재시도 횟수를 남깁니다.
 */
class DriveSyncWorker(
    private val client: DriveClient,
    private val network: NetworkInfo,
    private val readBytes: (String) -> ByteArray?,
    private val zone: ZoneId = ZoneId.systemDefault(),
    private val nowMs: () -> Long = System::currentTimeMillis
) {

    fun sync(
        prefs: SharedPreferences,
        settings: DriveSettings,
        connection: DriveConnection?,
        configured: Boolean = DriveConfig.isConfigured()
    ): DriveSyncOutcome {
        val total = DriveSyncQueue.totalCount(DriveSyncQueue.load(prefs))
        if (!configured) return DriveSyncOutcome(remaining = total, skipped = DriveSyncSkip.NOT_CONFIGURED)
        if (connection == null) return DriveSyncOutcome(remaining = total, skipped = DriveSyncSkip.DISCONNECTED)
        if (!network.isConnected()) return DriveSyncOutcome(remaining = total, skipped = DriveSyncSkip.OFFLINE)
        if (settings.wifiOnly && !network.isUnmetered()) {
            return DriveSyncOutcome(remaining = total, skipped = DriveSyncSkip.WIFI_ONLY)
        }

        val now = nowMs()
        val ready = DriveSyncQueue.readyItems(DriveSyncQueue.load(prefs), now)
        var uploaded = 0
        var failed = 0
        var authExpired = false

        for (item in ready) {
            val bytes = try {
                readBytes(item.uri)
            } catch (_: Throwable) {
                null
            }
            if (bytes == null || bytes.isEmpty()) {
                DriveSyncQueue.recordFailure(prefs, item.id, "read_failed", now)
                failed++
                continue
            }
            try {
                val parentId = resolveParentFolder(prefs, settings, item, connection.accessToken)
                val fileId = client.uploadFile(connection.accessToken, parentId, item.fileName, item.mimeType, bytes)
                if (fileId.isNullOrBlank()) {
                    DriveSyncQueue.recordFailure(prefs, item.id, "upload_failed", now)
                    failed++
                } else {
                    DriveSyncQueue.remove(prefs, item.id)
                    uploaded++
                }
            } catch (e: DriveApiException) {
                DriveSyncQueue.recordFailure(prefs, item.id, "HTTP ${e.statusCode}: ${e.message}", now)
                failed++
                if (e.statusCode == 401) {
                    authExpired = true
                    break
                }
            } catch (e: Throwable) {
                DriveSyncQueue.recordFailure(prefs, item.id, e.message ?: "upload_failed", now)
                failed++
            }
        }

        return DriveSyncOutcome(
            uploaded = uploaded,
            failed = failed,
            remaining = DriveSyncQueue.totalCount(DriveSyncQueue.load(prefs)),
            skipped = null,
            authExpired = authExpired
        )
    }

    /** 고른 폴더 아래 하위 폴더(현장별/날짜별)를 확보하고 최종 부모 폴더 ID를 돌려줍니다. */
    private fun resolveParentFolder(
        prefs: SharedPreferences,
        settings: DriveSettings,
        item: DriveQueueItem,
        accessToken: String
    ): String {
        val names = DriveFolderPolicy.subfolderNames(settings.subfolderMode, item.createdAtMs, zone, item.siteName)
        var parent = settings.folderId
        for (name in names) {
            val cached = DriveSubfolderCache.get(prefs, parent, name)
            if (cached != null) {
                parent = cached
                continue
            }
            val created = client.createFolder(accessToken, name, parent) ?: return parent
            DriveSubfolderCache.put(prefs, parent, name, created)
            parent = created
        }
        return parent
    }
}

/** v0.9.0: 갤러리에 저장한 파일 주소(`content://…` 또는 파일 경로)에서 바이트를 읽습니다. */
object DriveFileReader {

    const val MAX_UPLOAD_BYTES: Long = 200L * 1024 * 1024

    fun readBytes(context: Context, uriString: String): ByteArray? {
        return try {
            val uri = Uri.parse(uriString)
            val stream = when (uri.scheme) {
                "content" -> context.contentResolver.openInputStream(uri)
                "file" -> File(uri.path ?: return null).inputStream()
                null -> File(uriString).inputStream()
                else -> null
            } ?: return null
            stream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buf = ByteArray(16 * 1024)
                var total = 0L
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    total += n
                    if (total > MAX_UPLOAD_BYTES) return null
                    out.write(buf, 0, n)
                }
                out.toByteArray()
            }
        } catch (_: Throwable) {
            null
        }
    }
}

/**
 * v0.9.0: 화면(메인·드라이브 시트)에서 부르는 진입점입니다.
 * 사진·동영상 저장 직후 대기열에 넣고, 로그인·네트워크 조건이 맞을 때만 조용히 동기화합니다.
 */
object DriveSyncCoordinator {

    /** 사진 저장 직후: 자동 백업이 켜져 있으면 업로드 대기열에 넣습니다(로그인 전이어도 기록은 남음). */
    fun enqueuePhoto(
        prefs: SharedPreferences,
        uri: String,
        fileName: String,
        sizeBytes: Long,
        createdAtMs: Long,
        siteName: String?
    ): DriveQueueItem? {
        if (!DriveSettingsStore.load(prefs).autoBackup) return null
        return DriveSyncQueue.add(prefs, uri, fileName, "image/jpeg", sizeBytes, createdAtMs, siteName)
    }

    /** 동영상 저장 직후: 사진과 같은 대기열에 넣습니다. */
    fun enqueueVideo(
        prefs: SharedPreferences,
        uri: String,
        fileName: String,
        sizeBytes: Long,
        createdAtMs: Long
    ): DriveQueueItem? {
        if (!DriveSettingsStore.load(prefs).autoBackup) return null
        return DriveSyncQueue.add(prefs, uri, fileName, "video/mp4", sizeBytes, createdAtMs, null)
    }

    /**
     * 지금 동기화를 한 번 돌립니다. [manual]이 false(자동)면 자동 백업 설정이 꺼졌을 때 아무 것도 하지 않습니다.
     * 네트워크 호출이 있으므로 작업 스레드에서 부르세요.
     */
    fun sync(context: Context, manual: Boolean): DriveSyncOutcome {
        val prefs = context.getSharedPreferences(DriveConfig.PREFS_NAME, Context.MODE_PRIVATE)
        val settings = DriveSettingsStore.load(prefs)
        if (!manual && !settings.autoBackup) {
            return DriveSyncOutcome(remaining = DriveSyncQueue.totalCount(DriveSyncQueue.load(prefs)))
        }
        if (!DriveConfig.isConfigured()) {
            return DriveSyncOutcome(
                remaining = DriveSyncQueue.totalCount(DriveSyncQueue.load(prefs)),
                skipped = DriveSyncSkip.NOT_CONFIGURED
            )
        }
        val stored = DriveConnectionStore.load(prefs) ?: return DriveSyncOutcome(
            remaining = DriveSyncQueue.totalCount(DriveSyncQueue.load(prefs)),
            skipped = DriveSyncSkip.DISCONNECTED
        )
        val auth = GoogleAuthManager()
        val connection = try {
            auth.refreshIfNeeded(prefs, stored)
        } catch (_: Throwable) {
            null
        }
        if (connection == null) {
            return DriveSyncOutcome(
                remaining = DriveSyncQueue.totalCount(DriveSyncQueue.load(prefs)),
                skipped = DriveSyncSkip.AUTH_EXPIRED,
                authExpired = true
            )
        }
        val worker = DriveSyncWorker(
            client = GoogleDriveRestClient(),
            network = AndroidNetworkInfo(context),
            readBytes = { uri -> DriveFileReader.readBytes(context, uri) }
        )
        return worker.sync(prefs, settings, connection, configured = true)
    }
}
