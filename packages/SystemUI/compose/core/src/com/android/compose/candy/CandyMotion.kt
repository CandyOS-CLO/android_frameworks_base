/*
 * SPDX-FileCopyrightText: 2027 CandyOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.compose.candy

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MotionScheme

/**
 * The springs every CandyOS surface moves on.
 *
 * Things that move or change shape use a spatial spring. Large travel (slow) is damped the most, so
 * panels settle without wobbling, and small touch feedback (fast) the least. Colour and alpha use
 * an effects spring, which never overshoots.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
class CandyMotionScheme
private constructor(
    private val fastDamping: Float,
    private val fastStiffness: Float,
    private val defaultDamping: Float,
    private val defaultStiffness: Float,
    private val slowDamping: Float,
    private val slowStiffness: Float,
) : MotionScheme {
    override fun <T> fastSpatialSpec(): FiniteAnimationSpec<T> = spring(fastDamping, fastStiffness)

    override fun <T> defaultSpatialSpec(): FiniteAnimationSpec<T> =
        spring(defaultDamping, defaultStiffness)

    override fun <T> slowSpatialSpec(): FiniteAnimationSpec<T> = spring(slowDamping, slowStiffness)

    override fun <T> fastEffectsSpec(): FiniteAnimationSpec<T> = spring(1f, 3800f)

    override fun <T> defaultEffectsSpec(): FiniteAnimationSpec<T> = spring(1f, 1600f)

    override fun <T> slowEffectsSpec(): FiniteAnimationSpec<T> = spring(1f, 800f)

    companion object {
        private val Calm = CandyMotionScheme(1f, 1100f, 1f, 560f, 1f, 320f)
        private val Fluid = CandyMotionScheme(0.66f, 820f, 0.84f, 400f, 0.92f, 260f)
        private val Lively = CandyMotionScheme(0.5f, 760f, 0.7f, 420f, 0.86f, 280f)

        private val Stock = MotionScheme.expressive()

        /** The springs for the look that the user picked. */
        val current: MotionScheme
            get() =
                when {
                    CandyLook.isStock -> Stock
                    CandyLook.motion == CandyLook.MOTION_CALM -> Calm
                    CandyLook.motion == CandyLook.MOTION_LIVELY -> Lively
                    else -> Fluid
                }
    }
}
