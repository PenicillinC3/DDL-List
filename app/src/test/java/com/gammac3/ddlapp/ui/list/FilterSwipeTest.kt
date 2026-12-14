package com.gammac3.ddlapp.ui.list

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FilterSwipeTest {
    @Test
    fun `press outside a card or masthead can swipe without a group heading`() {
        val area = FilterSwipeArea()
        area.beginPress()
        assertTrue(area.canSwipe)
        area.excludePress()
        assertFalse(area.canSwipe)
    }

    @Test
    fun `an excluded start does not block the next press after a cancelled gesture`() {
        val area = FilterSwipeArea()
        area.beginPress()
        area.excludePress()
        area.beginPress()
        assertTrue(area.canSwipe)
    }

    @Test
    fun `swipes follow tab order in both directions and move only one step`() {
        assertEquals(DdlFilter.ACTIVE, DdlFilter.ALL.swipeTarget(-300f, 10f))
        assertEquals(DdlFilter.DONE, DdlFilter.ACTIVE.swipeTarget(-48f, 0f))
        assertEquals(DdlFilter.ACTIVE, DdlFilter.DONE.swipeTarget(100f, -12f))
        assertEquals(DdlFilter.ALL, DdlFilter.ACTIVE.swipeTarget(48f, 0f))
    }

    @Test
    fun `swipes stop at the first and last tabs and mirror in RTL`() {
        assertNull(DdlFilter.ALL.swipeTarget(80f, 0f))
        assertNull(DdlFilter.DONE.swipeTarget(-80f, 0f))
        assertEquals(DdlFilter.ACTIVE, DdlFilter.ALL.swipeTarget(80f, 0f, rtl = true))
        assertEquals(DdlFilter.ALL, DdlFilter.ACTIVE.swipeTarget(-80f, 0f, rtl = true))
    }

    @Test
    fun `taps short drags and vertical or diagonal scrolling keep the current filter`() {
        assertNull(DdlFilter.ACTIVE.swipeTarget(0f, 0f))
        assertNull(DdlFilter.ACTIVE.swipeTarget(-47f, 1f))
        assertNull(DdlFilter.ACTIVE.swipeTarget(80f, 140f))
        assertNull(DdlFilter.ACTIVE.swipeTarget(-80f, -80f))
    }
}
