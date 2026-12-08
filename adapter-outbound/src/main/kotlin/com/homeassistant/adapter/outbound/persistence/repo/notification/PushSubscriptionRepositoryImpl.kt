package com.homeassistant.adapter.outbound.persistence.repo.notification

import com.homeassistant.adapter.outbound.persistence.db.SqliteDatabases
import com.homeassistant.adapter.outbound.persistence.db.tables.PushSubscriptionTable
import com.homeassistant.platform.notification.api.domain.PushSubscription
import com.homeassistant.platform.notification.port.outbound.PushSubscriptionRepository
import com.homeassistant.sharedkernel.UserId
import org.jetbrains.exposed.sql.ResultRow
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.deleteWhere
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.upsert
import java.time.Clock

internal class PushSubscriptionRepositoryImpl(
    private val db: SqliteDatabases,
    private val clock: Clock = Clock.systemUTC(),
) : PushSubscriptionRepository {

    override fun findOf(owner: UserId): List<PushSubscription> = db.read {
        PushSubscriptionTable.selectAll()
            .where { PushSubscriptionTable.userId eq owner.value }
            .map { it.toSubscription() }
    }

    override fun save(subscription: PushSubscription): PushSubscription = db.write {
        PushSubscriptionTable.upsert {
            it[endpoint] = subscription.endpoint
            it[userId] = subscription.owner.value
            it[p256dh] = subscription.p256dh
            it[auth] = subscription.auth
            it[createdAt] = clock.millis()
        }
        subscription
    }

    override fun delete(owner: UserId, endpoint: String) {
        db.write {
            PushSubscriptionTable.deleteWhere {
                (PushSubscriptionTable.userId eq owner.value) and (PushSubscriptionTable.endpoint eq endpoint)
            }
        }
    }

    private fun ResultRow.toSubscription() = PushSubscription(
        owner = UserId(this[PushSubscriptionTable.userId]),
        endpoint = this[PushSubscriptionTable.endpoint],
        p256dh = this[PushSubscriptionTable.p256dh],
        auth = this[PushSubscriptionTable.auth],
    )
}
