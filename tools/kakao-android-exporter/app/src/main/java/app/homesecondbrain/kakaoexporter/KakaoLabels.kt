package app.homesecondbrain.kakaoexporter

/**
 * Android 카카오톡에서 내보내기 단계마다 누를 요소의 문구.
 *
 * 화면 요소의 text나 contentDescription과 앞뒤 공백을 빼고 정확히 같아야 한다.
 * 실제 기기에서 확인하지 않은 값이라, 단계가 멈추면 로그의 노드 트리를 보고 여기만 고친다.
 */
internal object KakaoLabels {
    /** 하단 탭의 채팅 목록. */
    const val CHATS_TAB = "채팅"

    /** 채팅 목록 위의 검색 버튼. 채팅방이 목록에 보이지 않을 때만 누른다. */
    const val SEARCH = "검색"

    /** 채팅방 오른쪽 위의 ≡ 버튼. */
    const val ROOM_MENU = "메뉴"

    /** 채팅방 메뉴 서랍의 톱니바퀴 버튼. */
    const val ROOM_SETTINGS = "채팅방 설정"

    /** 채팅방 설정의 내보내기 항목. */
    const val EXPORT_CHAT = "대화 내용 내보내기"

    /** 내보내기 방식 중 텍스트만 공유하는 항목. */
    const val TEXT_ONLY = "텍스트 메시지만 보내기"
}
