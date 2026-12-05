package com.gammac3.ddlapp.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.pow

// 纸卡投影：四边等距、无方向偏移，靠均匀模糊把卡片轻轻托起。
// Compose 的 Modifier.shadow 只做「往右下偏移」的拟物阴影，四边不对称，所以不用它。
//
// 也没有用 Paint.setShadowLayer / BlurMaskFilter：这两个在硬件加速画布上只对文字
// 可靠，画路径时在部分机型（尤其 API 26/27）直接不出图。这里改为叠一栅逐级外扩的
// 低透明度圆角矩形——纯填充绘制，任何 API 上都成立，边缘等距、无方向感。
// 层数越多过渡越平滑；在 10dp 模糊、6% 透明度下，16 层的色阶差肉眼不可见。

/** 是否处于暗色主题——按表面色明度判断，跟随 MaterialTheme 而非系统设置。 */
@Composable
private fun isDarkSurface(): Boolean =
    MaterialTheme.colorScheme.surface.luminance() < 0.5f

private val CardCorner = 18.dp

private const val ShadowLayers = 16

/**
 * 四边等距的柔和投影。需要在卡片外层留出阴影空间，否则会被父级裁剪。
 *
 * @param cornerRadius 卡片圆角，阴影轮廓随之圆角。
 * @param blurRadius 阴影外扩距离，四个方向相同。
 */
@Composable
fun Modifier.paperCardShadow(
    cornerRadius: Dp = CardCorner,
    blurRadius: Dp = 10.dp,
): Modifier {
    val dark = isDarkSurface()
    val shadowColor = if (dark) Color.Black else Color(0xFF5A4A30)
    val targetAlpha = if (dark) 0.22f else 0.06f
    val density = LocalDensity.current
    val radiusPx = with(density) { cornerRadius.toPx() }
    val blurPx = with(density) { blurRadius.toPx() }

    val perLayerAlpha =
        1f - (1f - targetAlpha).toDouble().pow(1.0 / ShadowLayers).toFloat()

    return this.drawBehind {
        for (i in 1..ShadowLayers) {
            val spread = blurPx * i / ShadowLayers
            drawRoundRect(
                color = shadowColor.copy(alpha = perLayerAlpha),
                topLeft = Offset(-spread, -spread),
                size = Size(size.width + spread * 2, size.height + spread * 2),
                cornerRadius = CornerRadius(radiusPx + spread, radiusPx + spread),
            )
        }
    }
}

@Composable
fun homeListCanvasColor(): Color =
    if (isDarkSurface()) MaterialTheme.colorScheme.background else HomeCanvas

@Composable
fun homeListCardColor(): Color =
    if (isDarkSurface()) paperCardColor() else HomeCard

/** 纸卡纸面：暗色提亮一档，让阴影有东西可衬。 */
@Composable
fun paperCardColor(): Color =
    if (isDarkSurface()) MaterialTheme.colorScheme.surfaceContainerHigh
    else MaterialTheme.colorScheme.surface
