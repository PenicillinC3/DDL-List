package com.gammac3.ddlapp.ui.theme

import androidx.compose.ui.geometry.Offset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class AppPrefsThemeTest {
    @Test
    fun `rapid selections commit immediately and late capture cannot restore an earlier theme`() {
        val initial = AppPrefs.themeMode.value
        try {
            AppPrefs.setThemeMode(ThemeMode.SYSTEM)
            var timeline = RippleTimeline<String>()
            val choices = listOf(ThemeMode.LIGHT, ThemeMode.DARK, ThemeMode.LIGHT)
            choices.forEachIndexed { index, mode ->
                val id = index + 1L
                AppPrefs.setThemeMode(mode) {
                    assertEquals(choices.getOrElse(index - 1) { ThemeMode.SYSTEM }, AppPrefs.themeMode.value)
                    timeline = timeline.add(ThemeRipple(id, null, Offset(id.toFloat(), 0f)))
                }
                assertEquals(mode, AppPrefs.themeMode.value)
            }

            timeline = timeline.attach(3L, "newest").remove(1L)
            assertSame(timeline, timeline.attach(1L, "late"))
            assertEquals(ThemeMode.LIGHT, AppPrefs.themeMode.value)
            assertEquals(listOf(2L, 3L), timeline.ripples.map { it.id })
        } finally {
            AppPrefs.setThemeMode(initial)
        }
    }
}
