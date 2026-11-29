-- Members get a role, and every registered user ends up in a household, because the application serves only household
-- members from now on.
ALTER TABLE household_members ADD COLUMN "role" TEXT DEFAULT 'MEMBER' NOT NULL;

-- A database with users but no household gets one.
INSERT INTO households (household_id, created_at)
SELECT 'household-' || lower(hex(randomblob(4))) || '-' || lower(hex(randomblob(2))) || '-4' ||
       substr(lower(hex(randomblob(2))), 2) || '-' || substr('89ab', 1 + abs(random()) % 4, 1) ||
       substr(lower(hex(randomblob(2))), 2) || '-' || lower(hex(randomblob(6))),
       CAST(unixepoch('subsec') * 1000 AS INTEGER)
WHERE NOT EXISTS (SELECT 1 FROM households) AND EXISTS (SELECT 1 FROM registered_users);

-- Users without a household join the oldest one.
INSERT INTO household_members (household_id, user_id, joined_at)
SELECT (SELECT h.household_id FROM households h ORDER BY h.created_at, h.household_id LIMIT 1),
       u.user_id,
       CAST(unixepoch('subsec') * 1000 AS INTEGER)
FROM registered_users u
WHERE NOT EXISTS (SELECT 1 FROM household_members m WHERE m.user_id = u.user_id);

-- In each household the member who joined first, or registered first among those who joined together, is the admin.
UPDATE household_members SET "role" = 'ADMIN'
WHERE user_id IN (
    SELECT (SELECT m.user_id
            FROM household_members m LEFT JOIN registered_users u ON u.user_id = m.user_id
            WHERE m.household_id = h.household_id
            ORDER BY m.joined_at, u.created_at, m.user_id
            LIMIT 1)
    FROM households h);
