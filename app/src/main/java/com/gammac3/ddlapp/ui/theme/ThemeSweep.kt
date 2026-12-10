package com.gammac3.ddlapp.ui.theme

import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer

// 换肤动效：从点击处扩散的柔边圆形揭幕（A 版）。
// 切主题前把当前整页录进一个 GraphicsLayer 并截成位图；旧帧盖在最上层，
// 从模式图标位置扩大的柔边圆擦除旧画面，露出新主题。
const val ThemeSweepMs = 380

val ThemeSweepEase = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)

private const val SweepSoft = 0.12f

internal fun themeSweepRadius(width: Float, height: Float, origin: Offset, progress: Float): Float {
    val cx = origin.x.coerceIn(0f, width)
    val cy = origin.y.coerceIn(0f, height)
    return maxOf(
        kotlin.math.hypot(cx, cy),
        kotlin.math.hypot(width - cx, cy),
        kotlin.math.hypot(cx, height - cy),
        kotlin.math.hypot(width - cx, height - cy),
    ) * progress
}

/**
 * 由 MainActivity 持有：录旧帧、换肤、圆形扩散三步串在这里。
 * [frame] 非空时 [ThemeSweepHost] 把它画在内容之上。
 */
@Stable
class ThemeSweep internal constructor() {

    internal var layer: GraphicsLayer? = null
        private set

    internal var frame by mutableStateOf<ImageBitmap?>(null)
        private set

    internal var progress by mutableFloatStateOf(0f)
        private set

    private var running = false
    // 连续切换时只记住最后一次请求：当前这轮扫完再接着播，不打断进行中的动画
    private var pendingApply: (() -> Unit)? = null
    private var pendingOrigin: Offset = Offset.Zero
    internal var origin by mutableStateOf(Offset.Zero)
        private set

    /** 把当前组合的 layer 绑上来；重组换了新 layer 也会跟着更新。 */
    internal fun bind(bindLayer: () -> GraphicsLayer) {
        layer = bindLayer()
    }

    /**
     * 录一帧 → 执行 [apply]（改主题）→ 从点击位置以柔边圆扩散擦除旧帧。
     * 上一轮还没扫完时先把请求排队（只留最后一次），扫完再接着播——动画不会被下一次点击顶掉；
     * 录帧失败时直接换肤，功能优先。
     */
    suspend fun run(origin: Offset, apply: () -> Unit) {
        if (running) {
            pendingOrigin = origin
            pendingApply = apply
            return
        }
        var nextOrigin = origin
        var nextApply = apply
        while (true) {
            val snap = layer?.let { runCatching { it.toImageBitmap() }.getOrNull() }
            if (snap == null) {
                nextApply()
                return
            }
            running = true
            this.origin = nextOrigin
            // 先把旧帧顶上去，再换主题：同一帧重组，不会有一瞬新主题裸露。
            frame = snap
            progress = 0f
            nextApply()
            try {
                animate(0f, 1f, animationSpec = tween(ThemeSweepMs, easing = ThemeSweepEase)) { v, _ ->
                    progress = v
                }
            } finally {
                running = false
                frame = null
            }
            // 期间攒下的最后一次请求，接着播；没有就收工
            val queued = pendingApply ?: return
            nextOrigin = pendingOrigin
            nextApply = queued
            pendingApply = null
        }
    }
}

/** 换肤触发入口；设置页通过它调，避免直接改偏好绕过动效。 */
val LocalThemeSweep = staticCompositionLocalOf<((ThemeMode, Offset) -> Unit)?> { null }

/**
 * 内容外包一层：把内容录进 [ThemeSweep] 的 GraphicsLayer（供 toImageBitmap 抓帧），
 * 有旧帧时再把旧帧按进度圆形扩散擦除。
 */
@Composable
fun ThemeSweepHost(sweep: ThemeSweep, content: @Composable () -> Unit) {
    val layer = rememberGraphicsLayer()
    SideEffect { sweep.bind { layer } }
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .drawWithContent {
                    // 内容录进 layer，再由 drawLayer 画出来：toImageBitmap 抓到的就是这一帧。
                    layer.record { this@drawWithContent.drawContent() }
                    drawLayer(layer)
                },
        ) {
            content()
        }
        val frame = sweep.frame
        if (frame != null) {
            Canvas(Modifier.fillMaxSize()) { drawSweep(frame, sweep.progress, sweep.origin) }
        }
    }
}

private fun DrawScope.drawSweep(frame: ImageBitmap, eased: Float, origin: Offset) {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return

    val cx = origin.x.coerceIn(0f, w)
    val cy = origin.y.coerceIn(0f, h)
    val radius = themeSweepRadius(w, h, origin, eased)
    val soft = (radius * SweepSoft).coerceAtLeast(10f)
    val inner = (radius - soft).coerceAtLeast(0f)
    val outer = (radius + soft).coerceAtLeast(1f)

    val bmp = frame.asAndroidBitmap()
    drawIntoCanvas { canvas ->
        val nc = canvas.nativeCanvas
        val save = nc.saveLayer(0f, 0f, w, h, null)
        nc.drawBitmap(bmp, null, RectF(0f, 0f, w, h), null)
        val mask = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                cx, cy, outer,
                intArrayOf(0, 0, 0xFF000000.toInt(), 0xFF000000.toInt()),
                floatArrayOf(0f, (inner / outer).coerceIn(0f, 1f), 1f, 1f),
                Shader.TileMode.CLAMP,
            )
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        }
        nc.drawRect(0f, 0f, w, h, mask)
        nc.restoreToCount(save)
    }
}
