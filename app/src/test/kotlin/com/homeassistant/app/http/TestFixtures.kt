package com.homeassistant.app.http

import com.homeassistant.feature.chat.api.port.inbound.Chat
import com.homeassistant.feature.chat.api.port.inbound.ChatRequest
import com.homeassistant.feature.chat.api.port.inbound.ChatResult
import com.homeassistant.feature.chat.api.port.inbound.ChatSessionResult
import com.homeassistant.feature.chat.port.inbound.ContextAccess
import com.homeassistant.feature.finance.api.domain.PaymentMethodSetting
import com.homeassistant.feature.finance.api.domain.RoutingAccount
import com.homeassistant.feature.finance.api.port.inbound.FindMonthlyRoutingFlow
import com.homeassistant.feature.finance.api.port.inbound.FindMonthlySpending
import com.homeassistant.feature.finance.api.port.inbound.FindTransactions
import com.homeassistant.feature.finance.api.port.inbound.ImportFinanceTransactions
import com.homeassistant.feature.finance.api.port.inbound.PaymentMethodSettings
import com.homeassistant.feature.finance.api.port.inbound.RoutingAccounts
import com.homeassistant.feature.identity.api.domain.HouseholdMember
import com.homeassistant.feature.identity.api.domain.HouseholdRole
import com.homeassistant.feature.identity.api.domain.Password
import com.homeassistant.feature.identity.api.domain.Permission
import com.homeassistant.feature.identity.api.port.inbound.HouseholdInvitation
import com.homeassistant.feature.identity.api.port.inbound.HouseholdMemberships
import com.homeassistant.feature.identity.api.port.inbound.Households
import com.homeassistant.feature.identity.api.port.inbound.PendingInvitation
import com.homeassistant.feature.identity.api.port.inbound.UserAuthentication
import com.homeassistant.feature.memory.api.port.inbound.SearchMemory
import com.homeassistant.feature.sourceimport.api.port.inbound.HouseholdImportBacklog
import com.homeassistant.feature.todo.api.domain.SubtaskProgress
import com.homeassistant.feature.todo.api.domain.Todo
import com.homeassistant.feature.todo.api.domain.TodoChange
import com.homeassistant.feature.todo.api.domain.TodoId
import com.homeassistant.feature.todo.api.port.inbound.TodoDraft
import com.homeassistant.feature.todo.api.port.inbound.TodoSearch
import com.homeassistant.feature.todo.api.port.inbound.Todos
import com.homeassistant.feature.todo.port.inbound.NudgeTodo
import com.homeassistant.platform.notification.api.domain.PushSubscription
import com.homeassistant.platform.notification.api.port.inbound.PushSubscriptions
import com.homeassistant.sharedkernel.HouseholdId
import com.homeassistant.sharedkernel.RegisteredUser
import com.homeassistant.sharedkernel.UserId

/** Households whose members of a user are [members]; a route under test calls nothing else on it. */
class FixedHouseholds(
    private val members: (UserId) -> List<HouseholdMember> = { emptyList() },
) : Households {
    override fun membersOf(userId: UserId): List<HouseholdMember> = members(userId)
    override fun create(userId: UserId): List<HouseholdMember> = error("unused")
    override fun invite(userId: UserId): HouseholdInvitation = error("unused")
    override fun pendingInvitations(userId: UserId): List<PendingInvitation> = error("unused")
    override fun revokeInvitation(userId: UserId, invitationId: String) = error("unused")
    override fun join(userId: UserId, code: String): List<HouseholdMember> = error("unused")
    override fun removeMember(userId: UserId, memberId: UserId) = error("unused")
    override fun changeRole(userId: UserId, memberId: UserId, role: HouseholdRole) = error("unused")
}

/** Puts the users [isMember] accepts in one household, none of them granted anything. */
class FixedHouseholdMemberships(private val isMember: (UserId) -> Boolean) : HouseholdMemberships {
    override fun householdOf(userId: UserId): HouseholdId? = if (isMember(userId)) HouseholdId("household") else null
    override fun isGranted(userId: UserId, permission: Permission): Boolean = false
}

/** Authentication a route under test never calls. */
object UnusedAuthentication : UserAuthentication {
    override fun signUp(name: String, password: Password) = error("unused")
    override fun login(name: String, password: Password) = error("unused")
    override fun logout(sessionId: String) = error("unused")
    override fun resolveSession(sessionId: String) = error("unused")
}

/** An import backlog a route under test never reads. */
val UnusedImportBacklog = HouseholdImportBacklog { error("unused") }

/** A finance import a route under test never calls. */
val UnusedFinanceImport = ImportFinanceTransactions { error("unused") }

/** A monthly spending query a route under test never calls. */
val UnusedMonthlySpending = FindMonthlySpending { _, _, _, _ -> error("unused") }

/** A monthly routing flow query a route under test never calls. */
val UnusedMonthlyRoutingFlow = FindMonthlyRoutingFlow { _, _, _ -> error("unused") }

/** Payment method settings a route under test never reads or saves. */
object UnusedPaymentMethodSettings : PaymentMethodSettings {
    override fun listOf(userId: UserId): List<PaymentMethodSetting> = error("unused")
    override fun save(
        settings: List<PaymentMethodSetting>,
        routingAccount: RoutingAccount?,
    ): List<PaymentMethodSetting> = error("unused")
}

/** Routing accounts a route under test never reads. */
object UnusedRoutingAccounts : RoutingAccounts {
    override fun findOf(userId: UserId): RoutingAccount? = error("unused")
}

/** A chat a route under test never asks. */
object UnusedChat : Chat {
    override fun prepareSession(userId: UserId): ChatSessionResult = error("unused")
    override fun answer(request: ChatRequest): ChatResult = error("unused")
}

/** Context access a route under test never asks. */
object UnusedContextAccess : ContextAccess {
    override fun ownerOf(contextToken: String): UserId? = error("unused")
    override fun mayReadContext(user: UserId): Boolean = error("unused")
}

/** A memory search a route under test never calls. */
val UnusedSearchMemory = SearchMemory { _, _ -> error("unused") }

/** A transaction search a route under test never calls. */
val UnusedFindTransactions = FindTransactions { _, _ -> error("unused") }

/** Todos a route under test never uses. */
object UnusedTodos : Todos {
    override fun create(requester: UserId, draft: TodoDraft): Todo = error("unused")
    override fun find(requester: UserId, search: TodoSearch): List<Todo> = error("unused")
    override fun findWithSubtasks(requester: UserId, id: TodoId): List<Todo> = error("unused")
    override fun findSubtaskProgress(requester: UserId, ids: Set<TodoId>): Map<TodoId, SubtaskProgress> =
        error("unused")
    override fun findTitles(requester: UserId, ids: Set<TodoId>): Map<TodoId, String> = error("unused")
    override fun update(requester: UserId, id: TodoId, expectedVersion: Long, changes: List<TodoChange>): Todo =
        error("unused")
    override fun delete(requester: UserId, id: TodoId) = error("unused")
    override fun findAssignableMembers(requester: UserId): List<RegisteredUser> = error("unused")
}

/** A nudge a route under test never sends. */
val UnusedNudgeTodo = NudgeTodo { _, _ -> error("unused") }

/** Push subscriptions a route under test never uses. */
object UnusedPushSubscriptions : PushSubscriptions {
    override fun applicationServerKey(): String = error("unused")
    override fun subscribe(subscription: PushSubscription): PushSubscription = error("unused")
    override fun isSubscribed(owner: UserId): Boolean = error("unused")
    override fun unsubscribe(owner: UserId, endpoint: String) = error("unused")
}
