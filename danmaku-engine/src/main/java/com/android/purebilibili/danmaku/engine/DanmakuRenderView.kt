package com.android.purebilibili.danmaku.engine

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.widget.FrameLayout
import com.bytedance.danmaku.render.engine.DanmakuRenderHost
import com.bytedance.danmaku.render.engine.DanmakuSurfaceView
import com.bytedance.danmaku.render.engine.DanmakuView
import com.bytedance.danmaku.render.engine.utils.CMD_SET_TOUCHABLE

/** Android View host that keeps the vendored renderer out of app-layer APIs. */
class DanmakuRenderView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
    val useSurfaceView: Boolean = false,
) : FrameLayout(context, attrs, defStyleAttr) {

    private val rendererHost: DanmakuRenderHost =
        if (useSurfaceView) DanmakuSurfaceView(context) else DanmakuView(context)
    private val rendererView: View = rendererHost.asView()

    val engine: DanmakuEngine = ByteDanceDanmakuEngine(rendererHost)

    init {
        clipChildren = false
        clipToPadding = false
        addView(
            rendererView,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        )
    }

    fun setRendererTouchable(touchable: Boolean) {
        rendererView.isClickable = touchable
        rendererView.isLongClickable = touchable
        rendererHost.controller.executeCommand(CMD_SET_TOUCHABLE, param = touchable)
    }

    /** 限制弹幕渲染帧率；fps <= 0 表示跟随屏幕刷新率（120Hz 自适应）。 */
    fun setMaxFrameRate(fps: Int) {
        rendererHost.setMaxFrameRate(fps)
    }

    /** 当前配置的最大帧率上限；0 表示跟随屏幕刷新率（120Hz 自适应）。 */
    val maxFrameRate: Int get() = rendererHost.maxFrameRate

    /** 已实际绘制的帧数；调试页用它算真实帧率。 */
    val renderedFrameCount: Long get() = rendererHost.renderedFrameCount

    internal val isNativeFrameRateHighActive: Boolean
        get() = rendererHost.isNativeFrameRateHighActive

    fun releaseRenderer() {
        engine.close()
        removeAllViews()
    }
}
