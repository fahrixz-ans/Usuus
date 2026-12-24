package com.fantrative.transactionflow.data.work

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.fantrative.transactionflow.data.notifications.NotificationChannels
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/** Menjadwalkan ulang seluruh pengingat setelah perangkat dinyalakan ulang. */
@AndroidEntryPoint
class BootReceiver : BroadcastReceiver() {

    @Inject
    lateinit var scheduler: NotificationScheduler

    @Inject
    lateinit var channels: NotificationChannels

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        channels.createAllChannels()
        scheduler.scheduleAllAsync()
    }
}
