package app.homesecondbrain.kakaoexporter

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo

private const val DUMP_TEXT_LIMIT = 20

/** 이 노드와 그 아래 모든 노드를 깊이 우선 순서로 돌려준다. */
internal fun AccessibilityNodeInfo.selfAndDescendants(): Sequence<AccessibilityNodeInfo> = sequence {
    yield(this@selfAndDescendants)
    for (index in 0 until childCount) {
        getChild(index)?.let { yieldAll(it.selfAndDescendants()) }
    }
}

/** 화면에 보이는 노드 중 text나 contentDescription이 [label]과 같은 첫 노드. 입력칸은 누를 대상이 아니므로 건너뛴다. */
internal fun AccessibilityNodeInfo.findNodeLabeled(label: String): AccessibilityNodeInfo? =
    findVisibleNode { it == label }

/** 화면에 보이는 노드 중 text나 contentDescription이 [prefix]로 시작하는 첫 노드. 입력칸은 누를 대상이 아니므로 건너뛴다. */
internal fun AccessibilityNodeInfo.findNodeLabelStartingWith(prefix: String): AccessibilityNodeInfo? =
    findVisibleNode { it.startsWith(prefix) }

private fun AccessibilityNodeInfo.findVisibleNode(matchesLabel: (String) -> Boolean): AccessibilityNodeInfo? =
    selfAndDescendants().firstOrNull { node ->
        node.isVisibleToUser && !node.isEditable &&
            listOfNotNull(node.text, node.contentDescription).any { matchesLabel(it.toString().trim()) }
    }

/** 이 노드부터 위로 올라가며 처음 만나는 누를 수 있는 노드. */
internal fun AccessibilityNodeInfo.selfOrClickableAncestor(): AccessibilityNodeInfo? =
    generateSequence(this) { it.parent }.firstOrNull { it.isClickable }

/** 체크박스로서 체크된 상태인지. 이를 대신하는 getChecked는 Android 16부터 있어 minSdk에서 쓸 수 없다. */
@Suppress("DEPRECATION")
internal fun AccessibilityNodeInfo.isTicked(): Boolean = isChecked

/**
 * 이 노드 아래의 내용 목록.
 *
 * 탭을 넘기는 영역처럼 안에 다른 스크롤 영역을 품은 바깥 영역은 빼고, 남은 스크롤 영역 중 화면을 가장 넓게 차지하는 것을 고른다.
 * 그래서 칩 줄처럼 작은 목록 대신 내용 목록이 골라진다.
 */
internal fun AccessibilityNodeInfo.findMainList(): AccessibilityNodeInfo? =
    selfAndDescendants()
        .filter { node -> node.isScrollable && node.selfAndDescendants().drop(1).none { it.isScrollable } }
        .maxByOrNull { node -> Rect().also(node::getBoundsInScreen).let { it.width() * it.height() } }

/**
 * 단계가 멈춘 화면을 보여 주는 창별 노드 트리.
 *
 * 줄마다 class, text, contentDescription, viewIdResourceName, clickable, enabled, checked, bounds를 적는다.
 * 키보드와 상태 표시줄 같은 시스템 창은 뺀다. 다른 대화의 미리보기가 길게 남지 않도록
 * text와 contentDescription은 [DUMP_TEXT_LIMIT]자까지만 적고, 입력칸에 쓴 내용은 적지 않는다.
 */
internal fun describeWindows(windows: List<AccessibilityWindowInfo>): String = buildString {
    windows.filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }.forEach { window ->
        val root = window.root
        appendLine("[창] ${window.title} package=${root?.packageName}")
        root?.let { appendNode(it, depth = 1) }
    }
}

private fun StringBuilder.appendNode(node: AccessibilityNodeInfo, depth: Int) {
    val bounds = Rect().also(node::getBoundsInScreen)
    val text = if (node.isEditable) "(입력칸)" else node.text.shortened()
    appendLine(
        "  ".repeat(depth) +
            "${node.className} text=$text desc=${node.contentDescription.shortened()} " +
            "id=${node.viewIdResourceName} clickable=${node.isClickable} enabled=${node.isEnabled} checked=${node.isTicked()} bounds=${bounds.toShortString()}",
    )
    for (index in 0 until node.childCount) {
        node.getChild(index)?.let { appendNode(it, depth + 1) }
    }
}

private fun CharSequence?.shortened(): String? =
    this?.let { if (it.length > DUMP_TEXT_LIMIT) "\"${it.take(DUMP_TEXT_LIMIT)}…\"" else "\"$it\"" }
