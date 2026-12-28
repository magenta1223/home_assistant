-- When someone last pressed whoever is responsible for a todo to do it, so that it is not nudged again at once.
ALTER TABLE todos ADD COLUMN last_nudged_at INTEGER;
