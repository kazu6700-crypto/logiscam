package com.brinworks.logiscam

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.brinworks.logiscam.core.DriveConfig
import com.brinworks.logiscam.core.DriveOAuthPendingStore
import com.brinworks.logiscam.util.GoogleAuthManager
import com.brinworks.logiscam.util.GoogleDriveRestClient
import com.brinworks.logiscam.util.GoogleSignInFlow
import com.brinworks.logiscam.util.LocaleHelper
import java.util.concurrent.Executors

/**
 * v0.9.0: 구글 로그인 리다이렉트(`com.brinworks.logiscam:/oauth2redirect?code=…&state=…`)를 받는 투명 화면입니다.
 *
 * - 저장된 state 와 다르면 승인 코드를 쓰지 않고 취소 안내만 띄웁니다.
 * - 승인 코드를 토큰으로 바꾸고 계정 이메일을 조회해 연결을 저장한 뒤 스스로 닫힙니다(성공/실패 안내만 Toast).
 * - 클라이언트 ID 미등록이면 아무 요청도 하지 않습니다.
 */
class OAuthRedirectActivity : AppCompatActivity() {

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences(DriveConfig.PREFS_NAME, Context.MODE_PRIVATE)
        val code = GoogleSignInFlow.parseRedirect(intent.data, DriveOAuthPendingStore.state(prefs))
        val verifier = DriveOAuthPendingStore.verifier(prefs)
        if (code == null || verifier == null || !DriveConfig.isConfigured()) {
            DriveOAuthPendingStore.clear(prefs)
            Toast.makeText(applicationContext, R.string.drive_sign_in_cancelled, Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        val appContext = applicationContext
        Executors.newSingleThreadExecutor().execute {
            val connection = try {
                GoogleSignInFlow.completeSignIn(
                    prefs = appContext.getSharedPreferences(DriveConfig.PREFS_NAME, Context.MODE_PRIVATE),
                    code = code,
                    verifier = verifier,
                    authManager = GoogleAuthManager(),
                    driveClient = GoogleDriveRestClient()
                )
            } catch (_: Throwable) {
                null
            }
            runOnUiThread {
                if (connection != null) {
                    Toast.makeText(
                        applicationContext,
                        appContext.getString(R.string.drive_connected_snack, connection.accountEmail),
                        Toast.LENGTH_SHORT
                    ).show()
                } else {
                    Toast.makeText(applicationContext, R.string.drive_sync_auth_expired, Toast.LENGTH_SHORT).show()
                }
                if (!isFinishing && !isDestroyed) finish()
            }
        }
    }
}
