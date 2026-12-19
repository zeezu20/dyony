package com.example.utils

import android.app.AlarmManager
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
import com.example.data.AppDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Schedules the daily scheduled reminders with AlarmManager and reschedules
 * itself after each fire / after device boot.
 */
object ScheduledReminderScheduler {

    const val KEY_DAILY_OVERDUE = "daily_overdue_reminder"
    const val KEY_PRE_DUE = "pre_due_reminder"
    const val MORNING_HOUR = 9
    const val REQUEST_CODE = 92098

    fun isEnabled(settings: Map<String, String>): Boolean =
        settings[KEY_DAILY_OVERDUE] == "true" || settings[KEY_PRE_DUE] == "true"

    /** Applies the current settings to AlarmManager (schedules or cancels). */
    fun refresh(context: Context, settings: Map<String, String>) {
        if (isEnabled(settings)) scheduleNext(context) else cancel(context)
    }

    fun scheduleNext(context: Context) {
        val triggerAt = ScheduledReminderPlanner.nextTriggerAt(
            MORNING_HOUR,
            System.currentTimeMillis()
        )
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, ScheduledReminderReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        try {
            val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                alarmManager.canScheduleExactAlarms()
            } else true
            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            }
        } catch (e: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        } catch (_: Exception) {
            alarmManager.set(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        }
    }

    fun cancel(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(context, ScheduledReminderReceiver::class.java)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pendingIntent != null) {
            alarmManager.cancel(pendingIntent)
            pendingIntent.cancel()
        }
    }
}

/** Fires at the scheduled morning time: shows summary notifications and schedules tomorrow. */
class ScheduledReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = AppDatabase.getDatabase(context)
                val settingsList = db.settingDao().getAllSettings().first()
                val settings = settingsList.associate { it.key to it.value }
                val dailyOverdue = settings[ScheduledReminderScheduler.KEY_DAILY_OVERDUE] == "true"
                val preDue = settings[ScheduledReminderScheduler.KEY_PRE_DUE] == "true"
                if (!dailyOverdue && !preDue) return@launch

                val now = System.currentTimeMillis()
                val parties = db.partyDao().getAllPartiesList()
                val debts = db.debtDao().getAllDebtsIncludingDeletedList()
                val payments = db.paymentDao().getAllPaymentsList()

                if (dailyOverdue) {
                    val overdue = ScheduledReminderPlanner.overdueDebts(debts, payments, parties, now)
                    if (overdue.isNotEmpty()) {
                        val names = overdue.take(3).joinToString("، ") { "${it.partyName} (${formatRemaining(it)})" }
                        val more = if (overdue.size > 3) " و${overdue.size - 3} آخرين" else ""
                        showReminderNotification(
                            context = context,
                            id = 92001,
                            title = "ديون متأخرة (${overdue.size})",
                            text = "تذكير صباحي: $names$more"
                        )
                    } else {
                        cancelNotification(context, 92001)
                    }
                }
                if (preDue) {
                    val upcoming = ScheduledReminderPlanner.preDueDebts(debts, payments, parties, now)
                    if (upcoming.isNotEmpty()) {
                        val names = upcoming.take(3).joinToString("، ") { "${it.partyName} (${formatRemaining(it)})" }
                        val more = if (upcoming.size > 3) " و${upcoming.size - 3} آخرين" else ""
                        showReminderNotification(
                            context = context,
                            id = 92002,
                            title = "ديون مستحقة قريباً (${upcoming.size})",
                            text = "موعد السداد خلال 24 ساعة: $names$more"
                        )
                    } else {
                        cancelNotification(context, 92002)
                    }
                }
                // Schedule the next morning run.
                ScheduledReminderScheduler.scheduleNext(context)
            } finally {
                pendingResult.finish()
            }
        }
    }

    private fun formatRemaining(info: ReminderDebtInfo): String =
        if (info.currency == "IQD") String.format(Locale.US, "%,.0f د.ع", info.remaining)
        else String.format(Locale.US, "$%.2f", info.remaining)

    private fun showReminderNotification(context: Context, id: Int, title: String, text: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = "diwani_scheduled_reminders"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(
                    channelId,
                    "تذكيرات الديون المجدولة",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply { description = "تذكير صباحي بالديون المتأخرة والمستحقة قريباً" }
            )
        }
        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            id,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .build()
        try {
            manager.notify(id, notification)
        } catch (_: SecurityException) {
        }
    }

    private fun cancelNotification(context: Context, id: Int) {
        try {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.cancel(id)
        } catch (_: Exception) {
        }
    }
}

/** Reschedules reminders after reboot / app update. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = AppDatabase.getDatabase(context)
                val settings = db.settingDao().getAllSettings().first().associate { it.key to it.value }
                ScheduledReminderScheduler.refresh(context, settings)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
