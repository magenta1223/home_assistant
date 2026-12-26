package app.homesecondbrain.kakaoexporter

/**
 * Android 뱅크샐러드에서 내보내기 단계마다 찾을 요소의 문구.
 *
 * 화면 요소의 text나 contentDescription과 앞뒤 공백을 빼고 정확히 같아야 한다.
 * 뱅크샐러드 26.52.2에서 확인한 값이다. 뱅크샐러드가 바뀌어 단계가 멈추면 로그의 노드 트리를 보고 여기만 고친다.
 */
internal object BanksaladLabels {
    /** 홈 위에 뜨는 광고에만 있는 버튼. 가계부 설정에도 "닫기"가 있어, 광고가 떠 있는지는 이 버튼으로 안다. */
    const val AD_SNOOZE = "하루동안 보지 않기"

    /** 홈 위에 뜨는 광고의 닫기 버튼. */
    const val AD_CLOSE = "닫기"

    /** 하단 탭의 가계부. */
    const val LEDGER_TAB = "AccountBook"

    /** 가계부 화면의 제목. 하단 탭의 선택 표시는 홈에 남아 있어, 가계부가 열렸는지는 이 제목으로 안다. */
    const val LEDGER_TITLE = "가계부"

    /** 가계부 오른쪽 위의 톱니바퀴 버튼. */
    const val LEDGER_SETTINGS = "설정"

    /** 가계부 설정의 내보내기 항목. */
    const val EXPORT_DATA = "데이터 내보내기"

    /** 내보내기 화면에 처음부터 골라져 있는 기간. */
    const val DEFAULT_PERIOD = "최근 1년"

    /** 내보내기 화면의 동의 체크박스 문구. */
    const val CONSENT = "개인정보 수집 및 이용에 동의합니다"

    /** 내보내기 화면의 메일 주소 줄. 이 줄을 눌러야 입력칸이 생긴다. */
    const val MAIL_ADDRESS = "이메일"

    /** 내보내기를 요청하는 버튼. 메일 주소와 동의가 채워지기 전에는 꺼져 있다. */
    const val EXPORT = "내보내기"

    /** 내보낸 파일의 비밀번호를 정하는 화면의 제목. 그 아래 숫자판의 문구는 숫자 그대로다. */
    const val FILE_PASSWORD_TITLE = "내보낼 엑셀 파일의\n비밀번호를 설정해주세요"

    /** 파일 비밀번호를 한 번 더 넣는 화면의 제목. 숫자 네 개를 다 누르면 저절로 이 화면으로 넘어온다. */
    const val FILE_PASSWORD_AGAIN_TITLE = "확인을 위해 한 번 더\n입력해주세요"

    /** 메일을 보냈다고 알리는 마지막 화면의 제목. */
    const val EXPORT_DONE = "내보내기 완료"

    /** 마지막 화면을 닫는 버튼. */
    const val EXPORT_DONE_CONFIRM = "확인"
}
