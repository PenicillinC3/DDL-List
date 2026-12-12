package com.gammac3.ddlapp.ui.theme

import android.graphics.Bitmap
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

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
class ThemeSweep internal constructor(private val scope: CoroutineScope) {

    internal var layer: GraphicsLayer? = null
        private set

    internal var frame by mutableStateOf<ImageBitmap?>(null)
        private set

    internal var progress by mutableFloatStateOf(0f)
        private set

    internal var origin by mutableStateOf(Offset.Zero)
        private set

    private var job: Job? = null
    // 抓帧串行化：连点时多个协程同时 toImageBitmap / 合成会互相踩，轻则黑帧重则崩
    private val captureLock = Mutex()

    /** 把当前组合的 layer 绑上来；重组换了新 layer 也会跟着更新。 */
    internal fun bind(bindLayer: () -> GraphicsLayer) {
        layer = bindLayer()
    }

    /**
     * 换肤：录当前内容 →（若涟漪还没扫完）把「此刻屏幕」合成成新帧 → 立刻换主题 →
     * 从点击处扩散擦除。连续点击时每一击都从自己的落点重新扩散，上一轮涟漪定格进新帧，
     * 画面不跳、请求也不会被吞。录帧失败时直接换肤，功能优先。
     */
    fun start(origin: Offset, apply: () -> Unit) {
        val previousJob = job
        job = scope.launch {
            var applied = false
            var baked: ImageBitmap? = null
            try {
                // 抓帧与合成串行执行；连点时后一击等前一击抓完再接手
                val captured = captureLock.withLock {
                    // 先把上一轮的状态读出来（取消会让它的 finally 清帧），再停掉它的动画
                    val previous = frame
                    val previousProgress = progress
                    val previousOrigin = this@ThemeSweep.origin
                    previousJob?.cancel()
                    val content = layer?.let { runCatching { it.toImageBitmap() }.getOrNull() }
                    when {
                        content == null || content.width <= 0 || content.height <= 0 -> null
                        previous != null && previous.width == content.width &&
                            previous.height == content.height ->
                            compositeFrame(content, previous, previousProgress, previousOrigin)
                        else -> content
                    }
                }
                if (captured != null) {
                    baked = captured
                    frame = captured
                    progress = 0f
                    this@ThemeSweep.origin = origin
                }
                apply()
                applied = true
                if (captured != null) {
                    animate(0f, 1f, animationSpec = tween(ThemeSweepMs, easing = ThemeSweepEase)) { v, _ ->
                        progress = v
                    }
                }
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                // 抓帧/绘制出任何意外都退回直接换肤，绝不让换肤把应用带崩
                if (!applied) runCatching { apply() }
            } finally {
                // 只在帧还是自己这帧时才清：被下一击顶替后不要误清新帧
                if (baked != null && frame === baked) frame = null
            }
        }
    }
}

/** 把「内容 + 未扫完的涟漪」画成一张新位图，供下一次扩散从当前画面接着扫。 */
private fun compositeFrame(
    content: ImageBitmap,
    frame: ImageBitmap,
    eased: Float,
    origin: Offset,
): ImageBitmap {
    val w = content.width
    val h = content.height
    val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(out)
    canvas.drawBitmap(content.asAndroidBitmap(), 0f, 0f, null)
    drawSweepOnCanvas(canvas, w.toFloat(), h.toFloat(), frame, eased, origin)
    return out.asImageBitmap()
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
    drawIntoCanvas {
        drawSweepOnCanvas(it.nativeCanvas, size.width, size.height, frame, eased, origin)
    }
}

/** 柔边圆擦除的共用实现：Compose 画布与「合成新帧」的离屏位图都走这里。 */
private fun drawSweepOnCanvas(
    nc: android.graphics.Canvas,
    w: Float,
    h: Float,
    frame: ImageBitmap,
    eased: Float,
    origin: Offset,
) {
    if (w <= 0f || h <= 0f) return

    val cx = origin.x.coerceIn(0f, w)
    val cy = origin.y.coerceIn(0f, h)
    val radius = themeSweepRadius(w, h, origin, eased)
    val soft = (radius * SweepSoft).coerceAtLeast(10f)
    val inner = (radius - soft).coerceAtLeast(0f)
    val outer = (radius + soft).coerceAtLeast(1f)

    val bmp = frame.asAndroidBitmap()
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
