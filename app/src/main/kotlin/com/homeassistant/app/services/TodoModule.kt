package com.homeassistant.app.services

import com.homeassistant.feature.identity.api.port.inbound.HouseholdMemberships
import com.homeassistant.feature.identity.api.port.inbound.Households
import com.homeassistant.feature.todo.adapter.inbound.scheduler.DueReminderWorker
import com.homeassistant.feature.todo.adapter.outbound.identity.IdentityHouseholdMembers
import com.homeassistant.feature.todo.adapter.outbound.identity.IdentityPermissionPolicy
import com.homeassistant.feature.todo.adapter.outbound.persistence.TodoRepositoryImpl
import com.homeassistant.feature.todo.usecase.RemindDueTodosService
import com.homeassistant.feature.todo.usecase.TodosService
import com.homeassistant.platform.notification.api.port.inbound.EnqueueNotifications
import com.homeassistant.platform.persistence.SqliteDatabases
import java.time.LocalTime
import java.time.ZoneId

/** Assembles the household todos kept in [db], which tell of their changes through [enqueueNotifications]. */
internal class TodoModule(
    db: SqliteDatabases,
    enqueueNotifications: EnqueueNotifications,
    households: Households,
    memberships: HouseholdMemberships,
) {
    private val repository = TodoRepositoryImpl(db, enqueueNotifications)

    /** Keeps the todos of each household, which members hand to each other and break into subtasks. */
    val todos = TodosService(
        repository,
        IdentityHouseholdMembers(households, memberships),
        IdentityPermissionPolicy(memberships),
        HOUSEHOLD_ZONE,
    )

    /** Reminds of the todos due each day, from 9 AM in the household's time zone. */
    val runtimes = listOf(DueReminderWorker(RemindDueTodosService(repository, HOUSEHOLD_ZONE, REMIND_AT)))

    private companion object {
        val HOUSEHOLD_ZONE: ZoneId = ZoneId.of("Asia/Seoul")
        val REMIND_AT: LocalTime = LocalTime.of(9, 0)
    }
}
