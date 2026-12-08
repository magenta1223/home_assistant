-- The browsers each user has notifications pushed to, one per endpoint the Push API gave the browser.
CREATE TABLE push_subscriptions (
    endpoint TEXT NOT NULL PRIMARY KEY,
    user_id TEXT NOT NULL,
    p256dh TEXT NOT NULL,
    auth TEXT NOT NULL,
    created_at INTEGER NOT NULL
);
CREATE INDEX push_subscriptions_user ON push_subscriptions (user_id);

-- Notifications waiting to be pushed, written in the same transaction as the change they tell about. A notification is
-- waiting while delivered_at and abandoned_at are both null, and is tried at next_attempt_at.
CREATE TABLE notification_outbox (
    id INTEGER NOT NULL PRIMARY KEY AUTOINCREMENT,
    recipient_id TEXT NOT NULL,
    title TEXT NOT NULL,
    body TEXT NOT NULL,
    path TEXT NOT NULL,
    created_at INTEGER NOT NULL,
    next_attempt_at INTEGER NOT NULL,
    failed_attempts INTEGER NOT NULL DEFAULT 0,
    last_error TEXT,
    delivered_at INTEGER,
    abandoned_at INTEGER
);
CREATE INDEX notification_outbox_waiting ON notification_outbox (delivered_at, abandoned_at, next_attempt_at);

-- The one VAPID key pair the application signs pushes with. It is made on first start and kept, because browsers
-- subscribed with its public key stop receiving pushes signed with any other.
CREATE TABLE web_push_keys (
    id INTEGER NOT NULL PRIMARY KEY CHECK (id = 1),
    x509_public_key TEXT NOT NULL,
    pkcs8_private_key TEXT NOT NULL
);
