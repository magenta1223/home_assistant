package app.homesecondbrain.kakaoexporter

/**
 * Home(PWA)에서 누르거나 기다릴 요소의 문구.
 *
 * 공유 화면의 Home 항목과, 저장소 `web/src/pages/knowledge/KnowledgePage.vue`·`ImportJobProgress.vue`의 지식 주입 화면 문구다.
 * Home 화면 문구가 바뀌면 여기만 고친다.
 */
internal object HomeLabels {
    /** 공유 화면에서 Home 항목의 둘째 줄에 보이는 앱 이름. 같은 이름의 연락처나 대화와 구분된다. */
    const val SHARE_TARGET_APP_NAME = "Home Second Brain"

    /** 2단계(파일)에서 3단계(볼 수 있는 사람)로 넘기는 버튼. 파일을 읽는 동안은 꺼져 있다. */
    const val NEXT = "다음"

    /** 4단계(확인)의 저장 버튼. */
    const val SAVE = "분석하고 저장"

    /** 저장이 받아들여진 뒤 진행 화면에 보이는 첫 단계. */
    const val ACCEPTED = "접수됨"

    /** 저장이 거절됐을 때 보이는 문구의 앞부분. */
    val SAVE_FAILURES = listOf(
        "기록을 넣지 못했습니다",
        "이미 저장된 기록이 있어",
        "기록 저장을 지금 사용할 수 없습니다",
    )

    /** 3단계에서 [count]명을 체크한 뒤 4단계로 넘기는 버튼. */
    fun nextAfterChoosing(count: Int): String = "${count}명 선택 · 다음"
}
