package com.brinworks.logiscam.util

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import com.brinworks.logiscam.core.DriveConfig
import com.brinworks.logiscam.core.DriveConnection
import com.brinworks.logiscam.core.DriveConnectionStore
import com.brinworks.logiscam.core.DriveOAuthPendingStore
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/** HTTP 응답 한 개(상태 코드·본문 문자열·원본 바이트). */
data class HttpResult(val code: Int, val body: String, val bytes: ByteArray = ByteArray(0)) {
    val isSuccess: Boolean get() = code in 200..299
}

/** OAuth 토큰 교환처럼 `application/x-www-form-urlencoded` POST만 하는 전송 어댑터(테스트에서 가짜로 바꿔 끼웁니다). */
interface FormTransport {
    fun postForm(url: String, form: Map<String, String>, headers: Map<String, String> = emptyMap()): HttpResult
}

/** 표준 HttpURLConnection 으로 폼 POST를 보냅니다(외부 라이브러리 없음). */
class HttpUrlFormTransport(
    private val connectTimeoutMs: Int = 15_000,
    private val readTimeoutMs: Int = 15_000
) : FormTransport {
    override fun postForm(url: String, form: Map<String, String>, headers: Map<String, String>): HttpResult {
        val body = form.entries.joinToString("&") { (k, v) ->
            URLEncoder.encode(k, "UTF-8") + "=" + URLEncoder.encode(v, "UTF-8")
        }
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                doOutput = true
                setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
                setRequestProperty("Accept", "application/json")
                for ((k, v) in headers) setRequestProperty(k, v)
            }
            conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            HttpResult(code, text)
        } catch (e: Exception) {
            HttpResult(0, e.message ?: "network_error")
        } finally {
            conn?.disconnect()
        }
    }
}

/** v0.9.0: OAuth PKCE(코드 교환을 가로채지 못하게 하는 표준 방식) 계산 도우미입니다. */
object Pkce {

    private const val VERIFIER_ALPHABET =
        "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~"

    /** 64자 verifier(허용 문자 43~128자, 추측 불가능한 난수). */
    fun codeVerifier(random: SecureRandom = SecureRandom()): String {
        val sb = StringBuilder(64)
        repeat(64) { sb.append(VERIFIER_ALPHABET[random.nextInt(VERIFIER_ALPHABET.length)]) }
        return sb.toString()
    }

    /** `BASE64URL(SHA-256(verifier))` — 패딩 `=` 없이. */
    fun codeChallenge(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
    }

    /** 요청을 구분하는 난수 state(24바이트). */
    fun state(random: SecureRandom = SecureRandom()): String {
        val bytes = ByteArray(24)
        random.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }
}

/** 토큰 교환 응답입니다. [refreshToken]은 첫 동의 때만 내려오므로 다음에는 저장해 둔 값을 이어 씁니다. */
data class GoogleTokens(
    val accessToken: String,
    val refreshToken: String?,
    val expiresInSec: Long,
    val scope: String?
)

/**
 * v0.9.0: 구글 OAuth 로그인(설치형 Android 앱 표준 PKCE 흐름)을 다루는 어댑터입니다.
 *
 * - [DriveConfig.OAUTH_CLIENT_ID]가 비어 있으면(= 미등록) 아무 요청도 시작하지 않습니다.
 * - 비밀 키(client_secret)는 쓰지 않습니다. Android 앱은 클라이언트 ID + PKCE 로 토큰을 교환합니다.
 * - 이 클래스는 토큰을 로그·파일에 남기지 않고, 돌려주는 값([GoogleTokens])으로만 다룹니다.
 */
