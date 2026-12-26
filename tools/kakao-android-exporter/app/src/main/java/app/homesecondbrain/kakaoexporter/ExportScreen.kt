package app.homesecondbrain.kakaoexporter

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo

/**
 * 내보내기 단계가 읽고 누르는 폰 화면.
 *
 * 단계마다 화면을 다시 읽어, 누를 요소가 정한 시간 안에 나타나지 않거나 누를 수 없으면 [ExportStepFailedException]으로 멈춘다.
 * 누른 것은 [ExportLog]에 남긴다.
 */
internal class ExportScreen(private val service: AccessibilityService) {

    /** 이 앱의 패키지 이름. */
    val ownPackage: String = service.packageName

    /** [appName] 앱을 열고 그 창이 보일 때까지 기다린다. 첫 화면부터 열리게 하지만, 보던 화면을 이어서 보여 주는 앱도 있다. */
    fun launch(packageName: String, appName: String) {
        val launchIntent = service.packageManager.getLaunchIntentForPackage(packageName)
            ?: throw ExportStepFailedException("$appName: 설치되어 있지 않음")
        service.startActivity(launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        await("$appName 화면") { rootsOf(packageName).firstOrNull() }
        log("$appName 실행")
    }

    /** [roots] 중 [label]과 같은 문구의 요소가 나타나면 누른다. */
    fun tap(label: String, roots: () -> List<AccessibilityNodeInfo>) {
        click(await("'$label'") { roots().firstNotNullOfOrNull { it.findNodeLabeled(label) } }, label)
    }

    /** [node]나 그 위의 누를 수 있는 요소를 누른다. [label]은 기록에 남길 이름이다. */
    fun click(node: AccessibilityNodeInfo, label: String) {
        val clickable = node.selfOrClickableAncestor()
            ?: throw ExportStepFailedException("'$label'과 그 위에 누를 수 있는 요소가 없음")
        if (!clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
            throw ExportStepFailedException("'$label' 누르기가 거부됨")
        }
        log("'$label' 누름")
    }

    /** [node]의 가운데를 손가락처럼 누른다. 누를 수 있다고 표시되지 않아 [click]으로 누를 수 없는 요소에 쓴다. */
    fun pressCenter(node: AccessibilityNodeInfo, label: String) {
        val bounds = Rect().also(node::getBoundsInScreen)
        val center = Path().apply { moveTo(bounds.exactCenterX(), bounds.exactCenterY()) }
        val press = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(center, 0, PRESS_MS))
            .build()
        if (!service.dispatchGesture(press, null, null)) throw ExportStepFailedException("'$label' 화면 누르기가 거부됨")
        log("'$label' 화면 누름")
    }

    /** 입력칸 [field]의 내용을 [text]로 바꾼다. 입력한 내용은 기록에 남기지 않는다. */
    fun enterText(field: AccessibilityNodeInfo, text: String) {
        val arguments = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        if (!field.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, arguments)) {
            throw ExportStepFailedException("입력칸에 쓰기가 거부됨")
        }
        log("입력칸에 씀")
    }

    /** [steps] 동안 키보드가 올라오지 않게 한다. 키보드에 가린 요소는 화면에 보이지 않는 것으로 읽혀 누를 수 없다. */
    fun withKeyboardHidden(steps: () -> Unit) {
        if (!service.softKeyboardController.setShowMode(AccessibilityService.SHOW_MODE_HIDDEN)) {
            throw ExportStepFailedException("키보드 숨기기가 거부됨")
        }
        try {
            steps()
        } finally {
            service.softKeyboardController.setShowMode(AccessibilityService.SHOW_MODE_AUTO)
        }
    }

    /** [find]가 찾을 때까지 기다린다. [timeoutMs] 안에 없으면 [description] 단계에서 멈춘다. */
    fun <T : Any> await(description: String, timeoutMs: Long = STEP_TIMEOUT_MS, find: () -> T?): T {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        while (SystemClock.uptimeMillis() < deadline) {
            find()?.let { return it }
            SystemClock.sleep(POLL_INTERVAL_MS)
        }
        return find() ?: throw ExportStepFailedException("$description: ${timeoutMs / 1_000}초 안에 나타나지 않음")
    }

    /** [list]를 맨 위로 올린다. */
    fun scrollToTop(list: AccessibilityNodeInfo) {
        while (list.performAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)) {
            SystemClock.sleep(SCROLL_SETTLE_MS)
        }
    }

    /** [find]가 노드를 찾을 때까지 [list]를 한 화면씩 내린다. 끝까지 내려도 없으면 [description] 단계에서 멈춘다. */
    tailrec fun scrollUntilFound(
        list: AccessibilityNodeInfo,
        description: String,
        find: () -> AccessibilityNodeInfo?,
    ): AccessibilityNodeInfo {
        val found = find()
        if (found != null) return found
        if (!list.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)) {
            throw ExportStepFailedException("$description: 목록 끝까지 내려도 없음")
        }
        SystemClock.sleep(SCROLL_SETTLE_MS)
        return scrollUntilFound(list, description, find)
    }

    /** 지금 보이는 [packageName] 앱의 창들. */
    fun rootsOf(packageName: String): List<AccessibilityNodeInfo> =
        service.windows.mapNotNull { it.root }.filter { it.packageName == packageName }

    /** 지금 앞에서 입력을 받는 창. */
    fun activeRoot(): AccessibilityNodeInfo? = service.windows.firstOrNull { it.isActive }?.root

    /** [message]를 단계별 기록에 남긴다. */
    fun log(message: String) = ExportLog.append(service, message)

    private companion object {
        const val STEP_TIMEOUT_MS = 10_000L
        const val POLL_INTERVAL_MS = 300L
        const val PRESS_MS = 50L

        /** 목록을 한 번 넘긴 뒤 새 항목이 그려질 때까지 기다리는 시간. 짧으면 넘기기 전 화면을 읽고 지나친다. */
        const val SCROLL_SETTLE_MS = 500L
    }
}

/** 내보내기 단계가 막혀 더 진행할 수 없음. [message]는 사용자에게 알릴 이유다. */
internal class ExportStepFailedException(message: String) : Exception(message)
