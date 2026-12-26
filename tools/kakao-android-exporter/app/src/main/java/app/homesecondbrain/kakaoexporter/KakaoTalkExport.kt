package app.homesecondbrain.kakaoexporter

import android.view.accessibility.AccessibilityNodeInfo

/**
 * 카카오톡 채팅방 하나의 "대화 내용 내보내기"를 Home(PWA)으로 공유하는 단계.
 *
 * 공유 화면에서 Home을 누르면 끝나고, 볼 수 있는 사람을 정해 저장하는 일은 Home이 한다.
 * 공유 화면은 시스템이나 제조사 앱의 창이라 카카오톡도 이 앱도 아닌 앞의 창에서 찾는다.
 */
internal class KakaoTalkExport(private val screen: ExportScreen) {

    /** 채팅 목록에서 이름이 [roomName]인 채팅방을 내보내 공유 화면에서 Home을 누른다. */
    fun exportRoom(roomName: String) {
        screen.launch(KAKAO_PACKAGE, "카카오톡")
        openChatsTab()
        openRoom(roomName)
        screen.tap(KakaoLabels.ROOM_MENU, ::kakaoRoots)
        screen.tap(KakaoLabels.ROOM_SETTINGS, ::kakaoRoots)
        screen.tap(KakaoLabels.EXPORT_CHAT, ::kakaoRoots)
        screen.tap(KakaoLabels.TEXT_ONLY, ::kakaoRoots)
        chooseHomeAsShareTarget()
    }

    /**
     * 하단 채팅 탭을 열고, 탭이 선택된 것으로 바뀔 때까지 기다린다. 그래야 다음 단계가 친구 탭의 목록을 채팅 목록으로 잡지 않는다.
     * 탭 문구 뒤에는 새 업데이트 수가 붙고, 이미 고른 탭은 누를 수 없게 바뀌므로 그때는 그대로 둔다.
     */
    private fun openChatsTab() {
        val chatsTab = screen.await("'${KakaoLabels.CHATS_TAB}'") { findChatsTab() }
        if (chatsTab.isSelected) {
            screen.log("'${KakaoLabels.CHATS_TAB}'이 이미 열려 있음")
            return
        }
        screen.click(chatsTab, KakaoLabels.CHATS_TAB)
        screen.await("'${KakaoLabels.CHATS_TAB}' 선택됨") { findChatsTab()?.takeIf { it.isSelected } }
    }

    private fun findChatsTab(): AccessibilityNodeInfo? =
        kakaoRoots().firstNotNullOfOrNull { it.findNodeLabelStartingWith(KakaoLabels.CHATS_TAB) }

    /** 열린 채팅 탭의 목록에서 [roomName]을 누른다. 목록을 맨 위로 올린 뒤, 채팅방이 보일 때까지 한 화면씩 내린다. */
    private fun openRoom(roomName: String) {
        val label = roomName + KakaoLabels.ROOM_NAME_END
        val chatList = screen.await("채팅 목록") { kakaoRoots().firstNotNullOfOrNull { it.findMainList() } }
        screen.scrollToTop(chatList)
        val room = screen.scrollUntilFound(chatList, "채팅방 '$roomName'") {
            kakaoRoots().firstNotNullOfOrNull { it.findNodeLabelStartingWith(label) }
        }
        screen.click(room, roomName)
    }

    /** 공유 화면에서 Home을 누른다. 공유 대상의 둘째 줄에 보이는 앱 이름으로 찾아, 같은 이름의 연락처나 대화를 피한다. */
    private fun chooseHomeAsShareTarget() {
        screen.tap(HOME_SHARE_TARGET) { listOfNotNull(shareSheetRoot()) }
    }

    private fun kakaoRoots(): List<AccessibilityNodeInfo> = screen.rootsOf(KAKAO_PACKAGE)

    private fun shareSheetRoot(): AccessibilityNodeInfo? =
        screen.activeRoot()?.takeIf { it.packageName != KAKAO_PACKAGE && it.packageName != screen.ownPackage }

    private companion object {
        const val KAKAO_PACKAGE = "com.kakao.talk"

        /** 공유 화면에서 Home 항목의 둘째 줄에 보이는 앱 이름. Home PWA의 manifest name이다. */
        const val HOME_SHARE_TARGET = "Home Second Brain"
    }
}
