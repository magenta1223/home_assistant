package app.homesecondbrain.kakaoexporter

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.TextView

/**
 * 내보내기 시험 화면.
 *
 * 채팅방 이름을 받아 [ExportAccessibilityService]에 시험을 맡기고, 서비스가 켜져 있는지와 [ExportLog]를 보여 준다.
 * 채팅방 이름은 다음 실행을 위해 기억한다.
 */
class MainActivity : Activity() {

    private lateinit var serviceStatus: TextView
    private lateinit var roomNameInput: EditText
    private lateinit var startExportButton: Button
    private lateinit var exportLog: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        serviceStatus = findViewById(R.id.service_status)
        roomNameInput = findViewById(R.id.room_name)
        startExportButton = findViewById(R.id.start_export)
        exportLog = findViewById(R.id.export_log)

        roomNameInput.setText(savedRoomName())
        findViewById<Button>(R.id.open_accessibility_settings).setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        startExportButton.setOnClickListener { startExportTest() }
    }

    override fun onResume() {
        super.onResume()
        showServiceStatus()
        exportLog.text = ExportLog.read(this)
    }

    private fun startExportTest() {
        val roomName = roomNameInput.text.toString().trim()
        if (roomName.isEmpty()) {
            roomNameInput.error = getString(R.string.room_name_required)
            return
        }
        saveRoomName(roomName)
        startService(ExportAccessibilityService.startIntent(this, roomName))
    }

    private fun showServiceStatus() {
        val enabled = ExportAccessibilityService.isEnabled(this)
        serviceStatus.setText(if (enabled) R.string.service_enabled else R.string.service_disabled)
        startExportButton.isEnabled = enabled
    }

    private fun savedRoomName(): String =
        getPreferences(MODE_PRIVATE).getString(KEY_ROOM_NAME, null) ?: getString(R.string.default_room_name)

    private fun saveRoomName(roomName: String) {
        getPreferences(MODE_PRIVATE).edit().putString(KEY_ROOM_NAME, roomName).apply()
    }

    private companion object {
        const val KEY_ROOM_NAME = "room_name"
    }
}
