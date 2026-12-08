-- The todos of each household. A top-level todo keeps who can see it (visibility, and todo_allowed_users when it is
-- RESTRICTED); a subtask has none and is seen by whoever can see its root. path lists the ids from the root down to the
-- todo itself as /root/.../id/, so a todo's subtree is every todo whose path starts with its own.
CREATE TABLE todos (
    id TEXT NOT NULL PRIMARY KEY,
    household_id TEXT NOT NULL,
    parent_id TEXT,
    root_id TEXT NOT NULL,
    path TEXT NOT NULL,
    title TEXT NOT NULL,
    description TEXT NOT NULL,
    status TEXT NOT NULL,
    priority TEXT NOT NULL,
    due_date TEXT,
    assignee_id TEXT,
    created_by TEXT NOT NULL,
    created_at INTEGER NOT NULL,
    completed_at INTEGER,
    visibility TEXT,
    version INTEGER NOT NULL
);
CREATE INDEX todos_household_status ON todos (household_id, status);
CREATE INDEX todos_root ON todos (root_id);
CREATE INDEX todos_path ON todos (path);

CREATE TABLE todo_allowed_users (
    todo_id TEXT NOT NULL,
    user_id TEXT NOT NULL,
    PRIMARY KEY (todo_id, user_id)
);
