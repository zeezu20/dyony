package com.example.utils

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import java.util.Locale

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) return
        val debtId = intent.getIntExtra("debtId", 0)
        val partyName = intent.getStringExtra("partyName") ?: "صديقي"
        val amount = intent.getDoubleExtra("amount", 0.0)
        val currency = intent.getStringExtra("currency") ?: "USD"
        val note = intent.getStringExtra("note") ?: "تذكير بموعد استحقاق دين"

        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = "diwani_reminders"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "تنبيهات ديوني",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "تنبيهات سداد واستحقاق الديون"
            }
            notificationManager.createNotificationChannel(channel)
        }

        val formattedAmount = if (currency == "IQD") {
            String.format(Locale.US, "%,.0f د.ع", amount)
        } else {
            String.format(Locale.US, "$%,.2f", amount)
        }

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            context,
            debtId,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle("تذكير موعد سداد: $partyName")
            .setContentText("المبلغ: $formattedAmount - $note")
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(contentPendingIntent)
            .setAutoCancel(true)

        try {
            notificationManager.notify(debtId, builder.build())
        } catch (_: SecurityException) {
        }
    }
}
