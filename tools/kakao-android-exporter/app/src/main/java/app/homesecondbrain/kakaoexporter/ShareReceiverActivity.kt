package app.homesecondbrain.kakaoexporter

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.TextView
import kotlin.concurrent.thread

/**
 * 공유 대상으로 받은 내보내기 결과를 확인하는 화면.
 *
 * 줄 수와 첫 줄만 보여 주고 앱 전용 [ExportLog]에 남긴다. 나머지 내용은 저장하지 않고, 어디로도 보내지 않는다.
 * 내보낸 대화는 수십 MB일 수 있어 백그라운드에서 읽는다.
 */
class ShareReceiverActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_share_receiver)
        thread(name = "share-summary") {
            val description = describeShare(intent)
            ExportLog.append(this, description)
            runOnUiThread { findViewById<TextView>(R.id.share_summary).text = description }
        }
    }

    private fun describeShare(intent: Intent): String {
        val summary = summarizeShare(intent) ?: return "공유 받음(${intent.type}): 읽을 내용이 없음"
        return "공유 받음(${intent.type}): ${summary.lineCount}줄, 첫 줄: ${summary.firstLine.orEmpty()}"
    }

    private fun summarizeShare(intent: Intent): SharedTextSummary? {
        val streamUri = sharedStreamUri(intent)
            ?: return intent.getStringExtra(Intent.EXTRA_TEXT)?.lineSequence()?.let(::summarize)
        return contentResolver.openInputStream(streamUri)?.bufferedReader()?.useLines(::summarize)
    }

    private fun sharedStreamUri(intent: Intent): Uri? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(Intent.EXTRA_STREAM)
        }

    private fun summarize(lines: Sequence<String>): SharedTextSummary =
        lines.fold(SharedTextSummary(lineCount = 0, firstLine = null)) { summary, line ->
            SharedTextSummary(summary.lineCount + 1, summary.firstLine ?: line)
        }

    private data class SharedTextSummary(val lineCount: Int, val firstLine: String?)
}
