-- What a notification says and whether its recipient saw it is kept apart from its delivery, so that the recipient can
-- read it again in the app. seen_at is when it was first listed to the recipient, and read_at when the recipient opened
-- what it is about; both are null until then. Notifications delivered or given up before this existed count as read.
CREATE TABLE notifications (
    id INTEGER NOT NULL PRIMARY KEY AUTOINCREMENT,
    recipient_id TEXT NOT NULL,
    title TEXT NOT NULL,
    body TEXT NOT NULL,
    path TEXT NOT NULL,
    created_at INTEGER NOT NULL,
    seen_at INTEGER,
    read_at INTEGER
);
INSERT INTO notifications (id, recipient_id, title, body, path, created_at, seen_at, read_at)
SELECT id, recipient_id, title, body, path, created_at,
       CASE WHEN delivered_at IS NOT NULL OR abandoned_at IS NOT NULL THEN created_at END,
       CASE WHEN delivered_at IS NOT NULL OR abandoned_at IS NOT NULL THEN created_at END
FROM notification_outbox;
CREATE INDEX notifications_recipient_id_id ON notifications (recipient_id, id);

-- The notifications still to be delivered, each tried at next_attempt_at. A delivered one is deleted; one given up, when
-- abandoned_at is set, stays with its last error.
CREATE TABLE notification_outbox_new (
    notification_id INTEGER NOT NULL PRIMARY KEY REFERENCES notifications (id) ON DELETE RESTRICT ON UPDATE RESTRICT,
    next_attempt_at INTEGER NOT NULL,
    failed_attempts INTEGER NOT NULL DEFAULT 0,
    last_error TEXT,
    abandoned_at INTEGER
);
INSERT INTO notification_outbox_new (notification_id, next_attempt_at, failed_attempts, last_error, abandoned_at)
SELECT id, next_attempt_at, failed_attempts, last_error, abandoned_at FROM notification_outbox WHERE delivered_at IS NULL;
DROP TABLE notification_outbox;
ALTER TABLE notification_outbox_new RENAME TO notification_outbox;
CREATE INDEX notification_outbox_waiting ON notification_outbox (abandoned_at, next_attempt_at);
