-- The due day a todo was last reminded of, so each due day is reminded of once and a new due day is reminded of again.
ALTER TABLE todos ADD COLUMN due_reminded_on TEXT;
CREATE INDEX todos_due_date ON todos (due_date);
