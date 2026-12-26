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
 * 카카오톡 화면을 차례로 눌러 채팅방 하나의 "대화 내용 내보내기"를 Home(PWA)으로 보내고, Home의 지식 주입 화면에서 저장까지 누르는 접근성 서비스.
 *
 * Home은 받은 파일을 고른 채로 지식 주입 화면을 연다. 서비스는 [ExportSettings]의 볼 수 있는 사람을 체크하고 저장한다.
 *
 * Home의 링크가 연 [ExportLinkActivity]가 [startIntent]로 시작한다. 저장된 [ExportSettings]가 다 정해지지 않았으면 시작하지 않는다.
 * 설정이 다 정해지지 않아 시작하지 못하거나 단계가 멈추면 [ExportFailureReport]로 알린다.
 * 이미 진행 중일 때 온 요청은 진행 중인 시험이 화면에 보이므로 로그에만 남긴다.
 * 창 변경 이벤트는 시스템이 노드 캐시를 새로 고치도록 구독만 하고 처리하지 않는다.
 * 단계마다 화면을 다시 읽어, 누를 요소가 [STEP_TIMEOUT_MS] 안에 나타나지 않으면 멈추고
 * 멈춘 단계와 그때의 노드 트리를 [ExportLog]에 남긴다.
 * 공유 화면은 시스템이나 제조사 앱의 창이라 서비스 설정에서 패키지를 제한하지 않고, 단계마다 찾을 창을 코드에서 고른다.
 */
class ExportAccessibilityService : AccessibilityService() {

