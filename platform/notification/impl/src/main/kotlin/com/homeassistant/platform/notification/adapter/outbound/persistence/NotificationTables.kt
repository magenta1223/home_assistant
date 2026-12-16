package com.homeassistant.platform.notification.adapter.outbound.persistence

import org.jetbrains.exposed.v1.core.Table

internal object PushSubscriptionTable : Table("push_subscriptions") {
    val endpoint = text("endpoint")
    val userId = text("user_id")
    val p256dh = text("p256dh")
    val auth = text("auth")
    val createdAt = long("created_at")
    override val primaryKey = PrimaryKey(endpoint)

    init {
        index(false, userId)
    }
}

internal object NotificationOutboxTable : Table("notification_outbox") {
    val id = long("id").autoIncrement()
    val recipientId = text("recipient_id")
    val title = text("title")
    val body = text("body")
    val path = text("path")
    val createdAt = long("created_at")
    val nextAttemptAt = long("next_attempt_at")
    val failedAttempts = integer("failed_attempts").default(0)
    val lastError = text("last_error").nullable()
    val deliveredAt = long("delivered_at").nullable()
    val abandonedAt = long("abandoned_at").nullable()
    override val primaryKey = PrimaryKey(id)

    init {
        index(false, deliveredAt, abandonedAt, nextAttemptAt)
    }
}

internal object WebPushKeyTable : Table("web_push_keys") {
    val id = integer("id")
    val x509PublicKey = text("x509_public_key")
    val pkcs8PrivateKey = text("pkcs8_private_key")
    override val primaryKey = PrimaryKey(id)
}
