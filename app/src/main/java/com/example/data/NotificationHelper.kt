package com.example.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.localization.AppStrings
import com.example.model.AnimalRecord

object NotificationHelper {
    private const val CHANNEL_ID = "pawguard_rescue_alerts"
    const val EXTRA_ANIMAL_ID = "extra_animal_id"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = context.getString(R.string.notification_channel_desc)
            }
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun postNewAnimalNotification(
        context: Context,
        animal: AnimalRecord,
        statusLabel: String,
        strings: AppStrings
    ) {
        if (!hasNotificationPermission(context)) return
        ensureChannel(context)

        val prefix = if (animal.urgentAdoption) {
            strings.notifUrgentPrefix
        } else {
            strings.notifNewAnimalPrefix
        }
        val title = "$prefix: ${animal.name}"
        val body = buildString {
            append(statusLabel)
            if (animal.locationLabel.isNotBlank()) {
                append(" • ")
                append(animal.locationLabel)
            }
            if (animal.urgentAdoption && animal.urgentReason.isNotBlank()) {
                append(" — ")
                append(animal.urgentReason)
            }
        }

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_ANIMAL_ID, animal.id)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            animal.id.hashCode(),
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_pawguard)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(
                if (animal.urgentAdoption) NotificationCompat.PRIORITY_HIGH
                else NotificationCompat.PRIORITY_DEFAULT
            )
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(animal.id.hashCode(), notification)
        } catch (_: SecurityException) {
            // Permission revoked concurrently
        }
    }

    fun postBurstSummaryNotification(
        context: Context,
        animals: List<AnimalRecord>,
        strings: AppStrings
    ) {
        if (animals.isEmpty() || !hasNotificationPermission(context)) return
        ensureChannel(context)

        val urgentCount = animals.count { it.urgentAdoption }
        val title = if (urgentCount > 0) {
            "${strings.notifUrgentPrefix}: ${animals.size} (+$urgentCount)"
        } else {
            "${strings.notifNewAnimalPrefix}: ${animals.size}"
        }
        val inbox = NotificationCompat.InboxStyle().setBigContentTitle(title)
        animals.take(5).forEach { a ->
            inbox.addLine("${a.name} • ${a.resolvedStatus().label(strings)}")
        }
        val summaryText = animals.take(3).joinToString(", ") { it.name } +
            if (animals.size > 3) " +${animals.size - 3}" else ""

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            BURST_NOTIFICATION_ID,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_pawguard)
            .setContentTitle(title)
            .setContentText(summaryText)
            .setStyle(inbox)
            .setPriority(
                if (urgentCount > 0) NotificationCompat.PRIORITY_HIGH
                else NotificationCompat.PRIORITY_DEFAULT
            )
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        try {
            NotificationManagerCompat.from(context).notify(BURST_NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
            // Permission revoked concurrently
        }
    }

    private const val BURST_NOTIFICATION_ID = 900_001
}
