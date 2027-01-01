package com.brinworks.logiscam.util

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.brinworks.logiscam.core.ExifGpsSanitizer

/**
 * 카카오톡 공유와 일반 공유 인텐트를 만듭니다. 서버·SDK 없이 안드로이드 기본 공유만 씁니다.
 * 다른 앱을 찾으려면 매니페스트에 `<queries>`가 필요합니다(INTEGRATION.md 참고).
 */
object ShareHelper {

    const val KAKAO_PACKAGE = "com.kakao.talk"

    /**
     * v0.8.0 안심 공유: 공유용 JPEG 바이트를 준비합니다.
     * [stripGps]가 켜져 있으면 위치정보(GPS EXIF)를 지운 사본을 돌려줍니다(원본 배열은 바꾸지 않음).
     * 옵션 기본값은 켜짐이며 저장 설정([com.brinworks.logiscam.core.FieldSettings.stripGpsOnShare])을 따릅니다.
     */
    fun prepareShareBytes(jpeg: ByteArray, stripGps: Boolean = true): ByteArray =
        if (stripGps) ExifGpsSanitizer.stripGps(jpeg) else jpeg.copyOf()

    /** 카카오톡으로 바로 보내는 인텐트입니다. */
    fun kakaoSendIntent(uri: Uri, mimeType: String, caption: String?): Intent =
        baseSendIntent(uri, mimeType, caption).apply { setPackage(KAKAO_PACKAGE) }

    /** 앱을 지정하지 않은 일반 공유 인텐트입니다. */
    fun genericSendIntent(uri: Uri, mimeType: String, caption: String?): Intent =
        baseSendIntent(uri, mimeType, caption)

    /** 여러 장을 한 번에 보내는 인텐트입니다(ACTION_SEND_MULTIPLE). */
    fun kakaoSendMultipleIntent(uris: ArrayList<Uri>, mimeType: String, caption: String?): Intent =
        baseSendMultipleIntent(uris, mimeType, caption).apply { setPackage(KAKAO_PACKAGE) }

    fun genericSendMultipleIntent(uris: ArrayList<Uri>, mimeType: String, caption: String?): Intent =
        baseSendMultipleIntent(uris, mimeType, caption)

    private fun baseSendIntent(uri: Uri, mimeType: String, caption: String?): Intent =
        Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            if (!caption.isNullOrBlank()) putExtra(Intent.EXTRA_TEXT, caption)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }

    private fun baseSendMultipleIntent(uris: ArrayList<Uri>, mimeType: String, caption: String?): Intent =
        Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = mimeType
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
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

    /** 여러 장을 카카오톡으로 먼저 보내고, 없으면 다른 앱 선택 창을 띄웁니다. */
    fun shareMultiple(
        context: Context,
        uris: ArrayList<Uri>,
        mimeType: String,
        caption: String? = null,
        preferKakao: Boolean = true
    ): Boolean {
        if (uris.isEmpty()) return false
        if (uris.size == 1) return share(context, uris[0], mimeType, caption, preferKakao)
        if (preferKakao) {
            val kakao = kakaoSendMultipleIntent(uris, mimeType, caption)
            if (kakao.resolveActivity(context.packageManager) != null) {
                return startSafely(context, kakao)
            }
        }
        val generic = genericSendMultipleIntent(uris, mimeType, caption)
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
