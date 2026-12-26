package app.homesecondbrain.kakaoexporter

import android.content.Context
import java.io.File
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * 내보내기 시험의 단계별 성공·실패 기록.
 *
 * 시험 중에는 카카오톡과 공유 화면이 앞에 오므로, 화면이 바뀌어도 남도록 앱 전용 저장소의 파일에 쓴다.
 */
internal object ExportLog {
    private const val FILE_NAME = "export-log.txt"
    private val timeFormat = DateTimeFormatter.ofPattern("HH:mm:ss")

    /** 이전 시험의 기록을 지운다. */
    @Synchronized
    fun clear(context: Context) {
        file(context).delete()
    }

    /** [message]를 지금 시각과 함께 덧붙인다. */
    @Synchronized
    fun append(context: Context, message: String) {
        file(context).appendText("${LocalTime.now().format(timeFormat)} $message\n")
    }

    /** 지금까지의 기록 전체. 기록이 없으면 빈 문자열이다. */
    @Synchronized
    fun read(context: Context): String = file(context).takeIf { it.exists() }?.readText().orEmpty()

    private fun file(context: Context) = File(context.filesDir, FILE_NAME)
}
