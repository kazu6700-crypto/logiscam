package com.brinworks.logiscam.util

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * 카카오톡 공유와 일반 공유 인텐트를 만듭니다. 서버·SDK 없이 안드로이드 기본 공유만 씁니다.
 * 다른 앱을 찾으려면 매니페스트에 `<queries>`가 필요합니다(INTEGRATION.md 참고).
 */
object ShareHelper {

    const val KAKAO_PACKAGE = "com.kakao.talk"

    /** 카카오톡으로 바로 보내는 인텐트입니다. */
    fun kakaoSendIntent(uri: Uri, mimeType: String, caption: String?): Intent =
        baseSendIntent(uri, mimeType, caption).apply { setPackage(KAKAO_PACKAGE) }

    /** 앱을 지정하지 않은 일반 공유 인텐트입니다. */
    fun genericSendIntent(uri: Uri, mimeType: String, caption: String?): Intent =
        baseSendIntent(uri, mimeType, caption)

    private fun baseSendIntent(uri: Uri, mimeType: String, caption: String?): Intent =
        Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            if (!caption.isNullOrBlank()) putExtra(Intent.EXTRA_TEXT, caption)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

    /**
     * 카카오톡을 먼저 시도하고, 없으면 다른 앱 선택 창을 띄웁니다.
     * 받을 앱이 하나도 없으면 false를 돌려줍니다.
     */
    fun share(
        context: Context,
        uri: Uri,
        mimeType: String,
        caption: String? = null,
        preferKakao: Boolean = true
    ): Boolean {
        if (preferKakao) {
            val kakao = kakaoSendIntent(uri, mimeType, caption)
            if (kakao.resolveActivity(context.packageManager) != null) {
                return startSafely(context, kakao)
            }
        }
        val generic = genericSendIntent(uri, mimeType, caption)
        if (generic.resolveActivity(context.packageManager) == null) return false
        val chooser = Intent.createChooser(generic, caption)
        return startSafely(context, chooser)
    }

    private fun startSafely(context: Context, intent: Intent): Boolean {
        return try {
            if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
            true
        } catch (_: Throwable) {
            false
        }
    }
}
