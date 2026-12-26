package app.homesecondbrain.kakaoexporter

/**
 * Android 카카오톡에서 내보내기 단계마다 누를 요소의 문구.
 *
 * 화면 요소의 text나 contentDescription과 앞뒤 공백을 빼고 정확히 같아야 한다. [CHATS_TAB]과 채팅 목록 항목만 앞부분이 같으면 된다.
 * 카카오톡 26.11.1(Android 17)에서 확인한 값이다. 카카오톡이 바뀌어 단계가 멈추면 로그의 노드 트리를 보고 여기만 고친다.
 */
internal object KakaoLabels {
    /** 하단 탭의 채팅 목록. 새 메시지가 있으면 뒤에 새 업데이트 수가 붙는다. */
    const val CHATS_TAB = "채팅 탭"

    /** 채팅 목록 항목의 contentDescription("이름, 마지막 메시지, 시각")에서 채팅방 이름 바로 뒤에 오는 문구. */
    const val ROOM_NAME_END = ", "

    /** 채팅방 오른쪽 위의 ≡ 버튼. */
    const val ROOM_MENU = "메뉴 더보기"

    /** 채팅방 메뉴 서랍의 톱니바퀴 버튼. */
    const val ROOM_SETTINGS = "채팅방 설정"

    /** 채팅방 설정의 내보내기 항목. */
    const val EXPORT_CHAT = "대화 내용 내보내기"

    /** 내보내기 방식 중 텍스트 메시지만 파일로 첨부해 공유 화면으로 보내는 항목. */
    const val TEXT_ONLY = "텍스트 메시지만 저장"
}
