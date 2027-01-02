/*
 * SPDX-FileCopyrightText: 2027 CandyOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.compose.candy

import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * CandyOS shapes.
 *
 * At rest a surface is evenly round. When it is on, two opposite corners pinch in, like the twist of
 * a sweet wrapper. The twist is the one silhouette that marks something as on.
 */
object CandyShapes {
    /** The corners that stay full on a twisted surface. */
    val TwistFull = 30.dp

    /** The corners that pinch in on a twisted surface. */
    val TwistPinch = 14.dp

    /** The corner scale for cards, dialogs and sheets, for the look that the user picked. */
    val scale: Shapes
        get() = if (CandyLook.isStock) StockScale else CandyScale

    private val StockScale = Shapes()

    private val CandyScale =
        Shapes(
            extraSmall = RoundedCornerShape(8.dp),
            small = RoundedCornerShape(12.dp),
            medium = RoundedCornerShape(18.dp),
            large = RoundedCornerShape(24.dp),
            extraLarge = RoundedCornerShape(34.dp),
        )

    /**
     * A shape whose corners are read while drawing, so that animating them doesn't recompose. Full
     * corners are at the top start and bottom end.
     */
    fun twist(full: () -> Dp, pinch: () -> Dp): RoundedCornerShape {
        val fullCorner = DynamicCorner(full)
        val pinchCorner = DynamicCorner(pinch)
        return RoundedCornerShape(
            topStart = fullCorner,
            topEnd = pinchCorner,
            bottomEnd = fullCorner,
            bottomStart = pinchCorner,
        )
    }

    private class DynamicCorner(private val radius: () -> Dp) : CornerSize {
        // A lively spring can pass zero on its way in.
        override fun toPx(shapeSize: Size, density: Density): Float =
            with(density) { radius().toPx().coerceAtLeast(0f) }
    }
}
