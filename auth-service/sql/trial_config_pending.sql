-- Retry LLM trial config if POST /internal/tenant-config failed after commit.
-- Run on telemaco_db (shared DEV/PROD). Idempotent.
ALTER TABLE tenants ADD COLUMN IF NOT EXISTS trial_config_pending BOOLEAN NOT NULL DEFAULT false;
ALTER TABLE tenants ADD COLUMN IF NOT EXISTS trial_config_attempts INTEGER NOT NULL DEFAULT 0;
