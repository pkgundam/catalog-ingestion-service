-- V5 left mapping_version_id with no CASCADE, blocking version deletes in test tear-down.
-- ON DELETE SET NULL preserves job history while allowing version deletion.
ALTER TABLE ingestion_job
    DROP CONSTRAINT ingestion_job_mapping_version_id_fkey,
    ADD CONSTRAINT ingestion_job_mapping_version_id_fkey
        FOREIGN KEY (mapping_version_id) REFERENCES mapping_version (id) ON DELETE SET NULL;
