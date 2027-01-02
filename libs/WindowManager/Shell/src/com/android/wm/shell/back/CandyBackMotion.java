/*
 * Copyright (C) 2027 CandyOS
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

package com.android.wm.shell.back;

import android.content.ContentResolver;
import android.content.Context;
import android.os.UserHandle;
import android.provider.Settings;
import android.view.animation.Interpolator;

import com.android.internal.dynamicanimation.animation.SpringForce;
import com.android.wm.shell.shared.animation.Interpolators;

/**
 * How a back gesture finishes once the finger lifts, by the CandyOS motion setting.
 *
 * <p>Ask for it when the gesture commits, so that a change in Settings shows on the next one.
 */
final class CandyBackMotion {

    private static final int CALM = 0;
    private static final int FLUID = 1;
    private static final int LIVELY = 2;
    /** Not a motion setting: the look is stock Android, see Settings.Secure.CANDY_LOOK. */
    private static final int STOCK = -1;

    /** How far the spring must decay in one run. A shorter run gets a stiffer spring. */
    private static final double MIN_DECAY = 7;

    private final int mMotion;

    private CandyBackMotion(int motion) {
        mMotion = motion;
    }

    static CandyBackMotion get(Context context) {
        final ContentResolver resolver = context.getContentResolver();
        final boolean isStock = Settings.Secure.getIntForUser(
                resolver, Settings.Secure.CANDY_LOOK, 0, UserHandle.USER_CURRENT) == 1;
        return new CandyBackMotion(isStock ? STOCK : Settings.Secure.getIntForUser(
                resolver, Settings.Secure.CANDY_MOTION, FLUID, UserHandle.USER_CURRENT));
    }

    /**
     * The window that comes back fills the screen on a critically damped spring. It has no
     * overshoot, which would show what is behind the window past its edge.
     */
    Interpolator settle(long durationMs) {
        if (mMotion == STOCK) {
            return Interpolators.EMPHASIZED;
        }
        final double stiffness = switch (mMotion) {
            case CALM -> 300;
            case LIVELY -> 460;
            default -> 380;
        };
        final double frequency =
                Math.max(Math.sqrt(stiffness) * durationMs / 1000d, MIN_DECAY);
        // What is left to travel at the end, spread over the run so that it ends on 1.
        final double remainder = (1 + frequency) * Math.exp(-frequency);
        return input -> {
            if (input <= 0) {
                return 0;
            }
            if (input >= 1) {
                return 1;
            }
            final double angle = frequency * input;
            return (float) (1 - (1 + angle) * Math.exp(-angle) + remainder * input);
        };
    }

    /** How much the windows give under the speed of the gesture. 1 is no bounce. */
    float flingDampingRatio() {
        return switch (mMotion) {
            case CALM -> 1f;
            case LIVELY -> 0.6f;
            case STOCK -> SpringForce.DAMPING_RATIO_LOW_BOUNCY;
            default -> 0.75f;
        };
    }
}
