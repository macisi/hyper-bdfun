package com.aritxonly.bdfun.ui

import android.content.Context
import android.graphics.Rect
import android.view.View
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalView
import com.aritxonly.bdfun.TeakOneTake
import com.aritxonly.bdfun.data.VideoItem
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 一镜到底的「起飞点」。
 *
 * 用法：
 * ```
 * val oneTake = rememberOneTakeAnchor()
 * VideoGridCard(
 *     modifier = oneTake.modifier,
 *     onClick = { oneTake.open(context, video, radiusPx) { 普通跳转() } },
 * )
 * ```
 * 它自己记着卡片在屏幕上的矩形，点的时候交给系统当放大起点。
 *
 * 放置时保存坐标引用，打开动画时再读取实时屏幕矩形。
 */
class OneTakeAnchor internal constructor() {

    internal var coordinates: LayoutCoordinates? = null
    internal var hostView: View? = null
    internal var modifier: Modifier = Modifier

    /** 系统在缩放过程中铺在底下的颜色；给黑色会看到整屏发黑，所以默认用页面底色。 */
    internal var backgroundColor: Int = 0

    /**
     * @param radiusPx 卡片圆角（px），要和卡片看起来一致，否则起飞瞬间会跳一下
     * @param backgroundColor 系统在图片背后铺的底色，不传就用当前页面背景色
     */
    fun open(
        context: Context,
        video: VideoItem,
        radiusPx: Float,
        backgroundColor: Int = 0,
        fallback: () -> Unit,
    ) {
        val color = if (backgroundColor != 0) backgroundColor else this.backgroundColor
        TeakOneTake.openVideo(context, video, screenRect(), radiusPx, color, fallback)
    }

    /** 只在真正起飞时换算一次：布局坐标 → 屏幕矩形。 */
    internal fun screenRect(): Rect? {
        val coords = coordinates?.takeIf { it.isAttached } ?: return null
        val view = hostView?.takeIf { it.isAttachedToWindow } ?: return null
        val bounds = coords.boundsInRoot()
        val location = IntArray(2)
        view.getLocationOnScreen(location)
        return Rect(
            (bounds.left + location[0]).roundToInt(),
            (bounds.top + location[1]).roundToInt(),
            (bounds.right + location[0]).roundToInt(),
            (bounds.bottom + location[1]).roundToInt(),
        )
    }
}

@Composable
fun rememberOneTakeAnchor(): OneTakeAnchor {
    val view = LocalView.current
    val pageBackground = MiuixTheme.colorScheme.background.toArgb()
    val anchor = remember { OneTakeAnchor() }
    DisposableEffect(anchor) {
        onDispose { anchor.coordinates = null; anchor.hostView = null }
    }
    anchor.backgroundColor = pageBackground
    anchor.hostView = view
    anchor.modifier = remember(anchor, view) {
        Modifier.onPlaced { coords -> anchor.coordinates = coords }
    }
    return anchor
}

internal fun OneTakeAnchor.openSeason(
    context: Context,
    id: Long,
    radiusPx: Float = 12f * context.resources.displayMetrics.density,
    fallback: () -> Unit,
) {
    if (id <= 0L) return fallback()
    TeakOneTake.openWith(
        context, screenRect(), radiusPx, backgroundColor, fallback,
        closePictureInPicturePages = true,
    ) { activity ->
        com.aritxonly.bdfun.presentation.pgc.bangumiIntent(activity, id)
    }
}
