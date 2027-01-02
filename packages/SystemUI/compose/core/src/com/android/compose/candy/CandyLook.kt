/*
 * SPDX-FileCopyrightText: 2027 CandyOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.compose.candy

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.provider.Settings
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot

/** The look the user picked, as Compose state. Read once per process and then observed. */
object CandyLook {
    private const val LOOK_CANDY = 0
    private const val LOOK_STOCK = 1

    const val MOTION_CALM = 0
    const val MOTION_FLUID = 1
    const val MOTION_LIVELY = 2

    private const val TAG = "CandyLook"

    private val KEYS =
        arrayOf(
            Settings.Secure.CANDY_LOOK,
            Settings.Secure.CANDY_MOTION,
            Settings.Secure.CANDY_GLAZE,
        )

    /** Whether the user picked stock Material 3 Expressive over the CandyOS look. */
    var isStock by mutableStateOf(false)
        private set

    /** One of [MOTION_CALM], [MOTION_FLUID] and [MOTION_LIVELY]. */
    var motion by mutableIntStateOf(MOTION_FLUID)
        private set

    /** Whether lit surfaces are glazed, see [candyGlaze]. Never on the stock look. */
    var glaze by mutableStateOf(true)
        private set

    private var isStarted = false

    @Synchronized
    fun start(context: Context) {
        if (isStarted) return
        isStarted = true
        // Previews and isolated hosts have no application context.
        val appContext = context.applicationContext ?: context
        val resolver = appContext.contentResolver ?: return
        val observer =
            object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean, uri: Uri?) = read()

                fun read() {
                    isStock =
                        Settings.Secure.getIntForUser(
                            resolver,
                            Settings.Secure.CANDY_LOOK,
                            LOOK_CANDY,
                            UserHandle.USER_CURRENT,
                        ) == LOOK_STOCK
                    motion =
                        Settings.Secure.getIntForUser(
                                resolver,
                                Settings.Secure.CANDY_MOTION,
                                MOTION_FLUID,
                                UserHandle.USER_CURRENT,
                            )
                            .coerceIn(MOTION_CALM, MOTION_LIVELY)
                    glaze =
                        !isStock &&
                            Settings.Secure.getIntForUser(
                                resolver,
                                Settings.Secure.CANDY_GLAZE,
                                1,
                                UserHandle.USER_CURRENT,
                            ) != 0
                }
            }
        try {
            for (key in KEYS) {
                resolver.registerContentObserver(
                    Settings.Secure.getUriFor(key),
                    /* notifyForDescendants= */ false,
                    observer,
                    UserHandle.USER_ALL,
                )
            }
            // The settings belong to a user, and a user switch changes none of them.
            appContext.registerReceiver(
                object : BroadcastReceiver() {
                    override fun onReceive(context: Context, intent: Intent) = observer.read()
                },
                IntentFilter(Intent.ACTION_USER_SWITCHED),
                Context.RECEIVER_NOT_EXPORTED,
            )
            // The first read happens while composing. A write in the composition's own snapshot
            // would be lost with it.
            Snapshot.global { observer.read() }
        } catch (e: SecurityException) {
            // PlatformTheme also runs in apps that can't see other users. They keep the defaults.
            Log.w(TAG, "Keeping the default look", e)
        }
    }
}
