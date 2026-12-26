package app.homesecondbrain.kakaoexporter

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent

/**
 * 내보내기가 시작하지 못했거나 중간에 멈춘 이유를 [ExportLog]에 남기고 알림으로 알린다.
 *
 * 내보내기는 이 앱의 화면 없이 Home의 링크로 시작하므로, 실패를 알릴 곳이 알림뿐이다. 성공하면 알리지 않는다.
 * 알림을 누르면 단계별 로그가 있는 [ExportSettingsActivity]를 연다. 알림 권한이 없으면 시스템이 알림을 보이지 않게 버린다.
 */
internal object ExportFailureReport {
    private const val CHANNEL_ID = "export-failure"
    private const val NOTIFICATION_ID = 1

    /** [reason]을 로그에 남기고 실패 알림으로 띄운다. 이전 실패 알림은 바뀐다. */
    fun report(context: Context, reason: String) {
        ExportLog.append(context, "실패: $reason")
        val notifications = context.getSystemService(NotificationManager::class.java)
        notifications.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, context.getString(R.string.failure_channel), NotificationManager.IMPORTANCE_DEFAULT),
        )
        val openLog = PendingIntent.getActivity(
            context,
            0,
            Intent(context, ExportSettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle(context.getString(R.string.failure_title))
            .setContentText(reason)
            .setStyle(Notification.BigTextStyle().bigText(reason))
            .setContentIntent(openLog)
            .setAutoCancel(true)
            .build()
        notifications.notify(NOTIFICATION_ID, notification)
    }
}
