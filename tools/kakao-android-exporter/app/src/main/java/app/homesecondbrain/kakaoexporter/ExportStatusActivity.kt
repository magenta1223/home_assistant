package app.homesecondbrain.kakaoexporter

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.TextView

/**
 * 내보내기 상태와 로그 화면.
 *
 * 앱 목록에는 없고, 접근성 설정의 이 서비스 설정과 [ExportFailureReport] 알림에서 열린다.
 * 서비스가 켜져 있는지와 [ExportLog]를 보여 준다. 실패를 알림으로 받도록 화면을 만들 때 알림 권한이 없으면 요청한다.
 */
class ExportStatusActivity : Activity() {

    private lateinit var serviceStatus: TextView
    private lateinit var exportLog: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_export_status)
        serviceStatus = findViewById(R.id.service_status)
        exportLog = findViewById(R.id.export_log)

        findViewById<Button>(R.id.open_accessibility_settings).setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        requestNotificationPermission()
    }

    override fun onResume() {
        super.onResume()
        val enabled = ExportAccessibilityService.isEnabled(this)
        serviceStatus.setText(if (enabled) R.string.service_enabled else R.string.service_disabled)
        exportLog.text = ExportLog.read(this)
    }

    private fun requestNotificationPermission() {
        if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), NOTIFICATION_PERMISSION_REQUEST)
        }
    }

    private companion object {
        const val NOTIFICATION_PERMISSION_REQUEST = 1
    }
}
