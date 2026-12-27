-- The due day a todo was last told to be overdue for, so each due day is told of once.
ALTER TABLE todos ADD COLUMN overdue_reminded_on TEXT;
