package com.bapa.core.notification
import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.os.Build
import com.bapa.MainActivity
object BapaNotifications {
    fun post(context: Context, channel: String, title: String, message: String, id: Int): Boolean {
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false
        val manager = context.getSystemService(NotificationManager::class.java)
        if (!manager.areNotificationsEnabled()) return false
        manager.createNotificationChannel(NotificationChannel(channel, channel.replace('_', ' '), NotificationManager.IMPORTANCE_DEFAULT))
        if (manager.getNotificationChannel(channel)?.importance == NotificationManager.IMPORTANCE_NONE) return false
        val intent = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val notification = Notification.Builder(context, channel).setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle(title).setContentText(message).setVisibility(Notification.VISIBILITY_SECRET).setContentIntent(intent).setOnlyAlertOnce(true).setAutoCancel(true).build()
        return try { manager.notify(id, notification); true } catch (_: SecurityException) { false }
    }
}
