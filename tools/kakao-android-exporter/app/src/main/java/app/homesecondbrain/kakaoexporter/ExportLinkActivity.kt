package app.homesecondbrain.kakaoexporter

import android.app.Activity
import android.os.Bundle

/**
 * Home의 "카카오톡에서 가져오기" 링크(intent://)가 여는 화면 없는 시작점.
 *
 * 웹 페이지의 링크는 Activity만 열 수 있어서 이 Activity가 [ExportAccessibilityService]에 시작을 맡기고 바로 닫힌다.
 * 링크에 담긴 값은 하나도 읽지 않는다. 채팅방과 볼 수 있는 사람은 이 앱에 저장된 [ExportSettings]만 쓴다.
 * 접근성 서비스가 꺼져 있으면 시작하지 않고 [ExportFailureReport]로 알린다.
 */
class ExportLinkActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (ExportAccessibilityService.isEnabled(this)) {
            startService(ExportAccessibilityService.startIntent(this))
        } else {
            ExportFailureReport.report(this, "접근성 서비스가 꺼져 있어 시작하지 않음")
        }
        finish()
    }
}
