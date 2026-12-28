package com.homeassistant.feature.todo.collaborator

import com.homeassistant.feature.todo.api.domain.Todo
import com.homeassistant.feature.todo.domain.DueReminder
import com.homeassistant.platform.notification.api.domain.Notification
import com.homeassistant.sharedkernel.UserId

/** The notifications that tell members about their todos; each opens the todo it tells about. */
internal object TodoNotifications {
    /** Tells [assignee] that [todo] was handed to them. */
    fun assigned(todo: Todo, assignee: UserId) =
        Notification(recipient = assignee, title = "할 일이 맡겨졌어요", body = todo.title, path = pathOf(todo))

    /** Tells the creator of [todo] that someone else finished it. */
    fun completed(todo: Todo) =
        Notification(recipient = todo.createdBy, title = "만든 할 일이 완료됐어요", body = todo.title, path = pathOf(todo))

    /** Gives [reminder] of its due day to whoever is responsible for [todo], its assignee or else its creator. */
    fun due(todo: Todo, reminder: DueReminder): Notification {
        val title = when (reminder) {
            DueReminder.DUE -> "오늘 마감인 할 일"
            DueReminder.OVERDUE -> "마감이 지난 할 일"
        }
        return Notification(recipient = todo.responsible, title = title, body = todo.title, path = pathOf(todo))
    }

    /** Tells whoever is responsible for [todo] that [nudgerName] presses them to do it. */
    fun nudged(todo: Todo, nudgerName: String) = Notification(
        recipient = todo.responsible,
        title = "${nudgerName}님이 재촉했어요",
        body = todo.title,
        path = pathOf(todo),
    )

    private fun pathOf(todo: Todo) = "/todo?id=${todo.id.value}"
}
