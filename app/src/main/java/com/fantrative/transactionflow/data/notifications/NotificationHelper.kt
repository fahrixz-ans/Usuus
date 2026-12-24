package com.fantrative.transactionflow.data.notifications

import android.Manifest
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.fantrative.transactionflow.R
import com.fantrative.transactionflow.domain.model.NotificationSettings
import com.fantrative.transactionflow.domain.model.NotificationType
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Pengirim notifikasi lokal. Semua notifikasi lewat sini agar konsisten:
 * - izin POST_NOTIFICATIONS (Android 13+) diperiksa;
 * - ID stabil per (jenis, objek) mencegah notifikasi ganda;
 * - privasi layar kunci (sembunyikan nominal) dihormati;
 * - deep link langsung ke halaman relevan.
 */
@Singleton
class NotificationHelper @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    fun canPostNotifications(): Boolean {
        return if (android.os.Build.VERSION.SDK_INT >= 33) {
            ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }

    fun notify(
        type: NotificationType,
        objectKey: String,
        title: String,
        body: String,
        settings: NotificationSettings,
        deepLink: String,
        actions: List<NotificationAction> = emptyList(),
    ) {
        if (!settings.isTypeEnabled(type)) return
        if (!canPostNotifications()) return

        val contentIntent = PendingIntent.getActivity(
            context,
            type.stableId(objectKey),
            Intent(Intent.ACTION_VIEW, Uri.parse(deepLink)).setPackage(context.packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(context, type.channelId)
            .setSmallIcon(R.drawable.ic_stat_transaction_flow)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)

        if (settings.soundEnabled) {
            builder.setDefaults(NotificationCompat.DEFAULT_SOUND)
        }
        if (settings.vibrationEnabled) {
            builder.setVibrate(longArrayOf(0, 250, 150, 250))
        } else {
            builder.setVibrate(longArrayOf(0))
        }
        if (settings.hideAmountOnLockScreen) {
            builder.setVisibility(NotificationCompat.VISIBILITY_SECRET)
        } else {
            builder.setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
        }

        for (action in actions) {
            val actionIntent = PendingIntent.getBroadcast(
                context,
                action.requestCode,
                Intent(context, NotificationActionReceiver::class.java).apply {
                    this.action = action.intentAction
                    putExtra(NotificationActionReceiver.EXTRA_ID, action.objectId)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(0, action.title, actionIntent)
        }

        try {
            NotificationManagerCompat.from(context)
                .notify(type.stableId(objectKey), builder.build())
        } catch (_: SecurityException) {
            // Izin dicabuk saat runtime: lewati secara aman.
        }
    }

    fun cancel(type: NotificationType, objectKey: String) {
        NotificationManagerCompat.from(context).cancel(type.stableId(objectKey))
    }
}

/** Aksi tombol notifikasi (mis. konfirmasi transaksi berulang). */
data class NotificationAction(
    val title: String,
    val intentAction: String,
    val objectId: String,
    val requestCode: Int,
)
