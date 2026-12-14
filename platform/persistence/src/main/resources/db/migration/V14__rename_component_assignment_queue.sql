-- The Component assignment queue is named for what it is: its table and unique index are renamed.
ALTER TABLE component_assignment_outbox RENAME TO component_assignment_queue;
DROP INDEX component_assignment_outbox_episode_id;
CREATE UNIQUE INDEX component_assignment_queue_episode_id ON component_assignment_queue (episode_id);
