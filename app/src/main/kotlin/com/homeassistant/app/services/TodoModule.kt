package com.homeassistant.app.services

import com.homeassistant.adapter.inbound.scheduler.DueReminderWorker
import com.homeassistant.adapter.outbound.persistence.repo.RepositoryStores
import com.homeassistant.feature.identity.api.port.inbound.HouseholdMemberships
import com.homeassistant.feature.identity.api.port.inbound.Households
import com.homeassistant.feature.todo.adapter.outbound.IdentityHouseholdMembers
import com.homeassistant.feature.todo.adapter.outbound.IdentityPermissionPolicy
import com.homeassistant.feature.todo.usecase.RemindDueTodosService
import com.homeassistant.feature.todo.usecase.TodosService
import java.time.LocalTime
import java.time.ZoneId

/** Assembles the household todos. */
internal class TodoModule(
    repositories: RepositoryStores,
    households: Households,
    memberships: HouseholdMemberships,
) {
    /** Keeps the todos of each household, which members hand to each other and break into subtasks. */
    val todos = TodosService(
        repositories.todos,
        IdentityHouseholdMembers(households, memberships),
        IdentityPermissionPolicy(memberships),
    )

    /** Reminds of the todos due each day, from 9 AM in the household's time zone. */
    val runtimes = listOf(DueReminderWorker(RemindDueTodosService(repositories.todos, HOUSEHOLD_ZONE, REMIND_AT)))

    private companion object {
        val HOUSEHOLD_ZONE: ZoneId = ZoneId.of("Asia/Seoul")
        val REMIND_AT: LocalTime = LocalTime.of(9, 0)
    }
}
