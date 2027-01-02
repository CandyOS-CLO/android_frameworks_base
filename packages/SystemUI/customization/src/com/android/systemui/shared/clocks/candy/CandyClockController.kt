/*
 * SPDX-FileCopyrightText: 2027 CandyOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.shared.clocks.candy

import android.content.Context
import android.content.res.Resources
import android.icu.util.TimeZone
import com.android.systemui.customization.R
import com.android.systemui.customization.clocks.DigitalTimeFormatter
import com.android.systemui.customization.clocks.TimeKeeper
import com.android.systemui.customization.clocks.view.DefaultClockFaceLayout
import com.android.systemui.monet.ColorScheme
import com.android.systemui.plugins.keyguard.VRect
import com.android.systemui.plugins.keyguard.data.model.AlarmData
import com.android.systemui.plugins.keyguard.data.model.WeatherData
import com.android.systemui.plugins.keyguard.data.model.ZenData
import com.android.systemui.plugins.keyguard.ui.clocks.ClockAnimations
import com.android.systemui.plugins.keyguard.ui.clocks.ClockAxisStyle
import com.android.systemui.plugins.keyguard.ui.clocks.ClockConfig
import com.android.systemui.plugins.keyguard.ui.clocks.ClockController
import com.android.systemui.plugins.keyguard.ui.clocks.ClockEventListeners
import com.android.systemui.plugins.keyguard.ui.clocks.ClockEvents
import com.android.systemui.plugins.keyguard.ui.clocks.ClockFaceConfig
import com.android.systemui.plugins.keyguard.ui.clocks.ClockFaceController
import com.android.systemui.plugins.keyguard.ui.clocks.ClockFaceEvents
import com.android.systemui.plugins.keyguard.ui.clocks.ClockPositionAnimationArgs
import com.android.systemui.plugins.keyguard.ui.clocks.ClockSettings
import com.android.systemui.plugins.keyguard.ui.clocks.ClockViewIds
import com.android.systemui.plugins.keyguard.ui.clocks.ThemeConfig
import com.android.systemui.plugins.keyguard.ui.clocks.TimeFormatKind
import java.io.PrintWriter
import java.util.Locale

const val CANDY_CLOCK_ID = "CANDY_CLOCK"

/** Drives the two faces of the CandyOS clock. */
class CandyClockController(
    context: Context,
    private val resources: Resources,
    settings: ClockSettings,
    private val timeKeeper: TimeKeeper,
) : ClockController {
    private val hours = DigitalTimeFormatter("hh", timeKeeper, enableContentDescription = true)
    private val minutes = DigitalTimeFormatter("mm", timeKeeper)
    private var nextAlarmMillis: Long? = null

    override val smallClock = Face(context, settings.seedColor, isLarge = false)
    override val largeClock = Face(context, settings.seedColor, isLarge = true)
    private val faces = listOf(smallClock, largeClock)

    override val config =
        ClockConfig(
            CANDY_CLOCK_ID,
            resources.getString(R.string.clock_candy_name),
            resources.getString(R.string.clock_candy_description),
        )

    override val eventListeners = ClockEventListeners()

    override val events =
        object : ClockEvents {
            override fun onTimeZoneChanged(timeZone: TimeZone) {
                timeKeeper.timeZone = timeZone
                updateFaces()
            }

            override fun onTimeFormatChanged(formatKind: TimeFormatKind) {
                hours.formatKind = formatKind
                minutes.formatKind = formatKind
                updateFaces()
            }

            override fun onLocaleChanged(locale: Locale) {
                hours.locale = locale
                minutes.locale = locale
                updateFaces()
            }

            override fun onWeatherDataChanged(data: WeatherData) {}

            override fun onAlarmDataChanged(data: AlarmData) {
                nextAlarmMillis = data.nextAlarmMillis
                updateFaces()
            }

            override fun onZenDataChanged(data: ZenData) {}
        }

    override fun initialize(isDarkTheme: Boolean, dozeFraction: Float, foldFraction: Float) {
        for (face in faces) {
            face.events.onThemeChanged(face.theme.copy(isDarkTheme = isDarkTheme))
            face.animations.doze(dozeFraction)
            face.animations.fold(foldFraction)
            face.events.onTimeTick()
        }
    }

    override fun dump(pw: PrintWriter) {
        pw.println("CandyClockController: nextAlarmMillis=$nextAlarmMillis")
    }

    private fun updateFaces() = faces.forEach { it.update() }

    /** How long there is left to sleep, or null when no alarm is close. */
    private fun alarmCaption(): String? {
        val alarm = nextAlarmMillis ?: return null
        val left = (alarm - timeKeeper.time.time + MINUTE_MILLIS - 1) / MINUTE_MILLIS
        if (left !in 1..ALARM_WINDOW_MINUTES) return null
        val hoursLeft = (left / 60).toInt()
        val minutesLeft = (left % 60).toInt()
        return when {
            hoursLeft == 0 -> resources.getString(R.string.clock_candy_alarm_minutes, minutesLeft)
            minutesLeft == 0 -> resources.getString(R.string.clock_candy_alarm_hours, hoursLeft)
            else -> resources.getString(R.string.clock_candy_alarm, hoursLeft, minutesLeft)
        }
    }

    inner class Face(private val context: Context, seedColor: Int?, private val isLarge: Boolean) :
        ClockFaceController {
        override val view =
            CandyClockView(context, isLarge).apply {
                id =
                    if (isLarge) ClockViewIds.LOCKSCREEN_CLOCK_VIEW_LARGE
                    else ClockViewIds.LOCKSCREEN_CLOCK_VIEW_SMALL
            }

        override val layout = DefaultClockFaceLayout(view)
        override val config = ClockFaceConfig()
        override var theme = ThemeConfig(isDarkTheme = true, seedColor = seedColor)

        override val events =
            object : ClockFaceEvents {
                override fun onTimeTick() {
                    timeKeeper.updateTime()
                    update()
                }

                override fun onThemeChanged(theme: ThemeConfig) {
                    this@Face.theme = theme
                    view.setColors(
                        hour = theme.getDefaultColor(context),
                        minute = minuteColor(theme),
                        aod = theme.getAodColor(context),
                    )
                }

                override fun onFontSettingChanged(fontSizePx: Float) = view.setTextSize(fontSizePx)

                override fun onTargetRegionChanged(targetRegion: VRect) {}

                override fun onSecondaryDisplayChanged(onSecondaryDisplay: Boolean) {}
            }

        override val animations =
            object : ClockAnimations {
                override fun enter() {}

                override fun doze(fraction: Float) {
                    view.dozeFraction = fraction.coerceIn(0f, 1f)
                }

                override fun fold(fraction: Float) {}

                override fun charge() = view.hop()

                override fun onPositionAnimated(anim: ClockPositionAnimationArgs) {}

                override fun onPickerCarouselSwiping(swipingFraction: Float) {}

                override fun onFidgetTap(x: Float, y: Float) = view.hop()

                override fun onFontAxesChanged(style: ClockAxisStyle) {}
            }

        fun update() {
            view.setTime(hours.getText(), minutes.getText())
            view.caption = if (isLarge) alarmCaption() else null
            view.contentDescription = hours.getContentDescription()
        }

        private fun minuteColor(theme: ThemeConfig): Int {
            val seed = theme.seedColor
            if (seed != null) {
                val accent = ColorScheme(seed, false).accent3
                return if (theme.isDarkTheme) accent.s200 else accent.s600
            }
            return context.getColor(
                if (theme.isDarkTheme) android.R.color.system_accent3_200
                else android.R.color.system_accent3_600
            )
        }
    }

    private companion object {
        const val MINUTE_MILLIS = 60_000L
        const val ALARM_WINDOW_MINUTES = 12 * 60L
    }
}
