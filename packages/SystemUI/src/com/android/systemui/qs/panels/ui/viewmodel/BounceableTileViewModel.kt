/*
 * Copyright (C) 2024 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.systemui.qs.panels.ui.viewmodel

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.spring
import androidx.compose.ui.unit.dp
import com.android.compose.animation.Bounceable
import com.android.compose.animation.BounceableImpl

class BounceableTileViewModel(
    private val containerBounceable: BounceableImpl = BounceableImpl(BounceSize)
) : Bounceable by containerBounceable {
    private val animatableIconBounceScale = Animatable(1f)
    private val animatableTextBounceScale = Animatable(1f)

    val iconBounceScale: Float
        get() = animatableIconBounceScale.value

    val textBounceScale: Float
        get() = animatableTextBounceScale.value

    suspend fun animateContentBounce(iconOnly: Boolean) {
        if (iconOnly) {
            animateIconBounce()
        } else {
            animateTextBounce()
        }
    }

    private suspend fun animateIconBounce() {
        animatableIconBounceScale.animateBounce(ICON_BOUNCE_VELOCITY)
    }

    private suspend fun animateTextBounce() {
        animatableTextBounceScale.animateBounce(TEXT_BOUNCE_VELOCITY)
    }

    /** Kicks the scale away from rest and lets a spring bring it back. Taps in a row add up. */
    private suspend fun Animatable<Float, AnimationVector1D>.animateBounce(kick: Float) {
        animateTo(SCALE_BOUNCE_AT_REST, BounceSpring, (velocity + kick).coerceAtMost(kick * 1.5f))
    }

    private companion object {
        val BounceSize = 8.dp
        val BounceSpring =
            spring(dampingRatio = 0.42f, stiffness = 520f, visibilityThreshold = 0.001f)
        const val ICON_BOUNCE_VELOCITY = 3.6f
        const val TEXT_BOUNCE_VELOCITY = 2f
        const val SCALE_BOUNCE_AT_REST = 1f
    }
}
