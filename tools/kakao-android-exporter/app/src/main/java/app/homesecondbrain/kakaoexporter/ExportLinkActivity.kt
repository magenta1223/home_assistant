package app.homesecondbrain.kakaoexporter

import android.app.Activity
import android.os.Bundle

/**
 * Home의 "카카오톡에서 가져오기" 링크(intent://)가 여는 화면 없는 시작점.
 *
 * 웹 페이지의 링크는 Activity만 열 수 있어서 이 Activity가 [ExportAccessibilityService]에 시작을 맡기고 바로 닫힌다.
 * 링크는 어느 웹 페이지에서나 열 수 있으므로, 링크에서는 채팅방 이름 하나만 읽고 그 값은 채팅 목록의 이름을 맞춰 보는 데만 쓴다.
 * 채팅방 이름이 없거나 접근성 서비스가 꺼져 있으면 시작하지 않고 [ExportFailureReport]로 알린다.
 */
class ExportLinkActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val roomName = intent.data?.getQueryParameter(ROOM_NAME_PARAMETER)?.trim().orEmpty()
        when {
            roomName.isEmpty() -> ExportFailureReport.report(this, "링크에 채팅방 이름이 없어 시작하지 않음")
            !ExportAccessibilityService.isEnabled(this) -> ExportFailureReport.report(this, "접근성 서비스가 꺼져 있어 시작하지 않음")
            else -> startService(ExportAccessibilityService.startIntent(this, roomName))
        }
        finish()
    }

    private companion object {
        /** 링크에서 채팅방 이름을 담는 query parameter. Home의 kakaoExporterLink.ts에 같은 이름이 있다. */
        const val ROOM_NAME_PARAMETER = "room"
    }
}