    private var exportThread: Thread? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startExport(ExportSettings.load(this))
        return START_NOT_STICKY
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) = Unit

    override fun onInterrupt() = Unit

    private fun startExport(settings: ExportSettings) {
        if (!settings.isComplete) {
            ExportFailureReport.report(this, "채팅방 이름이나 볼 수 있는 사람이 정해지지 않아 시작하지 않음")
            return
        }
        if (exportThread?.isAlive == true) {
            log("이미 시험이 진행 중이라 새 요청을 무시함")
            return
        }
        exportThread = thread(name = "kakao-export") { runExport(settings) }
    }

    private fun runExport(settings: ExportSettings) {
        ExportLog.clear(this)
        log("'${settings.roomName}' 내보내기 시험 시작")
        try {
            exportRoom(settings)
        } catch (failure: ExportStepFailedException) {
            ExportFailureReport.report(this, failure.message.orEmpty())
            log(describeWindows(windows))
        }
    }

    private fun exportRoom(settings: ExportSettings) {
        launchKakaoTalk()
        openChatsTab()
        openRoom(settings.roomName)
        tap(KakaoLabels.ROOM_MENU, ::kakaoRoots)
        tap(KakaoLabels.ROOM_SETTINGS, ::kakaoRoots)
        tap(KakaoLabels.EXPORT_CHAT, ::kakaoRoots)
        tap(KakaoLabels.TEXT_ONLY, ::kakaoRoots)
        chooseHomeAsShareTarget()
        saveInHome(settings.viewers)
    }

    private fun launchKakaoTalk() {
        val launchIntent = packageManager.getLaunchIntentForPackage(KAKAO_PACKAGE)
            ?: throw ExportStepFailedException("카카오톡이 설치되어 있지 않음")
        startActivity(launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        await("카카오톡 화면") { kakaoRoots().firstOrNull() }
        log("카카오톡 실행")
    }

    /**
     * 하단 채팅 탭을 열고, 탭이 선택된 것으로 바뀔 때까지 기다린다. 그래야 다음 단계가 친구 탭의 목록을 채팅 목록으로 잡지 않는다.
     * 탭 문구 뒤에는 새 업데이트 수가 붙고, 이미 고른 탭은 누를 수 없게 바뀌므로 그때는 그대로 둔다.
     */
    private fun openChatsTab() {
        val chatsTab = await("'${KakaoLabels.CHATS_TAB}'") { findChatsTab() }
        if (chatsTab.isSelected) {
            log("'${KakaoLabels.CHATS_TAB}'이 이미 열려 있음")
            return
        }
        click(chatsTab, KakaoLabels.CHATS_TAB)
        await("'${KakaoLabels.CHATS_TAB}' 선택됨") { findChatsTab()?.takeIf { it.isSelected } }
    }

    private fun findChatsTab(): AccessibilityNodeInfo? =
        kakaoRoots().firstNotNullOfOrNull { it.findNodeLabelStartingWith(KakaoLabels.CHATS_TAB) }

    /** 열린 채팅 탭의 목록에서 [roomName]을 누른다. 목록을 맨 위로 올린 뒤, 채팅방이 보일 때까지 한 화면씩 내린다. */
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
        tap(HomeLabels.SHARE_TARGET_APP_NAME) { listOfNotNull(shareSheetRoot()) }
    }

    /** Home의 지식 주입 화면에서 [viewers]를 볼 수 있는 사람으로 체크하고 저장한다. 가족 공개로 바꾸지 않는다. */
    private fun saveInHome(viewers: List<String>) {
        tapWhenEnabled(HomeLabels.NEXT)
        viewers.forEach(::checkViewer)
        tapWhenEnabled(HomeLabels.nextAfterChoosing(viewers.size))
        tapWhenEnabled(HomeLabels.SAVE)
        awaitSaveAccepted()
    }

    /** Home 화면의 [label] 버튼이 켜지기를 기다렸다가 누른다. */
    private fun tapWhenEnabled(label: String) {
        click(await("'$label'") { homeRoot()?.findNodeLabeled(label)?.takeIf { it.isEnabled } }, label)
    }

    /**
     * 볼 수 있는 사람 목록에서 [name]의 체크 상자를 누른다.
     *
     * 공유로 열린 Home은 체크를 모두 비운 채 시작한다. 혹시 이미 체크돼 있어 체크가 풀리면 체크한 사람 수가 맞지 않아
     * 다음 버튼 단계에서 멈추므로, 잘못된 사람으로 저장되지 않는다.
     */
    private fun checkViewer(name: String) {
        val checkBox = await("볼 수 있는 사람 '$name'") {
            homeRoot()?.findNodeLabeled(name)?.let { label -> generateSequence(label) { it.parent }.firstOrNull { it.isCheckable } }
        }
        click(checkBox, name)
    }

    /** 저장 결과를 기다린다. Home이 저장을 거절하면 거절 문구와 함께 멈춘다. */
    private fun awaitSaveAccepted() {
        val shownOutcome = await("저장 결과", SAVE_RESULT_TIMEOUT_MS) {
            homeRoot()?.let { root ->
                (listOf(HomeLabels.ACCEPTED) + HomeLabels.SAVE_FAILURES).firstOrNull { root.findNodeLabelStartingWith(it) != null }
            }
        }
        if (shownOutcome != HomeLabels.ACCEPTED) {
            throw ExportStepFailedException("Home이 저장을 거절함: $shownOutcome…")
        }
        log("Home 저장 접수됨")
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

    private fun <T : Any> await(description: String, timeoutMs: Long = STEP_TIMEOUT_MS, find: () -> T?): T {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        while (SystemClock.uptimeMillis() < deadline) {
            find()?.let { return it }
            SystemClock.sleep(POLL_INTERVAL_MS)
        }
        return find() ?: throw ExportStepFailedException("$description: ${timeoutMs / 1_000}초 안에 나타나지 않음")
    }

    private fun allRoots(): List<AccessibilityNodeInfo> = windows.mapNotNull { it.root }

    private fun kakaoRoots(): List<AccessibilityNodeInfo> = allRoots().filter { it.packageName == KAKAO_PACKAGE }

    private fun shareSheetRoot(): AccessibilityNodeInfo? =
        windows.firstOrNull { it.isActive }?.root?.takeIf { it.packageName != KAKAO_PACKAGE && it.packageName != packageName }

    /** 앞에 있는 Home 창. Home PWA는 Chrome의 WebAPK로 열려 창의 package가 Chrome이다. */
    private fun homeRoot(): AccessibilityNodeInfo? =
        windows.firstOrNull { it.isActive }?.root?.takeIf { it.packageName == HOME_BROWSER_PACKAGE }

    private fun log(message: String) = ExportLog.append(this, message)

    companion object {
        private const val KAKAO_PACKAGE = "com.kakao.talk"
        private const val HOME_BROWSER_PACKAGE = "com.android.chrome"
        private const val STEP_TIMEOUT_MS = 10_000L
        private const val POLL_INTERVAL_MS = 300L

        /**
         * Home이 "접수됨"을 보이기까지 기다리는 시간. Home은 파일을 다 올린 뒤에야 접수 결과를 보인다.
         * 카카오톡 내보내기는 base64가 아닌 텍스트 그대로 올라가므로, Home이 받는 파일의 상한 20MB를
         * 느린 휴대폰 업로드(약 3Mbps)로 올리는 시간(약 55초)에 맞췄다.
         */
        private const val SAVE_RESULT_TIMEOUT_MS = 60_000L

        /** 목록을 한 번 넘긴 뒤 새 항목이 그려질 때까지 기다리는 시간. 짧으면 넘기기 전 화면을 읽고 지나친다. */
        private const val SCROLL_SETTLE_MS = 500L

        /** 저장된 [ExportSettings]로 내보내기를 시작하는 startService용 Intent. */
        fun startIntent(context: Context): Intent = Intent(context, ExportAccessibilityService::class.java)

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
