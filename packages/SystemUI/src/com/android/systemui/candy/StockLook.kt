/*
 * SPDX-FileCopyrightText: 2027 CandyOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.candy

import android.content.Context
import android.content.om.OverlayIdentifier
import android.content.om.OverlayManager
import android.content.om.OverlayManagerTransaction
import android.content.pm.UserInfo
import android.database.ContentObserver
import android.os.UserHandle
import android.provider.Settings
import android.util.Log
import com.android.systemui.CoreStartable
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.dagger.qualifiers.Background
import com.android.systemui.settings.UserTracker
import com.android.systemui.util.settings.SecureSettings
import java.util.concurrent.Executor
import javax.inject.Inject

/**
 * Puts Android's own sizes, shapes and curves back while the user is on the stock look.
 *
 * They are in overlays that are off by default, so there is one set of resources to look after and
 * nothing to undo. Code that draws or moves things asks [com.android.compose.candy.CandyLook].
 */
@SysUISingleton
class StockLook
@Inject
constructor(
    private val overlayManager: OverlayManager,
    private val secureSettings: SecureSettings,
    private val userTracker: UserTracker,
    @Background private val bgExecutor: Executor,
) : CoreStartable {
    override fun start() {
        secureSettings.registerContentObserverForUserSync(
            Settings.Secure.CANDY_LOOK,
            /* notifyForDescendants= */ false,
            object : ContentObserver(null) {
                override fun onChange(selfChange: Boolean) = bgExecutor.execute { apply() }
            },
            UserHandle.USER_ALL,
        )
        userTracker.addCallback(
            object : UserTracker.Callback {
                override fun onUserChanged(newUser: Int, userContext: Context) = apply()

                override fun onProfilesChanged(profiles: List<UserInfo>) = apply()
            },
            bgExecutor,
        )
        bgExecutor.execute { apply() }
    }

    private fun apply() {
        val isStock =
            secureSettings.getIntForUser(
                Settings.Secure.CANDY_LOOK,
                LOOK_CANDY,
                userTracker.userId,
            ) == LOOK_STOCK
        // SystemUI and the system server belong to the system user, whoever is in front.
        val users =
            userTracker.userProfiles.mapTo(mutableSetOf(UserHandle.USER_SYSTEM)) { it.id }
        users.add(userTracker.userId)

        val transaction = OverlayManagerTransaction.Builder()
        var hasChanges = false
        for (overlay in OVERLAYS) {
            for (user in users) {
                // Null where the target app isn't installed for that user.
                val info = overlayManager.getOverlayInfo(overlay, UserHandle.of(user)) ?: continue
                if (info.isEnabled == isStock) continue
                transaction.setEnabled(overlay, isStock, user)
                hasChanges = true
            }
        }
        if (!hasChanges) return
        try {
            overlayManager.commit(transaction.build())
        } catch (e: SecurityException) {
            Log.e(TAG, "Couldn't switch the look", e)
        } catch (e: IllegalStateException) {
            Log.e(TAG, "Couldn't switch the look", e)
        }
    }

    private companion object {
        const val TAG = "StockLook"
        const val LOOK_CANDY = 0
        const val LOOK_STOCK = 1
        const val PREFIX = "co.aospa.overlay.stocklook."
        val OVERLAYS =
            listOf("framework", "systemui", "launcher").map { OverlayIdentifier(PREFIX + it) }
    }
}
