-- xMemory and sourceimport own their tables separately: xMemory keeps the ids of source records it read through the
-- sourceimport api, not a foreign key into sourceimport's source_records. SQLite cannot drop a constraint, so both
-- xMemory tables are rebuilt without it, keeping every row, the other constraints and the indexes.

CREATE TABLE episode_evidence_new (episode_id INT NOT NULL, source_record_id INT NOT NULL, CONSTRAINT pk_episode_evidence PRIMARY KEY (episode_id, source_record_id), CONSTRAINT fk_episode_evidence_episode_id__id FOREIGN KEY (episode_id) REFERENCES episodes(id) ON DELETE RESTRICT ON UPDATE RESTRICT, CONSTRAINT chk_episode_evidence_signed_integer_episode_id CHECK (episode_id BETWEEN -2147483648 AND 2147483647), CONSTRAINT chk_episode_evidence_signed_integer_source_record_id CHECK (source_record_id BETWEEN -2147483648 AND 2147483647));
INSERT INTO episode_evidence_new (episode_id, source_record_id)
SELECT episode_id, source_record_id FROM episode_evidence;
DROP TABLE episode_evidence;
ALTER TABLE episode_evidence_new RENAME TO episode_evidence;
CREATE INDEX episode_evidence_source_record_id ON episode_evidence (source_record_id);

CREATE TABLE xmemory_source_record_extractions_new (source_record_id INT NOT NULL PRIMARY KEY, status TEXT NOT NULL, attempts INT NOT NULL, claim_id TEXT NULL, last_error TEXT NULL, updated_at BIGINT NOT NULL, source_type TEXT NOT NULL DEFAULT '', source_name TEXT NOT NULL DEFAULT '', submitted_by TEXT NOT NULL DEFAULT '', recorded_at BIGINT NOT NULL DEFAULT 0, CONSTRAINT chk_xmemory_source_record_extractions_signed_integer_source_record_id CHECK (source_record_id BETWEEN -2147483648 AND 2147483647), CONSTRAINT chk_xmemory_source_record_extractions_signed_integer_attempts CHECK (attempts BETWEEN -2147483648 AND 2147483647));
INSERT INTO xmemory_source_record_extractions_new
    (source_record_id, status, attempts, claim_id, last_error, updated_at, source_type, source_name, submitted_by, recorded_at)
SELECT source_record_id, status, attempts, claim_id, last_error, updated_at, source_type, source_name, submitted_by, recorded_at
FROM xmemory_source_record_extractions;
DROP TABLE xmemory_source_record_extractions;
ALTER TABLE xmemory_source_record_extractions_new RENAME TO xmemory_source_record_extractions;
CREATE INDEX xmemory_source_record_extractions_claim_id ON xmemory_source_record_extractions (claim_id);
