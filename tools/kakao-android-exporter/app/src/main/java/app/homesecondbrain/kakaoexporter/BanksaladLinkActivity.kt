package app.homesecondbrain.kakaoexporter

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.util.Patterns

/**
 * Home의 "뱅크샐러드에서 가져오기" 링크(intent://)가 여는 시작점.
 *
 * 링크는 어느 웹 페이지에서나 열 수 있으므로, 링크에서는 받을 메일 주소 하나만 읽고 처음 보는 주소는 사용자에게 확인받는다.
 * 확인한 주소는 [ApprovedMailAddresses]에 기억해 다음부터 바로 시작한다.
 */
class BanksaladLinkActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val mailAddress = intent.data?.getQueryParameter(MAIL_ADDRESS_PARAMETER)?.trim().orEmpty()
        when {
            !Patterns.EMAIL_ADDRESS.matcher(mailAddress).matches() -> {
                ExportFailureReport.report(this, "링크의 메일 주소가 올바르지 않아 시작하지 않음")
                finish()
            }
            ApprovedMailAddresses.contains(this, mailAddress) -> {
                ExportAccessibilityService.exportBanksalad(this, mailAddress)
                finish()
            }
            else -> askToApprove(mailAddress)
        }
    }

    private fun askToApprove(mailAddress: String) {
        AlertDialog.Builder(this)
            .setTitle(R.string.approve_mail_address_title)
            .setMessage(getString(R.string.approve_mail_address_message, mailAddress))
            .setPositiveButton(R.string.approve_mail_address) { _, _ ->
                ApprovedMailAddresses.add(this, mailAddress)
                ExportAccessibilityService.exportBanksalad(this, mailAddress)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .setOnDismissListener { finish() }
            .show()
    }

    private companion object {
        /** 링크에서 메일 주소를 담는 query parameter. Home의 BanksaladImport.vue에 같은 이름이 있다. */
        const val MAIL_ADDRESS_PARAMETER = "mail"
    }
}
