package com.homeassistant.app.services

import com.homeassistant.feature.identity.api.port.inbound.HouseholdMemberships
import com.homeassistant.feature.identity.api.port.inbound.Households
import com.homeassistant.feature.todo.adapter.inbound.scheduler.DueReminderWorker
import com.homeassistant.feature.todo.adapter.outbound.identity.IdentityHouseholdMembers
import com.homeassistant.feature.todo.adapter.outbound.identity.IdentityPermissionPolicy
import com.homeassistant.feature.todo.adapter.outbound.notification.PushNotificationReach
import com.homeassistant.feature.todo.adapter.outbound.persistence.TodoRepositoryImpl
import com.homeassistant.feature.todo.usecase.NudgeTodoService
import com.homeassistant.feature.todo.usecase.RemindDueTodosService
import com.homeassistant.feature.todo.usecase.TodosService
import com.homeassistant.platform.liveupdate.api.port.inbound.PublishLiveUpdate
import com.homeassistant.platform.notification.api.port.inbound.EnqueueNotifications
import com.homeassistant.platform.notification.api.port.inbound.PushSubscriptions
import com.homeassistant.platform.persistence.SqliteDatabases
import java.time.LocalTime
import java.time.ZoneId

/**
 * Assembles the household todos kept in [db], which notify members of changes through [enqueueNotifications], asking
 * [pushSubscriptions] who can be told, and open pages through [publishLiveUpdate].
 */
internal class TodoModule(
    db: SqliteDatabases,
    enqueueNotifications: EnqueueNotifications,
    pushSubscriptions: PushSubscriptions,
    publishLiveUpdate: PublishLiveUpdate,
    households: Households,
    memberships: HouseholdMemberships,
) {
    private val repository = TodoRepositoryImpl(db, enqueueNotifications)
    private val householdMembers = IdentityHouseholdMembers(households, memberships)

    /** Keeps the todos of each household, which members hand to each other and break into subtasks. */
    val todos = TodosService(
        repository,
        householdMembers,
        IdentityPermissionPolicy(memberships),
        publishLiveUpdate,
        HOUSEHOLD_ZONE,
    )

    /** Has members press each other to do a todo. */
    val nudgeTodo = NudgeTodoService(repository, householdMembers, PushNotificationReach(pushSubscriptions))

    /** Reminds of the todos due each day, from 9 AM in the household's time zone. */
    val runtimes = listOf(DueReminderWorker(RemindDueTodosService(repository, HOUSEHOLD_ZONE, REMIND_AT)))

    private companion object {
        val HOUSEHOLD_ZONE: ZoneId = ZoneId.of("Asia/Seoul")
        val REMIND_AT: LocalTime = LocalTime.of(9, 0)
    }
}
