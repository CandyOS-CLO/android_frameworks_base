/*
 * SPDX-FileCopyrightText: CandyOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.systemui.qs.tiles.impl.datausage.domain.interactor

import android.app.usage.NetworkStatsManager
import android.content.Context
import android.net.NetworkStats
import android.net.NetworkTemplate
import android.provider.Settings
import android.telephony.TelephonyManager
import android.text.TextUtils
import android.text.format.Formatter
import android.util.Log
import com.android.systemui.dagger.SysUISingleton
import com.android.systemui.dagger.qualifiers.Application
import com.android.systemui.dagger.qualifiers.Background
import com.android.systemui.res.R
import com.android.systemui.shared.settings.data.repository.SystemSettingsRepository
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn

/**
 * Today's data usage for the Wi-Fi and mobile data tiles, or null while the option is off.
 *
 * The flows only query while a tile is listening, and always in the background: a query can wait on
 * netd for a long time.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@SysUISingleton
class TileDataUsageInteractor
@Inject
constructor(
    @Application private val context: Context,
    private val telephonyManager: TelephonyManager,
    systemSettingsRepository: SystemSettingsRepository,
    @Background private val backgroundDispatcher: CoroutineDispatcher,
) {
    private val networkStatsManager by lazy {
        context.getSystemService(NetworkStatsManager::class.java)
    }

    /** The last answer for each network, shown until the next one is in. */
    private val lastUsage = ConcurrentHashMap<String, String>()

    private val isEnabled: Flow<Boolean> =
        systemSettingsRepository
            .boolSetting(Settings.System.QS_SHOW_DATA_USAGE_TILE)
            .distinctUntilChanged()

    val wifiUsage: Flow<String?> =
        usageOf("wifi") { NetworkTemplate.Builder(NetworkTemplate.MATCH_WIFI).build() }

    fun mobileUsage(subId: Int): Flow<String?> =
        usageOf("mobile$subId") {
            val subscriberId = telephonyManager.getSubscriberId(subId) ?: return@usageOf null
            NetworkTemplate.Builder(NetworkTemplate.MATCH_CARRIER)
                .setSubscriberIds(setOf(subscriberId))
                .setMeteredness(NetworkStats.METERED_YES)
                .build()
        }

    private fun usageOf(key: String, template: () -> NetworkTemplate?): Flow<String?> =
        isEnabled
            .flatMapLatest { enabled ->
                if (!enabled) {
                    flowOf<String?>(null)
                } else {
                    flow<String?> {
                        emit(lastUsage[key])
                        while (true) {
                            val usage = queryToday(template)
                            if (usage == null) lastUsage.remove(key) else lastUsage[key] = usage
                            emit(usage)
                            delay(REFRESH_MS)
                        }
                    }
                }
            }
            .distinctUntilChanged()
            .flowOn(backgroundDispatcher)

    private fun queryToday(template: () -> NetworkTemplate?): String? =
        try {
            val startOfDay =
                LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
            template()
                ?.let {
                    networkStatsManager?.querySummaryForDevice(
                        it,
                        startOfDay,
                        System.currentTimeMillis(),
                    )
                }
                ?.let { Formatter.formatShortFileSize(context, it.rxBytes + it.txBytes) }
        } catch (e: RuntimeException) {
            // The stats service rethrows its own failures here, such as netd not being up yet, and a
            // label without the usage is better than losing the tile.
            Log.w(TAG, "Couldn't read today's data usage", e)
            null
        }

    /** Puts the usage first, because the tile cuts the end of a long label. */
    fun withUsage(label: CharSequence?, usage: String?): CharSequence? =
        when {
            usage == null -> label
            label.isNullOrEmpty() -> usage
            else ->
                TextUtils.expandTemplate(
                    context.getText(R.string.quick_settings_data_usage_label),
                    usage,
                    label,
                )
        }

    private companion object {
        const val TAG = "TileDataUsage"
        const val REFRESH_MS = 60_000L
    }
}
