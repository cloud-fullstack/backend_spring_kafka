-- Coda commerciale: integrazione e-commerce (dashboard + hook post-OTP).
-- Database: telemaco_db (SPRING_DATASOURCE_URL). CONDIVISO DEV/PROD.
-- L'app non fa DDL a runtime.
--
-- Prima: pg_dump -Fc telemaco_db > telemaco_db_$(date +%F)-pre-integration-requests.dump
--   psql -d telemaco_db -v app_role=NOME -v ON_ERROR_STOP=1 -f integration_requests.sql

BEGIN;

CREATE TABLE IF NOT EXISTS integration_requests (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    user_id UUID,
    kind TEXT NOT NULL,
    platform TEXT,
    target TEXT,
    notes TEXT,
    source TEXT NOT NULL,
    catalog_url TEXT,
    created_at TIMESTAMPTZ DEFAULT now(),
    erase_after TIMESTAMPTZ NOT NULL DEFAULT (now() + INTERVAL '12 months')
);

ALTER TABLE integration_requests ADD COLUMN IF NOT EXISTS erase_after TIMESTAMPTZ;
UPDATE integration_requests
   SET erase_after = COALESCE(created_at, now()) + INTERVAL '12 months'
 WHERE erase_after IS NULL;
ALTER TABLE integration_requests ALTER COLUMN erase_after SET DEFAULT (now() + INTERVAL '12 months');
ALTER TABLE integration_requests ALTER COLUMN erase_after SET NOT NULL;

CREATE INDEX IF NOT EXISTS integration_requests_tenant_idx
    ON integration_requests (tenant_id, created_at);

CREATE UNIQUE INDEX IF NOT EXISTS integration_requests_dedup
    ON integration_requests (tenant_id, kind, COALESCE(platform, ''));

GRANT SELECT, INSERT, DELETE ON TABLE integration_requests TO :"app_role";

COMMIT;
