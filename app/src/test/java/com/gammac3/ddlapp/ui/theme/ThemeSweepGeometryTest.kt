package com.gammac3.ddlapp.ui.theme

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Test

class ThemeSweepGeometryTest {
    @Test
    fun `circle boundary follows the reference without a density sized halo`() {
        assertEquals(500f, themeSweepRadius(300f, 400f, Offset.Zero, 1f), 0.001f)
        assertEquals(250f, themeSweepRadius(300f, 400f, Offset.Zero, 0.5f), 0.001f)
    }

    @Test
    fun `completed sweep reaches the opposite corner from a noncentral tap`() {
        assertEquals(500f, themeSweepRadius(375f, 500f, Offset(75f, 400f), 1f), 0.001f)
    }

    @Test
    fun `out of bounds coordinates are clipped to the screen`() {
        assertEquals(500f, themeSweepRadius(300f, 400f, Offset(-1f, 401f), 1f), 0.001f)
    }

    @Test
    fun `radius is zero at animation start`() {
        assertEquals(0f, themeSweepRadius(300f, 400f, Offset(150f, 200f), 0f), 0.001f)
    }
}
