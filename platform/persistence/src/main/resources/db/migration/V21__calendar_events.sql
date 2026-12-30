-- The events of each household. starts_at and ends_at are when the first occurrence is, in local date times; an all-day
-- event has the midnights that begin its first and its last day. The repeat_ columns are null for an event that does
-- not repeat. first_day is the day of starts_at, also when that occurrence is left out; last_day is the last day an
-- occurrence is on, or null when it repeats without end.
-- reminded_start is when the occurrence last reminded of starts, written like starts_at.
CREATE TABLE calendar_events (
    id TEXT NOT NULL PRIMARY KEY,
    household_id TEXT NOT NULL,
    title TEXT NOT NULL,
    all_day INTEGER NOT NULL,
    starts_at TEXT NOT NULL,
    ends_at TEXT NOT NULL,
    place TEXT NOT NULL,
    memo TEXT NOT NULL,
    visibility TEXT NOT NULL,
    repeat_frequency TEXT,
    repeat_interval INTEGER,
    repeat_days_of_week TEXT,
    repeat_day_of_month INTEGER,
    repeat_month INTEGER,
    repeat_until TEXT,
    first_day TEXT NOT NULL,
    last_day TEXT,
    reminded_start TEXT,
    created_by TEXT NOT NULL,
    created_at INTEGER NOT NULL,
    version INTEGER NOT NULL
);
CREATE INDEX calendar_events_household_id_first_day ON calendar_events (household_id, first_day);

-- Who takes part in an event.
CREATE TABLE calendar_event_participants (
    event_id TEXT NOT NULL,
    user_id TEXT NOT NULL,
    PRIMARY KEY (event_id, user_id)
);

-- Who can see an event whose visibility is RESTRICTED.
CREATE TABLE calendar_event_allowed_users (
    event_id TEXT NOT NULL,
    user_id TEXT NOT NULL,
    PRIMARY KEY (event_id, user_id)
);

-- The days a repeating event is left out on.
CREATE TABLE calendar_event_excluded_days (
    event_id TEXT NOT NULL,
    day TEXT NOT NULL,
    PRIMARY KEY (event_id, day)
);
