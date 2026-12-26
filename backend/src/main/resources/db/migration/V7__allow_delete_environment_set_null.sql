-- Allow deleting an Environment even when referenced by past Test Runs.
-- Historical Test Runs are preserved with environment_id = NULL (same behavior as suite_id).
ALTER TABLE test_runs
    ALTER COLUMN environment_id DROP NOT NULL;

ALTER TABLE test_runs
    DROP CONSTRAINT IF EXISTS test_runs_environment_id_fkey;

ALTER TABLE test_runs
    ADD CONSTRAINT test_runs_environment_id_fkey
        FOREIGN KEY (environment_id) REFERENCES environments(id) ON DELETE SET NULL;
