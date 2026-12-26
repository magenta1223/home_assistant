package app.homesecondbrain.kakaoexporter

import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo

/**
 * 뱅크샐러드 가계부의 최근 1년 내역을 메일로 보내는 "데이터 내보내기" 단계.
 *
 * 뱅크샐러드는 열 때 지문을 묻는다. 지문은 사용자가 직접 대고, 이 단계는 그동안 잠금 화면이 사라지기를 기다린다.
 * 뱅크샐러드는 새로 열어도 지난번에 보던 화면을 이어서 보여 주므로, 이미 열려 있는 화면은 다시 열지 않는다.
 * 다 보내면 뱅크샐러드의 "내보내기 완료" 화면을 그대로 두어 사용자가 결과를 보게 한다.
 */
internal class BanksaladExport(private val screen: ExportScreen) {

    /** 최근 1년 내역을 비밀번호 [filePassword]로 잠가 [mailAddress]로 보내 달라고 뱅크샐러드에 요청한다. */
    fun exportTo(mailAddress: String, filePassword: String) {
        screen.launch(BANKSALAD_PACKAGE, "뱅크샐러드")
        waitForUnlock()
        closeAd()
        closeLastResult()
        openExportForm()
        agreeToConsent()
        screen.withKeyboardHidden {
            enterMailAddress(mailAddress)
            submit()
        }
        enterFilePassword(BanksaladLabels.FILE_PASSWORD_TITLE, filePassword)
        enterFilePassword(BanksaladLabels.FILE_PASSWORD_AGAIN_TITLE, filePassword)
        awaitLabel(BanksaladLabels.EXPORT_DONE)
        screen.log("뱅크샐러드 내보내기 완료")
    }

    /**
     * 사용자가 지문을 대어 뱅크샐러드 화면이 보일 때까지 기다린다. 광고, 하단 탭, 가계부 설정, 내보내기 화면, 지난번 완료 화면 중 하나로 안다.
     * 지난번 화면이 잠깐 보인 뒤에 잠금 화면이 덮이므로, 잠금 화면이 뜰 시간을 먼저 준다.
     */
    private fun waitForUnlock() {
        SystemClock.sleep(LOCK_SCREEN_MS)
        screen.await("뱅크샐러드 잠금 해제", UNLOCK_TIMEOUT_MS) {
            listOf(
                BanksaladLabels.AD_SNOOZE,
                BanksaladLabels.LEDGER_TAB,
                BanksaladLabels.EXPORT_DATA,
                BanksaladLabels.CONSENT,
                BanksaladLabels.EXPORT_DONE,
            ).firstNotNullOfOrNull(::find)
        }
    }

    /** 홈 위에 광고가 떠 있으면 닫는다. */
    private fun closeAd() {
        if (isOpen(BanksaladLabels.AD_SNOOZE)) screen.tap(BanksaladLabels.AD_CLOSE, ::banksaladRoots)
    }

    /** 지난번 내보내기의 완료 화면이 남아 있으면 닫는다. */
    private fun closeLastResult() {
        if (isOpen(BanksaladLabels.EXPORT_DONE)) screen.tap(BanksaladLabels.EXPORT_DONE_CONFIRM, ::banksaladRoots)
    }

    /** 내보내기 화면을 열고 기간이 최근 1년인지 확인한다. */
    private fun openExportForm() {
        if (!isOpen(BanksaladLabels.CONSENT)) {
            if (!isOpen(BanksaladLabels.EXPORT_DATA)) openLedgerSettings()
            screen.tap(BanksaladLabels.EXPORT_DATA, ::banksaladRoots)
        }
        awaitLabel(BanksaladLabels.DEFAULT_PERIOD)
    }

    private fun openLedgerSettings() {
        screen.tap(BanksaladLabels.LEDGER_TAB, ::banksaladRoots)
        awaitLabel(BanksaladLabels.LEDGER_TITLE)
        screen.tap(BanksaladLabels.LEDGER_SETTINGS, ::banksaladRoots)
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
        screen.pressCenter(awaitLabel(BanksaladLabels.MAIL_ADDRESS), BanksaladLabels.MAIL_ADDRESS)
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

    /** 제목이 [title]인 화면의 숫자판에서 [filePassword]를 한 자리씩 누른다. 기록과 알림에 숫자가 남지 않도록 누른 숫자는 이름에 넣지 않는다. */
    private fun enterFilePassword(title: String, filePassword: String) {
        awaitLabel(title)
        filePassword.forEach { digit ->
            screen.click(screen.await("비밀번호 숫자판") { find(digit.toString()) }, "비밀번호 숫자")
        }
    }

    /** [label]이 있는 화면이 이미 열려 있는지. */
    private fun isOpen(label: String): Boolean = find(label) != null

    private fun awaitLabel(label: String): AccessibilityNodeInfo = screen.await("'$label'") { find(label) }

    private fun find(label: String): AccessibilityNodeInfo? = banksaladRoots().firstNotNullOfOrNull { it.findNodeLabeled(label) }

    private fun banksaladRoots(): List<AccessibilityNodeInfo> = screen.rootsOf(BANKSALAD_PACKAGE)

    private companion object {
        const val BANKSALAD_PACKAGE = "com.rainist.banksalad2"

        /** 뱅크샐러드를 연 뒤 잠금 화면이 뜰 때까지 기다리는 시간. */
        const val LOCK_SCREEN_MS = 1_500L

        /** 사용자가 지문을 댈 때까지 기다리는 시간. */
        const val UNLOCK_TIMEOUT_MS = 60_000L
    }
}
