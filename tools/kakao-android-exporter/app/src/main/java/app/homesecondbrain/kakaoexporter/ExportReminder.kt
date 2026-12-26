package app.homesecondbrain.kakaoexporter

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * 매일 정한 시각에 내보내기를 시작할지 묻는 알림.
 *
 * 내보내기는 화면을 대신 누르므로 휴대폰이 잠겨 있으면 진행할 수 없다. 그래서 알림으로 사용자에게 잠금을 풀어 두라고 하고,
 * 사용자가 "시작"을 누르면 화면이 켜진 채라고 보고 [ExportAccessibilityService]를 시작한다. 잠긴 상태에서 누르면 잠금 해제를 먼저 요구한다.
 * 알람은 정확한 시각을 보장하지 않는 반복 알람이고, 재부팅하면 [ExportReminderReceiver]가 다시 건다.
 */
internal object ExportReminder {
    private const val PREFERENCES = "export-reminder"
    private const val KEY_MINUTE_OF_DAY = "minute_of_day"
    private const val DEFAULT_MINUTE_OF_DAY = 21 * 60
    private const val CHANNEL_ID = "export-reminder"
    private const val NOTIFICATION_ID = 1

    /** 알림을 보낼 시각. 정한 적이 없으면 21:00이다. */
    fun time(context: Context): LocalTime {
        val minuteOfDay = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .getInt(KEY_MINUTE_OF_DAY, DEFAULT_MINUTE_OF_DAY)
        return LocalTime.of(minuteOfDay / 60, minuteOfDay % 60)
    }

    /** 알림 시각을 [time]으로 바꾸고 알람을 다시 건다. */
    fun changeTime(context: Context, time: LocalTime) {
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit()
            .putInt(KEY_MINUTE_OF_DAY, time.hour * 60 + time.minute)
            .apply()
        schedule(context)
    }

    /** 다음 알림 시각부터 하루마다 알림을 보내도록 알람을 건다. 이미 걸린 알람은 바뀐다. */
    fun schedule(context: Context) {
        context.getSystemService(AlarmManager::class.java).setInexactRepeating(
            AlarmManager.RTC_WAKEUP,
            nextOccurrence(time(context)),
            AlarmManager.INTERVAL_DAY,
            PendingIntent.getBroadcast(context, 0, Intent(context, ExportReminderReceiver::class.java), PendingIntent.FLAG_IMMUTABLE),
        )
    }

    /** 내보내기를 시작할지 묻는 알림을 띄운다. */
    fun show(context: Context) {
        val notifications = context.getSystemService(NotificationManager::class.java)
        notifications.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, context.getString(R.string.reminder_channel), NotificationManager.IMPORTANCE_DEFAULT),
        )
        val start = Notification.Action.Builder(
            null,
            context.getString(R.string.reminder_start),
            PendingIntent.getService(context, 0, ExportAccessibilityService.startIntent(context), PendingIntent.FLAG_IMMUTABLE),
        ).setAuthenticationRequired(true).build()
        val notification = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle(context.getString(R.string.reminder_title))
            .setContentText(context.getString(R.string.reminder_text))
            .setStyle(Notification.BigTextStyle().bigText(context.getString(R.string.reminder_text)))
            .addAction(start)
            .build()
        notifications.notify(NOTIFICATION_ID, notification)
    }

    /** 띄운 알림을 닫는다. */
    fun dismiss(context: Context) {
        context.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
    }

    private fun nextOccurrence(time: LocalTime): Long {
        val now = LocalDateTime.now()
        val today = now.toLocalDate().atTime(time)
        val next = if (today.isAfter(now)) today else today.plusDays(1)
        return next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }
}

/** 알람이 울리면 [ExportReminder] 알림을 띄우고, 재부팅 뒤에는 알람을 다시 건다. */
class ExportReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) ExportReminder.schedule(context) else ExportReminder.show(context)
    }
}
