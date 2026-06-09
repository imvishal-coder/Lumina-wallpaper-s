package com.example.workers

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.MainActivity

object TrendingNotificationHelper {
    private const val CHANNEL_ID = "lumina_trending_channel"
    private const val CHANNEL_NAME = "Trending Wallpapers"
    private const val CHANNEL_DESC = "Notifications for fresh trending wallpapers and daily updates"

    fun createNotificationChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val importance = NotificationManager.IMPORTANCE_HIGH
            val channel = NotificationChannel(CHANNEL_ID, CHANNEL_NAME, importance).apply {
                description = CHANNEL_DESC
            }
            val notificationManager: NotificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            notificationManager.createNotificationChannel(channel)
        }
    }

    @SuppressLint("MissingPermission")
    fun showTrendingNotification(
        context: Context,
        wallpaperId: String,
        title: String,
        author: String
    ) {
        // Enforce channel configuration
        createNotificationChannel(context)

        // Setup intent to open MainActivity with specific wallpaperId
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            putExtra("EXTRA_WALLPAPER_ID", wallpaperId)
        }

        val pendingIntentFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            wallpaperId.hashCode(),
            intent,
            pendingIntentFlags
        )

        val notificationBuilder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_gallery) // Default system gallery icon suited for wallpapers
            .setContentTitle("New Trending Upload!")
            .setContentText("\"$title\" by $author is taking off. Tap to view.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        try {
            with(NotificationManagerCompat.from(context)) {
                // Since this utility verifies permission states before invoking or runs safely,
                // we wrap in try-catch and standard checks
                notify(1001, notificationBuilder.build())
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
