package com.gammac3.ddlapp.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// 两套字面，一条分界：
// 西文一律 Timeless Serif Text，中文一律思源宋体（Source Han Serif SC）。
// 两份字体原样随包发布，运行时由 ScriptTypeface 逐字回退拼成一套字面
// （见 ScriptTypeface.kt）。只有 400 / 600 两档，层级靠字号与留白，不靠加粗。
// 设置 → 字体可切到系统黑体（FontMode.SANS）：整套字面换系统无衬线，字号与版式不变。

enum class FontMode { SERIF, SANS }

/** 当前字体档位，由 DdlAppTheme 按偏好提供；下面的字体令牌都按它取。 */
val LocalFontMode = staticCompositionLocalOf { FontMode.SERIF }

private val SerifUiFamily = FontFamily(
    scriptFont(FontWeight.W400),
    scriptFont(FontWeight.W500, faceWeight = 500),
    scriptFont(FontWeight.W600),
    scriptFont(FontWeight.W700),
)

private val SerifTitleFamily = FontFamily(
    scriptFont(FontWeight.W400, faceWeight = 400),
    scriptFont(FontWeight.W500, faceWeight = 500),
    scriptFont(FontWeight.W600, faceWeight = 400),
    scriptFont(FontWeight.W700, faceWeight = 400),
)

/** 界面正文与控件：宋体（默认）或系统黑体。 */
val UiFont: FontFamily
    @Composable get() = if (LocalFontMode.current == FontMode.SANS) FontFamily.SansSerif else SerifUiFamily

/** 编辑式标题：同一套字面，固定 400，不加粗。 */
val SerifFont: FontFamily
    @Composable get() = if (LocalFontMode.current == FontMode.SANS) FontFamily.SansSerif else SerifTitleFamily

/** 应用标题：宋体正体。 */
val TitleFont: FontFamily
    @Composable get() = SerifFont

/**
 * 版式页黑体：默认思源黑体（OFL，400/700 子集，assets/fonts/sans_*.otf）；
 * 「字体样式」选系统时整体回退系统无衬线，与其余字面一致。
 */
val SansFont: FontFamily
    @Composable get() {
        val assets = LocalContext.current.applicationContext.assets
        val bundled = remember(assets) {
            FontFamily(
                Font("fonts/sans_400.otf", assets, FontWeight.W400),
                Font("fonts/sans_700.otf", assets, FontWeight.W700),
            )
        }
        return if (LocalFontMode.current == FontMode.SANS) FontFamily.SansSerif else bundled
    }

/** 倒计时：数字按 tnum 等宽（调用处已开 fontFeatureSettings）。 */
val DataFont: FontFamily
    @Composable get() = UiFont

/** 卡片数字行：中文思源黑体 + 数字/符号等宽 Cascadia Mono（组合字面，见 ScriptTypeface.getMono）。 */
private val MonoFamily = FontFamily(
    monoFont(FontWeight.W400, faceWeight = 400),
    monoFont(FontWeight.W700, faceWeight = 700),
)

/** 「字体样式」选系统时，等宽组合也回退系统无衬线，不再混入随包字体。 */
val MonoFont: FontFamily
    @Composable get() = if (LocalFontMode.current == FontMode.SANS) FontFamily.SansSerif else MonoFamily

/** 日期/期限：衬线数字 + 思源宋体。 */
val FigureFont: FontFamily
    @Composable get() = SerifFont

private fun serifStyle(
    family: FontFamily,
    size: Int,
    lineHeight: Float,
    spacing: Double = 0.0,
) = TextStyle(
    fontFamily = family,
    fontWeight = FontWeight.W400,
    fontSize = size.sp,
    lineHeight = (size * lineHeight).sp,
    letterSpacing = spacing.sp,
)

/** 同一套字号/行高，只把字族整体换成等宽组合（Cascadia Mono + 思源黑体）。
 *  日期与时间选择器是 M3 组件、字族由 Typography 决定，只能在局部套这一份覆盖。 */
@Composable
fun monoTypography(): Typography {
    // 先把字族取出来：MonoFont 是 @Composable 的，不能在下面的局部函数里调用
    val mono = MonoFont
    return ddlTypography().let { b ->
        fun TextStyle.mono() = copy(fontFamily = mono)
        b.copy(
            displayLarge = b.displayLarge.mono(),
            displayMedium = b.displayMedium.mono(),
            displaySmall = b.displaySmall.mono(),
            headlineLarge = b.headlineLarge.mono(),
            headlineMedium = b.headlineMedium.mono(),
            headlineSmall = b.headlineSmall.mono(),
            titleLarge = b.titleLarge.mono(),
            titleMedium = b.titleMedium.mono(),
            titleSmall = b.titleSmall.mono(),
            bodyLarge = b.bodyLarge.mono(),
            bodyMedium = b.bodyMedium.mono(),
            bodySmall = b.bodySmall.mono(),
            labelLarge = b.labelLarge.mono(),
            labelMedium = b.labelMedium.mono(),
            labelSmall = b.labelSmall.mono(),
        )
    }
}

/** 全局基线：正文界面字，标题衬线字。字体档位切换时整体重建。 */
@Composable
fun ddlTypography(): Typography {
    val serif = SerifFont
    val ui = UiFont
    return Typography().let { base ->
        base.copy(
            displayLarge = serifStyle(serif, 48, 1.12f),
            displayMedium = serifStyle(serif, 40, 1.15f),
            displaySmall = serifStyle(serif, 34, 1.18f),
            headlineLarge = serifStyle(serif, 30, 1.2f),
            headlineMedium = serifStyle(serif, 26, 1.22f),
            headlineSmall = serifStyle(serif, 22, 1.25f),
            titleLarge = serifStyle(serif, 22, 1.25f),
            titleMedium = base.titleMedium.copy(fontFamily = ui, fontWeight = FontWeight.W600),
            titleSmall = base.titleSmall.copy(fontFamily = ui, fontWeight = FontWeight.W600),
            bodyLarge = base.bodyLarge.copy(fontFamily = ui),
            bodyMedium = base.bodyMedium.copy(fontFamily = ui),
            bodySmall = base.bodySmall.copy(fontFamily = ui),
            labelLarge = base.labelLarge.copy(fontFamily = ui),
            labelMedium = base.labelMedium.copy(fontFamily = ui),
            labelSmall = base.labelSmall.copy(fontFamily = ui),
        )
    }
}
