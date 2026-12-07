package com.gammac3.ddlapp.ui.list

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.gammac3.ddlapp.ui.theme.homeListCanvasColor

/**
 * 悬浮磨砂头部：把滚动内容的图形层在本区域用逐级增大的半径重绘，
 * 每层再叠一条向下渐隐的遮罩，滚上来的内容在顶部被「磨」成渐进高斯模糊，
 * 底部边缘自然淡出、无分隔线。Android 12 以下 blur 不生效，自动退化为渐隐。
 *
 * @param contentLayer 页面滚动内容录制的图形层（drawWithContent 里 record）。
 * @param headerHeight 头部自身高度（含状态栏），由调用方实测传入。
 * @param invalidate 供两侧探针：绘制时调用一次，读滚动位置等快照状态以驱动重绘，
 *   否则磨砂层会停在旧纹理。
 */
@Composable
fun FrostedHeader(
    contentLayer: GraphicsLayer,
    headerHeight: Dp,
    modifier: Modifier = Modifier,
    invalidate: () -> Unit = {},
    content: @Composable () -> Unit,
) {
    val fadeHeight = 22.dp
    val stripHeight = headerHeight + fadeHeight
    val tint = homeListCanvasColor()
    // 高度占比、模糊半径、遮罩实心段占比（越往上层越糊、实心段越短）
    val bands = listOf(
        Triple(1.00f, 1.5.dp, 0.60f),
        Triple(0.70f, 5.dp, 0.42f),
        Triple(0.48f, 10.dp, 0.30f),
        Triple(0.32f, 18.dp, 0.22f),
    )
    Box(modifier.fillMaxWidth()) {
        bands.forEach { (hFrac, radius, solid) ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(stripHeight * hFrac)
                    .clipToBounds()
                    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                    .drawWithContent {
                        drawContent()
                        drawRect(
                            brush = Brush.verticalGradient(
                                0f to Color.Black,
                                solid to Color.Black,
                                1f to Color.Transparent,
                            ),
                            blendMode = BlendMode.DstIn,
                        )
                    }
                    .blur(radius, BlurredEdgeTreatment.Rectangle)
                    .drawBehind {
                        // 读一下滚动/内容状态：内容每动一像素都让这层重绘，纹理不滞后
                        invalidate()
                        drawLayer(contentLayer)
                    },
            )
        }
        // 画布色霜面：头部段内半透明遮住模糊纹理，向下渐隐到画布本体
        Box(
            Modifier
                .fillMaxWidth()
                .height(stripHeight)
                .drawBehind {
                    val headerFrac = headerHeight / stripHeight
                    drawRect(
                        brush = Brush.verticalGradient(
                            0f to tint.copy(alpha = 0.55f),
                            headerFrac * 0.75f to tint.copy(alpha = 0.30f),
                            headerFrac to Color.Transparent,
                        ),
                    )
                },
        )
        content()
    }
}
