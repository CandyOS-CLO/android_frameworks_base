/*
 * Copyright (C) 2026 The PenguinOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.shade.ui

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

/** How strong the user wants blurs to be. Compose draws again what it read here on a change. */
object BlurSettings {
    private const val DEFAULT_STRENGTH = 100
    /** Beyond this the blur costs more than it shows. */
    private const val MAX_STRENGTH = 150

    private var strength by mutableIntStateOf(DEFAULT_STRENGTH)
    private var isStarted = false

    @JvmStatic
    @Synchronized
    fun start(context: Context) {
        if (isStarted) return
        isStarted = true
        val resolver = context.contentResolver
        fun read() {
            strength =
                Settings.Secure.getIntForUser(
                        resolver,
                        Settings.Secure.BLUR_STRENGTH,
                        DEFAULT_STRENGTH,
                        UserHandle.USER_CURRENT,
                    )
                    .coerceIn(0, MAX_STRENGTH)
        }
        val observer =
            object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) = read()
            }
        resolver.registerContentObserver(
            Settings.Secure.getUriFor(Settings.Secure.BLUR_STRENGTH),
            /* notifyForDescendants= */ false,
            observer,
            UserHandle.USER_ALL,
        )
        read()
    }

    /** A blur radius at the strength the user chose. */
    @JvmStatic
    fun radius(radius: Int): Int =
        if (strength == DEFAULT_STRENGTH) radius else Math.round(radius * strength / 100f)
}
