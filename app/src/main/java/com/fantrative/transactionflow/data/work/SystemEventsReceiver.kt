package com.fantrative.transactionflow.data.work

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.fantrative.transactionflow.data.notifications.NotificationChannels
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Menjadwalkan ulang alarm 21.00 saat zona waktu atau jam sistem berubah,
 * agar pengingat tetap akurat terhadap tanggal lokal.
 */
@AndroidEntryPoint
class SystemEventsReceiver : BroadcastReceiver() {

    @Inject
    lateinit var scheduler: NotificationScheduler

    @Inject
    lateinit var channels: NotificationChannels

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_TIME_CHANGED -> {
                channels.createAllChannels()
                scheduler.scheduleAllAsync()
            }
        }
    }
}
