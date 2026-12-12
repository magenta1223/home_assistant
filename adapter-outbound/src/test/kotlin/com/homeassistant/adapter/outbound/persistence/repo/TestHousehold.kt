package com.homeassistant.adapter.outbound.persistence.repo

import com.homeassistant.adapter.outbound.persistence.repo.identity.HouseholdRepositoryImpl
import com.homeassistant.feature.memory.xmemory.domain.Viewer as MemoryViewer
import com.homeassistant.feature.todo.domain.Viewer as TodoViewer
import com.homeassistant.platform.persistence.SqliteDatabases
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.UserId

/** The household the records of these tests are written in. */
internal val TEST_HOUSEHOLD = HouseholdId("household-1")

/** [userId] viewing todos as a member of the household stored for them now, as the use cases read it. */
internal fun RepositoryStores.todoViewerOf(userId: UserId): TodoViewer =
    TodoViewer(userId, households.findMembershipOf(userId)?.householdId)

/** [userId] viewing memory as a member of the household stored for them now, as the use cases read it. */
internal fun RepositoryStores.memoryViewerOf(userId: UserId): MemoryViewer =
    MemoryViewer(userId, households.findMembershipOf(userId)?.householdId)

/** [userId] viewing memory as a member of the household stored for them in [this] database now. */
internal fun SqliteDatabases.memoryViewerOf(userId: UserId): MemoryViewer =
    MemoryViewer(userId, HouseholdRepositoryImpl(this).findMembershipOf(userId)?.householdId)
