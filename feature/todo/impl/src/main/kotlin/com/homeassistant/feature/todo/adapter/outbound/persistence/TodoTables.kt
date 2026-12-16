package com.homeassistant.feature.todo.adapter.outbound.persistence

import org.jetbrains.exposed.v1.core.Table

internal object TodoTable : Table("todos") {
    val id = text("id")
    val householdId = text("household_id")
    val parentId = text("parent_id").nullable()
    val rootId = text("root_id")
    val path = text("path")
    val title = text("title")
    val description = text("description")
    val status = text("status")
    val priority = text("priority")
    val dueDate = text("due_date").nullable()
    val dueRemindedOn = text("due_reminded_on").nullable()
    val assigneeId = text("assignee_id").nullable()
    val createdBy = text("created_by")
    val createdAt = long("created_at")
    val completedAt = long("completed_at").nullable()
    val visibility = text("visibility").nullable()
    val version = long("version")
    override val primaryKey = PrimaryKey(id)

    init {
        index(false, householdId, status)
        index(false, rootId)
        index(false, path)
        index(false, dueDate)
    }
}

internal object TodoAllowedUserTable : Table("todo_allowed_users") {
    val todoId = text("todo_id")
    val userId = text("user_id")
    override val primaryKey = PrimaryKey(todoId, userId)
}
