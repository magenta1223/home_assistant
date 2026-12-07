package com.homeassistant.app.services

import com.homeassistant.adapter.outbound.persistence.repo.RepositoryStores
import com.homeassistant.feature.todo.usecase.TodosService

/** Assembles the household todos. */
internal class TodoModule(repositories: RepositoryStores) {
    /** Keeps the todos of each household, which members hand to each other and break into subtasks. */
    val todos = TodosService(repositories.todos, repositories.householdMembers, repositories.permissions)
}
