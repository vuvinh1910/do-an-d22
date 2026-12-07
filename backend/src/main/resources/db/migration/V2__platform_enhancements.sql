-- ====================================================================
-- Flyway Migration: V2__platform_enhancements.sql
-- Description: Mở rộng schema cho Platform (N:M TestSuite-TestCase, timestamps, metrics)
-- ====================================================================

-- 1. Bổ sung bảng N:M giữa test_suites và test_cases
CREATE TABLE IF NOT EXISTS test_suite_test_cases (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    suite_id UUID NOT NULL REFERENCES test_suites(id) ON DELETE CASCADE,
    test_case_id UUID NOT NULL REFERENCES test_cases(id) ON DELETE CASCADE,
    order_index INT DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (suite_id, test_case_id)
);

CREATE INDEX IF NOT EXISTS idx_suite_tc_suite_id ON test_suite_test_cases(suite_id);
CREATE INDEX IF NOT EXISTS idx_suite_tc_case_id ON test_suite_test_cases(test_case_id);

-- 2. Bổ sung các cột trạng thái và thời gian cho environments
ALTER TABLE environments 
    ADD COLUMN IF NOT EXISTS is_active BOOLEAN DEFAULT TRUE,
    ADD COLUMN IF NOT EXISTS updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP;

-- 3. Bổ sung timestamps cho environment_variables
ALTER TABLE environment_variables
    ADD COLUMN IF NOT EXISTS created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP,
    ADD COLUMN IF NOT EXISTS updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP;

-- 4. Bổ sung updated_at cho test_suites
ALTER TABLE test_suites
    ADD COLUMN IF NOT EXISTS updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP;

-- 5. Bổ sung project_id và updated_at cho test_cases nếu chưa có
ALTER TABLE test_cases
    ADD COLUMN IF NOT EXISTS project_id UUID REFERENCES projects(id) ON DELETE CASCADE,
    ADD COLUMN IF NOT EXISTS updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP;

CREATE INDEX IF NOT EXISTS idx_test_cases_project_id ON test_cases(project_id);

-- 6. Bổ sung metrics cho test_runs
ALTER TABLE test_runs
    ADD COLUMN IF NOT EXISTS skipped_tests INT DEFAULT 0,
    ADD COLUMN IF NOT EXISTS duration_ms BIGINT DEFAULT 0;

CREATE INDEX IF NOT EXISTS idx_test_runs_env_id ON test_runs(environment_id);
CREATE INDEX IF NOT EXISTS idx_test_runs_suite_id ON test_runs(suite_id);
CREATE INDEX IF NOT EXISTS idx_test_runs_status ON test_runs(status);
CREATE INDEX IF NOT EXISTS idx_test_runs_created_at ON test_runs(created_at);
