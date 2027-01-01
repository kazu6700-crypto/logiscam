package com.brinworks.logiscam.core

import android.content.SharedPreferences

/**
 * v0.9.0: 구글 로그인·드라이브 연동 설정 상수입니다.
 *
 * - [OAUTH_CLIENT_ID]는 Google Cloud Console에 Android OAuth 클라이언트를 등록한 뒤 그 값으로 바꿉니다.
 *   지금은 비어 있어서(= 미등록) 앱은 가짜 로그인을 하지 않고 "설정이 필요합니다" 안내만 보여 줍니다.
 * - 비밀 키(OAuth 시크릿)는 Android 설치형 앱에서 쓰지 않으며, 이 코드 어디에도 저장하지 않습니다.
 *   토큰은 실행 중에만 기기 비공개 SharedPreferences에 보관하고 로그·문서에 남기지 않습니다.
 * - 접근 범위는 [SCOPE_DRIVE_FILE] 하나뿐입니다(드라이브 전체 접근 금지).
 */
object DriveConfig {

    /**
     * Google Cloud Console > Android OAuth 클라이언트 ID (v0.9.1 등록 완료).
     * 프로젝트 BRINWORKS LIN CAM / 클라이언트 LIN CAM Android Debug / 패키지 com.brinworks.logiscam.
     * Android 클라이언트 ID는 공개 식별자이며 시크릿이 없습니다. 값을 비우면 미등록 상태(설정 안내만 표시)로 돌아갑니다.
     */
    const val OAUTH_CLIENT_ID = "1078212389439-fe72mt4kb9384boh3bmgbr9j8qpge5b5.apps.googleusercontent.com"

    /** 접근 범위 최소화: 이 앱이 만들거나 연 파일만 다루는 drive.file 범위만 요청합니다. */
    const val SCOPE_DRIVE_FILE = "https://www.googleapis.com/auth/drive.file"

    val SCOPES: List<String> = listOf(SCOPE_DRIVE_FILE)

    /**
     * 커스텀 리다이렉트 주소: com.brinworks.logiscam:/oauth2redirect (AndroidManifest 의 OAuthRedirectActivity 와 짝).
     * v0.9.2: 구글 Android OAuth 클라이언트의 맞춤 URI 스킴 형식(package:/path)입니다. host 가 아니라 **path**(`/oauth2redirect`)이며
     * AndroidManifest 의 `<data>` 도 같은 scheme 과 path 로 받아야 승인 뒤 브라우저에서 앱으로 돌아옵니다.
     */
    const val REDIRECT_SCHEME = "com.brinworks.logiscam"
    const val REDIRECT_PATH = "/oauth2redirect"
    const val REDIRECT_URI = "$REDIRECT_SCHEME:$REDIRECT_PATH"

    const val AUTH_ENDPOINT = "https://accounts.google.com/o/oauth2/v2/auth"
    const val TOKEN_ENDPOINT = "https://oauth2.googleapis.com/token"
    const val DRIVE_API_BASE = "https://www.googleapis.com/drive/v3"
    const val DRIVE_UPLOAD_BASE = "https://www.googleapis.com/upload/drive/v3"

    /** SharedPreferences 이름 — 앱의 다른 설정(FieldSettings 등)과 같은 파일을 씁니다. */
    const val PREFS_NAME = "logiscam"

    /** 인트로를 이미 봤는지(로그인 또는 건너뛰기 완료) 기록하는 키. */
    const val KEY_INTRO_SEEN = "intro_seen"

    /** OAuth 클라이언트 ID가 등록되었는지. 비어 있으면 로그인·업로드를 시작하지 않습니다. */
    fun isConfigured(clientId: String = OAUTH_CLIENT_ID): Boolean = clientId.isNotBlank()

    /** 사용자에게 보여 줄 짧은 클라이언트 ID 마스킹(로그·문서용 — 전체 값을 남기지 않습니다). */
    fun maskedClientId(clientId: String = OAUTH_CLIENT_ID): String {
        if (clientId.isBlank()) return "(미등록)"
        val tail = clientId.takeLast(10)
        return "…$tail"
    }
}

/**
 * v0.9.0: 구글 로그인 연결 상태입니다.
 * 토큰은 기기 비공개 SharedPreferences에만 보관하고 화면·로그에 찍지 않습니다.
 */
data class DriveConnection(
    val accountEmail: String,
    val accessToken: String,
    val refreshToken: String?,
    val expiresAtMs: Long
) {
    /** 만료 60초 전부터는 만료로 봅니다(토큰 갱신 뒤 사용). */
    fun isExpired(nowMs: Long): Boolean = nowMs >= expiresAtMs - 60_000L
}

/** v0.9.0: [DriveConnection]을 SharedPreferences("logiscam")에 읽고 쓰는 도우미입니다. */
object DriveConnectionStore {

    const val KEY_EMAIL = "drive_account_email"
    const val KEY_ACCESS_TOKEN = "drive_access_token"
    const val KEY_REFRESH_TOKEN = "drive_refresh_token"
    const val KEY_EXPIRES_AT = "drive_expires_at"

    fun load(prefs: SharedPreferences): DriveConnection? {
        val email = prefs.getString(KEY_EMAIL, null)?.takeIf { it.isNotBlank() } ?: return null
        val access = prefs.getString(KEY_ACCESS_TOKEN, null)?.takeIf { it.isNotBlank() } ?: return null
        val refresh = prefs.getString(KEY_REFRESH_TOKEN, null)?.takeIf { it.isNotBlank() }
        val expiresAt = prefs.getLong(KEY_EXPIRES_AT, 0L)
        return DriveConnection(email, access, refresh, expiresAt)
    }

    fun save(prefs: SharedPreferences, connection: DriveConnection) {
        prefs.edit()
            .putString(KEY_EMAIL, connection.accountEmail)
            .putString(KEY_ACCESS_TOKEN, connection.accessToken)
            .putString(KEY_REFRESH_TOKEN, connection.refreshToken)
            .putLong(KEY_EXPIRES_AT, connection.expiresAtMs)
            .apply()
    }

    /** 연결 해제: 계정·토큰만 지웁니다(폴더 설정과 대기열은 남겨 두어 다시 연결하면 이어서 올립니다). */
    fun clear(prefs: SharedPreferences) {
        prefs.edit()
            .remove(KEY_EMAIL)
            .remove(KEY_ACCESS_TOKEN)
            .remove(KEY_REFRESH_TOKEN)
            .remove(KEY_EXPIRES_AT)
            .apply()
    }
}

/** v0.9.0: 로그인 진행 중 잠시 보관하는 PKCE verifier·state(성공/취소하면 지웁니다). */
object DriveOAuthPendingStore {

    const val KEY_STATE = "drive_oauth_state"
    const val KEY_VERIFIER = "drive_oauth_verifier"
    const val KEY_STARTED_AT = "drive_oauth_started_at"

    fun save(prefs: SharedPreferences, state: String, verifier: String, startedAtMs: Long) {
        prefs.edit()
            .putString(KEY_STATE, state)
            .putString(KEY_VERIFIER, verifier)
            .putLong(KEY_STARTED_AT, startedAtMs)
            .apply()
    }

    fun state(prefs: SharedPreferences): String? = prefs.getString(KEY_STATE, null)

    fun verifier(prefs: SharedPreferences): String? = prefs.getString(KEY_VERIFIER, null)

    fun clear(prefs: SharedPreferences) {
        prefs.edit().remove(KEY_STATE).remove(KEY_VERIFIER).remove(KEY_STARTED_AT).apply()
    }
}
