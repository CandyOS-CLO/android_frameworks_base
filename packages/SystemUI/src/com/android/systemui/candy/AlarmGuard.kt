/*
 * SPDX-FileCopyrightText: 2027 CandyOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.candy

import android.app.AlarmManager.AlarmClockInfo
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.os.PowerManager
import android.os.UserHandle
import android.provider.Settings
import android.text.format.DateFormat
import com.android.systemui.CoreStartable
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.dagger.qualifiers.Application
import com.android.systemui.dagger.qualifiers.Background
import com.android.systemui.res.R
import com.android.systemui.statusbar.policy.BatteryController
import com.android.systemui.statusbar.policy.NextAlarmController
import com.android.systemui.util.NotificationChannels
import com.android.systemui.util.settings.SecureSettings
import java.time.Duration
import java.util.Date
import java.util.concurrent.Executor
import javax.inject.Inject

/**
 * Warns when the battery is likely to run out before the next alarm.
 *
 * It only looks when the battery level or the alarm changes, so it sets no wakeups of its own, and
 * it warns once for each alarm.
 */
@SysUISingleton
class AlarmGuard
@Inject
constructor(
    @Application private val context: Context,
    private val batteryController: BatteryController,
    private val nextAlarmController: NextAlarmController,
    private val notificationManager: NotificationManager,
    private val powerManager: PowerManager,
    private val secureSettings: SecureSettings,
    @Background private val bgExecutor: Executor,
) : CoreStartable {
    // All of these are only used on bgExecutor.
    private var isPluggedIn = true
    private var lastLevel = -1
    private var nextAlarmMillis = 0L
    private var warnedAlarmMillis = 0L

    override fun start() {
        batteryController.addCallback(
            object : BatteryController.BatteryStateChangeCallback {
                override fun onBatteryLevelChanged(
                    level: Int,
                    pluggedIn: Boolean,
                    charging: Boolean,
                ) {
                    bgExecutor.execute {
                        // The battery also reports its temperature and voltage this way.
                        if (level == lastLevel && pluggedIn == isPluggedIn) return@execute
                        lastLevel = level
                        isPluggedIn = pluggedIn
                        check()
                    }
                }
            }
        )
        nextAlarmController.addCallback(
            object : NextAlarmController.NextAlarmChangeCallback {
                override fun onNextAlarmChanged(nextAlarm: AlarmClockInfo?) {
                    bgExecutor.execute {
                        nextAlarmMillis = nextAlarm?.triggerTime ?: 0L
                        check()
                    }
                }
            }
        )
    }

    private fun check() {
        val untilAlarm = nextAlarmMillis - System.currentTimeMillis()
        if (isPluggedIn || untilAlarm !in 1..WINDOW_MILLIS) {
            cancel()
            return
        }
        if (warnedAlarmMillis == nextAlarmMillis) return
        // The user may have moved the alarm that the warning is about.
        cancel()

        // Null while the system has no history to go by.
        val batteryLeft = powerManager.batteryDischargePrediction?.toMillis() ?: return
        if (batteryLeft >= untilAlarm + MARGIN_MILLIS) return
        val isEnabled =
            secureSettings.getIntForUser(
                Settings.Secure.CANDY_ALARM_GUARD,
                1,
                UserHandle.USER_CURRENT,
            ) != 0
        if (!isEnabled) return

        warnedAlarmMillis = nextAlarmMillis
        warn(batteryLeft)
    }

    private fun warn(batteryLeftMillis: Long) {
        val alarmTime = DateFormat.getTimeFormat(context).format(Date(nextAlarmMillis))
        val hoursLeft = Duration.ofMillis(batteryLeftMillis).toHours().toInt()
        val text =
            if (hoursLeft < 1) {
                context.getString(R.string.candy_alarm_guard_text_soon)
            } else {
                context.resources.getQuantityString(
                    R.plurals.candy_alarm_guard_text,
                    hoursLeft,
                    hoursLeft,
                )
            }
        val notification =
            Notification.Builder(context, NotificationChannels.ALERTS)
                .setSmallIcon(R.drawable.ic_power_low)
                .setContentTitle(context.getString(R.string.candy_alarm_guard_title, alarmTime))
                .setContentText(text)
                .setCategory(Notification.CATEGORY_REMINDER)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setAutoCancel(true)
                .build()
        notificationManager.notifyAsUser(TAG, NOTIFICATION_ID, notification, UserHandle.ALL)
    }

    private fun cancel() {
        if (warnedAlarmMillis == 0L) return
        warnedAlarmMillis = 0L
        notificationManager.cancelAsUser(TAG, NOTIFICATION_ID, UserHandle.ALL)
    }

    private companion object {
        const val TAG = "AlarmGuard"
        const val NOTIFICATION_ID = 1

        /** An alarm further away than a night is no reason to charge now. */
        const val WINDOW_MILLIS = 12 * 60 * 60 * 1000L

        /** The estimate is rough, so leave half an hour. */
        const val MARGIN_MILLIS = 30 * 60 * 1000L
    }
}
