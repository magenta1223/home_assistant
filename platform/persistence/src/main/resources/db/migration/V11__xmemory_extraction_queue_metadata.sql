-- xMemory's extraction queue keeps the source, submitter and recorded time of each source record, read through the
-- sourceimport api, so claiming the next source no longer reads source_records. Every stored record gets a queue row:
-- one never claimed so far is queued as PENDING.
ALTER TABLE xmemory_source_record_extractions ADD COLUMN source_type TEXT NOT NULL DEFAULT '';
ALTER TABLE xmemory_source_record_extractions ADD COLUMN source_name TEXT NOT NULL DEFAULT '';
ALTER TABLE xmemory_source_record_extractions ADD COLUMN submitted_by TEXT NOT NULL DEFAULT '';
ALTER TABLE xmemory_source_record_extractions ADD COLUMN recorded_at BIGINT NOT NULL DEFAULT 0;

UPDATE xmemory_source_record_extractions
SET source_type = (SELECT source_type FROM source_records WHERE id = source_record_id),
    source_name = (SELECT source_name FROM source_records WHERE id = source_record_id),
    submitted_by = (SELECT submitted_by FROM source_records WHERE id = source_record_id),
    recorded_at = (SELECT created_at FROM source_records WHERE id = source_record_id);

INSERT INTO xmemory_source_record_extractions
    (source_record_id, status, attempts, claim_id, last_error, updated_at, source_type, source_name, submitted_by, recorded_at)
SELECT id, 'PENDING', 0, NULL, NULL, created_at, source_type, source_name, submitted_by, created_at
FROM source_records
WHERE id NOT IN (SELECT source_record_id FROM xmemory_source_record_extractions);
