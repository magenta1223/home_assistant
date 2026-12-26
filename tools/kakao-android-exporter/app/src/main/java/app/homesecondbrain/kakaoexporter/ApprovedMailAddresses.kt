package app.homesecondbrain.kakaoexporter

import android.content.Context

/** 사용자가 이 폰에서 뱅크샐러드 내보내기를 보내도 된다고 확인한 메일 주소들. */
internal object ApprovedMailAddresses {
    private const val PREFERENCES_NAME = "approved-mail-addresses"

    /** [mailAddress]로 보내도 된다고 사용자가 확인한 적이 있는지. */
    fun contains(context: Context, mailAddress: String): Boolean = preferences(context).contains(mailAddress)

    /** [mailAddress]를 확인한 주소로 기억한다. */
    fun add(context: Context, mailAddress: String) = preferences(context).edit().putBoolean(mailAddress, true).apply()

    private fun preferences(context: Context) = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
}
