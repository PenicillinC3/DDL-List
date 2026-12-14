package com.gammac3.ddlapp.ui.theme

import android.util.Log
import androidx.annotation.MainThread
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.LifecycleStartEffect
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.hypot

private const val ThemeSweepMs = 380
private val ThemeSweepEase = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)

private const val CaptureTimeoutMs = 150L
private const val FrameBudgetBytes = 20L * 1024 * 1024

internal fun themeSweepRadius(width: Float, height: Float, origin: Offset, progress: Float): Float {
    val cx = origin.x.coerceIn(0f, width)
    val cy = origin.y.coerceIn(0f, height)
    return hypot(maxOf(cx, width - cx), maxOf(cy, height - cy)) * progress
}

/** All state belongs to the host's main thread. Captures never write theme preferences. */
@Stable
class ThemeSweep internal constructor(private val scope: CoroutineScope) {
    private var timeline by mutableStateOf(RippleTimeline<ImageBitmap>())
    private val jobs = mutableMapOf<Long, Job>()
    private var nextId = 0L
    private var contentDraw = 0L
    private var contentLayers: List<GraphicsLayer> = emptyList()
    private var captureLayers: List<GraphicsLayer> = emptyList()
    private val pendingSources = mutableMapOf<Long, GraphicsLayer>()
    private val clip = Path()
    internal var activeLayer by mutableStateOf<GraphicsLayer?>(null)
        private set
    private var lastDrawnLayer: GraphicsLayer? = null
    private var coordinates: LayoutCoordinates? = null
    private var layoutSize = IntSize.Zero
    internal val statusBarSource by derivedStateOf {
        timeline.sourceAt(Offset(layoutSize.width / 2f, 0f), layoutSize)
    }
    internal val navigationBarSource by derivedStateOf {
        timeline.sourceAt(Offset(layoutSize.width / 2f, layoutSize.height.toFloat()), layoutSize)
    }

    internal fun updateLayout(value: LayoutCoordinates) {
        if (layoutSize != value.size) clearRipples()
        layoutSize = value.size
        coordinates = value
    }

    internal fun bindLayers(content: List<GraphicsLayer>, captures: List<GraphicsLayer>) {
        contentLayers = content
        captureLayers = captures
        activeLayer = content.first()
    }

    internal fun unbind() {
        clearRipples()
        contentLayers = emptyList()
        captureLayers = emptyList()
        activeLayer = null
        coordinates = null
        layoutSize = IntSize.Zero
    }

    internal fun onContentRecorded(layer: GraphicsLayer) {
        lastDrawnLayer = layer
        contentDraw++
    }

