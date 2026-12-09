-- ====================================================================
-- Flyway Migration: V6__user_account_status.sql
-- Description: Add account status (ACTIVE, LOCKED, DISABLED) to users
--              and promote demo account to ADMIN if present.
-- ====================================================================

ALTER TABLE users
    ADD COLUMN IF NOT EXISTS status VARCHAR(30) NOT NULL DEFAULT 'ACTIVE';

CREATE INDEX IF NOT EXISTS idx_users_status ON users(status);
CREATE INDEX IF NOT EXISTS idx_users_role ON users(role);

UPDATE users
SET role = 'ADMIN'
WHERE LOWER(email) = 'demo@openapi-test.local';