class GoogleAuthManager(
    private val clientId: String = DriveConfig.OAUTH_CLIENT_ID,
    private val transport: FormTransport = HttpUrlFormTransport(),
    private val clock: () -> Long = System::currentTimeMillis
) {

    fun isConfigured(): Boolean = DriveConfig.isConfigured(clientId)

    /** 브라우저로 보낼 구글 로그인 주소를 만듭니다(drive.file 범위 하나만 요청). */
    fun buildAuthUrl(
        state: String,
        codeChallenge: String,
        scope: String = DriveConfig.SCOPE_DRIVE_FILE,
        prompt: String = "consent"
    ): String {
        val params = linkedMapOf(
            "client_id" to clientId,
            "redirect_uri" to DriveConfig.REDIRECT_URI,
            "response_type" to "code",
            "scope" to scope,
            "code_challenge" to codeChallenge,
            "code_challenge_method" to "S256",
            "access_type" to "offline",
            "prompt" to prompt,
            "state" to state
        )
        val query = params.entries.joinToString("&") { (k, v) ->
            URLEncoder.encode(k, "UTF-8") + "=" + URLEncoder.encode(v, "UTF-8")
        }
        return DriveConfig.AUTH_ENDPOINT + "?" + query
    }

    /** 토큰 응답 JSON을 해석합니다(access_token 이 없으면 null). */
    fun parseTokenResponse(body: String): GoogleTokens? {
        return try {
            val o = JSONObject(body)
            val access = o.optString("access_token", "").takeIf { it.isNotBlank() } ?: return null
            GoogleTokens(
                accessToken = access,
                refreshToken = o.optString("refresh_token", "").takeIf { it.isNotBlank() },
                expiresInSec = o.optLong("expires_in", 3600L).coerceAtLeast(60L),
                scope = o.optString("scope", "").takeIf { it.isNotBlank() }
            )
        } catch (_: Throwable) {
            null
        }
    }

    /** 승인 코드를 토큰으로 바꿉니다. 클라이언트 미등록·실패면 null입니다(예외를 밖으로 던지지 않음). */
    fun exchangeCode(code: String, codeVerifier: String): GoogleTokens? {
        if (!isConfigured()) return null
        val result = transport.postForm(
            DriveConfig.TOKEN_ENDPOINT,
            linkedMapOf(
                "client_id" to clientId,
                "code" to code,
                "code_verifier" to codeVerifier,
                "grant_type" to "authorization_code",
                "redirect_uri" to DriveConfig.REDIRECT_URI
            )
        )
        if (!result.isSuccess) return null
        return parseTokenResponse(result.body)
    }

    /** 만료된 access token 을 refresh token 으로 새로 받습니다. */
    fun refreshAccessToken(refreshToken: String): GoogleTokens? {
        if (!isConfigured()) return null
        val result = transport.postForm(
            DriveConfig.TOKEN_ENDPOINT,
            linkedMapOf(
                "client_id" to clientId,
                "refresh_token" to refreshToken,
                "grant_type" to "refresh_token"
            )
        )
        if (!result.isSuccess) return null
        return parseTokenResponse(result.body)
    }

    /**
     * 저장된 연결이 만료 가까우면 refresh token 으로 갱신해 저장합니다.
     * 갱신할 수 없으면(토큰 없음·실패) null — 호출자는 "다시 로그인" 안내를 보여 줍니다.
     */
    fun refreshIfNeeded(prefs: SharedPreferences, connection: DriveConnection): DriveConnection? {
        if (!connection.isExpired(clock())) return connection
        val refresh = connection.refreshToken ?: return null
        val tokens = refreshAccessToken(refresh) ?: return null
        val updated = connection.copy(
            accessToken = tokens.accessToken,
            refreshToken = tokens.refreshToken ?: connection.refreshToken,
            expiresAtMs = clock() + tokens.expiresInSec * 1000L
        )
        DriveConnectionStore.save(prefs, updated)
        return updated
    }
}

/**
 * v0.9.0: 화면(인트로·드라이브 시트)에서 구글 로그인을 시작하고 리다이렉트를 마무리하는 어댑터입니다.
 * 외부 SDK 없이 표준 브라우저 Intent + PKCE + HttpURLConnection 만 씁니다.
 */
object GoogleSignInFlow {

    /** 브라우저로 구글 로그인 화면을 엽니다. 클라이언트 ID 미등록이면 false(아무 것도 하지 않음). */
    fun start(activity: Activity, clientId: String = DriveConfig.OAUTH_CLIENT_ID): Boolean {
        if (!DriveConfig.isConfigured(clientId)) return false
        val prefs = activity.getSharedPreferences(DriveConfig.PREFS_NAME, Context.MODE_PRIVATE)
        val verifier = Pkce.codeVerifier()
        val state = Pkce.state()
        DriveOAuthPendingStore.save(prefs, state, verifier, System.currentTimeMillis())
        val url = GoogleAuthManager(clientId).buildAuthUrl(state, Pkce.codeChallenge(verifier))
        return try {
            activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            true
        } catch (_: Throwable) {
            DriveOAuthPendingStore.clear(prefs)
            false
        }
    }

    /** 리다이렉트 주소에서 승인 코드를 꺼냅니다. state 가 저장된 값과 다르면 null(다른 요청 차단). */
    fun parseRedirect(uri: Uri?, expectedState: String?): String? {
        if (uri == null) return null
        val returnedState = uri.getQueryParameter("state")
        if (expectedState.isNullOrBlank() || returnedState != expectedState) return null
        val error = uri.getQueryParameter("error")
        if (!error.isNullOrBlank()) return null
        return uri.getQueryParameter("code")?.takeIf { it.isNotBlank() }
    }

    /**
     * 승인 코드 → 토큰 교환 → 계정 이메일 조회 → 연결 저장까지 마칩니다.
     * 하나라도 실패하면 null을 돌려주고 연결을 저장하지 않습니다(가짜 성공 없음).
     */
    fun completeSignIn(
        prefs: SharedPreferences,
        code: String,
        verifier: String,
        authManager: GoogleAuthManager = GoogleAuthManager(),
        driveClient: DriveClient = GoogleDriveRestClient(),
        clock: () -> Long = System::currentTimeMillis
    ): DriveConnection? {
        val tokens = authManager.exchangeCode(code, verifier) ?: return null
        val email = driveClient.fetchAccountEmail(tokens.accessToken) ?: return null
        val connection = DriveConnection(
            accountEmail = email,
            accessToken = tokens.accessToken,
            refreshToken = tokens.refreshToken,
            expiresAtMs = clock() + tokens.expiresInSec * 1000L
        )
        DriveConnectionStore.save(prefs, connection)
        DriveOAuthPendingStore.clear(prefs)
        return connection
    }
}
