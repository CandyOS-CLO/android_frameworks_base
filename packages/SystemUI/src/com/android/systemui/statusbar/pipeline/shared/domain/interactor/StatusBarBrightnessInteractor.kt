/*
 * SPDX-FileCopyrightText: CandyOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.statusbar.pipeline.shared.domain.interactor

import android.provider.Settings
import com.android.systemui.brightness.domain.interactor.BrightnessPolicyEnforcementInteractor
import com.android.systemui.brightness.domain.interactor.ScreenBrightnessInteractor
import com.android.systemui.brightness.domain.model.GammaBrightness
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.dagger.qualifiers.Application
import com.android.systemui.shared.settings.data.repository.SystemSettingsRepository
import com.android.systemui.util.policy.PolicyRestriction
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Changes the brightness while a finger slides along the status bar. */
@OptIn(ExperimentalCoroutinesApi::class)
@SysUISingleton
class StatusBarBrightnessInteractor
@Inject
constructor(
    private val screenBrightnessInteractor: ScreenBrightnessInteractor,
    policyInteractor: BrightnessPolicyEnforcementInteractor,
    systemSettingsRepository: SystemSettingsRepository,
    @Application scope: CoroutineScope,
) {
    /** The brightness a slide starts from, or null while sliding isn't possible. */
    private val startBrightness: StateFlow<GammaBrightness?> =
        systemSettingsRepository
            .boolSetting(Settings.System.STATUS_BAR_BRIGHTNESS_CONTROL)
            .distinctUntilChanged()
            .flatMapLatest { enabled ->
                if (!enabled) {
                    flowOf(null)
                } else {
                    combine(
                        screenBrightnessInteractor.gammaBrightness,
                        screenBrightnessInteractor.brightnessOverriddenByWindow,
                        policyInteractor.brightnessPolicyRestriction,
                    ) { brightness, overridden, restriction ->
                        brightness.takeIf {
                            !overridden && restriction !is PolicyRestriction.Restricted
                        }
                    }
                }
            }
            .stateIn(scope, SharingStarted.Eagerly, null)

    // Only the newest request counts, and the one that ends a slide is always the newest.
    private val requests = Channel<Request>(Channel.CONFLATED)

    init {
        scope.launch {
            for (request in requests) {
                if (request.isFinal) {
                    screenBrightnessInteractor.setBrightness(request.brightness)
                } else {
                    screenBrightnessInteractor.setTemporaryBrightness(request.brightness)
                }
            }
        }
    }

    /** Starts a slide, or returns null if the brightness can't be changed here right now. */
    fun startSlide(): Slide? = startBrightness.value?.let { Slide(it) }

    inner class Slide(private val start: GammaBrightness) {
        private var current = start

        /** Moves to [fraction] of the full range away from where the slide started. */
        fun moveBy(fraction: Float) {
            val min = screenBrightnessInteractor.minGammaBrightness.value
            val max = screenBrightnessInteractor.maxGammaBrightness.value
            val value = start.value + (fraction * (max - min)).toInt()
            current = GammaBrightness(value.coerceIn(min, max))
            requests.trySend(Request(current, isFinal = false))
        }

        fun finish() {
            requests.trySend(Request(current, isFinal = true))
        }
    }

    private class Request(val brightness: GammaBrightness, val isFinal: Boolean)
}
