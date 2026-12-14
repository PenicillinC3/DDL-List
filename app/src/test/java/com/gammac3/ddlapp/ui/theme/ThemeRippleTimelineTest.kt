package com.gammac3.ddlapp.ui.theme

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeRippleTimelineTest {
    @Test
    fun `a returning theme keeps one frame reservation until the last wave ends`() {
        val bytes = snapshotBytes(1440, 3168)
        val first = ThemeRipple(1L, "light", Offset.Zero, draw = 7L, reservedBytes = bytes)
        val reused = ThemeRipple(3L, "light", Offset(50f, 60f), draw = 7L)
        val timeline = RippleTimeline<String>().add(first).add(reused).remove(1L)

        assertFalse(timeline.canReserve(8L, bytes, bytes))
        assertTrue(timeline.remove(3L).canReserve(8L, bytes, bytes))
    }

    @Test
    fun `a second tap before the next draw cannot label the first page with the new mode`() {
        val first = ThemeRipple(1L, "light", Offset.Zero, draw = 1L, sourceMode = ThemeMode.LIGHT)
        val next = ThemeRipple(2L, "light", Offset(30f, 10f), draw = 1L, sourceMode = ThemeMode.DARK)
        val timeline = RippleTimeline<String>().add(first).add(next)

        assertEquals(ThemeMode.LIGHT, timeline.ripples.last().sourceMode)
        assertEquals(Offset(30f, 10f), timeline.ripples.last().origin)
    }

    @Test
    fun `status bar follows the wave that has reached the top of the display`() {
        val size = IntSize(600, 800)
        val first = ThemeRipple(1L, "day", Offset(300f, 400f), progress = 0.7f, sourceMode = ThemeMode.LIGHT)
        val second = ThemeRipple(2L, "night", Offset(0f, 400f), progress = 0.2f, sourceMode = ThemeMode.DARK)
        val state = RippleTimeline(listOf(first, second))
        val top = Offset(300f, 0f)
        assertEquals(ThemeMode.LIGHT, state.sourceAt(top, size))
        assertEquals(ThemeMode.DARK, state.advance(1L, 0.9f).sourceAt(top, size))
        assertEquals(null, state.advance(2L, 0.9f).sourceAt(top, size))
        assertEquals(null, RippleTimeline<String>().sourceAt(top, size))
    }

    @Test
    fun `effect keys remain stable when composition rebuilds layer lists`() {
        val owner = Any()
        val contentLayer = Any()
        val captureLayer = Any()
        val before = themeSweepEffectKeys(owner, listOf(contentLayer), listOf(captureLayer))
        val after = themeSweepEffectKeys(owner, listOf(contentLayer), listOf(captureLayer))

        assertArrayEquals(before, after)
        assertSame(owner, after[0])
        assertSame(contentLayer, after[1])
        assertSame(captureLayer, after[2])
    }

    @Test
    fun `high density readback is sized before bitmap allocation`() {
        val source = IntSize(1440, 3168)
        val budget = 6L * 1024 * 1024
        val target = snapshotSize(source, budget)

        assertTrue(snapshotBytes(target.width, target.height) <= budget)
        assertEquals(source.width.toFloat() / source.height, target.width.toFloat() / target.height, 0.002f)
        assertEquals(IntSize(1, 1), snapshotSize(IntSize(2000, 1), 4L))
        assertEquals(IntSize.Zero, snapshotSize(IntSize(2000, 1), 3L))
    }

    @Test
    fun `1440p display snapshot remains full resolution within per-ripple budget`() {
        val source = IntSize(1440, 3168)
        val perRippleBudget = 20L * 1024 * 1024

        assertEquals(source, snapshotSize(source, perRippleBudget))
        assertEquals(18_247_680L, snapshotBytes(source.width, source.height))
    }

    @Test
    fun `four rapid clicks keep independent origins and progress`() {
        var timeline = RippleTimeline<String>()
        timeline = timeline.add(ThemeRipple(1L, "frame-1", Offset(10f, 20f)))
        timeline = timeline.add(ThemeRipple(2L, "frame-2", Offset(30f, 40f)))
        timeline = timeline.add(ThemeRipple(3L, "frame-3", Offset(50f, 60f)))
        timeline = timeline.add(ThemeRipple(4L, "frame-4", Offset(70f, 80f)))

        timeline = timeline.advance(1L, 0.25f)
        timeline = timeline.advance(3L, 0.75f)

        assertEquals(listOf(1L, 2L, 3L, 4L), timeline.ripples.map { it.id })
        assertEquals(listOf(Offset(10f, 20f), Offset(30f, 40f), Offset(50f, 60f), Offset(70f, 80f)),
            timeline.ripples.map { it.origin })
        assertEquals(listOf(0.25f, 0f, 0.75f, 0f), timeline.ripples.map { it.progress })
        assertEquals(listOf("frame-1", "frame-2", "frame-3", "frame-4"),
            timeline.ripples.map { it.frame })
    }

    @Test
    fun `captures completing out of click order keep each ripple in click order`() {
        var timeline = RippleTimeline<String>()
            .add(ThemeRipple(1L, null, Offset(10f, 20f), draw = 11L))
            .add(ThemeRipple(2L, null, Offset(30f, 40f), draw = 12L))
            .add(ThemeRipple(3L, null, Offset(50f, 60f), draw = 13L))

        timeline = timeline.attach(13L, "third")
            .attach(11L, "first")
            .attach(12L, "second")
            .advance(3L, 0.2f)
            .advance(1L, 0.8f)

        assertEquals(listOf(1L, 2L, 3L), timeline.ripples.map { it.id })
        assertEquals(listOf("first", "second", "third"), timeline.ripples.map { it.frame })
        assertEquals(listOf(0.8f, 0f, 0.2f), timeline.ripples.map { it.progress })
    }

    @Test
    fun `the previous live page keeps expanding when its snapshot is ready`() {
        val timeline = RippleTimeline<String>()
            .add(ThemeRipple(1L, "first-composite", Offset(10f, 20f), progress = 0.6f))
            .add(ThemeRipple(2L, null, Offset(30f, 40f)))

        assertEquals(null, timeline.ripples.last().frame)
        val captured = timeline.attach(2L, "second-composite")

        fun layers(state: RippleTimeline<String>) = buildList {
            state.forEachLayer { source, clip -> add((source?.frame ?: "live") to clip?.progress) }
        }
        assertEquals(listOf("first-composite" to null, "second-composite" to 0.6f, "live" to 0f), layers(captured))
        val advanced = captured.advance(1L, 0.8f).advance(2L, 0.3f)
        assertEquals(listOf("first-composite" to null, "second-composite" to 0.8f, "live" to 0.3f), layers(advanced))
        assertEquals(listOf("second-composite" to null, "live" to 0.3f), layers(advanced.remove(1L)))
    }

    @Test
    fun `pending captures keep their place and the newest circle reveals live content`() {
        val timeline = RippleTimeline<String>()
            .add(ThemeRipple(1L, "first-composite", Offset(10f, 20f), progress = 0.7f))
            .add(ThemeRipple(2L, "second-composite", Offset(30f, 40f), progress = 0.2f))
            .add(ThemeRipple(3L, null, Offset(50f, 60f)))

        val order = buildList {
            timeline.forEachLayer { source, clip -> add(source?.id to clip?.id) }
        }
        assertEquals(listOf(1L to null, 2L to 1L, 3L to 2L, null to 3L), order)
    }

    @Test
    fun `adding a ripple preserves progress of earlier ripples`() {
        val earlier = ThemeRipple(1L, "earlier", Offset(10f, 20f), progress = 0.4f)
        val timeline = RippleTimeline(listOf(earlier))
            .add(ThemeRipple(2L, "later", Offset(30f, 40f)))

        assertSame(earlier, timeline.ripples[0])
        assertEquals(0.4f, timeline.ripples[0].progress)
        assertEquals(0f, timeline.ripples[1].progress)
    }

    @Test
    fun `completing an older ripple leaves newer ripple intact`() {
        val newer = ThemeRipple(2L, "newer", Offset(30f, 40f), progress = 0.2f)
        val timeline = RippleTimeline(
            listOf(
                ThemeRipple(1L, "older", Offset(10f, 20f), progress = 1f),
                newer,
            ),
        ).remove(1L)

        assertEquals(listOf(newer), timeline.ripples)
        assertEquals(0.2f, timeline.ripples.single().progress)
    }

    @Test
    fun `unknown or already removed ripple updates cannot affect current state`() {
        val active = ThemeRipple(2L, "active", Offset(30f, 40f), progress = 0.2f)
        val timeline = RippleTimeline(listOf(active))

        assertSame(timeline, timeline.advance(1L, 0.9f))
        assertSame(timeline, timeline.remove(1L))
        assertNotSame(timeline, timeline.advance(2L, 0.6f))
        assertEquals(0.6f, timeline.advance(2L, 0.6f).ripples.single().progress)
    }

    @Test
    fun `same draw shares one allocation without sharing progress or origin`() {
        val bytes = snapshotBytes(100, 100)
        val first = ThemeRipple<String>(1L, null, Offset(10f, 20f), draw = 7L, reservedBytes = bytes)
        val second = first.copy(id = 2L, origin = Offset(50f, 30f))
        val timeline = RippleTimeline(listOf(first, second))

        assertTrue(timeline.canReserve(7L, bytes, bytes))
        assertFalse(timeline.canReserve(8L, bytes, bytes))
        val captured = timeline.attach(7L, "one snapshot").advance(2L, 0.5f)
        assertSame(captured.ripples[0].frame, captured.ripples[1].frame)
        assertEquals(listOf(0f, 0.5f), captured.ripples.map { it.progress })
        assertFalse(captured.remove(1L).canReserve(8L, bytes, bytes))
    }

    @Test
    fun `cancelled capture cannot attach to a later click from another draw`() {
        val old = ThemeRipple<String>(1L, null, Offset.Zero)
        val latest = ThemeRipple(2L, "latest", Offset(10f, 20f))
        val timeline = RippleTimeline(listOf(old, latest)).remove(old.id)

        assertSame(timeline, timeline.attach(old.draw, "stale"))
        assertEquals(listOf(latest), timeline.ripples)
    }

    @Test
    fun `zero size reserves no bitmap and failed capture frees its reservation`() {
        val bytes = snapshotBytes(100, 100)
        val pending = ThemeRipple<String>(1L, null, Offset.Zero, reservedBytes = bytes)
        val timeline = RippleTimeline(listOf(pending))

        assertFalse(RippleTimeline<String>().canReserve(1L, snapshotBytes(100, 0), bytes))
        assertFalse(timeline.canReserve(2L, bytes, bytes))
        assertTrue(timeline.remove(pending.id).canReserve(2L, bytes, bytes))
    }
}
