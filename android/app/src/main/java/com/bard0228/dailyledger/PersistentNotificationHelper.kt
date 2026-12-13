package com.bard0228.dailyledger

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat

object PersistentNotificationHelper {
    private const val CHANNEL_ID = "quick_entry_channel"
    private const val NOTIFICATION_ID = 1001

    fun sync(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!LedgerPrefs.isPersistentNotificationEnabled(context)) {
            nm.cancel(NOTIFICATION_ID)
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "快速記帳常駐入口",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "點擊通知直接開啟懸浮快速記帳視窗"
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }

        val intent = Intent(context, QuickEntryActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val pi = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tile_ledger)
            .setContentTitle("日常記帳本")
            .setContentText("點擊快速記一筆")
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pi)
            .build()

        nm.notify(NOTIFICATION_ID, notification)
    }
}