    @MainThread
    fun start(rootOrigin: Offset, from: ThemeMode) {
        val source = lastDrawnLayer?.takeUnless { it.isReleased } ?: return
        val layout = coordinates?.takeIf { it.isAttached } ?: return
        val size = source.size
        if (size != layout.size || size.width <= 0 || size.height <= 0) return

        // During one burst we only need one clean page per mode. Each click still owns
        // its own origin and animation, even when it arrives before the next draw.
        val shared = timeline.ripples.firstOrNull { it.sourceMode == from }
            ?: timeline.ripples.lastOrNull { it.draw == contentDraw }
        val draw = shared?.draw ?: contentDraw
        val target = snapshotSize(size, FrameBudgetBytes)
        val bytes = snapshotBytes(target.width, target.height)
        if (!timeline.canReserve(draw, bytes, FrameBudgetBytes * ThemeMode.entries.size)) return
        if (shared == null) {
            val next = contentLayers.firstOrNull { it !== source && it !in pendingSources.values } ?: return
            pendingSources[draw] = source
            activeLayer = next
        }

        val id = ++nextId
        val local = rootOrigin - layout.localToRoot(Offset.Zero)
        timeline = timeline.add(ThemeRipple(
            id = id,
            frame = shared?.frame,
            origin = Offset(local.x.coerceIn(0f, size.width.toFloat()), local.y.coerceIn(0f, size.height.toFloat())),
            draw = draw,
            reservedBytes = bytes,
            sourceMode = from,
        ))

        // Register before starting: capture can fail or finish synchronously on the caller's stack.
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            jobs[id] = coroutineContext.job
            try {
                coroutineContext.ensureActive()
                if (shared == null) {
                    launch(start = CoroutineStart.UNDISPATCHED) {
                        readFrame(draw, source, target, captureLayers[from.ordinal])
                    }
                }
                animate(0f, 1f, animationSpec = tween(ThemeSweepMs, easing = ThemeSweepEase)) { value, _ ->
                    timeline = timeline.advance(id, value)
                }
            } finally {
                jobs.remove(id)
                timeline = timeline.remove(id)
            }
        }
    }

    private suspend fun readFrame(draw: Long, source: GraphicsLayer, target: IntSize, scratch: GraphicsLayer) {
        try {
            val frame = withTimeoutOrNull(CaptureTimeoutMs) { capture(source, target, scratch) }
            currentCoroutineContext().ensureActive()
            if (frame != null && frame.width == target.width && frame.height == target.height) {
                timeline = timeline.attach(draw, frame)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("ThemeSweep", "换肤快照失败", e)
        } catch (e: OutOfMemoryError) {
            Log.w("ThemeSweep", "换肤快照内存不足", e)
        } finally {
            pendingSources.remove(draw)
            // Only drop waves whose source failed. Other pages can still animate independently.
            timeline.ripples.filter { it.draw == draw && it.frame == null }.forEach { jobs[it.id]?.cancel() }
        }
    }

    private suspend fun capture(source: GraphicsLayer, target: IntSize, scratch: GraphicsLayer): ImageBitmap? {
        if (source.isReleased || scratch.isReleased) return null
        val size = source.size
        if (size == target) return source.toImageBitmap()
        try {
            scratch.record(Density(1f), LayoutDirection.Ltr, target) {
                scale(target.width.toFloat() / size.width, target.height.toFloat() / size.height, Offset.Zero) {
                    drawLayer(source)
                }
            }
            return scratch.toImageBitmap()
        } finally {
            if (!scratch.isReleased) scratch.record(Density(1f), LayoutDirection.Ltr, IntSize(1, 1)) {}
        }
    }

    internal fun clearRipples() {
        val running = jobs.values.toList()
        jobs.clear()
        timeline = RippleTimeline()
        pendingSources.clear()
        lastDrawnLayer = null
        running.forEach(Job::cancel)
    }

    internal fun drawRipples(scope: DrawScope, live: GraphicsLayer) = with(scope) {
        if (size.isEmpty()) return@with
        try {
            timeline.forEachLayer { source, reveal ->
                if (reveal == null) {
                    drawPage(source, live)
                } else if (reveal.progress > 0f) {
                    val radius = themeSweepRadius(size.width, size.height, reveal.origin, reveal.progress)
                    clip.reset()
                    clip.addOval(Rect(reveal.origin, radius))
                    clipPath(clip) { drawPage(source, live) }
                }
            }
        } catch (e: RuntimeException) {
            Log.w("ThemeSweep", "换肤涟漪绘制失败", e)
            clearRipples()
            drawLayer(live)
        } catch (e: OutOfMemoryError) {
            Log.w("ThemeSweep", "换肤涟漪绘制内存不足", e)
            clearRipples()
            drawLayer(live)
        }
    }

    private fun DrawScope.drawPage(source: ThemeRipple<ImageBitmap>?, live: GraphicsLayer) {
        val frame = source?.frame
        if (frame != null) {
            drawImage(frame, dstSize = live.size)
        } else {
            // A pending readback keeps the old layer pinned until its immutable bitmap is ready.
            drawLayer(source?.let { pendingSources[it.draw] } ?: live)
        }
    }
}

/** Settings route theme clicks through the host with a point in root coordinates. */
val LocalThemeSweep = staticCompositionLocalOf<((ThemeMode, Offset) -> Unit)?> { null }

@Composable
fun ThemeSweepHost(sweep: ThemeSweep, content: @Composable () -> Unit) {
    val contentLayers = List(ThemeMode.entries.size + 1) { rememberGraphicsLayer() }
    val captureLayers = List(ThemeMode.entries.size) { rememberGraphicsLayer() }
    // Lists are recreated by composition, but each rememberGraphicsLayer slot is stable.
    // Key each layer, not the transient list wrappers, so a theme recomposition keeps animations alive.
    DisposableEffect(*themeSweepEffectKeys(sweep, contentLayers, captureLayers)) {
        sweep.bindLayers(contentLayers, captureLayers)
        onDispose { sweep.unbind() }
    }
    LifecycleStartEffect(sweep) {
        onStopOrDispose { sweep.clearRipples() }
    }
    Box(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned(sweep::updateLayout)
            .drawWithContent {
                val surfaceLayer = sweep.activeLayer
                if (surfaceLayer == null || surfaceLayer.isReleased) {
                    drawContent()
                } else {
                    // Record the unmasked page only. Reading density from the nested record
                    // scope can recurse through LayoutNodeDrawScope on Android.
                    surfaceLayer.record { this@drawWithContent.drawContent() }
                    sweep.onContentRecorded(surfaceLayer)
                    sweep.drawRipples(this, surfaceLayer)
                }
            },
    ) {
        Box(Modifier.fillMaxSize()) { content() }
    }
}
