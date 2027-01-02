/*
 * SPDX-FileCopyrightText: 2027 CandyOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.compose.candy

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/** How much light a glazed surface catches. */
enum class GlazeStrength(internal val sheen: Float, internal val edge: Float) {
    /** A surface at rest: only a hairline of light along its top edge. */
    Rest(sheen = 0.03f, edge = 0.14f),

    /** A surface that is on, or that the user is holding. */
    Lit(sheen = 0.20f, edge = 0.42f),
}

/**
 * Light falling on a hard sugar surface: a soft sheen over the upper half and a bright upper edge.
 *
 * It is two gradients drawn behind the content. There is no blur, no shader and no extra layer, and
 * nothing is redrawn while the surface stays still.
 */
fun Modifier.candyGlaze(shape: Shape, strength: GlazeStrength): Modifier = drawWithCache {
    if (!CandyLook.glaze || size.minDimension <= 0f) {
        return@drawWithCache onDrawBehind {}
    }
    val sheen =
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = strength.sheen),
            0.55f to Color.Transparent,
        )
    val edge =
        Brush.verticalGradient(
            0f to Color.White.copy(alpha = strength.edge),
            0.45f to Color.White.copy(alpha = strength.edge * 0.15f),
            1f to Color.Transparent,
        )
    // The container clips the outer half of the stroke.
    val stroke = Stroke(width = 1.5.dp.toPx())
    onDrawBehind {
        // Made here so that a corner on a spring only redraws, and the gradients are kept.
        val outline = shape.createOutline(size, layoutDirection, this)
        drawOutline(outline, sheen)
        drawOutline(outline, edge, style = stroke)
    }
}
