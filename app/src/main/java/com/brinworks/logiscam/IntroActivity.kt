package com.brinworks.logiscam

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Bundle
import android.view.View
import android.view.WindowManager
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.brinworks.logiscam.core.DriveConfig
import com.brinworks.logiscam.core.DriveConnectionStore
import com.brinworks.logiscam.util.GoogleSignInFlow
import com.brinworks.logiscam.util.LocaleHelper
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * v0.9.0 첫 화면 인트로(출근온 스타일)입니다.
 *
 * - 최초 실행(`intro_seen = false`)에는 이 화면이 먼저 뜹니다.
 * - `Google로 시작하기`: OAuth 클라이언트 ID가 등록되어 있으면 표준 브라우저로 구글 로그인을 엽니다.
 *   아직 미등록이면 "Google Cloud Console 설정이 필요합니다(클라이언트 ID 미등록)" 안내를 보여 주고
 *   가짜 로그인 성공은 만들지 않습니다.
 * - `로그인 없이 바로 촬영하기` 또는 로그인 완료 → `intro_seen = true` 저장 → 카메라(MainActivity)로 이동.
 * - 다음 실행부터는 인트로를 건너뛰고 곧바로 카메라 화면이 열립니다.
 * - 더보기 시트의 `인트로 다시 보기`는 [EXTRA_FORCE]로 이 화면을 띄우고, 끝나면 [EXTRA_RETURN_TO_CALLER]로
 *   기존 카메라 화면으로 돌아갑니다.
 */
class IntroActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_FORCE = "extra_force_intro"
        const val EXTRA_RETURN_TO_CALLER = "extra_return_to_caller"

        /** v0.9.1: 테스트에서 미등록(빈 클라이언트 ID) 상태를 재현할 때만 쓰는 덮어쓰기 값입니다. 실제 앱에서는 항상 null입니다. */
        internal var clientIdOverride: String? = null

        /** 더보기 시트에서 '인트로 다시 보기'를 누를 때 쓰는 Intent 를 만듭니다. */
        fun replayIntent(context: Context): Intent =
            Intent(context, IntroActivity::class.java)
                .putExtra(EXTRA_FORCE, true)
                .putExtra(EXTRA_RETURN_TO_CALLER, true)
    }

    private lateinit var prefs: SharedPreferences
    private var awaitingSignIn = false

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleHelper.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.statusBarColor = ContextCompat.getColor(this, R.color.intro_bg_start)
        window.navigationBarColor = ContextCompat.getColor(this, R.color.intro_bg_end)
        prefs = getSharedPreferences(DriveConfig.PREFS_NAME, Context.MODE_PRIVATE)

        val force = intent.getBooleanExtra(EXTRA_FORCE, false)
        if (!force && prefs.getBoolean(DriveConfig.KEY_INTRO_SEEN, false)) {
            // v0.9.0: 두 번째 실행부터는 인트로를 건너뛰고 바로 카메라 화면으로 들어갑니다.
            goToCamera()
            return
        }

        setContentView(R.layout.activity_intro)
        findViewById<TextView>(R.id.tvIntroVersion).text =
            getString(R.string.intro_version, appVersionName())

        findViewById<View>(R.id.btnIntroGoogle).setOnClickListener { onGoogleClicked() }
        findViewById<View>(R.id.btnIntroSkip).setOnClickListener { finishIntro() }
    }

    override fun onResume() {
        super.onResume()
        // v0.9.0: 브라우저에서 구글 로그인을 마치고 돌아오면(연결이 저장됐으면) 인트로를 끝냅니다.
        if (awaitingSignIn) {
            awaitingSignIn = false
            val connection = DriveConnectionStore.load(prefs)
            if (connection != null) {
                Toast.makeText(this, getString(R.string.intro_welcome_connected, connection.accountEmail), Toast.LENGTH_SHORT).show()
                finishIntro()
            }
        }
    }

    private fun onGoogleClicked() {
        val clientId = clientIdOverride ?: DriveConfig.OAUTH_CLIENT_ID
        if (!DriveConfig.isConfigured(clientId)) {
            // v0.9.0: 클라이언트 ID 미등록 — 가짜 로그인 없이 설정 안내만 보여 줍니다.
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.intro_config_needed_title)
                .setMessage(R.string.intro_config_needed_message)
                .setPositiveButton(R.string.intro_continue_without_login) { _, _ -> finishIntro() }
                .setNegativeButton(R.string.drive_dialog_cancel, null)
                .show()
            return
        }
        awaitingSignIn = GoogleSignInFlow.start(this, clientId)
        if (!awaitingSignIn) {
            Toast.makeText(this, R.string.intro_sign_in_launch_failed, Toast.LENGTH_SHORT).show()
        }
    }

    /** 인트로를 끝냅니다: 다시 보기로 들어온 경우엔 카메라 화면으로 돌아가고, 첫 실행이면 카메라를 엽니다. */
    private fun finishIntro() {
        prefs.edit().putBoolean(DriveConfig.KEY_INTRO_SEEN, true).apply()
        if (intent.getBooleanExtra(EXTRA_FORCE, false) || intent.getBooleanExtra(EXTRA_RETURN_TO_CALLER, false)) {
            finish()
            return
        }
        goToCamera()
    }

    private fun goToCamera() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    private fun appVersionName(): String = try {
        packageManager.getPackageInfo(packageName, 0).versionName ?: "0.10.0"
    } catch (_: Throwable) {
        "0.10.0"
    }
}
