package com.brinworks.logiscam

import androidx.appcompat.app.AlertDialog
import android.content.Context
import android.content.DialogInterface
import android.content.SharedPreferences
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.net.Uri
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.view.ContextThemeWrapper
import androidx.appcompat.widget.SwitchCompat
import androidx.test.core.app.ApplicationProvider
import com.brinworks.logiscam.core.AppLanguage
import com.brinworks.logiscam.core.DriveConfig
import com.brinworks.logiscam.core.DriveConnection
import com.brinworks.logiscam.core.DriveConnectionStore
import com.brinworks.logiscam.core.DriveFolder
import com.brinworks.logiscam.core.DriveFolderPolicy
import com.brinworks.logiscam.core.DriveOAuthPendingStore
import com.brinworks.logiscam.core.DriveQueueItem
import com.brinworks.logiscam.core.DriveSettings
import com.brinworks.logiscam.core.DriveSettingsStore
import com.brinworks.logiscam.core.DriveSubfolderCache
import com.brinworks.logiscam.core.DriveSubfolderMode
import com.brinworks.logiscam.core.DriveSyncQueue
import com.brinworks.logiscam.ui.DriveSheetState
import com.brinworks.logiscam.ui.DriveSheetUi
import com.brinworks.logiscam.util.DriveApiException
import com.brinworks.logiscam.util.DriveClient
import com.brinworks.logiscam.util.DriveSyncCoordinator
import com.brinworks.logiscam.util.DriveSyncSkip
import com.brinworks.logiscam.util.DriveSyncWorker
import com.brinworks.logiscam.util.DriveTransport
import com.brinworks.logiscam.util.FormTransport
import com.brinworks.logiscam.util.GoogleAuthManager
import com.brinworks.logiscam.util.GoogleDriveRestClient
import com.brinworks.logiscam.util.GoogleSignInFlow
import com.brinworks.logiscam.util.HttpResult
import com.brinworks.logiscam.util.NetworkInfo
import com.brinworks.logiscam.util.Pkce
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

