package app.homesecondbrain.kakaoexporter

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import android.view.accessibility.AccessibilityNodeInfo
import kotlin.concurrent.thread

/**
 * 카카오톡 화면을 차례로 눌러 채팅방 하나의 "대화 내용 내보내기"를 Home(PWA)의 공유 대상으로 보내는 접근성 서비스.
 *
 * Home은 받은 파일을 고른 채로 지식 추가 화면을 연다. 저장은 그 화면에서 사람이 한다.
 *
 * [startIntent]로 시작한다. 창 변경 이벤트는 시스템이 노드 캐시를 새로 고치도록 구독만 하고 처리하지 않는다.
 * 단계마다 화면을 다시 읽어, 누를 요소가 [STEP_TIMEOUT_MS] 안에 나타나지 않으면 멈추고
 * 멈춘 단계와 그때의 노드 트리를 [ExportLog]에 남긴다.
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
        openChatsTab()
        openRoom(roomName)
        tap(KakaoLabels.ROOM_MENU, ::kakaoRoots)
        tap(KakaoLabels.ROOM_SETTINGS, ::kakaoRoots)
        tap(KakaoLabels.EXPORT_CHAT, ::kakaoRoots)
        tap(KakaoLabels.TEXT_ONLY, ::kakaoRoots)
        chooseHomeAsShareTarget()
    }

    private fun launchKakaoTalk() {
        val launchIntent = packageManager.getLaunchIntentForPackage(KAKAO_PACKAGE)
            ?: throw ExportStepFailedException("카카오톡이 설치되어 있지 않음")
        startActivity(launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        await("카카오톡 화면") { kakaoRoots().firstOrNull() }
        log("카카오톡 실행")
    }

    /** 하단 채팅 탭을 누른다. 탭 문구 뒤에는 새 업데이트 수가 붙고, 이미 고른 탭은 누를 수 없게 바뀌므로 그때는 그대로 둔다. */
    private fun openChatsTab() {
        val chatsTab = await("'${KakaoLabels.CHATS_TAB}'") {
            kakaoRoots().firstNotNullOfOrNull { it.findNodeLabelStartingWith(KakaoLabels.CHATS_TAB) }
        }
        if (chatsTab.isSelected) {
            log("'${KakaoLabels.CHATS_TAB}'이 이미 열려 있음")
            return
        }
        click(chatsTab, KakaoLabels.CHATS_TAB)
    }

    /** 채팅 목록에서 [roomName]을 누른다. 목록을 맨 위로 올린 뒤, 채팅방이 보일 때까지 한 화면씩 내린다. */
    private fun openRoom(roomName: String) {
        val label = roomName + KakaoLabels.ROOM_NAME_END
        val chatList = await("채팅 목록") { kakaoRoots().firstNotNullOfOrNull { it.findMainList() } }
        scrollToTop(chatList)
        val room = scrollUntilFound(chatList, "채팅방 '$roomName'") {
            kakaoRoots().firstNotNullOfOrNull { it.findNodeLabelStartingWith(label) }
        }
        click(room, roomName)
    }

    private fun scrollToTop(list: AccessibilityNodeInfo) {
        while (list.performAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)) {
            SystemClock.sleep(SCROLL_SETTLE_MS)
        }
    }

    /** [find]가 노드를 찾을 때까지 [list]를 한 화면씩 내린다. 끝까지 내려도 없으면 [description] 단계에서 멈춘다. */
    private tailrec fun scrollUntilFound(
        list: AccessibilityNodeInfo,
        description: String,
        find: () -> AccessibilityNodeInfo?,
    ): AccessibilityNodeInfo {
        val found = find()
        if (found != null) return found
        if (!list.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)) {
            throw ExportStepFailedException("$description: 목록 끝까지 내려도 없음")
        }
        SystemClock.sleep(SCROLL_SETTLE_MS)
        return scrollUntilFound(list, description, find)
    }

    /** 공유 화면에서 Home을 누른다. 공유 대상의 둘째 줄에 보이는 앱 이름으로 찾아, 같은 이름의 연락처나 대화를 피한다. */
    private fun chooseHomeAsShareTarget() {
        tap(HOME_APP_NAME) { listOfNotNull(shareSheetRoot()) }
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

    private fun <T : Any> await(description: String, find: () -> T?): T {
        val deadline = SystemClock.uptimeMillis() + STEP_TIMEOUT_MS
        while (SystemClock.uptimeMillis() < deadline) {
            find()?.let { return it }
            SystemClock.sleep(POLL_INTERVAL_MS)
        }
        return find() ?: throw ExportStepFailedException("$description: ${STEP_TIMEOUT_MS / 1_000}초 안에 나타나지 않음")
    }

    private fun allRoots(): List<AccessibilityNodeInfo> = windows.mapNotNull { it.root }

    private fun kakaoRoots(): List<AccessibilityNodeInfo> = allRoots().filter { it.packageName == KAKAO_PACKAGE }

    private fun shareSheetRoot(): AccessibilityNodeInfo? =
        windows.firstOrNull { it.isActive }?.root?.takeIf { it.packageName != KAKAO_PACKAGE && it.packageName != packageName }

    private fun log(message: String) = ExportLog.append(this, message)

    companion object {
        private const val EXTRA_ROOM_NAME = "room_name"
        private const val KAKAO_PACKAGE = "com.kakao.talk"
        private const val HOME_APP_NAME = "Home Second Brain"
        private const val STEP_TIMEOUT_MS = 10_000L
        private const val POLL_INTERVAL_MS = 300L

        /** 목록을 한 번 넘긴 뒤 새 항목이 그려질 때까지 기다리는 시간. 짧으면 넘기기 전 화면을 읽고 지나친다. */
        private const val SCROLL_SETTLE_MS = 500L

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
