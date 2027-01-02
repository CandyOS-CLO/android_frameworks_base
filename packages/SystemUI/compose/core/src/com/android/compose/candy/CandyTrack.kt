/*
 * SPDX-FileCopyrightText: 2027 CandyOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.compose.candy

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * A slider track filled like a jar of syrup.
 *
 * The fill has no thumb. Its surface lags behind a fast drag and then sloshes level again. Only the
 * draw phase reads the value, so a drag doesn't recompose or lay out anything.
 *
 * @param fraction how full the track is, from 0 to 1
 * @param isVertical whether it fills from the bottom up instead of from the start
 * @param interactionSource shows a ring when the slider has keyboard focus
 */
@Composable
fun CandyTrack(
    fraction: () -> Float,
    activeColor: Color,
    inactiveColor: Color,
    interactionSource: InteractionSource,
    modifier: Modifier = Modifier,
    isVertical: Boolean = false,
    cornerSize: Dp = 20.dp,
) {
    val currentFraction by rememberUpdatedState(fraction)
    val trailing = remember { Animatable(fraction()) }
    LaunchedEffect(trailing) {
        snapshotFlow { currentFraction() }
            .collect {
                if (CandyLook.motion == CandyLook.MOTION_CALM) {
                    trailing.snapTo(it)
                } else {
                    // Each run takes over the speed of the one it replaces.
                    launch { trailing.animateTo(it, SloshSpring) }
                }
            }
    }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val focusColor = MaterialTheme.colorScheme.secondary

    Spacer(
        modifier.drawWithCache {
            val corner = cornerSize.toPx().coerceAtMost(size.minDimension / 2f)
            val jar = Path().apply { addRoundRect(RoundRect(size.toRect(), CornerRadius(corner))) }
            val syrup = Path()
            val sheen = sheenBrush(size, isVertical)
            val edge =
                Brush.verticalGradient(
                    0f to Color.White.copy(alpha = 0.16f),
                    0.4f to Color.Transparent,
                )
            val edgeStroke = Stroke(1.5.dp.toPx())
            val focusStroke = Stroke(4.dp.toPx())
            val length = if (isVertical) size.height else size.width
            val breadth = if (isVertical) size.width else size.height

            onDrawBehind {
                val level = currentFraction().coerceIn(0f, 1f)
                val slosh =
                    if (CandyLook.motion == CandyLook.MOTION_CALM) {
                        0f
                    } else {
                        val limit = breadth * MAX_SLOSH
                        ((trailing.value - level) * length).coerceIn(-limit, limit)
                    }
                syrup.fillTo(level * length, slosh, size, isVertical)

                mirrorIf(!isVertical && layoutDirection == LayoutDirection.Rtl) {
                    clipPath(jar) {
                        drawRect(inactiveColor)
                        if (level > 0f) {
                            drawPath(syrup, activeColor)
                            if (CandyLook.glaze) drawPath(syrup, sheen)
                        }
                        if (CandyLook.glaze) drawPath(jar, edge, style = edgeStroke)
                        if (isFocused) drawPath(jar, focusColor, style = focusStroke)
                    }
                }
            }
        }
    )
}

private inline fun DrawScope.mirrorIf(mirror: Boolean, block: DrawScope.() -> Unit) {
    if (mirror) scale(scaleX = -1f, scaleY = 1f) { block() } else block()
}

/** Light runs along the length of the track, close to one side of it. */
private fun sheenBrush(size: Size, isVertical: Boolean): Brush {
    val stops =
        arrayOf(
            0f to Color.White.copy(alpha = 0.10f),
            0.22f to Color.White.copy(alpha = 0.24f),
            0.6f to Color.Transparent,
        )
    return if (isVertical) {
        Brush.horizontalGradient(*stops, startX = 0f, endX = size.width)
    } else {
        Brush.verticalGradient(*stops, startY = 0f, endY = size.height)
    }
}

/** Fills up to [level] pixels, with the middle of the surface pushed out by [slosh] pixels. */
private fun Path.fillTo(level: Float, slosh: Float, size: Size, isVertical: Boolean) {
    rewind()
    if (isVertical) {
        val y = size.height - level
        moveTo(0f, size.height)
        lineTo(0f, y)
        cubicTo(size.width * 0.3f, y - slosh, size.width * 0.7f, y - slosh, size.width, y)
        lineTo(size.width, size.height)
    } else {
        moveTo(0f, 0f)
        lineTo(level, 0f)
        cubicTo(level + slosh, size.height * 0.3f, level + slosh, size.height * 0.7f, level, size.height)
        lineTo(0f, size.height)
    }
    close()
}

private val SloshSpring =
    spring(dampingRatio = 0.38f, stiffness = 260f, visibilityThreshold = 0.001f)

/** The furthest the surface bulges, as a part of the track's breadth. */
private const val MAX_SLOSH = 0.3f
