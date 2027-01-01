package com.brinworks.logiscam.util

import android.content.Context
import android.speech.tts.TextToSpeech
import com.brinworks.logiscam.core.AppLanguage
import com.brinworks.logiscam.core.FieldTtsScript
import java.util.Locale

/**
 * v0.8.0: 저장 직후 촬영 번호를 소리로 알려 주는 TTS 도우미입니다. (오토코인 `현장카메라` 벤치마킹)
 *
 * - Android 기본 [TextToSpeech] 엔진만 씁니다(서버 없음·비용 0원·외부 전송 없음).
 * - 엔진 준비가 끝나기 전에 부르면 마지막 요청 하나를 기억해 두었다가 준비되면 읽습니다.
 * - 앱 언어를 엔진이 지원하지 않으면(몽골어 등) 숫자만 읽도록 대체합니다([FieldTtsScript.fallbackUtterance]).
 * - 엔진이 없거나 초기화에 실패해도 조용히 넘어갑니다(촬영·저장을 막지 않음).
 */
class FieldTts(context: Context) {

    private var tts: TextToSpeech? = null
    private var ready = false
    private var pending: Triple<Int, AppLanguage, String>? = null

    init {
        try {
            val appContext = context.applicationContext
            tts = TextToSpeech(appContext) { status ->
                ready = status == TextToSpeech.SUCCESS
                val request = pending
                pending = null
                if (ready && request != null) speakNow(request.first, request.second, request.third)
            }
        } catch (_: Throwable) {
            tts = null
            ready = false
        }
    }

    /** [number]를 앱 언어로 읽습니다. 예: `촬영 번호 12` */
    fun speakNumber(number: Int, language: AppLanguage) {
        val utterance = FieldTtsScript.utterance(number, language)
        if (!ready) {
            pending = Triple(number, language, utterance)
            return
        }
        speakNow(number, language, utterance)
    }

    private fun speakNow(number: Int, language: AppLanguage, utterance: String) {
        val engine = tts ?: return
        try {
            val locale = FieldTtsScript.localeFor(language)
            val result = engine.setLanguage(locale)
            val supported = result != TextToSpeech.LANG_MISSING_DATA &&
                result != TextToSpeech.LANG_NOT_SUPPORTED &&
                result != TextToSpeech.ERROR
            val text: String
            if (supported) {
                text = utterance
            } else {
                // 지원하지 않는 언어(몽골어 등)는 숫자만, 기본 로캘로 읽습니다. 그래도 안 되면 조용히 넘어갑니다.
                val fallback = FieldTtsScript.fallbackUtterance(number, language) ?: return
                engine.setLanguage(Locale.US)
                text = fallback
            }
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "field_number_$number")
        } catch (_: Throwable) {
            // TTS 실패는 촬영·저장에 영향을 주지 않습니다.
        }
    }

    /** 화면이 닫힐 때 TTS 엔진을 정리합니다. */
    fun shutdown() {
        pending = null
        ready = false
        val engine = tts
        tts = null
        runCatching { engine?.stop() }
        runCatching { engine?.shutdown() }
    }
}
