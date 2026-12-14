package com.gammac3.ddlapp.ui.list

import org.junit.Assert.assertEquals
import org.junit.Test

class FilterHeaderPositionTest {
    @Test
    fun `initial placement and an unmeasured restored list respect the title inset`() {
        assertEquals(80, filterHeaderTop(80, 40, null, 0, 0))
        assertEquals(65, filterHeaderTop(80, 40, null, 0, 15))
    }

    @Test
    fun `anchor keeps moving through the title when content padding changes the first visible index`() {
        assertEquals(40, filterHeaderTop(80, 40, -40, 0, 40))
        assertEquals(39, filterHeaderTop(80, 40, -41, 1, 0))
        assertEquals(-39, filterHeaderTop(80, 40, -119, 2, 0))
    }

    @Test
    fun `block leaves the viewport smoothly and returns with its anchor`() {
        assertEquals(-40, filterHeaderTop(80, 40, null, 2, 0))
        assertEquals(-39, filterHeaderTop(80, 40, -119, 2, 0))
        assertEquals(80, filterHeaderTop(80, 40, 0, 0, 0))
    }
}
