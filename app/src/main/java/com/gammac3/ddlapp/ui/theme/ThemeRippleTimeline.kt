package com.gammac3.ddlapp.ui.theme

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import kotlin.math.sqrt

/** Each click advances independently. Clicks between draws can share the same snapshot. */
internal data class ThemeRipple<T>(
    val id: Long,
    val frame: T?,
    val origin: Offset,
    val progress: Float = 0f,
    val draw: Long = id,
    val reservedBytes: Long = 0L,
    val sourceMode: ThemeMode = ThemeMode.SYSTEM,
)

/** Individual stable layer objects are effect keys, never the transient lists holding them. */
internal fun themeSweepEffectKeys(
    owner: Any,
    contentLayers: List<Any>,
    captureLayers: List<Any>,
): Array<Any?> = arrayOf(owner, *contentLayers.toTypedArray(), *captureLayers.toTypedArray())

/** Pure state transitions shared by ThemeSweep and its JVM tests. */
internal data class RippleTimeline<T>(val ripples: List<ThemeRipple<T>> = emptyList()) {
    fun add(ripple: ThemeRipple<T>): RippleTimeline<T> {
        require(ripples.none { it.id == ripple.id }) { "Ripple ids must be unique" }
        val shared = ripples.firstOrNull { it.draw == ripple.draw }
        // Every reference carries the reservation. The budget counts each distinct draw once.
        val next = if (shared == null) ripple else ripple.copy(
            frame = shared.frame,
            reservedBytes = shared.reservedBytes,
            sourceMode = shared.sourceMode,
        )
        return copy(ripples = ripples + next)
    }

    fun advance(id: Long, progress: Float): RippleTimeline<T> {
        val index = ripples.indexOfFirst { it.id == id }
        if (index < 0) return this
        return copy(
            ripples = ripples.toMutableList().apply {
                this[index] = this[index].copy(progress = progress.coerceIn(0f, 1f))
            },
        )
    }

    /**
     * Draw the initial page, then reveal each destination inside its own growing circle.
     * A second click turns the previous live page into a snapshot, keeping its mask moving.
     * A null source is live content. A null clip is the full background.
     */
    inline fun forEachLayer(draw: (source: ThemeRipple<T>?, clip: ThemeRipple<T>?) -> Unit) {
        var clip: ThemeRipple<T>? = null
        for (source in ripples) {
            draw(source, clip)
            clip = source
        }
        draw(null, clip)
    }

    // System bar icons are outside the Compose canvas. Sample the page under each bar
    // with the same clip order as the renderer. Null delegates to the live theme.
    fun sourceAt(point: Offset, size: IntSize): ThemeMode? {
        var visible: ThemeMode? = null
        forEachLayer { source, clip ->
            if (clip == null || (point - clip.origin).getDistance() <=
                themeSweepRadius(size.width.toFloat(), size.height.toFloat(), clip.origin, clip.progress)
            ) {
                visible = source?.sourceMode
            }
        }
        return visible
    }

    fun attach(draw: Long, frame: T): RippleTimeline<T> =
        if (ripples.none { it.draw == draw && it.frame == null }) this
        else copy(ripples = ripples.map {
            if (it.draw == draw && it.frame == null) it.copy(frame = frame) else it
        })

    fun canReserve(draw: Long, bytes: Long, budget: Long): Boolean =
        bytes > 0 && (ripples.any { it.draw == draw } ||
            bytes <= budget - ripples.distinctBy { it.draw }.sumOf { it.reservedBytes })

    fun remove(id: Long): RippleTimeline<T> {
        val remaining = ripples.filterNot { it.id == id }
        return if (remaining.size == ripples.size) this else copy(ripples = remaining)
    }
}

internal fun snapshotBytes(width: Int, height: Int): Long =
    if (width > 0 && height > 0) width.toLong() * height * 4L else 0L

/** Scale the recorded layer before readback so full-size bitmaps aren't allocated on high-DPI screens. */
internal fun snapshotSize(source: IntSize, byteLimit: Long): IntSize {
    val bytes = snapshotBytes(source.width, source.height)
    if (bytes == 0L || byteLimit < 4L) return IntSize.Zero
    if (bytes <= byteLimit) return source

    val scale = sqrt(byteLimit.toDouble() / bytes)
    val pixels = byteLimit / 4
    val width = (source.width * scale).toInt().coerceIn(1, pixels.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
    val maxHeight = (pixels / width).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    val height = (source.height * scale).toInt().coerceIn(1, maxHeight)
    return IntSize(width, height)
}
