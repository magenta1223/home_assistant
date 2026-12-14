-- Every Episode either already has its Components extracted or has a row in the Component assignment queue: an
-- Episode with neither is queued as PENDING.
INSERT INTO component_assignment_outbox (episode_id, status, attempts, last_error, updated_at)
SELECT id, 'PENDING', 0, NULL, CAST(strftime('%s', 'now') AS INTEGER) * 1000
FROM episodes
WHERE NOT EXISTS (SELECT 1 FROM component_extractions WHERE component_extractions.episode_id = episodes.id)
  AND NOT EXISTS (SELECT 1 FROM component_assignment_outbox WHERE component_assignment_outbox.episode_id = episodes.id);
