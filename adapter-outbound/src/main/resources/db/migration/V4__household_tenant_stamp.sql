-- Source records, import jobs and Episodes carry the household they were written in. An existing row takes its
-- author's household, an Episode the household of its evidence, and a row whose author has none the oldest household.
-- SQLite cannot add a NOT NULL column without a default, so each table is rebuilt with the new column and its rows,
-- keeping its AUTOINCREMENT counter.

CREATE TABLE source_records_new (id INTEGER PRIMARY KEY AUTOINCREMENT, source_type TEXT NOT NULL, source_name TEXT NOT NULL, content TEXT NOT NULL, deduplication_key TEXT NOT NULL, created_at BIGINT NOT NULL, submitted_by TEXT NOT NULL, household_id TEXT NOT NULL, visibility TEXT NOT NULL, reference_id INT NULL, CONSTRAINT fk_source_records_reference_id__id FOREIGN KEY (reference_id) REFERENCES source_references(id) ON DELETE RESTRICT ON UPDATE RESTRICT, CONSTRAINT chk_source_records_signed_integer_id CHECK (id BETWEEN -2147483648 AND 2147483647), CONSTRAINT chk_source_records_signed_integer_reference_id CHECK (reference_id BETWEEN -2147483648 AND 2147483647));
INSERT INTO source_records_new (id, source_type, source_name, content, deduplication_key, created_at, submitted_by, household_id, visibility, reference_id)
SELECT r.id, r.source_type, r.source_name, r.content, r.deduplication_key, r.created_at, r.submitted_by,
       COALESCE((SELECT m.household_id FROM household_members m WHERE m.user_id = r.submitted_by),
                (SELECT h.household_id FROM households h ORDER BY h.created_at, h.household_id LIMIT 1)),
       r.visibility, r.reference_id
FROM source_records r;
DELETE FROM sqlite_sequence WHERE name = 'source_records_new';
INSERT INTO sqlite_sequence (name, seq) SELECT 'source_records_new', seq FROM sqlite_sequence WHERE name = 'source_records';
DROP TABLE source_records;
ALTER TABLE source_records_new RENAME TO source_records;
CREATE UNIQUE INDEX source_records_source_type_deduplication_key ON source_records (source_type, deduplication_key);
CREATE INDEX source_records_source_type_source_name ON source_records (source_type, source_name);

CREATE TABLE source_import_jobs_new (id INTEGER PRIMARY KEY AUTOINCREMENT, requested_by_user_id TEXT NOT NULL, household_id TEXT NOT NULL, source_type TEXT NOT NULL, source_name TEXT NOT NULL, reference_id INT NULL, visibility TEXT NOT NULL, status TEXT NOT NULL, attempts INT NOT NULL, record_count INT NULL, last_error TEXT NULL, updated_at BIGINT NOT NULL, CONSTRAINT fk_source_import_jobs_reference_id__id FOREIGN KEY (reference_id) REFERENCES source_references(id) ON DELETE RESTRICT ON UPDATE RESTRICT, CONSTRAINT chk_source_import_jobs_signed_integer_id CHECK (id BETWEEN -2147483648 AND 2147483647), CONSTRAINT chk_source_import_jobs_signed_integer_reference_id CHECK (reference_id BETWEEN -2147483648 AND 2147483647), CONSTRAINT chk_source_import_jobs_signed_integer_attempts CHECK (attempts BETWEEN -2147483648 AND 2147483647), CONSTRAINT chk_source_import_jobs_signed_integer_record_count CHECK (record_count BETWEEN -2147483648 AND 2147483647));
INSERT INTO source_import_jobs_new (id, requested_by_user_id, household_id, source_type, source_name, reference_id, visibility, status, attempts, record_count, last_error, updated_at)
SELECT j.id, j.requested_by_user_id,
       COALESCE((SELECT m.household_id FROM household_members m WHERE m.user_id = j.requested_by_user_id),
                (SELECT h.household_id FROM households h ORDER BY h.created_at, h.household_id LIMIT 1)),
       j.source_type, j.source_name, j.reference_id, j.visibility, j.status, j.attempts, j.record_count, j.last_error, j.updated_at
FROM source_import_jobs j;
DELETE FROM sqlite_sequence WHERE name = 'source_import_jobs_new';
INSERT INTO sqlite_sequence (name, seq) SELECT 'source_import_jobs_new', seq FROM sqlite_sequence WHERE name = 'source_import_jobs';
DROP TABLE source_import_jobs;
ALTER TABLE source_import_jobs_new RENAME TO source_import_jobs;

CREATE TABLE episodes_new (id INTEGER PRIMARY KEY AUTOINCREMENT, created_by_user_id TEXT NOT NULL, household_id TEXT NOT NULL, title TEXT NOT NULL, content TEXT NOT NULL, visibility TEXT NOT NULL, idempotency_key TEXT NOT NULL, created_at BIGINT NOT NULL, CONSTRAINT chk_episodes_signed_integer_id CHECK (id BETWEEN -2147483648 AND 2147483647));
INSERT INTO episodes_new (id, created_by_user_id, household_id, title, content, visibility, idempotency_key, created_at)
SELECT e.id, e.created_by_user_id,
       COALESCE((SELECT r.household_id FROM episode_evidence ev JOIN source_records r ON r.id = ev.source_record_id
                 WHERE ev.episode_id = e.id ORDER BY r.id LIMIT 1),
                (SELECT m.household_id FROM household_members m WHERE m.user_id = e.created_by_user_id),
                (SELECT h.household_id FROM households h ORDER BY h.created_at, h.household_id LIMIT 1)),
       e.title, e.content, e.visibility, e.idempotency_key, e.created_at
FROM episodes e;
DELETE FROM sqlite_sequence WHERE name = 'episodes_new';
INSERT INTO sqlite_sequence (name, seq) SELECT 'episodes_new', seq FROM sqlite_sequence WHERE name = 'episodes';
DROP TABLE episodes;
ALTER TABLE episodes_new RENAME TO episodes;
CREATE INDEX episodes_created_by_user_id_visibility ON episodes (created_by_user_id, visibility);
CREATE UNIQUE INDEX episodes_idempotency_key ON episodes (idempotency_key);
CREATE INDEX episodes_household_id_visibility ON episodes (household_id, visibility);
