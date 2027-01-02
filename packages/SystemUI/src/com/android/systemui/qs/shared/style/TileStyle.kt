/*
 * SPDX-FileCopyrightText: 2026 fruitzail
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.qs.shared.style

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The tile style setting as Compose state, read and observed once for the whole process. */
private object TileStyle {
    const val DEFAULT = 0
    const val ROUND = 1
    const val SQUARE = 2
    const val SOFT = 3

    var style by mutableIntStateOf(DEFAULT)
        private set

    private var isStarted = false

    @Synchronized
    fun start(context: Context) {
        if (isStarted) return
        isStarted = true
        val resolver = context.applicationContext.contentResolver
        fun read(): Int =
            Settings.Secure.getIntForUser(
                resolver,
                Settings.Secure.QS_TILE_STYLE,
                DEFAULT,
                UserHandle.USER_CURRENT,
            )
        val observer =
            object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    style = read()
                }
            }
        resolver.registerContentObserver(
            Settings.Secure.getUriFor(Settings.Secure.QS_TILE_STYLE),
            /* notifyForDescendants= */ false,
            observer,
            UserHandle.USER_ALL,
        )
        // The first read happens while composing. A write in the composition's own snapshot would be
        // lost with it.
        Snapshot.global { style = read() }
    }
}

/** The corner radius of a tile or its icon in the style the user chose, or [stock]. */
@Composable
@ReadOnlyComposable
internal fun tileCornerRadius(stock: Dp): Dp {
    TileStyle.start(LocalContext.current)
    return when (TileStyle.style) {
        // More than half of any tile, which makes a pill.
        TileStyle.ROUND -> 100.dp
        TileStyle.SQUARE -> 4.dp
        TileStyle.SOFT -> 16.dp
        else -> stock
    }
}

/** Whether tiles use the CandyOS shapes rather than one of the fixed styles. */
@Composable
@ReadOnlyComposable
internal fun isDefaultTileStyle(): Boolean {
    TileStyle.start(LocalContext.current)
    return TileStyle.style == TileStyle.DEFAULT
}
