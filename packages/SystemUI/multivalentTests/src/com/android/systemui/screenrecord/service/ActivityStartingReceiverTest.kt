/*
 * Copyright (C) 2026 The Android Open Source Project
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

package com.android.systemui.screenrecord.service

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SmallTest
import com.android.systemui.SysuiTestCase
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.doThrow
import org.mockito.kotlin.isNull
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever

@SmallTest
@RunWith(AndroidJUnit4::class)
class ActivityStartingReceiverTest : SysuiTestCase() {
    @Test
    fun editorRemovedBeforeBroadcast_doesNotCrash() {
        val context = mock<Context>()
        val edit = Intent(Intent.ACTION_EDIT).setType("video/mp4")
        val broadcast = ActivityStartingReceiver.wrapIntent(mContext, edit, null)
        doThrow(ActivityNotFoundException())
            .whenever(context)
            .startActivity(any<Intent>(), isNull<Bundle>())

        ActivityStartingReceiver().onReceive(context, broadcast)

        verify(context).startActivity(edit, null)
    }
}
