-- The visibility shared with the household is called HOUSEHOLD instead of PUBLIC.
UPDATE episodes SET visibility = 'HOUSEHOLD' WHERE visibility = 'PUBLIC';
UPDATE source_records SET visibility = 'HOUSEHOLD' WHERE visibility = 'PUBLIC';
UPDATE source_import_jobs SET visibility = 'HOUSEHOLD' WHERE visibility = 'PUBLIC';
