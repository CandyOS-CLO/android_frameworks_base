/*
 * SPDX-FileCopyrightText: CandyOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.statusbar.pipeline.shared.ui.composable

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import com.android.systemui.statusbar.pipeline.shared.domain.interactor.StatusBarBrightnessInteractor
import kotlin.math.abs

/**
 * Changes the brightness when a finger slides sideways along the status bar.
 *
 * A clearly horizontal drag is consumed here. [forwardVerticalDragAndSwipeToShadeRootView] leaves
 * consumed drags alone, so everything else still opens the shade.
 */
internal fun Modifier.slideToAdjustBrightness(
    interactor: StatusBarBrightnessInteractor,
    touchSlop: Float,
): Modifier =
    pointerInput(interactor, touchSlop) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val slide = interactor.startSlide() ?: return@awaitEachGesture

            var startX = 0f
            var isSliding = false
            try {
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!isSliding) {
                        if (event.changes.size > 1 || !change.pressed || change.isConsumed) break
                        val moved = change.position - down.position
                        if (moved.getDistance() <= touchSlop) continue
                        if (abs(moved.x) < 2 * abs(moved.y)) break
                        isSliding = true
                        startX = change.position.x
                    }
                    event.changes.forEach { it.consume() }
                    if (!change.pressed) break
                    slide.moveBy((change.position.x - startX) / size.width)
                }
            } finally {
                if (isSliding) slide.finish()
            }
        }
    }
