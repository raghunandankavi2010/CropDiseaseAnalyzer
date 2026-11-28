package com.raghu.croptriage.core.data.sync

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

object Notifications {
    const val CHANNEL_VERDICTS = "verdicts"
    const val CHANNEL_DOWNLOADS = "downloads"
    const val EXTRA_SCAN_ID = "scan_id"
    const val ID_DOWNLOAD = 1001

    fun createChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL_VERDICTS, "Expert replies", NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(NotificationChannel(CHANNEL_DOWNLOADS, "Downloads", NotificationManager.IMPORTANCE_LOW))
    }

    /** Opens the app (on the scan, when [scanId] is given). */
    fun openApp(context: Context, scanId: String? = null): PendingIntent? {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return null
        scanId?.let { intent.putExtra(EXTRA_SCAN_ID, it) }
        return PendingIntent.getActivity(context, scanId.hashCode(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    fun verdictReady(context: Context, scanId: String, label: String) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            android.os.Build.VERSION.SDK_INT >= 33) return
        val n = NotificationCompat.Builder(context, CHANNEL_VERDICTS)
            .setSmallIcon(android.R.drawable.stat_notify_chat)
            .setContentTitle("An expert replied")
            .setContentText(label)
            .setContentIntent(openApp(context, scanId))
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(scanId.hashCode(), n)
    }
}
