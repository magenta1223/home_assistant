package app.homesecondbrain.kakaoexporter

import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo

/**
 * 뱅크샐러드 가계부의 최근 1년 내역을 메일로 보내는 "데이터 내보내기" 단계.
 *
 * 뱅크샐러드는 열 때 지문을 묻는다. 지문은 사용자가 직접 대고, 이 단계는 그동안 하단 탭이 나타나기를 기다린다.
 * "내보내기" 다음 화면은 아직 확인하지 못해, 그 화면에서 멈추고 실패로 알린다.
 */
internal class BanksaladExport(private val screen: ExportScreen) {

    /** 최근 1년 내역을 [mailAddress]로 보내 달라고 뱅크샐러드에 요청한다. */
    fun exportTo(mailAddress: String) {
        screen.launch(BANKSALAD_PACKAGE, "뱅크샐러드")
        waitForUnlock()
        closeAd()
        openLedger()
        openExportForm()
        agreeToConsent()
        enterMailAddress(mailAddress)
        submit()
        stopAtUnknownScreen()
    }

    /** 사용자가 지문을 대어 하단 탭이나 그 위의 광고가 보일 때까지 기다린다. */
    private fun waitForUnlock() {
        screen.await("뱅크샐러드 잠금 해제", UNLOCK_TIMEOUT_MS) {
            find(BanksaladLabels.AD_CLOSE) ?: find(BanksaladLabels.LEDGER_TAB)
        }
    }

    /** 홈 위에 광고가 떠 있으면 닫는다. */
    private fun closeAd() {
        find(BanksaladLabels.AD_CLOSE)?.let { screen.click(it, BanksaladLabels.AD_CLOSE) }
    }

    private fun openLedger() {
        screen.tap(BanksaladLabels.LEDGER_TAB, ::banksaladRoots)
        awaitLabel(BanksaladLabels.LEDGER_TITLE)
    }

    private fun openExportForm() {
        screen.tap(BanksaladLabels.LEDGER_SETTINGS, ::banksaladRoots)
        screen.tap(BanksaladLabels.EXPORT_DATA, ::banksaladRoots)
        awaitLabel(BanksaladLabels.DEFAULT_PERIOD)
    }

    /** 동의를 체크한다. 이미 체크되어 있으면 그대로 둔다. */
    private fun agreeToConsent() {
        val consent = awaitLabel(BanksaladLabels.CONSENT)
        if (isConsentTicked(consent)) return
        screen.click(consent, BanksaladLabels.CONSENT)
        screen.await("동의 체크됨") { find(BanksaladLabels.CONSENT)?.takeIf(::isConsentTicked) }
    }

    /** 동의 문구를 감싼 누를 수 있는 줄 안의 체크박스가 체크되어 있는지. */
    private fun isConsentTicked(consent: AccessibilityNodeInfo): Boolean =
        consent.selfOrClickableAncestor()?.selfAndDescendants().orEmpty().any { it.isTicked() }

    /** 메일 주소 줄을 눌러 생긴 입력칸에 [mailAddress]를 넣는다. */
    private fun enterMailAddress(mailAddress: String) {
        screen.touch(awaitLabel(BanksaladLabels.MAIL_ADDRESS), BanksaladLabels.MAIL_ADDRESS)
        screen.enterText(screen.await("메일 주소 입력칸") { findMailField() }, mailAddress)
        screen.await("메일 주소 입력됨") { findMailField()?.takeIf { it.text?.toString() == mailAddress } }
    }

    private fun findMailField(): AccessibilityNodeInfo? =
        banksaladRoots().firstNotNullOfOrNull { root -> root.selfAndDescendants().firstOrNull { it.isEditable } }

    private fun submit() {
        val export = screen.await("켜진 '${BanksaladLabels.EXPORT}' 버튼") {
            find(BanksaladLabels.EXPORT)?.takeIf { it.isEnabled && it.selfOrClickableAncestor()?.isEnabled == true }
        }
        screen.click(export, BanksaladLabels.EXPORT)
    }

    /** 다음 화면이 그려지기를 기다렸다가 멈춘다. 그래야 실패 기록의 노드 트리에 다음 화면이 남는다. */
    private fun stopAtUnknownScreen(): Nothing {
        SystemClock.sleep(NEXT_SCREEN_MS)
        throw ExportStepFailedException("뱅크샐러드 '${BanksaladLabels.EXPORT}'를 누른 다음 단계는 아직 만들지 않음")
    }

    private fun awaitLabel(label: String): AccessibilityNodeInfo = screen.await("'$label'") { find(label) }

    private fun find(label: String): AccessibilityNodeInfo? = banksaladRoots().firstNotNullOfOrNull { it.findNodeLabeled(label) }

    private fun banksaladRoots(): List<AccessibilityNodeInfo> = screen.rootsOf(BANKSALAD_PACKAGE)

    private companion object {
        const val BANKSALAD_PACKAGE = "com.rainist.banksalad2"

        /** 사용자가 지문을 댈 때까지 기다리는 시간. */
        const val UNLOCK_TIMEOUT_MS = 60_000L

        /** 내보내기를 요청한 뒤 다음 화면이 그려질 때까지 기다리는 시간. */
        const val NEXT_SCREEN_MS = 3_000L
    }
}
