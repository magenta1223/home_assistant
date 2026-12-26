package app.homesecondbrain.kakaoexporter

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import kotlin.concurrent.thread

/**
 * Home(PWA)이 요청한 내보내기를 다른 앱의 화면을 대신 눌러 진행하는 접근성 서비스.
 *
 * Home의 링크가 연 [ExportLinkActivity]가 링크의 채팅방 이름을 담아 [startIntent]로 시작하고, [KakaoTalkExport]가 단계를 밟는다.
 * 단계가 멈추면 [ExportFailureReport]로 알리고 그때의 노드 트리를 [ExportLog]에 남긴다.
 * 이미 진행 중일 때 온 요청은 진행 중인 시험이 화면에 보이므로 로그에만 남긴다.
 * 창 변경 이벤트는 시스템이 노드 캐시를 새로 고치도록 구독만 하고 처리하지 않는다.
 * 단계마다 다른 앱의 창을 읽으므로 서비스 설정에서 패키지를 제한하지 않는다.
 */
class ExportAccessibilityService : AccessibilityService() {

    private var exportThread: Thread? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        intent?.getStringExtra(EXTRA_ROOM_NAME)?.let(::startExport)
        return START_NOT_STICKY
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) = Unit

    override fun onInterrupt() = Unit

    private fun startExport(roomName: String) {
        if (exportThread?.isAlive == true) {
            log("이미 시험이 진행 중이라 새 요청을 무시함")
            return
        }
        exportThread = thread(name = "kakao-export") { runExport(roomName) }
    }

    private fun runExport(roomName: String) {
        ExportLog.clear(this)
        log("'$roomName' 내보내기 시험 시작")
        try {
            KakaoTalkExport(ExportScreen(this)).exportRoom(roomName)
        } catch (failure: ExportStepFailedException) {
            ExportFailureReport.report(this, failure.message.orEmpty())
            log(describeWindows(windows))
        }
    }

    private fun log(message: String) = ExportLog.append(this, message)

    companion object {
        private const val EXTRA_ROOM_NAME = "room_name"

        /** 채팅 목록에서 이름이 [roomName]인 채팅방을 내보내는 startService용 Intent. */
        fun startIntent(context: Context, roomName: String): Intent =
            Intent(context, ExportAccessibilityService::class.java).putExtra(EXTRA_ROOM_NAME, roomName)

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