/**
 * v0.9.0 계약 테스트 — 출근온 스타일 인트로 + 구글 로그인·드라이브 특정 폴더 연동 로컬 구현.
 *
 * ① 인트로 최초/재실행 분기, 건너뛰기 저장(intro_seen), 인트로 다시 보기, 클라이언트 ID 미등록 안내(가짜 로그인 없음)
 * ② 폴더 정책(현장별·날짜별·단일 폴더·이름 안전 처리)과 설정 저장(Wi-Fi 전용·자동 백업 기본 켜짐)
 * ③ 오프라인 안전 업로드 큐(영속·중복 방지·실패 횟수/오류/백오프·성공 제거)
 * ④ 동기화 작업자(미등록·미연결·오프라인·Wi-Fi 제한 건너뛰기, 하위 폴더 생성/캐시, 업로드, 401 중단)
 * ⑤ Google OAuth PKCE·최소 범위(drive.file)·토큰 응답 파싱·리다이렉트 state 검증
 * ⑥ 드라이브 REST 클라이언트(about·files.list·create·multipart 업로드, Bearer 헤더)
 * ⑦ 드라이브 시트 UI 바인딩·상태 표시·콜백, 384dp 4개 언어, 미리보기 PNG 2장
 * ⑧ 4개 언어 키 일치(418키)·형식 지정자·한글 0건(새 키), 소스 계약(권한 7개 유지·외부 SDK 없음·비밀/토큰 하드코딩/로그 없음)
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ko-rKR-w384dp-h780dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class V090IntroDriveTest {

    private val prefsName = "logiscam"
    private val zone = ZoneId.of("Asia/Seoul")
    private val monday = ZonedDateTime.of(2027, 1, 4, 9, 5, 0, 0, zone).toInstant().toEpochMilli()
    private val previewDir = File("build/v091_preview")

    @Before
    fun resetPrefs() {
        appContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE).edit().clear().commit()
    }

    private fun appContext(): Context = ApplicationProvider.getApplicationContext()

    private fun prefs(): SharedPreferences = appContext().getSharedPreferences(prefsName, Context.MODE_PRIVATE)

    private fun themed(): Context = ContextThemeWrapper(appContext(), R.style.Theme_LogiScam_Dark)

    private fun localized(language: AppLanguage): Context {
        val base = themed()
        val locale = when (language) {
            AppLanguage.KOREAN -> Locale.KOREAN
            AppLanguage.ENGLISH -> Locale.ENGLISH
            AppLanguage.CHINESE -> Locale.SIMPLIFIED_CHINESE
            AppLanguage.MONGOLIAN -> Locale.forLanguageTag("mn-MN")
        }
        val config = Configuration(base.resources.configuration).apply { setLocale(locale) }
        return ContextThemeWrapper(base.createConfigurationContext(config), R.style.Theme_LogiScam_Dark)
    }

    private fun inflate(layout: Int, context: Context = themed()): View =
        LayoutInflater.from(context).inflate(layout, null)

    private fun px(ctx: Context, dp: Int): Int = (dp * ctx.resources.displayMetrics.density).toInt()

    private fun parseStrings(xml: String): LinkedHashMap<String, String> {
        val map = LinkedHashMap<String, String>()
        val regex = Regex("<string name=\"([^\"]+)\">(.*?)</string>", RegexOption.DOT_MATCHES_ALL)
        for (match in regex.findAll(xml)) map[match.groupValues[1]] = match.groupValues[2]
        return map
    }

    private fun savePng(name: String, bitmap: Bitmap) {
        previewDir.mkdirs()
        FileOutputStream(File(previewDir, name)).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun render(root: View): Bitmap {
        val bmp = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.rgb(30, 58, 110))
        root.draw(canvas)
        return bmp
    }

    private fun sampleConnection(email: String = "tester@example.com") = DriveConnection(
        accountEmail = email,
        accessToken = "test-access-token",
        refreshToken = "test-refresh-token",
        expiresAtMs = monday + 3_600_000L
    )

    // ---------------------------------------------------------------- 가짜 어댑터

    private class FakeNetwork(var connected: Boolean = true, var unmetered: Boolean = true) : NetworkInfo {
        override fun isConnected(): Boolean = connected
        override fun isUnmetered(): Boolean = unmetered
    }

    private class FakeDriveClient : DriveClient {
        val emailResult: String? = "tester@example.com"
        var folderSeq = 0
        val createdFolders = ArrayList<Triple<String, String, String>>()
        val uploads = ArrayList<Triple<String, String, ByteArray>>() // parentId, fileName, bytes
        var uploadError: Throwable? = null
        var uploadErrorAtCall: Int = -1
        var uploadCalls = 0
        var createFolderError: Throwable? = null

        override fun fetchAccountEmail(accessToken: String): String? = emailResult

        override fun listFolders(accessToken: String): List<DriveFolder> = emptyList()

        override fun createFolder(accessToken: String, name: String, parentId: String): String? {
            createFolderError?.let { throw it }
            createdFolders.add(Triple(accessToken, name, parentId))
            folderSeq += 1
            return "folder-$folderSeq"
        }

        override fun uploadFile(accessToken: String, parentId: String, fileName: String, mimeType: String, bytes: ByteArray): String? {
            uploadCalls += 1
            val error = uploadError
            if (error != null && (uploadErrorAtCall < 0 || uploadErrorAtCall == uploadCalls)) throw error
            uploads.add(Triple(parentId, fileName, bytes))
            return "file-${uploads.size}"
        }
    }

    private class RecordingFormTransport(
        var response: HttpResult = HttpResult(200, "{\"access_token\":\"at-1\",\"expires_in\":3600}")
    ) : FormTransport {
        val calls = ArrayList<Pair<String, Map<String, String>>>()
        override fun postForm(url: String, form: Map<String, String>, headers: Map<String, String>): HttpResult {
            calls.add(url to form)
            return response
        }
    }

    private class RecordingDriveTransport : DriveTransport {
        val gets = ArrayList<Pair<String, Map<String, String>>>()
        val jsons = ArrayList<Pair<String, String>>()
        val multiparts = ArrayList<List<Any>>()
        var getResponder: (String) -> HttpResult = { HttpResult(200, "{}") }
        var jsonResponder: (String, String) -> HttpResult = { _, _ -> HttpResult(200, "{\"id\":\"id-1\"}") }
        var multipartResponder: (String, String, ByteArray) -> HttpResult = { _, _, _ -> HttpResult(200, "{\"id\":\"up-1\"}") }

        override fun get(url: String, headers: Map<String, String>): HttpResult {
            gets.add(url to headers)
            return getResponder(url)
        }

        override fun postJson(url: String, headers: Map<String, String>, json: String): HttpResult {
            jsons.add(url to json)
            return jsonResponder(url, json)
        }

        override fun postMultipart(
            url: String,
            headers: Map<String, String>,
            boundary: String,
            metadataJson: String,
            contentMimeType: String,
            content: ByteArray
        ): HttpResult {
            multiparts.add(listOf(url, headers, boundary, metadataJson, contentMimeType, content))
            return multipartResponder(url, metadataJson, content)
        }
    }

    // ---------------------------------------------------------------- ① 설정 상수

    @Test
    fun driveConfig_clientIdRegisteredByDefault_andEmptyArgumentStaysUnconfigured() {
        // v0.9.1: Google Cloud Console에서 Android OAuth 클라이언트를 등록해 기본 클라이언트 ID가 채워졌습니다.
        assertTrue("기본 OAUTH_CLIENT_ID는 비어 있으면 안 됩니다", DriveConfig.OAUTH_CLIENT_ID.isNotBlank())
        assertTrue(DriveConfig.isConfigured())
        assertTrue(DriveConfig.OAUTH_CLIENT_ID.endsWith(".apps.googleusercontent.com"))
        assertFalse("Android 클라이언트 ID는 공개 식별자입니다(시크릿 없음)", DriveConfig.OAUTH_CLIENT_ID.contains("secret", ignoreCase = true))
        assertTrue(DriveConfig.maskedClientId().startsWith("…"))
        // 빈 값·공백을 인자로 넘기면 여전히 미등록으로 봅니다(가짜 로그인 금지 경로 유지).
        assertFalse("빈 클라이언트 ID는 미등록입니다", DriveConfig.isConfigured(""))
        assertFalse(DriveConfig.isConfigured("   "))
        assertEquals("(미등록)", DriveConfig.maskedClientId(""))
        assertTrue(DriveConfig.isConfigured("123.apps.googleusercontent.com"))
        assertEquals(listOf("https://www.googleapis.com/auth/drive.file"), DriveConfig.SCOPES)
        assertEquals("com.brinworks.logiscam:/oauth2redirect", DriveConfig.REDIRECT_URI)
        assertTrue(DriveConfig.maskedClientId("1234567890abcdef.apps.googleusercontent.com").startsWith("…"))
        assertEquals("intro_seen", DriveConfig.KEY_INTRO_SEEN)
    }

    // ---------------------------------------------------------------- ② 폴더 정책·설정

    @Test
    fun driveFolderPolicy_subfolderNames_forSiteDateSingle_andSanitizesNames() {
        assertEquals(listOf("도립리 창고"), DriveFolderPolicy.subfolderNames(DriveSubfolderMode.SITE, monday, zone, "도립리 / 창고"))
        assertEquals(listOf("20270104"), DriveFolderPolicy.subfolderNames(DriveSubfolderMode.SITE, monday, zone, "   "))
        assertEquals(listOf("20270104"), DriveFolderPolicy.subfolderNames(DriveSubfolderMode.SITE, monday, zone, null))
        assertEquals(listOf("20270104"), DriveFolderPolicy.subfolderNames(DriveSubfolderMode.DATE, monday, zone, "도립리 창고"))
        assertEquals(emptyList<String>(), DriveFolderPolicy.subfolderNames(DriveSubfolderMode.SINGLE, monday, zone, "도립리 창고"))

        // 이름 안전 처리: 경로 구분자·예약 문자는 공백으로, 빈 이름·점만 있는 이름은 거부
        assertEquals("a b c", DriveFolderPolicy.sanitizeFolderName("a/b:c"))
        assertEquals("도립리 창고", DriveFolderPolicy.sanitizeFolderName("  도립리   창고  "))
        assertNull(DriveFolderPolicy.sanitizeFolderName("   "))
        assertNull(DriveFolderPolicy.sanitizeFolderName("..."))
        assertNull(DriveFolderPolicy.sanitizeFolderName(".."))
        assertNull(DriveFolderPolicy.sanitizeFolderName(null))
        assertFalse(DriveFolderPolicy.sanitizeFolderName("../../etc")!!.contains(".."))
        assertTrue(DriveFolderPolicy.sanitizeFolderName("가".repeat(80))!!.length <= DriveFolderPolicy.MAX_FOLDER_NAME_LENGTH)

        // 날짜 폴더는 자정 경계에서도 zone 기준
        val lateNight = ZonedDateTime.of(2027, 1, 4, 23, 59, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals("20270104", DriveFolderPolicy.dateFolder(lateNight, zone))
        assertEquals("20270104", DriveFolderPolicy.dateFolder(lateNight, ZoneId.of("UTC")))

        // 표시 경로
        val root = DriveSettings()
        assertEquals("내 드라이브 / 도립리 창고", DriveFolderPolicy.displayPath("내 드라이브", root, monday, zone, "도립리 창고"))
        assertEquals("내 드라이브 / 20270104", DriveFolderPolicy.displayPath("내 드라이브", root.copy(subfolderMode = DriveSubfolderMode.DATE), monday, zone, "도립리 창고"))
        assertEquals("내 드라이브", DriveFolderPolicy.displayPath("내 드라이브", root.copy(subfolderMode = DriveSubfolderMode.SINGLE), monday, zone, "도립리 창고"))
        val picked = root.withFolder(DriveFolder("f-1", "업무 사진"))
        assertEquals("업무 사진 / 도립리 창고", DriveFolderPolicy.displayPath("내 드라이브", picked, monday, zone, "도립리 창고"))

        for (mode in DriveSubfolderMode.entries) assertEquals(mode, DriveSubfolderMode.fromValue(mode.prefsValue))
        assertEquals(DriveSubfolderMode.SITE, DriveSubfolderMode.fromValue(null))
        assertEquals(DriveSubfolderMode.SITE, DriveSubfolderMode.fromValue("unknown"))
    }

    @Test
    fun driveSettingsStore_defaults_matchBrief_andRoundTripInPrefs() {
        val d = DriveSettings()
        assertEquals("root", d.folderId)
        assertEquals("", d.folderName)
        assertEquals(DriveSubfolderMode.SITE, d.subfolderMode)
        assertTrue("Wi-Fi에서만 업로드 기본 켜짐", d.wifiOnly)
        assertTrue("자동 백업 기본 켜짐", d.autoBackup)
        assertEquals(d, DriveSettingsStore.load(prefs()))

        val custom = DriveSettings(
            folderId = "folder-9",
            folderName = "업무 사진",
            subfolderMode = DriveSubfolderMode.DATE,
            wifiOnly = false,
            autoBackup = false
        )
        DriveSettingsStore.save(prefs(), custom)
        assertEquals(custom, DriveSettingsStore.load(prefs()))
        assertEquals("folder-9", prefs().getString(DriveSettingsStore.KEY_FOLDER_ID, null))
        assertEquals("date", prefs().getString(DriveSettingsStore.KEY_SUBFOLDER_MODE, null))
        assertFalse(prefs().getBoolean(DriveSettingsStore.KEY_WIFI_ONLY, true))
        assertFalse(prefs().getBoolean(DriveSettingsStore.KEY_AUTO_BACKUP, true))
    }

    // ---------------------------------------------------------------- ③ 업로드 큐

    @Test
    fun driveSyncQueue_persistsAcrossReload_dedupesAndTracksFailures() {
        assertTrue(DriveSyncQueue.load(prefs()).isEmpty())
        val first = DriveSyncQueue.add(prefs(), "content://media/1", "도립리_001.jpg", "image/jpeg", 1200L, monday, "도립리 창고", id = "q1")
        assertNotNull(first)
        assertEquals("도립리 창고", first!!.siteName)
        // 같은 주소는 다시 넣지 않습니다
        assertNull(DriveSyncQueue.add(prefs(), "content://media/1", "도립리_001.jpg", "image/jpeg", 1200L, monday, "도립리 창고", id = "q1b"))
        val second = DriveSyncQueue.add(prefs(), "content://media/2", "도립리_002.jpg", "image/jpeg", 1300L, monday + 1000, "도립리 창고", id = "q2")
        assertNotNull(second)

        // 새로 읽어도 그대로(영속 JSON)
        val reloaded = DriveSyncQueue.load(prefs())
        assertEquals(2, reloaded.size)
        assertEquals("도립리_001.jpg", reloaded[0].fileName)
        assertEquals("content://media/2", reloaded[1].uri)
        assertEquals(0, reloaded[0].attempts)
        assertEquals(2, DriveSyncQueue.waitingCount(reloaded))
        assertEquals(0, DriveSyncQueue.failedCount(reloaded))

        // 실패 기록: 시도 횟수 +1, 오류 보존, 백오프만큼 다음 시도가 늦춰짐
        val now = monday + 5000
        DriveSyncQueue.recordFailure(prefs(), "q1", "HTTP 500: server_error", now)
        val failed = DriveSyncQueue.load(prefs()).first { it.id == "q1" }
        assertEquals(1, failed.attempts)
        assertEquals("HTTP 500: server_error", failed.lastError)
        assertEquals(now + DriveSyncQueue.BASE_BACKOFF_MS, failed.nextAttemptAtMs)
        assertTrue(failed.isFailed)
        assertFalse(failed.hasGivenUp)
        assertEquals(1, DriveSyncQueue.failedCount(DriveSyncQueue.load(prefs())))
        assertEquals(1, DriveSyncQueue.waitingCount(DriveSyncQueue.load(prefs())))

        // 지금은 실패 건을 건너뛰고 새 건만 준비됨, 시간이 지나면 실패 건도 다시 시도 대상
        assertEquals(listOf("q2"), DriveSyncQueue.readyItems(DriveSyncQueue.load(prefs()), now).map { it.id })
        assertEquals(setOf("q1", "q2"), DriveSyncQueue.readyItems(DriveSyncQueue.load(prefs()), now + DriveSyncQueue.BASE_BACKOFF_MS).map { it.id }.toSet())

        // 성공하면 대기열에서 제거
        DriveSyncQueue.remove(prefs(), "q2")
        assertEquals(listOf("q1"), DriveSyncQueue.load(prefs()).map { it.id })

        // 백오프 계산
        assertEquals(0L, DriveSyncQueue.backoffMs(0))
        assertEquals(60_000L, DriveSyncQueue.backoffMs(1))
        assertEquals(120_000L, DriveSyncQueue.backoffMs(2))
        assertEquals(240_000L, DriveSyncQueue.backoffMs(3))
        assertEquals(960_000L, DriveSyncQueue.backoffMs(5))
        assertEquals(DriveSyncQueue.MAX_BACKOFF_MS, DriveSyncQueue.backoffMs(10))

        // 최대 시도 횟수를 넘기면 포기 상태 — 아주 먼 미래에도 준비 대상이 아님
        var t = now
        repeat(DriveSyncQueue.MAX_ATTEMPTS - 1) {
            t += 1_000_000
            DriveSyncQueue.recordFailure(prefs(), "q1", "HTTP 500", t)
        }
        val gaveUp = DriveSyncQueue.load(prefs()).first { it.id == "q1" }
        assertEquals(DriveSyncQueue.MAX_ATTEMPTS, gaveUp.attempts)
        assertTrue(gaveUp.hasGivenUp)
        assertTrue(DriveSyncQueue.readyItems(DriveSyncQueue.load(prefs()), Long.MAX_VALUE / 2).isEmpty())

        // 깨진 JSON이 들어 있어도 크래시 없이 빈 목록
        prefs().edit().putString(DriveSyncQueue.PREFS_KEY, "{not json").commit()
        assertTrue(DriveSyncQueue.load(prefs()).isEmpty())
    }

    // ---------------------------------------------------------------- ④ 동기화 작업자

    @Test
    fun driveSyncWorker_skipsUnlessConfiguredConnectedOnline_andRespectsWifiOnly() {
        val client = FakeDriveClient()
        val network = FakeNetwork()
        val worker = DriveSyncWorker(client, network, { "image-bytes".toByteArray() }, zone) { monday }
        val settings = DriveSettings()
        val conn = sampleConnection()
        DriveSyncQueue.add(prefs(), "content://media/1", "a.jpg", "image/jpeg", 11L, monday, "도립리 창고", id = "q1")

        // 미등록
        var out = worker.sync(prefs(), settings, conn, configured = false)
        assertEquals(DriveSyncSkip.NOT_CONFIGURED, out.skipped)
        assertEquals(1, out.remaining)

        // 로그인 전
        out = worker.sync(prefs(), settings, null, configured = true)
        assertEquals(DriveSyncSkip.DISCONNECTED, out.skipped)

        // 오프라인
        network.connected = false
        out = worker.sync(prefs(), settings, conn, configured = true)
        assertEquals(DriveSyncSkip.OFFLINE, out.skipped)

        // 요금 드는 연결 + Wi-Fi에서만 업로드(기본 켜짐) → 건너뜀
        network.connected = true
        network.unmetered = false
        out = worker.sync(prefs(), settings, conn, configured = true)
        assertEquals(DriveSyncSkip.WIFI_ONLY, out.skipped)
        assertEquals(0, client.uploadCalls)
        assertEquals(1, DriveSyncQueue.load(prefs()).size)

        // Wi-Fi가 아니어도 설정을 끄면 올라감
        out = worker.sync(prefs(), settings.copy(wifiOnly = false), conn, configured = true)
        assertNull(out.skipped)
        assertEquals(1, out.uploaded)
        assertEquals(0, out.remaining)
        assertTrue(DriveSyncQueue.load(prefs()).isEmpty())

        // 하위 정리(현장별): 현장명 폴더를 만들고 그 안에 업로드
        assertEquals(1, client.createdFolders.size)
        val (_, folderName, parentId) = client.createdFolders[0]
        assertEquals("도립리 창고", folderName)
        assertEquals("root", parentId)
        assertEquals(1, client.uploads.size)
        assertEquals("folder-1", client.uploads[0].first)
        assertEquals("a.jpg", client.uploads[0].second)
        assertEquals("image-bytes", String(client.uploads[0].third))
    }

    @Test
    fun driveSyncWorker_dateSubfolderReusesCache_singleFolderSkipsCreate() {
        val client = FakeDriveClient()
        val network = FakeNetwork(unmetered = true)
        val worker = DriveSyncWorker(client, network, { "x".toByteArray() }, zone) { monday }

        // 날짜별: 같은 날짜 폴더를 두 번 만들지 않습니다(캐시)
        val dateSettings = DriveSettings(subfolderMode = DriveSubfolderMode.DATE)
        DriveSyncQueue.add(prefs(), "content://media/1", "a.jpg", "image/jpeg", 1L, monday, null, id = "a")
        DriveSyncQueue.add(prefs(), "content://media/2", "b.jpg", "image/jpeg", 1L, monday + 5_000, null, id = "b")
        var out = worker.sync(prefs(), dateSettings, sampleConnection(), configured = true)
        assertEquals(2, out.uploaded)
        assertEquals(1, client.createdFolders.size)
        assertEquals("20270104", client.createdFolders[0].second)
        assertEquals("folder-1", client.uploads[0].first)
        assertEquals("folder-1", client.uploads[1].first)
        assertEquals("folder-1", DriveSubfolderCache.get(prefs(), "root", "20270104"))

        // 단일 폴더: 고른 폴더에 바로 올리고 새 폴더를 만들지 않습니다
        val before = client.createdFolders.size
        val single = DriveSettings(folderId = "picked-1", folderName = "업무 사진", subfolderMode = DriveSubfolderMode.SINGLE)
        DriveSyncQueue.add(prefs(), "content://media/3", "c.jpg", "image/jpeg", 1L, monday, "도립리 창고", id = "c")
        out = worker.sync(prefs(), single, sampleConnection(), configured = true)
        assertEquals(1, out.uploaded)
        assertEquals(before, client.createdFolders.size)
        assertEquals("picked-1", client.uploads.last().first)
        assertTrue(DriveSyncQueue.load(prefs()).isEmpty())
    }

    @Test
    fun driveSyncWorker_keepsFailureWithCountAndMessage_andStopsOn401() {
        val client = FakeDriveClient()
        val network = FakeNetwork(unmetered = true)
        val worker = DriveSyncWorker(client, network, { "x".toByteArray() }, zone) { monday }
        val settings = DriveSettings(subfolderMode = DriveSubfolderMode.SINGLE, folderId = "root")
        DriveSyncQueue.add(prefs(), "content://media/1", "a.jpg", "image/jpeg", 1L, monday, null, id = "a")

        // 서버 오류: 오류 메시지·시도 횟수 보존
        client.uploadError = DriveApiException(500, "upload_500: backend")
        var out = worker.sync(prefs(), settings, sampleConnection(), configured = true)
        assertEquals(0, out.uploaded)
        assertEquals(1, out.failed)
        assertFalse(out.authExpired)
        val failed = DriveSyncQueue.load(prefs()).single()
        assertEquals(1, failed.attempts)
        assertTrue(failed.lastError!!.contains("HTTP 500"))
        assertEquals(1, out.remaining)

        // 파일을 읽지 못하면 read_failed 로 기록
        val unreadable = DriveSyncWorker(FakeDriveClient(), network, { null }, zone) { monday + 10_000_000 }
        out = unreadable.sync(prefs(), settings, sampleConnection(), configured = true)
        assertEquals(1, out.failed)
        assertEquals("read_failed", DriveSyncQueue.load(prefs()).single().lastError)
        assertEquals(2, DriveSyncQueue.load(prefs()).single().attempts)

        // 401: 로그인 만료로 표시하고 남은 항목은 시도하지 않습니다
        val prefs2 = appContext().getSharedPreferences("logiscam_v090_401", Context.MODE_PRIVATE).apply { edit().clear().commit() }
        DriveSyncQueue.add(prefs2, "content://media/1", "a.jpg", "image/jpeg", 1L, monday, null, id = "a")
        DriveSyncQueue.add(prefs2, "content://media/2", "b.jpg", "image/jpeg", 1L, monday, null, id = "b")
        val client401 = FakeDriveClient().apply { uploadError = DriveApiException(401, "upload_401: invalid credentials") }
        val worker401 = DriveSyncWorker(client401, network, { "x".toByteArray() }, zone) { monday }
        out = worker401.sync(prefs2, settings, sampleConnection(), configured = true)
        assertTrue(out.authExpired)
        assertEquals(1, client401.uploadCalls)
        assertEquals(1, out.failed)
        assertEquals(2, out.remaining)
        prefs2.edit().clear().commit()
    }

    // ---------------------------------------------------------------- ⑤ OAuth

    @Test
    fun googleAuth_pkceVector_buildsMinimalScopeUrl_andExchangesTokens() {
        // RFC 7636 예시 벡터
        assertEquals(
            "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM",
            Pkce.codeChallenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk")
        )
        val verifier = Pkce.codeVerifier()
        assertEquals(64, verifier.length)
        assertTrue(verifier.all { it.isLetterOrDigit() || it in "-._~" })
        assertTrue(Pkce.codeVerifier() != verifier)
        assertTrue(Pkce.state() != Pkce.state())
        assertFalse(Pkce.codeChallenge(verifier).contains("="))

        val transport = RecordingFormTransport(HttpResult(200, "{\"access_token\":\"at-1\",\"refresh_token\":\"rt-1\",\"expires_in\":3599,\"scope\":\"https://www.googleapis.com/auth/drive.file\"}"))
        val manager = GoogleAuthManager("test-client.apps.googleusercontent.com", transport) { monday }
        assertTrue(manager.isConfigured())

        val url = manager.buildAuthUrl("state-1", Pkce.codeChallenge(verifier))
        val uri = Uri.parse(url)
        assertEquals("https", uri.scheme)
        assertEquals("accounts.google.com", uri.host)
        assertEquals("test-client.apps.googleusercontent.com", uri.getQueryParameter("client_id"))
        assertEquals(DriveConfig.REDIRECT_URI, uri.getQueryParameter("redirect_uri"))
        assertEquals("code", uri.getQueryParameter("response_type"))
        assertEquals(DriveConfig.SCOPE_DRIVE_FILE, uri.getQueryParameter("scope"))
        assertEquals("S256", uri.getQueryParameter("code_challenge_method"))
        assertEquals(Pkce.codeChallenge(verifier), uri.getQueryParameter("code_challenge"))
        assertEquals("state-1", uri.getQueryParameter("state"))
        assertEquals("offline", uri.getQueryParameter("access_type"))
        // 범위는 drive.file 하나뿐
        assertFalse(url.contains("auth/drive.readonly"))
        assertFalse(url.contains("auth/drive "))
        assertFalse(url.contains("client_secret"))

        val tokens = manager.exchangeCode("auth-code", verifier)
        assertNotNull(tokens)
        assertEquals("at-1", tokens!!.accessToken)
        assertEquals("rt-1", tokens.refreshToken)
        assertEquals(3599L, tokens.expiresInSec)
        val form = transport.calls.single().second
        assertEquals("test-client.apps.googleusercontent.com", form["client_id"])
        assertEquals("auth-code", form["code"])
        assertEquals(verifier, form["code_verifier"])
        assertEquals("authorization_code", form["grant_type"])
        assertEquals(DriveConfig.REDIRECT_URI, form["redirect_uri"])
        assertFalse(form.containsKey("client_secret"))

        // refresh token 으로 새 access token
        transport.response = HttpResult(200, "{\"access_token\":\"at-2\",\"expires_in\":3600}")
        val refreshed = manager.refreshAccessToken("rt-1")
        assertEquals("at-2", refreshed!!.accessToken)
        val refreshForm = transport.calls.last().second
        assertEquals("refresh_token", refreshForm["grant_type"])
        assertEquals("rt-1", refreshForm["refresh_token"])

        // 실패 응답·깨진 JSON·토큰 없음 → null (예외 없음)
        transport.response = HttpResult(400, "{\"error\":\"invalid_grant\"}")
        assertNull(manager.exchangeCode("bad", verifier))
        transport.response = HttpResult(200, "not-json")
        assertNull(manager.parseTokenResponse("not-json"))
        assertNull(manager.parseTokenResponse("{\"expires_in\":3600}"))

        // 미등록 클라이언트는 어떤 요청도 보내지 않음
        val offTransport = RecordingFormTransport()
        val offManager = GoogleAuthManager("", offTransport)
        assertFalse(offManager.isConfigured())
        assertNull(offManager.exchangeCode("code", verifier))
        assertNull(offManager.refreshAccessToken("rt"))
        assertTrue(offTransport.calls.isEmpty())
    }

    @Test
    fun googleAuth_refreshIfNeeded_savesNewToken_andSignInFlowValidatesRedirect() {
        val transport = RecordingFormTransport(HttpResult(200, "{\"access_token\":\"fresh-token\",\"expires_in\":3600}"))
        val manager = GoogleAuthManager("cid.apps.googleusercontent.com", transport) { monday + 3_600_000L }
        val expired = sampleConnection().copy(expiresAtMs = monday) // 이미 만료
        DriveConnectionStore.save(prefs(), expired)
        val updated = manager.refreshIfNeeded(prefs(), expired)
        assertNotNull(updated)
        assertEquals("fresh-token", updated!!.accessToken)
        assertEquals("test-refresh-token", updated.refreshToken)
        assertEquals("fresh-token", DriveConnectionStore.load(prefs())!!.accessToken)
        assertEquals(monday + 3_600_000L + 3_600_000L, updated.expiresAtMs)

        // 만료가 아니면 요청하지 않고 그대로
        val calls = transport.calls.size
        val valid = sampleConnection().copy(expiresAtMs = monday + 10_000_000L)
        assertEquals(valid, manager.refreshIfNeeded(prefs(), valid))
        assertEquals(calls, transport.calls.size)

        // refresh token 이 없으면 갱신 불가 → null
        assertNull(manager.refreshIfNeeded(prefs(), expired.copy(refreshToken = null)))

        // 리다이렉트 검증
        val good = Uri.parse("com.brinworks.logiscam:/oauth2redirect?code=abc&state=s1")
        assertEquals("abc", GoogleSignInFlow.parseRedirect(good, "s1"))
        assertNull(GoogleSignInFlow.parseRedirect(good, "other"))
        assertNull(GoogleSignInFlow.parseRedirect(good, null))
        assertNull(GoogleSignInFlow.parseRedirect(Uri.parse("com.brinworks.logiscam:/oauth2redirect?error=access_denied&state=s1"), "s1"))
        assertNull(GoogleSignInFlow.parseRedirect(Uri.parse("com.brinworks.logiscam:/oauth2redirect?state=s1"), "s1"))
        assertNull(GoogleSignInFlow.parseRedirect(null, "s1"))

        // 승인 코드 → 토큰 → 이메일 → 연결 저장
        val flowTransport = RecordingFormTransport(HttpResult(200, "{\"access_token\":\"flow-at\",\"refresh_token\":\"flow-rt\",\"expires_in\":3600}"))
        val flowManager = GoogleAuthManager("cid.apps.googleusercontent.com", flowTransport) { monday }
        DriveOAuthPendingStore.save(prefs(), "s1", "verifier-1", monday)
        val saved = GoogleSignInFlow.completeSignIn(prefs(), "abc", "verifier-1", flowManager, FakeDriveClient()) { monday }
        assertNotNull(saved)
        assertEquals("tester@example.com", saved!!.accountEmail)
        assertEquals("flow-at", DriveConnectionStore.load(prefs())!!.accessToken)
        assertNull(DriveOAuthPendingStore.state(prefs()))

        // 이메일을 못 가져오면 저장하지 않음(가짜 성공 없음)
        prefs().edit().clear().commit()
        val noEmail = object : DriveClient {
            override fun fetchAccountEmail(accessToken: String): String? = null
            override fun listFolders(accessToken: String): List<DriveFolder> = emptyList()
            override fun createFolder(accessToken: String, name: String, parentId: String): String? = null
            override fun uploadFile(accessToken: String, parentId: String, fileName: String, mimeType: String, bytes: ByteArray): String? = null
        }
        assertNull(GoogleSignInFlow.completeSignIn(prefs(), "abc", "v", flowManager, noEmail) { monday })
        assertNull(DriveConnectionStore.load(prefs()))
    }

    // ---------------------------------------------------------------- ⑥ 드라이브 REST

    @Test
    fun driveRestClient_usesBearerAndMinimalEndpoints_withMultipartUpload() {
        val transport = RecordingDriveTransport()
        transport.getResponder = { url ->
            when {
                url.contains("/about") -> HttpResult(200, "{\"user\":{\"emailAddress\":\"tester@example.com\",\"displayName\":\"Tester\"}}")
                url.contains("/files?q=") -> HttpResult(200, "{\"files\":[{\"id\":\"f1\",\"name\":\"업무 사진\"},{\"id\":\"f2\",\"name\":\"현장\"}]}")
                else -> HttpResult(404, "{}")
            }
        }
        val client = GoogleDriveRestClient(transport) { "BOUNDARY123" }

        // about — 이메일 조회
        assertEquals("tester@example.com", client.fetchAccountEmail("tok"))
        val (aboutUrl, aboutHeaders) = transport.gets[0]
        assertTrue(aboutUrl.startsWith("https://www.googleapis.com/drive/v3/about?fields="))
        assertTrue(aboutUrl.contains("user(emailAddress,displayName)"))
        assertEquals("Bearer tok", aboutHeaders["Authorization"])

        // 폴더 목록
        val folders = client.listFolders("tok")
        assertEquals(listOf(DriveFolder("f1", "업무 사진"), DriveFolder("f2", "현장")), folders)
        val listUrl = transport.gets[1].first
        assertTrue(listUrl.contains("/drive/v3/files?q="))
        val decodedListUrl = Uri.decode(listUrl).replace("+", " ")
        assertTrue(decodedListUrl, decodedListUrl.contains("mimeType='application/vnd.google-apps.folder' and trashed=false"))
        assertTrue(decodedListUrl, decodedListUrl.contains("files(id,name)"))

        // 폴더 만들기
        val folderId = client.createFolder("tok", "새 폴더", "root")
        assertEquals("id-1", folderId)
        val (createUrl, createJson) = transport.jsons[0]
        assertTrue(createUrl.startsWith("https://www.googleapis.com/drive/v3/files?fields="))
        val createBody = org.json.JSONObject(createJson)
        assertEquals("새 폴더", createBody.getString("name"))
        assertEquals("application/vnd.google-apps.folder", createBody.getString("mimeType"))
        assertEquals("root", createBody.getJSONArray("parents").getString(0))

        // 업로드(multipart/related)
        val bytes = byteArrayOf(1, 2, 3, 4, 5)
        val fileId = client.uploadFile("tok", "f1", "도립리_001.jpg", "image/jpeg", bytes)
        assertEquals("up-1", fileId)
        val part = transport.multiparts[0]
        val uploadUrl = part[0] as String
        assertTrue(uploadUrl.startsWith("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart"))
        assertEquals("Bearer tok", (part[1] as Map<*, *>)["Authorization"])
        assertEquals("BOUNDARY123", part[2])
        val metadata = org.json.JSONObject(part[3] as String)
        assertEquals("도립리_001.jpg", metadata.getString("name"))
        assertEquals("f1", metadata.getJSONArray("parents").getString(0))
        assertEquals("image/jpeg", part[4])
        assertTrue(bytes.contentEquals(part[5] as ByteArray))

        // multipart 본문 구조
        val body = String(GoogleDriveRestClient.buildMultipartBody("B", "{\"name\":\"a.jpg\"}", "image/jpeg", bytes), Charsets.ISO_8859_1)
        assertTrue(body.startsWith("--B\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n{\"name\":\"a.jpg\"}\r\n--B\r\nContent-Type: image/jpeg\r\n\r\n"))
        assertTrue(body.endsWith("\r\n--B--\r\n"))

        // 오류 상태 코드는 401 등을 담은 예외로
        transport.multipartResponder = { _, _, _ -> HttpResult(401, "{\"error\":{\"message\":\"Invalid Credentials\"}}") }
        try {
            client.uploadFile("tok", "f1", "a.jpg", "image/jpeg", bytes)
            throw AssertionError("401 이면 예외가 나야 합니다")
        } catch (e: DriveApiException) {
            assertEquals(401, e.statusCode)
            assertTrue(e.message!!.contains("upload_401"))
        }
        transport.jsonResponder = { _, _ -> HttpResult(403, "{}") }
        try {
            client.createFolder("tok", "x", "root")
            throw AssertionError("403 이면 예외가 나야 합니다")
        } catch (e: DriveApiException) {
            assertEquals(403, e.statusCode)
        }
        // 해석 실패는 안전하게 빈 값
        assertNull(GoogleDriveRestClient.parseAboutEmail("not-json"))
        assertNull(GoogleDriveRestClient.parseAboutEmail("{\"user\":{}}"))
        assertTrue(GoogleDriveRestClient.parseFolderList("not-json").isEmpty())
        assertTrue(GoogleDriveRestClient.parseFolderList("{\"files\":[{\"name\":\"이름만\"}]}").isEmpty())
        assertNull(GoogleDriveRestClient.parseId("{}"))
    }

    // ---------------------------------------------------------------- ⑦ 드라이브 시트 UI

    @Test
    fun driveSheetUi_showsUnconfiguredNotice_andBindsChipsSwitchesFoldersAndButtons() {
        val ctx = localized(AppLanguage.KOREAN)
        val view = inflate(R.layout.sheet_drive, ctx)
        var state = DriveSheetState(
            configured = false,
            connected = false,
            accountEmail = null,
            settings = DriveSettings(),
            waitingCount = 2,
            failedCount = 1,
            folders = listOf(DriveFolder("f1", "업무 사진"), DriveFolder("f2", "현장"))
        )
        val settingCalls = ArrayList<DriveSettings>()
        val picked = ArrayList<DriveFolder>()
        var signIns = 0
        var disconnects = 0
        var newFolder = 0
        var refreshFolders = 0
        var syncNow = 0
        var closed = 0
        DriveSheetUi.bind(
            view = view,
            language = AppLanguage.KOREAN,
            stateProvider = { state },
            onSignIn = { signIns++ },
            onDisconnect = { disconnects++ },
            onPickFolder = { picked.add(it) },
            onRequestNewFolder = { newFolder++ },
            onRefreshFolders = { refreshFolders++ },
            onSettings = { state = state.copy(settings = it); settingCalls.add(it) },
            onSyncNow = { syncNow++ },
            onClose = { closed++ },
            nowMs = { monday }
        )

        // 미등록: 설정 안내가 보이고, 로그인 버튼은 숨김, 동기화 버튼은 비활성
        assertEquals(View.VISIBLE, view.findViewById<View>(R.id.driveConfigNoticeCard).visibility)
        assertTrue(view.findViewById<TextView>(R.id.tvDriveConfigNotice).text.toString().contains("클라이언트 ID 미등록"))
        assertEquals(View.GONE, view.findViewById<View>(R.id.btnDriveSignIn).visibility)
        assertEquals(View.GONE, view.findViewById<View>(R.id.btnDriveDisconnect).visibility)
        assertEquals(View.GONE, view.findViewById<View>(R.id.btnDriveNewFolder).visibility)
        assertEquals("미연결", view.findViewById<TextView>(R.id.tvDriveStatus).text.toString())
        assertEquals("대기 2건 · 실패 1건", view.findViewById<TextView>(R.id.tvDriveQueue).text.toString())
        assertFalse(view.findViewById<TextView>(R.id.btnDriveSyncNow).isEnabled)
        assertEquals("내 드라이브", view.findViewById<TextView>(R.id.tvDriveFolder).text.toString())
        assertEquals("내 드라이브 / 도립리 창고", view.findViewById<TextView>(R.id.tvDriveFolderPath).text.toString())
        assertTrue(view.findViewById<SwitchCompat>(R.id.swDriveWifi).isChecked)
        assertTrue(view.findViewById<SwitchCompat>(R.id.swDriveAuto).isChecked)

        // 폴더 목록: 내 드라이브 + 불러온 폴더 2개
        val container = view.findViewById<LinearLayout>(R.id.containerDriveFolders)
        assertEquals(3, container.childCount)
        assertEquals("내 드라이브", (container.getChildAt(0) as TextView).text.toString())
        assertEquals("업무 사진", (container.getChildAt(1) as TextView).text.toString())
        container.getChildAt(1).performClick()
        assertEquals(listOf(DriveFolder("f1", "업무 사진")), picked)

        // 하위 정리 칩: 날짜별 선택 → 설정 변경 1회, 같은 칩을 또 눌러도 콜백 없음
        view.findViewById<View>(R.id.btnDriveSubDate).performClick()
        assertEquals(DriveSubfolderMode.DATE, settingCalls.last().subfolderMode)
        val callsAfterChip = settingCalls.size
        view.findViewById<View>(R.id.btnDriveSubDate).performClick()
        assertEquals(callsAfterChip, settingCalls.size)
        view.findViewById<View>(R.id.btnDriveSubSingle).performClick()
        assertEquals(DriveSubfolderMode.SINGLE, settingCalls.last().subfolderMode)

        // 스위치: 행 아무 곳이나 누르면 한 번만 토글
        view.findViewById<View>(R.id.rowDriveWifi).performClick()
        assertFalse(settingCalls.last().wifiOnly)
        view.findViewById<View>(R.id.rowDriveAuto).performClick()
        assertFalse(settingCalls.last().autoBackup)

        // 나머지 버튼 콜백
        view.findViewById<View>(R.id.btnDriveClose).performClick()
        assertEquals(1, closed)

        // 연결된 상태 다시 그리기
        state = state.copy(
            configured = true,
            connected = true,
            accountEmail = "tester@example.com",
            lastError = "HTTP 500: server_error"
        )
        DriveSheetUi.render(view, state, AppLanguage.KOREAN, monday, { picked.add(it) })
        assertEquals(View.GONE, view.findViewById<View>(R.id.driveConfigNoticeCard).visibility)
        assertEquals("연결됨: tester@example.com", view.findViewById<TextView>(R.id.tvDriveStatus).text.toString())
        assertEquals(View.VISIBLE, view.findViewById<View>(R.id.btnDriveDisconnect).visibility)
        assertEquals(View.GONE, view.findViewById<View>(R.id.btnDriveSignIn).visibility)
        assertEquals(View.VISIBLE, view.findViewById<View>(R.id.btnDriveNewFolder).visibility)
        assertEquals(View.VISIBLE, view.findViewById<View>(R.id.tvDriveLastError).visibility)
        assertEquals("마지막 오류: HTTP 500: server_error", view.findViewById<TextView>(R.id.tvDriveLastError).text.toString())
        assertTrue(view.findViewById<TextView>(R.id.btnDriveSyncNow).isEnabled)
        view.findViewById<View>(R.id.btnDriveSyncNow).performClick()
        assertEquals(1, syncNow)
        view.findViewById<View>(R.id.btnDriveDisconnect).performClick()
        assertEquals(1, disconnects)
        view.findViewById<View>(R.id.btnDriveNewFolder).performClick()
        assertEquals(1, newFolder)
        view.findViewById<View>(R.id.btnDriveRefreshFolders).performClick()
        assertEquals(1, refreshFolders)

        // 동기화 중에는 버튼이 잠기고 문구가 바뀝니다
        state = state.copy(syncing = true)
        DriveSheetUi.render(view, state, AppLanguage.KOREAN, monday, null)
        assertEquals("동기화 중…", view.findViewById<TextView>(R.id.btnDriveSyncNow).text.toString())
        assertFalse(view.findViewById<TextView>(R.id.btnDriveSyncNow).isEnabled)
        assertEquals(1, signIns + disconnects) // 로그인 버튼은 숨김 상태에서 호출하지 않았음
    }

    @Test
    fun driveSheetLayout_fitsAt384dpInFourLanguages() {
        for (language in AppLanguage.entries) {
            val ctx = localized(language)
            val view = inflate(R.layout.sheet_drive, ctx)
            val state = DriveSheetState(
                configured = false,
                connected = false,
                accountEmail = null,
                settings = DriveSettings(),
                waitingCount = 1,
                failedCount = 0
            )
            DriveSheetUi.bind(view, language, { state }, {}, {}, {}, {}, {}, {}, {}, {}, { monday })
            val w = px(ctx, 384)
            view.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(px(ctx, 4000), View.MeasureSpec.AT_MOST)
            )
            view.layout(0, 0, w, view.measuredHeight)
            assertEquals("$language width", w, view.measuredWidth)
            assertTrue("$language height ${view.measuredHeight}", view.measuredHeight in px(ctx, 300)..px(ctx, 4000))
            // 주요 버튼·칩이 0 크기로 찌그러지지 않음
            for (id in listOf(R.id.btnDriveSubSite, R.id.btnDriveSubDate, R.id.btnDriveSubSingle, R.id.btnDriveSyncNow)) {
                val v = view.findViewById<View>(id)
                assertTrue("$language $id width", v.width > 0)
                assertTrue("$language $id height", v.height > 0)
            }
            // 칩 글자가 0으로 잘리지 않음(최소 폭 확보)
            val chip = view.findViewById<TextView>(R.id.btnDriveSubSite)
            assertTrue("$language chip width ${chip.width}", chip.width >= px(ctx, 60))
        }
    }

    // ---------------------------------------------------------------- ① 인트로 활동

    @Test
    fun introActivity_firstRunShowsIntro_andSkipSavesSeenThenGoesToCamera() {
        val controller = Robolectric.buildActivity(IntroActivity::class.java).setup()
        val activity = controller.get()
        shadowOf(Looper.getMainLooper()).idle()

        assertNotNull("첫 실행에는 인트로 버튼이 있어야 합니다", activity.findViewById<View>(R.id.btnIntroGoogle))
        assertEquals("v0.10.0", activity.findViewById<TextView>(R.id.tvIntroVersion).text.toString())
        assertEquals("린캠", activity.findViewById<TextView>(R.id.tvIntroAppName).text.toString())
        assertNull("첫 실행에는 저절로 카메라로 넘어가지 않습니다", shadowOf(activity).nextStartedActivity)
        assertFalse(prefs().getBoolean(DriveConfig.KEY_INTRO_SEEN, false))

        activity.findViewById<View>(R.id.btnIntroSkip).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(prefs().getBoolean(DriveConfig.KEY_INTRO_SEEN, false))
        val next = shadowOf(activity).nextStartedActivity
        assertNotNull("건너뛰면 카메라 화면으로 이동합니다", next)
        assertEquals(MainActivity::class.java.name, next.component?.className)
        assertTrue(activity.isFinishing)

        // 다음 실행부터는 인트로를 건너뛰고 곧바로 카메라로
        val second = Robolectric.buildActivity(IntroActivity::class.java).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        assertNull("인트로 레이아웃을 그리지 않습니다", second.findViewById<View>(R.id.btnIntroGoogle))
        val secondNext = shadowOf(second).nextStartedActivity
        assertNotNull(secondNext)
        assertEquals(MainActivity::class.java.name, secondNext.component?.className)
        assertTrue(second.isFinishing)
    }

    @Test
    fun introActivity_replayShowsIntroAndReturnsToCallerWithoutRestartingCamera() {
        prefs().edit().putBoolean(DriveConfig.KEY_INTRO_SEEN, true).commit()
        val intent = IntroActivity.replayIntent(appContext())
        val activity = Robolectric.buildActivity(IntroActivity::class.java, intent).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        assertNotNull("다시 보기에서는 인트로를 보여 줍니다", activity.findViewById<View>(R.id.btnIntroSkip))
        activity.findViewById<View>(R.id.btnIntroSkip).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        assertNull("다시 보기는 기존 카메라 화면으로 돌아갑니다(새로 열지 않음)", shadowOf(activity).nextStartedActivity)
        assertTrue(activity.isFinishing)
        assertTrue(prefs().getBoolean(DriveConfig.KEY_INTRO_SEEN, false))
    }

    @Test
    fun introActivity_googleWhenClientIdMissing_showsFriendlyNoticeAndNoFakeLogin() {
        // v0.9.1: 기본 클라이언트 ID가 등록됐으므로, 빈 ID(미등록)를 인자로 넘긴 상태를 재현해 안내 경로를 유지 검증합니다.
        IntroActivity.clientIdOverride = ""
        try {
            val activity = Robolectric.buildActivity(IntroActivity::class.java).setup().get()
            shadowOf(Looper.getMainLooper()).idle()
            activity.findViewById<View>(R.id.btnIntroGoogle).performClick()
            shadowOf(Looper.getMainLooper()).idle()

            assertNull("미등록 상태에서는 브라우저를 열지 않습니다", shadowOf(activity).nextStartedActivity)
            val dialog = ShadowDialog.getLatestDialog() as? AlertDialog
            assertNotNull("설정 안내 대화상자가 떠야 합니다", dialog)
            val title = dialog!!.findViewById<TextView>(androidx.appcompat.R.id.alertTitle)?.text?.toString().orEmpty()
            val message = dialog.findViewById<TextView>(android.R.id.message)?.text?.toString().orEmpty()
            assertTrue("제목: $title", title.contains("Google Cloud Console 설정이 필요합니다"))
            assertTrue("본문: $message", message.contains("클라이언트 ID 미등록"))
            // 아직 로그인되지 않았고 인트로도 끝나지 않았습니다(가짜 로그인 성공 없음)
            assertNull(DriveConnectionStore.load(prefs()))
            assertNull(DriveOAuthPendingStore.state(prefs()))
            assertFalse(prefs().getBoolean(DriveConfig.KEY_INTRO_SEEN, false))

            // '로그인 없이 촬영하기'를 누르면 인트로를 끝내고 카메라로
            dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick()
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue(prefs().getBoolean(DriveConfig.KEY_INTRO_SEEN, false))
            val next = shadowOf(activity).nextStartedActivity
            assertNotNull(next)
            assertEquals(MainActivity::class.java.name, next.component?.className)
        } finally {
            IntroActivity.clientIdOverride = null
        }
    }

    @Test
    fun introActivity_googleWhenClientIdRegistered_startsPkceBrowserSignInWithoutFakeConnection() {
        // v0.9.1: 클라이언트 ID 등록 후에는 Google 버튼이 표준 브라우저(PKCE, drive.file 범위)를 엽니다.
        val activity = Robolectric.buildActivity(IntroActivity::class.java).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        activity.findViewById<View>(R.id.btnIntroGoogle).performClick()
        shadowOf(Looper.getMainLooper()).idle()

        val started = shadowOf(activity).nextStartedActivity
        assertNotNull("등록 상태에서는 구글 로그인 브라우저를 엽니다", started)
        assertEquals(android.content.Intent.ACTION_VIEW, started.action)
        val url = started.dataString.orEmpty()
        assertTrue("인증 주소: $url", url.startsWith(DriveConfig.AUTH_ENDPOINT))
        assertTrue(url.contains("client_id=" + DriveConfig.OAUTH_CLIENT_ID))
        assertTrue(url.contains("code_challenge_method=S256"))
        assertTrue(url.contains("scope="))
        assertFalse("드라이브 전체 범위 금지", url.contains("auth/drive%2F") || url.contains("auth/drive&"))
        assertFalse("시크릿은 넣지 않습니다", url.contains("client_secret"))
        // 브라우저를 열었을 뿐 로그인 완료로 꾸미지 않습니다
        assertNull(DriveConnectionStore.load(prefs()))
        assertNotNull("PKCE state 가 저장돼야 합니다", DriveOAuthPendingStore.state(prefs()))
        assertFalse(prefs().getBoolean(DriveConfig.KEY_INTRO_SEEN, false))
    }

    // ---------------------------------------------------------------- 메인 연결

    @Test
    fun mainActivity_moreSheet_opensDriveSheet_andReplayIntroLaunchesIntro() {
        prefs().edit().putBoolean("coach_date_v1", true).commit()
        val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        shadowOf(Looper.getMainLooper()).idle()

        activity.findViewById<View>(R.id.btnMore).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val more = ShadowDialog.getLatestDialog()
        assertNotNull(more)
        assertNotNull("더보기에 구글 드라이브 연동 행이 있어야 합니다", more.findViewById<View>(R.id.rowMoreDrive))
        assertNotNull("더보기에 인트로 다시 보기 행이 있어야 합니다", more.findViewById<View>(R.id.rowMoreIntro))

        more.findViewById<View>(R.id.rowMoreDrive).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val sheet = ShadowDialog.getLatestDialog()
        assertNotNull("드라이브 연동 시트가 열려야 합니다", sheet)
        assertNotNull(sheet.findViewById<View>(R.id.driveSheetScroll))
        // v0.9.1: 클라이언트 ID가 등록되어 미등록 안내 카드는 숨김이고, 아직 로그인 전이라 상태는 '미연결'입니다.
        assertEquals(
            "등록 상태에서는 미등록 안내 카드가 숨겨져야 합니다",
            View.GONE,
            sheet.findViewById<View>(R.id.driveConfigNoticeCard).visibility
        )
        assertEquals("미연결", sheet.findViewById<TextView>(R.id.tvDriveStatus).text.toString())
        // 아직 로그인(연결) 전이므로 연결 정보는 비어 있습니다
        assertNull(DriveConnectionStore.load(prefs()))

        val moreAgain = Robolectric.buildActivity(MainActivity::class.java).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        moreAgain.findViewById<View>(R.id.btnMore).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val dialog = ShadowDialog.getLatestDialog()!!
        dialog.findViewById<View>(R.id.rowMoreIntro).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val next = shadowOf(moreAgain).nextStartedActivity
        assertNotNull(next)
        assertEquals(IntroActivity::class.java.name, next.component?.className)
        assertTrue(next.getBooleanExtra(IntroActivity.EXTRA_FORCE, false))
        assertTrue(next.getBooleanExtra(IntroActivity.EXTRA_RETURN_TO_CALLER, false))
    }

    @Test
    fun driveSyncCoordinator_enqueueRespectsAutoBackup_andSyncSkipsGracefullyWhenNotConnected() {
        val prefs = prefs()
        val item = DriveSyncCoordinator.enqueuePhoto(prefs, "content://media/9", "도립리_001.jpg", 100L, monday, "도립리 창고")
        assertNotNull(item)
        assertEquals("image/jpeg", item!!.mimeType)
        assertEquals("도립리 창고", item.siteName)
        // 같은 주소는 중복으로 넣지 않음
        assertNull(DriveSyncCoordinator.enqueuePhoto(prefs, "content://media/9", "도립리_001.jpg", 100L, monday, "도립리 창고"))
        val video = DriveSyncCoordinator.enqueueVideo(prefs, "content://media/10", "LINCAM_1.mp4", 500L, monday)
        assertNotNull(video)
        assertEquals("video/mp4", video!!.mimeType)

        // 자동 백업 끄면 새로 넣지 않음
        DriveSettingsStore.save(prefs, DriveSettingsStore.load(prefs).copy(autoBackup = false))
        assertNull(DriveSyncCoordinator.enqueuePhoto(prefs, "content://media/11", "b.jpg", 100L, monday, "도립리 창고"))
        assertEquals(2, DriveSyncQueue.load(prefs).size)

        // v0.9.1: 클라이언트 ID는 등록됐지만 아직 구글 로그인 전(연결 없음) → 동기화는 건너뛰기만 하고 큐를 건드리지 않음(네트워크 호출 없음)
        val outcome = DriveSyncCoordinator.sync(appContext(), manual = true)
        assertEquals(DriveSyncSkip.DISCONNECTED, outcome.skipped)
        assertEquals(2, outcome.remaining)
        assertEquals(2, DriveSyncQueue.load(prefs).size)
    }

    // ---------------------------------------------------------------- ⑧ 4개 언어 418키

    @Test
    fun fourLanguageStrings_haveSameKeysAndOrder_withV092KeysAt418() {
        val ko = parseStrings(File("src/main/res/values/strings.xml").readText())
        val en = parseStrings(File("src/main/res/values-en/strings.xml").readText())
        val zh = parseStrings(File("src/main/res/values-zh-rCN/strings.xml").readText())
        val mn = parseStrings(File("src/main/res/values-mn/strings.xml").readText())
        assertEquals(430, ko.size)
        assertEquals("en keys", ko.keys.toList(), en.keys.toList())
        assertEquals("zh keys", ko.keys.toList(), zh.keys.toList())
        assertEquals("mn keys", ko.keys.toList(), mn.keys.toList())

        val newKeys = listOf(
            "intro_badge", "intro_slogan", "intro_subtitle", "intro_google_start", "intro_skip",
            "intro_version", "intro_config_needed_title", "intro_config_needed_message",
            "intro_continue_without_login", "intro_hero_desc", "intro_sign_in_launch_failed",
            "intro_welcome_connected",
            "more_drive_sync", "more_intro_replay",
            "drive_sheet_title", "drive_sheet_caption", "drive_status_label", "drive_status_connected",
            "drive_status_disconnected", "drive_config_needed", "drive_config_needed_caption",
            "drive_sign_in", "drive_disconnect", "drive_folder_label", "drive_folder_root",
            "drive_folder_new", "drive_folder_refresh", "drive_folder_list_caption",
            "drive_folder_new_title", "drive_folder_new_hint", "drive_folder_new_caption",
            "drive_folder_new_ok", "drive_folder_new_cancel", "drive_folder_new_invalid",
            "drive_folder_created", "drive_folder_create_failed", "drive_folder_selected",
            "drive_subfolder_label", "drive_subfolder_site", "drive_subfolder_date",
            "drive_subfolder_single", "drive_subfolder_caption", "drive_wifi_only",
            "drive_auto_backup", "drive_queue_label", "drive_queue_counts", "drive_sync_now",
            "drive_sync_running", "drive_sync_done", "drive_sync_skipped_disconnected",
            "drive_sync_skipped_offline", "drive_sync_skipped_wifi", "drive_sync_auth_expired",
            "drive_last_error", "drive_disconnected_snack", "drive_connected_snack",
            "drive_sign_in_cancelled", "drive_scope_note", "drive_queue_caption",
            "drive_dialog_ok", "drive_dialog_cancel"
        )
        assertEquals(61, newKeys.size)
        val spec = Regex("%(?:\\d+\\$)?[-#+ 0,(]*\\d*(?:\\.\\d+)?[a-zA-Z]")
        val hangul = Regex("[\\uAC00-\\uD7A3]")
        for (key in newKeys) assertTrue("missing new key $key", ko.containsKey(key))
        for (key in ko.keys) {
            for (map in listOf(en, zh, mn)) {
                assertTrue("'$key' blank", map.getValue(key).isNotBlank())
                assertEquals(
                    "format specifiers of '$key'",
                    spec.findAll(ko.getValue(key)).map { it.value }.toList(),
                    spec.findAll(map.getValue(key)).map { it.value }.toList()
                )
            }
        }
        for (key in newKeys) {
            assertFalse("mn '$key' has Hangul", hangul.containsMatchIn(mn.getValue(key)))
            assertFalse("zh '$key' has Hangul", hangul.containsMatchIn(zh.getValue(key)))
            assertFalse("en '$key' has Hangul", hangul.containsMatchIn(en.getValue(key)))
        }
        assertEquals("현장 기록 · 자동 백업", ko.getValue("intro_badge"))
        assertTrue(ko.getValue("intro_slogan").contains("\\n"))
        assertEquals("Google로 시작하기", ko.getValue("intro_google_start"))
        assertEquals("로그인 없이 바로 촬영하기", ko.getValue("intro_skip"))
        assertEquals("Google로 시작하기", ko.getValue("drive_sign_in"))
        assertEquals("구글 드라이브 연동", ko.getValue("more_drive_sync"))
        assertEquals("인트로 다시 보기", ko.getValue("more_intro_replay"))
        assertTrue(ko.getValue("drive_config_needed").contains("클라이언트 ID 미등록"))
        assertEquals("미연결", ko.getValue("drive_status_disconnected"))

        // 한국어 새 문장은 '~습니다/~입니다' 체
        for (key in listOf("intro_subtitle", "intro_config_needed_message", "drive_sheet_caption", "drive_disconnected_snack", "drive_folder_new_invalid")) {
            assertTrue("$key: ${ko.getValue(key)}", ko.getValue(key).endsWith("."))
        }
        // 인트로·시트 문구를 4개 언어로 실제 읽어 봅니다(리소스 컴파일 확인)
        for (language in AppLanguage.entries) {
            val ctx = localized(language)
            assertTrue(ctx.getString(R.string.intro_skip).isNotBlank())
            assertTrue(ctx.getString(R.string.drive_sheet_title).isNotBlank())
            assertEquals("v0.9.1", ctx.getString(R.string.intro_version, "0.9.1"))
        }
    }

    // ---------------------------------------------------------------- 미리보기 PNG

    @Test
    fun previewPngs_introKo_andDriveSheetKo() {
        previewDir.mkdirs()
        val ko = localized(AppLanguage.KOREAN)
        val w = px(ko, 384)

        // 1) 인트로 전체 화면 384dp
        val intro = inflate(R.layout.activity_intro, ko)
        intro.findViewById<TextView>(R.id.tvIntroVersion).text = "v0.9.1"
        intro.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(px(ko, 780), View.MeasureSpec.EXACTLY)
        )
        intro.layout(0, 0, w, px(ko, 780))
        val introBitmap = render(intro)
        savePng("v091_01_intro_ko.png", introBitmap)
        // 배경이 딥 블루(#1E3A6E ~ #25477F)이고, 버튼이 흰색인지 픽셀로 확인
        val bg = introBitmap.getPixel(w / 2, px(ko, 4))
        assertTrue("배경은 파란 계열이어야 합니다", Color.blue(bg) > Color.red(bg) + 30)
        val google = intro.findViewById<View>(R.id.btnIntroGoogle)
        val gx = google.right - px(ko, 10)
        val gy = google.top + google.height / 2
        val gp = introBitmap.getPixel(gx, gy)
        assertTrue("Google 버튼은 흰색이어야 합니다: ${Integer.toHexString(gp)}", Color.red(gp) > 200 && Color.green(gp) > 200 && Color.blue(gp) > 200)
        val hero = intro.findViewById<View>(R.id.ivIntroHero)
        val heroPix = introBitmap.getPixel(hero.left + hero.width / 2, hero.top + hero.height / 2)
        assertFalse("일러스트가 그려져야 합니다(단색 아님)", heroPix == Color.rgb(30, 58, 110))

        // 2) 구글 드라이브 연동 시트(연결된 예시 상태 — 이메일·폴더는 가짜 샘플)
        val sheet = inflate(R.layout.sheet_drive, ko)
        val state = DriveSheetState(
            configured = true,
            connected = true,
            accountEmail = "demo@gmail.com",
            settings = DriveSettings(folderId = "f1", folderName = "업무 사진"),
            waitingCount = 2,
            failedCount = 0,
            folders = listOf(DriveFolder("f1", "업무 사진"), DriveFolder("f2", "현장 기록"), DriveFolder("f3", "입고 검수"))
        )
        DriveSheetUi.bind(sheet, AppLanguage.KOREAN, { state }, {}, {}, {}, {}, {}, {}, {}, {}, { monday })
        sheet.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(px(ko, 1400), View.MeasureSpec.AT_MOST)
        )
        sheet.layout(0, 0, w, sheet.measuredHeight)
        savePng("v091_02_drive_sheet_ko.png", render(sheet))

        for (name in listOf("v091_01_intro_ko.png", "v091_02_drive_sheet_ko.png")) {
            val f = File(previewDir, name)
            assertTrue("preview missing: ${f.absolutePath}", f.isFile && f.length() > 500)
        }
        assertTrue("인트로 일러스트 drawable 이 있어야 합니다", ko.resources.getIdentifier("intro_hero", "drawable", appContext().packageName) != 0)
        // v0.9.1: 새 인트로 일러스트(차니·라니 남매, 안전모·안전조끼 제거, 캐주얼 맨투맨) — 720×720 JPEG, 이전(59,002 B)과 비슷한 크기 유지
        val heroFile = File("src/main/res/drawable-nodpi/intro_hero.jpg")
        assertTrue("intro_hero.jpg 가 있어야 합니다", heroFile.isFile)
        assertTrue("JPEG 크기: ${heroFile.length()}", heroFile.length() in 20_000..85_000)
        val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeFile(heroFile.absolutePath, opts)
        assertEquals("일러스트 너비", 720, opts.outWidth)
        assertEquals("일러스트 높이", 720, opts.outHeight)
        assertEquals("JPEG 형식", "image/jpeg", opts.outMimeType)
    }

    // ---------------------------------------------------------------- 소스 계약

    @Test
    fun sourceContract_v090Wiring_noNewPermissionsOrSdks_andNoHardcodedSecretsOrTokenLogs() {
        val javaRoot = File("src/main/java/com/brinworks/logiscam")
        val main = File(javaRoot, "MainActivity.kt").readText()
        val intro = File(javaRoot, "IntroActivity.kt").readText()
        val redirect = File(javaRoot, "OAuthRedirectActivity.kt").readText()
        val gradle = File("build.gradle.kts").readText()
        val manifest = File("src/main/AndroidManifest.xml").readText()
        val driveConfig = File(javaRoot, "core/DriveConfig.kt").readText()

        // 인트로가 런처, 카메라는 내부 화면
        assertTrue(manifest.contains("android:name=\".IntroActivity\""))
        assertTrue(
            "인트로가 런처(MAIN/LAUNCHER)여야 합니다",
            Regex("android:name=\\\"\\.IntroActivity\\\"[\\s\\S]*?android.intent.action.MAIN[\\s\\S]*?android.intent.category.LAUNCHER")
                .containsMatchIn(manifest)
        )
        assertTrue(manifest.contains("com.brinworks.logiscam") && manifest.contains("oauth2redirect"))
        assertTrue("리다이렉트 활동 주소는 DriveConfig 상수와 짝입니다", redirect.contains("OAuthRedirectActivity"))
        assertTrue(intro.contains("DriveConfig.KEY_INTRO_SEEN"))
        assertTrue(intro.contains("DriveConfig.isConfigured(clientId)"))
        assertTrue(intro.contains("MaterialAlertDialogBuilder"))
        assertTrue(intro.contains("GoogleSignInFlow.start(this, clientId)"))
        assertTrue(intro.contains("LocaleHelper.wrap(newBase)"))

        // 메인 연결: 더보기 → 드라이브 시트 · 인트로 다시 보기 · 저장 직후 대기열 기록 · 자동 동기화
        assertTrue(main.contains("rowMoreDrive"))
        assertTrue(main.contains("rowMoreIntro"))
        assertTrue(main.contains("IntroActivity.replayIntent(this)"))
        assertTrue(main.contains("openDriveSheet()"))
        assertTrue(main.contains("DriveSheetUi.bind("))
        assertTrue(main.contains("DriveSyncCoordinator.enqueuePhoto("))
        assertTrue(main.contains("DriveSyncCoordinator.enqueueVideo("))
        assertTrue(main.contains("maybeAutoSyncDrive()"))
        assertTrue(main.contains("DriveSheetUi.render(view, stateProvider(), language"))
        val dateBlock = main.substringAfter("private fun handleDateCapture").substringBefore("// ------------------------------------------------------------------ v0.8.0 현장 카메라")
        val iSave = dateBlock.indexOf("PhotoStore.saveDateStamp(")
        val iEnqueue = dateBlock.indexOf("DriveSyncCoordinator.enqueuePhoto(")
        assertTrue("저장 성공 뒤에 대기열에 넣습니다", iSave in 0 until iEnqueue)

        // 권한 추가 없음 — 기존 7개 그대로
        val permissions = Regex("uses-permission[^>]*android:name=\"([^\"]+)\"").findAll(manifest)
            .map { it.groupValues[1] }.toSet()
        assertEquals(
            setOf(
                "android.permission.CAMERA",
                "android.permission.RECORD_AUDIO",
                "android.permission.WRITE_EXTERNAL_STORAGE",
                "android.permission.ACCESS_NETWORK_STATE",
                "android.permission.INTERNET",
                "android.permission.ACCESS_COARSE_LOCATION",
                "android.permission.ACCESS_FINE_LOCATION"
            ),
            permissions
        )
        // 외부 SDK 없음 — 오프라인 표준 HttpURLConnection 만 사용
        for (banned in listOf("play-services", "okhttp", "retrofit", "firebase", "billingclient", "mlkit", "appauth", "androidx.browser")) {
            assertFalse("$banned 를 추가하면 안 됩니다", gradle.contains(banned))
        }
        assertTrue(gradle.contains("applicationId = \"com.brinworks.logiscam\""))
        assertTrue(gradle.contains("versionCode = 30"))
        assertTrue(gradle.contains("versionName = \"0.10.0\""))
        assertTrue(gradle.contains("storeFile = rootProject.file(\"debug.keystore\")"))

        // v0.9.1: Android OAuth 클라이언트 ID 등록 완료 — 공개 식별자(*.apps.googleusercontent.com)만, 시크릿 없음
        assertTrue(driveConfig.contains("const val OAUTH_CLIENT_ID = \"" + DriveConfig.OAUTH_CLIENT_ID + "\""))
        assertTrue(DriveConfig.OAUTH_CLIENT_ID.endsWith(".apps.googleusercontent.com"))
        assertTrue(driveConfig.contains("https://www.googleapis.com/auth/drive.file"))
        assertFalse("드라이브 전체 접근 범위는 넣지 않습니다", driveConfig.contains("auth/drive\""))
        assertFalse(driveConfig.contains("auth/drive.readonly"))
        val newFiles = listOf(
            "core/DriveConfig.kt", "core/DriveFolderPolicy.kt", "core/DriveSyncQueue.kt",
            "util/GoogleAuthManager.kt", "util/GoogleDriveRestClient.kt", "util/DriveSyncWorker.kt",
            "ui/DriveSheetUi.kt", "IntroActivity.kt", "OAuthRedirectActivity.kt"
        )
        for (rel in newFiles) {
            val text = File(javaRoot, rel).readText()
            assertFalse("$rel 에 시크릿 하드코딩 금지", text.contains("client_secret =", ignoreCase = true))
            assertFalse("$rel 에 토큰 로그 금지", text.contains("Log.d") || text.contains("Log.i") || text.contains("Log.e") || text.contains("println("))
        }
        // 실제 요청 주소는 표준 구글 엔드포인트만
        val rest = File(javaRoot, "util/GoogleDriveRestClient.kt").readText()
        assertTrue(rest.contains("HttpURLConnection"))
        assertTrue(File(javaRoot, "util/GoogleAuthManager.kt").readText().contains("HttpURLConnection"))
        assertTrue(rest.contains("uploadType=multipart"))
        assertTrue(rest.contains("multipart/related"))
    }
}
