/*
 * Copyright (C) 2021 The Android Open Source Project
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
package com.android.keyguard

import android.database.ContentObserver
import android.hardware.display.DisplayManager
import android.os.UserHandle
import android.provider.Settings
import android.text.TextUtils
import android.view.Display
import android.view.View
import com.android.systemui.util.ViewController
import javax.inject.Inject

/** Controller for [CarrierText]. */
class CarrierTextController
@Inject
constructor(view: CarrierText, carrierTextManagerBuilder: CarrierTextManager.Builder) :
    ViewController<CarrierText>(view) {

    private val carrierTextManager: CarrierTextManager =
        carrierTextManagerBuilder
            .setShowAirplaneMode(mView.showAirplaneMode)
            .setShowMissingSim(mView.showMissingSim)
            .setDebugLocationString(mView.debugLocation)
            .build()

    private var visibility = View.GONE

    private val carrierTextCallback: CarrierTextManager.CarrierTextCallback =
        object : CarrierTextManager.CarrierTextCallback {
            override fun updateCarrierInfo(info: CarrierTextManager.CarrierTextCallbackInfo) {
                lastInfo = info
                updateText()
            }
        }

    private var lastInfo: CarrierTextManager.CarrierTextCallbackInfo? = null
    private var showCarrier = true
    private var customText: String? = null

    private val settingsObserver =
        object : ContentObserver(mView.context.mainThreadHandler) {
            override fun onChange(selfChange: Boolean) {
                updateSettings()
                updateText()
            }
        }

    private val displayManager: DisplayManager? =
        mView.context.getSystemService(DisplayManager::class.java)

    private val displayListener: DisplayManager.DisplayListener =
        object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) {}

            override fun onDisplayRemoved(displayId: Int) {}

            override fun onDisplayChanged(displayId: Int) {
                val display = mView.display
                if (display != null && display.displayId == displayId) {
                    updateEllipsize()
                }
            }
        }
    private val visibilityListener = CarrierText.OnVisibilityChangedListener { visibility: Int ->
        this.onVisibilityChanged(visibility)
    }

    public override fun onViewAttached() {
        for (key in SETTINGS) {
            mView.context.contentResolver.registerContentObserver(
                Settings.System.getUriFor(key),
                false,
                settingsObserver,
                UserHandle.USER_ALL,
            )
        }
        updateSettings()
        carrierTextManager.setListening(carrierTextCallback)
        displayManager?.registerDisplayListener(displayListener, null)
        mView.setOnVisibilityChangedListener(visibilityListener)
        mView.setSelected(true)
        visibility = mView.visibility
        updateEllipsize()
    }

    public override fun onViewDetached() {
        carrierTextManager.setListening(null)
        mView.context.contentResolver.unregisterContentObserver(settingsObserver)
        displayManager?.unregisterDisplayListener(displayListener)
        mView.setOnVisibilityChangedListener(null)
        mView.setSelected(false)
    }

    private fun updateSettings() {
        val resolver = mView.context.contentResolver
        showCarrier =
            Settings.System.getIntForUser(
                resolver,
                Settings.System.LOCKSCREEN_SHOW_CARRIER,
                1,
                UserHandle.USER_CURRENT,
            ) != 0
        customText =
            Settings.System.getStringForUser(
                    resolver,
                    Settings.System.LOCKSCREEN_SHOW_CUSTOM_CARRIER_TEXT,
                    UserHandle.USER_CURRENT,
                )
                ?.takeIf { it.isNotBlank() }
    }

    private fun updateText() {
        val info = lastInfo ?: return
        mView.text =
            when {
                !showCarrier -> ""
                // Messages about a missing SIM, airplane mode or a satellite link stay as they are.
                !info.anySimReady || info.airplaneMode || info.isInSatelliteMode -> info.carrierText
                else -> customText ?: info.carrierText
            }
    }

    private fun onVisibilityChanged(visibility: Int) {
        if (this.visibility == visibility) {
            return
        }

        this.visibility = visibility
        updateEllipsize()
    }

    private fun updateEllipsize() {
        val display = mView.display
        val isDisplayOn =
            display != null &&
                (display.state == Display.STATE_ON || display.committedState == Display.STATE_ON)
        mView.ellipsize =
            if (visibility == View.VISIBLE && isDisplayOn) {
                TextUtils.TruncateAt.MARQUEE
            } else {
                TextUtils.TruncateAt.END
            }
    }

    private companion object {
        val SETTINGS =
            listOf(
                Settings.System.LOCKSCREEN_SHOW_CARRIER,
                Settings.System.LOCKSCREEN_SHOW_CUSTOM_CARRIER_TEXT,
            )
    }
}
