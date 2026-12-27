-- How a todo repeats: repeat_basis is SCHEDULE or COMPLETION and is null when it does not. original_due_date is the due
-- day the recurrence gave this round, kept when the round is rescheduled. previous_id is the todo of the round before
-- that this one was made from, and canceled_with_parent marks a subtask canceled only because its parent was closed.
ALTER TABLE todos ADD COLUMN repeat_basis TEXT;
ALTER TABLE todos ADD COLUMN repeat_frequency TEXT;
ALTER TABLE todos ADD COLUMN repeat_interval BIGINT;
ALTER TABLE todos ADD COLUMN repeat_days_of_week TEXT;
ALTER TABLE todos ADD COLUMN repeat_day_of_month BIGINT;
ALTER TABLE todos ADD COLUMN repeat_month BIGINT;
ALTER TABLE todos ADD COLUMN original_due_date TEXT;
ALTER TABLE todos ADD COLUMN previous_id TEXT;
ALTER TABLE todos ADD COLUMN canceled_with_parent BOOLEAN NOT NULL DEFAULT 0;
CREATE UNIQUE INDEX todos_previous_id_unique ON todos (previous_id);
