package com.homeassistant.feature.todo.collaborator

import com.homeassistant.feature.todo.api.domain.Todo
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

    /** Tells whoever is responsible for [todo], its assignee or else its creator, that it is due today. */
    fun dueToday(todo: Todo) =
        Notification(recipient = todo.assignee ?: todo.createdBy, title = "오늘 마감인 할 일", body = todo.title, path = pathOf(todo))

    private fun pathOf(todo: Todo) = "/todo?id=${todo.id.value}"
}
