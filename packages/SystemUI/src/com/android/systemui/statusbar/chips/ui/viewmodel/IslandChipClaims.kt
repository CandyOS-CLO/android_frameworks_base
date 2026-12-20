/*
 * Copyright (C) 2026 The PenguinOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.statusbar.chips.ui.viewmodel

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Tracks status bar chips currently owned by the Dynamic Island so stock chips do not duplicate. */
object IslandChipClaims {
    data class Claims(
        val notificationKeys: Set<String> = emptySet(),
        val screenRecord: Boolean = false,
    )

    private val mutableClaims = MutableStateFlow(Claims())
    val claims: StateFlow<Claims> = mutableClaims.asStateFlow()

    fun update(claims: Claims) {
        mutableClaims.value = claims
    }
}
