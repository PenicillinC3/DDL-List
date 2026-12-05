package com.gammac3.ddlapp.ui.theme

import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer

// 换肤动效：斜向柔边扫影（C 版）。
// 切主题前把当前整页录进一个 GraphicsLayer 并截成位图，新主题照常渲染；
// 旧帧盖在最上层，一条 135° 的柔边渐变把它从左上一路擦到右下——新主题被「扫」出来。
// 与筛选/换页同一条 ease-in-out；整页都在变，所以时长更长（470ms）。
const val ThemeSweepMs = 470

val ThemeSweepEase = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)

// 柔边占渐变轴的比例（预览里是 ±11%）。
private const val SweepSoft = 0.11f

/**
 * 由 MainActivity 持有：录旧帧、换肤、扫影三步串在这里。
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

    /** 把当前组合的 layer 绑上来；重组换了新 layer 也会跟着更新。 */
    internal fun bind(bindLayer: () -> GraphicsLayer) {
        layer = bindLayer()
    }

    /**
     * 录一帧 → 执行 [apply]（改主题）→ 把旧帧斜向扫掉。
     * 录帧失败或上一次还没扫完时直接换肤，功能优先。
     */
    suspend fun run(apply: () -> Unit) {
        val gl = layer
        if (running || gl == null) {
            apply()
            return
        }
        val snap = runCatching { gl.toImageBitmap() }.getOrNull()
        if (snap == null) {
            apply()
            return
        }
        running = true
        // 先把旧帧顶上去，再换主题：同一帧重组，不会有一瞬新主题裸露。
        frame = snap
        progress = 0f
        apply()
        try {
            animate(0f, 1f, animationSpec = tween(ThemeSweepMs, easing = ThemeSweepEase)) { v, _ ->
                progress = v
            }
        } finally {
            running = false
            frame = null
        }
    }
}

/** 换肤触发入口；设置页通过它调，避免直接改偏好绕过动效。 */
val LocalThemeSweep = staticCompositionLocalOf<((ThemeMode) -> Unit)?> { null }

/**
 * 内容外包一层：把内容录进 [ThemeSweep] 的 GraphicsLayer（供 toImageBitmap 抓帧），
 * 有旧帧时再把旧帧按进度扫掉。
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
            Canvas(Modifier.fillMaxSize()) { drawSweep(frame, sweep.progress) }
        }
    }
}

private fun DrawScope.drawSweep(frame: ImageBitmap, eased: Float) {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return

    // 扫影头部沿渐变轴从 -16% 走到 126%，柔边 ±11%。
    // 头部之后（左上侧）的旧帧已被扫走 → alpha 0；之前（右下侧）还没扫到 → alpha 1。
    val head = -0.16f + eased * 1.42f
    val tail = head + SweepSoft * 2f
    if (head >= 1f) return

    val bmp = frame.asAndroidBitmap()
    drawIntoCanvas { canvas ->
        val nc = canvas.nativeCanvas
        val save = nc.saveLayer(0f, 0f, w, h, null)
        nc.drawBitmap(bmp, null, RectF(0f, 0f, w, h), null)

        if (tail > 0f) {
            // 左上段抹掉（0），右下段保留（1），中间柔边过渡。DST_IN 只作用于旧帧。
            val a = head.coerceIn(0f, 1f)
            val b = tail.coerceIn(0f, 1f)
            val positions = ArrayList<Float>(4)
            val colors = ArrayList<Int>(4)
            positions += 0f; colors += 0
            if (a > 0f) { positions += a; colors += 0 }
            if (b > a) { positions += b; colors += 0xFF000000.toInt() }
            if (b < 1f) { positions += 1f; colors += 0xFF000000.toInt() }
            if (positions.size >= 2) {
                val mask = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    shader = LinearGradient(
                        0f, 0f, w, h,
                        colors.toIntArray(), positions.toFloatArray(), Shader.TileMode.CLAMP,
                    )
                    xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
                }
                nc.drawRect(0f, 0f, w, h, mask)
            }
        }
        nc.restoreToCount(save)
    }
}
