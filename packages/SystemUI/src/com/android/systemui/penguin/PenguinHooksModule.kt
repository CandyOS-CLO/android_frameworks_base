/*
 * Copyright (C) 2026 The PenguinOS Project
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.penguin

import dagger.BindsOptionalOf
import dagger.Module

/** Lets a SystemUI variant provide the Dynamic Island. Without one the status bar is unchanged. */
@Module
interface PenguinHooksModule {
    @BindsOptionalOf fun optionalStatusBarIsland(): StatusBarIsland
}
