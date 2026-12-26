package app.homesecondbrain.kakaoexporter

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import kotlin.concurrent.thread

/**
 * 카카오톡 화면을 차례로 눌러 채팅방 하나의 "대화 내용 내보내기"를 이 앱의 공유 대상([ShareReceiverActivity])으로 보내는 접근성 서비스.
 *
 * [startIntent]로 시작한다. 접근성 이벤트는 구독하지 않고 단계마다 화면을 다시 읽어, 누를 요소가 [STEP_TIMEOUT_MS] 안에
 * 나타나지 않으면 멈추고 멈춘 단계와 그때의 노드 트리를 [ExportLog]에 남긴다.
 * 공유 화면은 시스템이나 제조사 앱의 창이라 서비스 설정에서 패키지를 제한하지 않고, 단계마다 찾을 창을 코드에서 고른다.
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
            exportRoom(roomName)
        } catch (failure: ExportStepFailedException) {
            log("실패: ${failure.message}")
            log(describeWindows(windows))
        }
    }

    private fun exportRoom(roomName: String) {
        launchKakaoTalk()
        tap(KakaoLabels.CHATS_TAB, ::kakaoRoots)
        openRoom(roomName)
        tap(KakaoLabels.ROOM_MENU, ::kakaoRoots)
        tap(KakaoLabels.ROOM_SETTINGS, ::kakaoRoots)
        tap(KakaoLabels.EXPORT_CHAT, ::kakaoRoots)
        tap(KakaoLabels.TEXT_ONLY, ::kakaoRoots)
        val shareTarget = getString(R.string.app_name)
        tap(shareTarget, ::allRoots)
    }

    private fun launchKakaoTalk() {
        val launchIntent = packageManager.getLaunchIntentForPackage(KAKAO_PACKAGE)
            ?: throw ExportStepFailedException("카카오톡이 설치되어 있지 않음")
        startActivity(launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        await("카카오톡 화면") { kakaoRoots().firstOrNull() }
        log("카카오톡 실행")
    }

    /** 채팅 목록에서 [roomName]을 누른다. 목록에 보이지 않으면 카카오톡 검색으로 찾는다. */
    private fun openRoom(roomName: String) {
        val listedRoom = poll(ROOM_LIST_TIMEOUT_MS) { kakaoRoots().firstNotNullOfOrNull { it.findNodeLabeled(roomName) } }
        if (listedRoom != null) {
            click(listedRoom, roomName)
            return
        }
        log("'$roomName'이 목록에 보이지 않아 검색함")
        tap(KakaoLabels.SEARCH, ::kakaoRoots)
        typeSearchQuery(roomName)
        tap(roomName, ::kakaoRoots)
    }

    private fun typeSearchQuery(query: String) {
        val searchField = await("검색 입력칸") {
            kakaoRoots().firstNotNullOfOrNull { root -> root.selfAndDescendants().firstOrNull { it.isEditable } }
        }
        val arguments = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, query)
        }
        if (!searchField.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, arguments)) {
            throw ExportStepFailedException("검색어 입력이 거부됨")
        }
        log("검색어 '$query' 입력")
    }

    private fun tap(label: String, roots: () -> List<AccessibilityNodeInfo>) {
        click(await("'$label'") { roots().firstNotNullOfOrNull { it.findNodeLabeled(label) } }, label)
    }

    private fun click(node: AccessibilityNodeInfo, label: String) {
        val clickable = generateSequence(node) { it.parent }.firstOrNull { it.isClickable }
            ?: throw ExportStepFailedException("'$label'과 그 위에 누를 수 있는 요소가 없음")
        if (!clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            throw ExportStepFailedException("'$label' 누르기가 거부됨")
        }
        log("'$label' 누름")
    }

    private fun <T : Any> await(description: String, find: () -> T?): T =
        poll(STEP_TIMEOUT_MS, find)
            ?: throw ExportStepFailedException("$description: ${STEP_TIMEOUT_MS / 1_000}초 안에 나타나지 않음")

    private fun <T : Any> poll(timeoutMs: Long, find: () -> T?): T? {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        while (SystemClock.uptimeMillis() < deadline) {
            find()?.let { return it }
            SystemClock.sleep(POLL_INTERVAL_MS)
        }
        return find()
    }

    private fun allRoots(): List<AccessibilityNodeInfo> = windows.mapNotNull { it.root }

    private fun kakaoRoots(): List<AccessibilityNodeInfo> = allRoots().filter { it.packageName == KAKAO_PACKAGE }

    private fun log(message: String) = ExportLog.append(this, message)

    companion object {
        private const val EXTRA_ROOM_NAME = "room_name"
        private const val KAKAO_PACKAGE = "com.kakao.talk"
        private const val STEP_TIMEOUT_MS = 10_000L
        private const val ROOM_LIST_TIMEOUT_MS = 3_000L
        private const val POLL_INTERVAL_MS = 300L

        /** 채팅방 [roomName]의 내보내기 시험을 시작하는 startService용 Intent. */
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

private class ExportStepFailedException(message: String) : Exception(message)
