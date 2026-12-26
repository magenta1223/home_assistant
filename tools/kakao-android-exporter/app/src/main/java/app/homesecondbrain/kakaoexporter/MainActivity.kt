package app.homesecondbrain.kakaoexporter

import android.Manifest
import android.app.Activity
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import java.time.LocalTime

/**
 * 내보내기 시험 화면.
 *
 * 채팅방 이름과 볼 수 있는 사람을 [ExportSettings]로 저장하고 [ExportAccessibilityService]에 실행을 맡긴다.
 * 서비스가 켜져 있는지와 [ExportLog]를 보여 준다. 설정은 화면을 떠날 때도 저장한다.
 * 매일 알림([ExportReminder])의 시각을 정한다. 화면을 만들 때 알람을 걸고, 알림 권한이 없으면 요청한다.
 */
class MainActivity : Activity() {

    private lateinit var serviceStatus: TextView
    private lateinit var roomNameInput: EditText
    private lateinit var viewersInput: EditText
    private lateinit var reminderTimeButton: Button
    private lateinit var startExportButton: Button
    private lateinit var exportLog: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        serviceStatus = findViewById(R.id.service_status)
        roomNameInput = findViewById(R.id.room_name)
        viewersInput = findViewById(R.id.viewers)
        reminderTimeButton = findViewById(R.id.reminder_time)
        startExportButton = findViewById(R.id.start_export)
        exportLog = findViewById(R.id.export_log)

        val settings = ExportSettings.load(this)
        roomNameInput.setText(settings.roomName)
        viewersInput.setText(settings.viewersText)
        findViewById<Button>(R.id.open_accessibility_settings).setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        startExportButton.setOnClickListener { startExportTest() }
        reminderTimeButton.setOnClickListener { pickReminderTime() }
        showReminderTime()
        requestNotificationPermission()
        ExportReminder.schedule(this)
    }

    override fun onResume() {
        super.onResume()
        showServiceStatus()
        exportLog.text = ExportLog.read(this)
    }

    override fun onPause() {
        super.onPause()
        enteredSettings().save(this)
    }

    private fun startExportTest() {
        val settings = enteredSettings()
        settings.save(this)
        if (settings.roomName.isEmpty()) roomNameInput.error = getString(R.string.room_name_required)
        if (settings.viewers.isEmpty()) viewersInput.error = getString(R.string.viewers_required)
        if (settings.isComplete) startService(ExportAccessibilityService.startIntent(this))
    }

    private fun pickReminderTime() {
        val current = ExportReminder.time(this)
        TimePickerDialog(this, { _, hour, minute ->
            ExportReminder.changeTime(this, LocalTime.of(hour, minute))
            showReminderTime()
        }, current.hour, current.minute, true).show()
    }

    private fun showReminderTime() {
        reminderTimeButton.text = getString(R.string.reminder_time, ExportReminder.time(this).toString())
    }

    private fun requestNotificationPermission() {
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), NOTIFICATION_PERMISSION_REQUEST)
        }
    }

    private fun enteredSettings(): ExportSettings =
        ExportSettings.of(roomNameInput.text.toString(), viewersInput.text.toString())

    private fun showServiceStatus() {
        val enabled = ExportAccessibilityService.isEnabled(this)
        serviceStatus.setText(if (enabled) R.string.service_enabled else R.string.service_disabled)
        startExportButton.isEnabled = enabled
    }

    private companion object {
        const val NOTIFICATION_PERMISSION_REQUEST = 1
    }
}
