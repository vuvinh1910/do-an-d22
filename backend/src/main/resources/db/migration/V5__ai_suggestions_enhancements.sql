-- ====================================================================
-- Flyway Migration: V5__ai_suggestions_enhancements.sql
-- Description: Enhance ai_suggestions table with project_id, model_name, rationale, reviewed_at
-- ====================================================================

ALTER TABLE ai_suggestions
    ADD COLUMN IF NOT EXISTS project_id UUID REFERENCES projects(id) ON DELETE CASCADE,
    ADD COLUMN IF NOT EXISTS model_name VARCHAR(100) DEFAULT 'heuristic-openapi-analyzer-v1',
    ADD COLUMN IF NOT EXISTS rationale TEXT,
    ADD COLUMN IF NOT EXISTS reviewed_at TIMESTAMP WITH TIME ZONE;

CREATE INDEX IF NOT EXISTS idx_ai_suggestions_project_id ON ai_suggestions(project_id);
CREATE INDEX IF NOT EXISTS idx_ai_suggestions_operation_id ON ai_suggestions(operation_id);
CREATE INDEX IF NOT EXISTS idx_ai_suggestions_status ON ai_suggestions(status);
