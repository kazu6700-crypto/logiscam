package com.brinworks.logiscam.ui

import android.content.Context
import android.graphics.Canvas
import android.util.AttributeSet
import android.view.View
import com.brinworks.logiscam.core.AppLanguage
import com.brinworks.logiscam.core.WatermarkData
import com.brinworks.logiscam.util.WatermarkRenderer

/**
 * 뷰파인더 위에 찍히는 모습 그대로의 워터마크 미리보기입니다.
 * [WatermarkRenderer.draw]를 그대로 호출하므로 사진에 구워지는 결과와 같은 비율·같은 색입니다(WYSIWYG).
 * 그림자(shadowLayer)를 그리려면 소프트웨어 레이어가 필요해 SOFTWARE로 그립니다.
 */
class WatermarkPreviewView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var data: WatermarkData? = null
    private var language: AppLanguage = AppLanguage.KOREAN

    init {
        setLayerType(LAYER_TYPE_SOFTWARE, null)
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun show(watermark: WatermarkData?, lang: AppLanguage) {
        data = watermark
        language = lang
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val watermark = data ?: return
        if (width <= 0 || height <= 0) return
        WatermarkRenderer.draw(canvas, width.toFloat(), height.toFloat(), watermark, language)
    }
}
