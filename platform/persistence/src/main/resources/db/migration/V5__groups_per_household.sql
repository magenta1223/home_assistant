-- Groups belong to one household. An existing Group takes the household of its Components' Episodes, and one without
-- members the oldest household. A Group whose Components come from several households is removed, so its Components
-- are grouped again within their own household on the next memory update.

DELETE FROM component_groups WHERE id IN (
    SELECT gm.group_id FROM component_group_memberships gm
    JOIN components c ON c.id = gm.component_id
    JOIN episodes e ON e.id = c.source_episode_id
    GROUP BY gm.group_id HAVING COUNT(DISTINCT e.household_id) > 1);
DELETE FROM component_group_memberships WHERE group_id NOT IN (SELECT id FROM component_groups);

CREATE TABLE component_groups_new (id INTEGER PRIMARY KEY AUTOINCREMENT, household_id TEXT NOT NULL, revision BIGINT NOT NULL, centroid TEXT NOT NULL, CONSTRAINT chk_component_groups_signed_integer_id CHECK (id BETWEEN -2147483648 AND 2147483647));
INSERT INTO component_groups_new (id, household_id, revision, centroid)
SELECT g.id,
       COALESCE((SELECT e.household_id FROM component_group_memberships gm
                 JOIN components c ON c.id = gm.component_id
                 JOIN episodes e ON e.id = c.source_episode_id
                 WHERE gm.group_id = g.id LIMIT 1),
                (SELECT h.household_id FROM households h ORDER BY h.created_at, h.household_id LIMIT 1)),
       g.revision, g.centroid
FROM component_groups g;
DELETE FROM sqlite_sequence WHERE name = 'component_groups_new';
INSERT INTO sqlite_sequence (name, seq) SELECT 'component_groups_new', seq FROM sqlite_sequence WHERE name = 'component_groups';
DROP TABLE component_groups;
ALTER TABLE component_groups_new RENAME TO component_groups;
CREATE INDEX component_groups_household_id ON component_groups (household_id);
