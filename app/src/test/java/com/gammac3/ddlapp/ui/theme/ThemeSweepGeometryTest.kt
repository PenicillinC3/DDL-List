package com.gammac3.ddlapp.ui.theme

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Test

class ThemeSweepGeometryTest {
    @Test
    fun `radius reaches the farthest screen corner at completion`() {
        assertEquals(500f, themeSweepRadius(300f, 400f, Offset(0f, 0f), 1f), 0.001f)
    }

    @Test
    fun `radius is zero at animation start`() {
        assertEquals(0f, themeSweepRadius(300f, 400f, Offset(150f, 200f), 0f), 0.001f)
    }
}
