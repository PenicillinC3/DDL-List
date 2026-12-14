package com.gammac3.ddlapp.ui.list

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlin.math.abs

private const val FilterSwipeDistanceDp = 48f
internal val CardMargin = 16.dp

// Android limits back-gesture exclusions per edge. Keep the outer strip available for Back.
internal fun Modifier.filterSwipeMargins(density: Density): Modifier = with(density) {
    val outer = 4.dp.toPx()
    val inner = CardMargin.toPx()
    val halfHeight = 100.dp.toPx()
    systemGestureExclusion { coordinates ->
        val center = coordinates.size.height / 2f
        Rect(outer, center - halfHeight, inner, center + halfHeight)
    }.systemGestureExclusion { coordinates ->
        val center = coordinates.size.height / 2f
        val width = coordinates.size.width
        Rect(width - inner, center - halfHeight, width - outer, center + halfHeight)
    }
}

internal fun DdlFilter.swipeTarget(dxDp: Float, dyDp: Float, rtl: Boolean = false): DdlFilter? {
    if (abs(dxDp) < FilterSwipeDistanceDp || abs(dxDp) <= abs(dyDp)) return null
    val forward = if (rtl) dxDp > 0 else dxDp < 0
    return DdlFilter.entries.getOrNull(ordinal + if (forward) 1 else -1)
}

/** One per home screen. Compose hit testing accounts for scrolling, placement animations and overlays. */
internal class FilterSwipeArea {
    var canSwipe = true
        private set

    fun beginPress() {
        canSwipe = true
    }

    fun excludePress() {
        canSwipe = false
    }

    val exclude = Modifier.pointerInput(this) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            excludePress()
        }
    }

    fun detect(filter: DdlFilter, rtl: Boolean, onSelect: (DdlFilter) -> Unit): Modifier =
        Modifier.pointerInput(this, filter, rtl, onSelect) {
            awaitEachGesture {
                // Initial travels down the tree. Hit children mark the press on Main before it returns here.
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                beginPress()
                val press = awaitPointerEvent(PointerEventPass.Main)
                if (!canSwipe || press.changes.size != 1) return@awaitEachGesture

                var horizontal = false
                while (true) {
                    // Claim only horizontal drags, before a tab or button can interpret one as a tap.
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.singleOrNull() ?: return@awaitEachGesture
                    if (change.id != down.id || change.isConsumed) return@awaitEachGesture
                    val delta = change.position - down.position
                    if (!change.pressed) {
                        if (horizontal) {
                            filter.swipeTarget(delta.x / density, delta.y / density, rtl)?.let(onSelect)
                        }
                        return@awaitEachGesture
                    }
                    if (!horizontal) {
                        if (delta.getDistance() < viewConfiguration.touchSlop) continue
                        if (abs(delta.x) <= abs(delta.y)) return@awaitEachGesture
                        horizontal = true
                    }
                    change.consume()
                }
            }
        }
}
