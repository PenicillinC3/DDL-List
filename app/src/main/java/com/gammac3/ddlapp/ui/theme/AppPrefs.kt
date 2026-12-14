package com.gammac3.ddlapp.ui.theme

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 深色模式三档：跟随系统 / 始终浅色 / 始终深色。 */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** 界面偏好：深色模式与字体两档，存 SharedPreferences，用 StateFlow 驱动主题即时重组。 */
object AppPrefs {
    private const val NAME = "ddl_settings"
    private const val KEY_THEME = "theme_mode"
    private const val KEY_FONT = "font_mode"

    private var prefs: SharedPreferences? = null

    private val _themeMode = MutableStateFlow(ThemeMode.SYSTEM)
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _fontMode = MutableStateFlow(FontMode.SERIF)
    val fontMode: StateFlow<FontMode> = _fontMode.asStateFlow()

    /** 在 Application.onCreate 里调用一次；读不到或值非法时退回默认档。 */
    fun init(context: Context) {
        val p = context.applicationContext.getSharedPreferences(NAME, Context.MODE_PRIVATE)
        prefs = p
        _themeMode.value = ThemeMode.entries
            .firstOrNull { it.name == p.getString(KEY_THEME, null) } ?: ThemeMode.SYSTEM
        _fontMode.value = FontMode.entries
            .firstOrNull { it.name == p.getString(KEY_FONT, null) } ?: FontMode.SERIF
    }

    fun setThemeMode(mode: ThemeMode, beforeChange: () -> Unit = {}) {
        if (_themeMode.value == mode) return
        beforeChange()
        _themeMode.value = mode
        prefs?.edit()?.putString(KEY_THEME, mode.name)?.apply()
    }

    fun setFontMode(mode: FontMode) {
        _fontMode.value = mode
        prefs?.edit()?.putString(KEY_FONT, mode.name)?.apply()
    }
}
