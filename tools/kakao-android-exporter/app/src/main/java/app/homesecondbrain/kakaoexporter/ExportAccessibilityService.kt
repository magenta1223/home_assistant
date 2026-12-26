package app.homesecondbrain.kakaoexporter

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import kotlin.concurrent.thread

/**
 * Home(PWA)이 요청한 내보내기를 다른 앱의 화면을 대신 눌러 진행하는 접근성 서비스.
 *
 * Home의 링크가 연 [ExportLinkActivity]와 [BanksaladLinkActivity]가 시작하고, [KakaoTalkExport]와 [BanksaladExport]가 단계를 밟는다.
 * 단계가 멈추면 [ExportFailureReport]로 알리고 그때의 노드 트리를 [ExportLog]에 남긴다.
 * 이미 진행 중일 때 온 요청은 진행 중인 시험이 화면에 보이므로 로그에만 남긴다.
 * 창 변경 이벤트는 시스템이 창 목록과 노드 캐시를 새로 고치도록 구독만 하고 처리하지 않는다.
 * 단계마다 다른 앱의 창을 읽으므로 서비스 설정에서 패키지를 제한하지 않는다.
 */
class ExportAccessibilityService : AccessibilityService() {

    private var exportThread: Thread? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        intent?.getStringExtra(EXTRA_ROOM_NAME)?.let { roomName ->
            startExport("카카오톡 '$roomName'") { KakaoTalkExport(it).exportRoom(roomName) }
        }
        val mailAddress = intent?.getStringExtra(EXTRA_MAIL_ADDRESS)
        val filePassword = intent?.getStringExtra(EXTRA_FILE_PASSWORD)
        if (mailAddress != null && filePassword != null) {
            startExport("뱅크샐러드") { BanksaladExport(it).exportTo(mailAddress, filePassword) }
        }
        return START_NOT_STICKY
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) = Unit

    override fun onInterrupt() = Unit

    private fun startExport(target: String, export: (ExportScreen) -> Unit) {
        if (exportThread?.isAlive == true) {
            log("이미 시험이 진행 중이라 새 요청을 무시함")
            return
        }
        exportThread = thread(name = "export") { runExport(target, export) }
    }

    private fun runExport(target: String, export: (ExportScreen) -> Unit) {
        ExportLog.clear(this)
        log("$target 내보내기 시험 시작")
        try {
            export(ExportScreen(this))
        } catch (failure: ExportStepFailedException) {
            ExportFailureReport.report(this, failure.message.orEmpty())
            log(describeWindows(windows))
        }
    }

    private fun log(message: String) = ExportLog.append(this, message)

    companion object {
        private const val EXTRA_ROOM_NAME = "room_name"
        private const val EXTRA_MAIL_ADDRESS = "mail_address"
        private const val EXTRA_FILE_PASSWORD = "file_password"

        /** 카카오톡 채팅 목록에서 이름이 [roomName]인 채팅방을 Home으로 내보내기 시작한다. 서비스가 꺼져 있으면 실패로 알린다. */
        fun exportKakaoTalkRoom(context: Context, roomName: String) =
            start(context, Bundle().apply { putString(EXTRA_ROOM_NAME, roomName) })

        /** 뱅크샐러드의 최근 1년 내역을 [filePassword]로 잠가 [mailAddress]로 내보내기 시작한다. 서비스가 꺼져 있으면 실패로 알린다. */
        fun exportBanksalad(context: Context, mailAddress: String, filePassword: String) =
            start(
                context,
                Bundle().apply {
                    putString(EXTRA_MAIL_ADDRESS, mailAddress)
                    putString(EXTRA_FILE_PASSWORD, filePassword)
                },
            )

        private fun start(context: Context, request: Bundle) {
            if (!isEnabled(context)) {
                ExportFailureReport.report(context, "접근성 서비스가 꺼져 있어 시작하지 않음")
                return
            }
            context.startService(Intent(context, ExportAccessibilityService::class.java).putExtras(request))
        }

        /** 사용자가 접근성 설정에서 이 서비스를 켰는지. */
        fun isEnabled(context: Context): Boolean =
            context.getSystemService(AccessibilityManager::class.java)
                .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                .any { enabledService ->
                    enabledService.resolveInfo.serviceInfo.let {
                        it.packageName == context.packageName && it.name == ExportAccessibilityService::class.java.name
                    }
                }
    }
}
