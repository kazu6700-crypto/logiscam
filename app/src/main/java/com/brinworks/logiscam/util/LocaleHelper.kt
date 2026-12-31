package com.brinworks.logiscam.util

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import com.brinworks.logiscam.core.AppLanguage
import java.util.Locale

/**
 * 한/영/중/몽 전환 헬퍼입니다. 시스템 언어 설정은 건드리지 않고, 앱 안에서 고른 언어로
 * 리소스(strings.xml)를 읽도록 Context를 감싸 줍니다.
 *
 * 사용법:
 * 1. 언어를 고른 뒤 [save]로 저장하고 Activity를 [recreate]합니다(상단바 언어 칩 → 언어 선택 시트).
 * 2. 각 Activity의 `attachBaseContext`에서 [wrap]한 Context를 넘깁니다.
 * 3. 화면 문구는 `resources.getString(R.string.키)`로 읽습니다.
 *
 * 언어 결정 순서([current]): 사용자가 고른 값 → 시스템 언어 → 한국어.
 */
object LocaleHelper {

    private const val PREFS_NAME = "logiscam"
    private const val KEY_LANGUAGE = "app_language"

    /** 사용자가 고른 언어 태그입니다. 고른 적이 없으면 null입니다. */
    fun savedTag(context: Context): String? =
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_LANGUAGE, null)

    /** 지금 화면에 적용할 언어입니다. 고른 값이 없으면 시스템 언어를 따릅니다. */
    fun current(context: Context): AppLanguage =
        AppLanguage.resolve(savedTag(context), Locale.getDefault().language)

    fun save(context: Context, language: AppLanguage) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LANGUAGE, language.tag)
            .apply()
    }

    /** 언어를 다음 언어로 바꾸고 저장합니다. 호출한 쪽에서 Activity를 recreate하면 반영됩니다. */
    fun toggle(context: Context): AppLanguage {
        val next = AppLanguage.toggle(current(context))
        save(context, next)
        return next
    }

    /**
     * 리소스를 읽을 때 쓸 [Locale]입니다.
     * 중국어는 지역이 없는 `zh` 대신 간체 지역을 명시한 `zh-CN`을 써서 `values-zh-rCN` 리소스가
     * 언제나 확실히 골라지게 합니다. v0.6.7: 몽골어는 `mn-MN`(언어 `mn`, 지역 `MN`)을 써서
     * `values-mn` 리소스와 캐시 언어 태그(`mn-MN`)가 확실히 정해지게 합니다.
     */
    fun localeFor(language: AppLanguage): Locale = when (language) {
        AppLanguage.CHINESE -> Locale.SIMPLIFIED_CHINESE
        AppLanguage.MONGOLIAN -> Locale.forLanguageTag("mn-MN")
        else -> Locale.forLanguageTag(language.tag)
    }

    /** [language]로 리소스를 읽는 Context를 만듭니다. 기본값은 현재 적용 언어입니다. */
    fun wrap(context: Context, language: AppLanguage = current(context)): Context {
        val locale = localeFor(language)
        val config = Configuration(context.resources.configuration)
        config.setLocale(locale)
        config.setLocales(LocaleList(locale))
        return context.createConfigurationContext(config)
    }

    /** 화면에 보여 줄 링크용 현재 언어 표시 이름입니다. */
    fun displayName(context: Context): String = current(context).displayName
}
