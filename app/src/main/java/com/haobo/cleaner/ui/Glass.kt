package com.haobo.cleaner.ui

import android.view.View
import androidx.compose.foundation.clickable
import androidx.compose.runtime.remember
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.liquidglass.LiquidGlassView

/**
 * 液态玻璃面板（View 版 Liquid Glass 2.0）：
 * 真正的高斯模糊 + 边缘折射 + 色散，API 33+ 走透镜管线，低版本自动降级为模糊玻璃。
 */
@Composable
fun GlassPanel(
    backdrop: View,
    modifier: Modifier = Modifier,
    corner: Dp = 22.dp,
    tint: Long = 0x33FFFFFF,
    dispersion: Float = 0.20f,
    fillContent: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val radiusPx = with(LocalDensity.current) { corner.toPx() }
    Box(modifier = modifier) {
        AndroidView(
            modifier = Modifier.matchParentSize(),
            factory = { ctx ->
                LiquidGlassView(ctx).apply {
                    cornerRadius = radiusPx
                    blurAmount = 0.08f
                    saturation = 145f
                    glassTint = tint.toInt()
                    bevelWidth = radiusPx * 0.85f
                    refractionHeight = radiusPx * 1.15f
                    dispersionStrength = dispersion
                    enablePressEffect = false
                    isClickable = false
                    isFocusable = false
                    backdropSource = backdrop
                }
            },
        )
        Box(
            modifier = if (fillContent) Modifier.matchParentSize() else Modifier.fillMaxWidth(),
            content = content,
        )
        if (onClick != null) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onClick,
                    ),
            )
        }
    }
}
