package app.homesecondbrain.kakaoexporter

import android.content.Context

/**
 * 내보낼 채팅방과, Home에 저장할 때 그 기록을 볼 수 있게 체크할 가족 이름.
 *
 * Home에 저장한 기록은 지울 수 없으므로 볼 수 있는 사람에 기본값을 두지 않는다. [isComplete]가 아니면 내보내기를 시작하지 않는다.
 */
internal data class ExportSettings(val roomName: String, val viewers: List<String>) {

    /** 채팅방 이름과 볼 수 있는 사람이 모두 정해졌는지. */
    val isComplete: Boolean get() = roomName.isNotEmpty() && viewers.isNotEmpty()

    /** 볼 수 있는 사람을 화면에 보여 줄 쉼표 구분 문구. */
    val viewersText: String get() = viewers.joinToString("$VIEWER_SEPARATOR ")

    /** 실행할 때 쓰도록 저장한다. */
    fun save(context: Context) {
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).edit()
            .putString(KEY_ROOM_NAME, roomName)
            .putString(KEY_VIEWERS, viewers.joinToString(VIEWER_SEPARATOR))
            .apply()
    }

    companion object {
        private const val PREFERENCES = "export-settings"
        private const val KEY_ROOM_NAME = "room_name"
        private const val KEY_VIEWERS = "viewers"
        private const val VIEWER_SEPARATOR = ","

        /** 쉼표로 나눈 [viewersText]를 Home에 보이는 가족 이름 목록으로 읽는다. 같은 이름은 한 번만 남긴다. */
        fun of(roomName: String, viewersText: String): ExportSettings =
            ExportSettings(
                roomName = roomName.trim(),
                viewers = viewersText.split(VIEWER_SEPARATOR).map(String::trim).filter(String::isNotEmpty).distinct(),
            )

        /** 마지막으로 저장한 설정. 저장한 적이 없으면 빈 설정이다. */
        fun load(context: Context): ExportSettings {
            val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            return of(preferences.getString(KEY_ROOM_NAME, null).orEmpty(), preferences.getString(KEY_VIEWERS, null).orEmpty())
        }
    }
}
