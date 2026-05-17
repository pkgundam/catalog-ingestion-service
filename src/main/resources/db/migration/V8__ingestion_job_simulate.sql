-- Simulation flag stored on the job so the worker can reproduce controlled failures
-- without touching the happy-path code path.  NULL means normal processing.
ALTER TABLE ingestion_job ADD COLUMN simulate TEXT;
