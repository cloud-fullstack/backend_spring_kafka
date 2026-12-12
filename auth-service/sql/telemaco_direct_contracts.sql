-- Contratti diretti per paese/lingua: modelli, accettazioni e copie per tenant.
-- Da applicare A MANO su telemaco_db (ddl-auto: validate). Idempotente.
-- Prima: pg_dump -Fc telemaco_db > telemaco_db_pre_contracts.dump
BEGIN;

ALTER TABLE legal_documents ADD COLUMN IF NOT EXISTS country      CHAR(2);
ALTER TABLE legal_documents ADD COLUMN IF NOT EXISTS body_markdown text;
ALTER TABLE legal_documents ADD COLUMN IF NOT EXISTS status       TEXT NOT NULL DEFAULT 'draft';
ALTER TABLE legal_documents ALTER COLUMN status SET DEFAULT 'draft';
ALTER TABLE legal_documents ADD COLUMN IF NOT EXISTS reviewed_by  TEXT;
ALTER TABLE legal_documents ADD COLUMN IF NOT EXISTS reviewed_at  DATE;
ALTER TABLE legal_documents ADD COLUMN IF NOT EXISTS pdf_template BYTEA;

DO $$
BEGIN
  IF EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'legal_documents_doc_type_check') THEN
    ALTER TABLE legal_documents DROP CONSTRAINT legal_documents_doc_type_check;
  END IF;
  ALTER TABLE legal_documents ADD CONSTRAINT legal_documents_doc_type_check CHECK (doc_type IN (
      'tenant_terms','tenant_privacy','dpa_art28','data_retention_policy',
      'direct_master','country_schedule'));
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'legal_documents_status_check') THEN
    ALTER TABLE legal_documents ADD CONSTRAINT legal_documents_status_check
      CHECK (status IN ('draft','approved','retired'));
  END IF;
  IF EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'legal_documents_doc_type_version_language_key') THEN
    ALTER TABLE legal_documents DROP CONSTRAINT legal_documents_doc_type_version_language_key;
  END IF;
END $$;
CREATE UNIQUE INDEX IF NOT EXISTS ux_legal_documents_key
    ON legal_documents (doc_type, version, language, COALESCE(country, '--'));

CREATE TABLE IF NOT EXISTS tenant_contract_acceptances (
    id                 UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    tenant_id          UUID NOT NULL REFERENCES tenants(id) ON DELETE RESTRICT,
    user_id            UUID REFERENCES users(id) ON DELETE SET NULL,
    legal_document_id  UUID NOT NULL REFERENCES legal_documents(id),
    doc_type           TEXT NOT NULL,
    version            TEXT NOT NULL,
    language           TEXT NOT NULL,
    country            CHAR(2) NOT NULL,
    body_sha256        TEXT NOT NULL,
    source             TEXT NOT NULL DEFAULT 'registration'
                       CHECK (source IN ('registration','dashboard','social_signup')),
    accepted_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    ip_address         INET,
    user_agent         TEXT,
    UNIQUE (tenant_id, legal_document_id)
);
CREATE INDEX IF NOT EXISTS idx_tca_tenant ON tenant_contract_acceptances (tenant_id, accepted_at DESC);

CREATE OR REPLACE FUNCTION tca_block_update() RETURNS trigger AS $$
BEGIN
  RAISE EXCEPTION 'tenant_contract_acceptances è append-only';
END $$ LANGUAGE plpgsql;
DROP TRIGGER IF EXISTS trg_tca_no_update ON tenant_contract_acceptances;
CREATE TRIGGER trg_tca_no_update BEFORE UPDATE ON tenant_contract_acceptances
    FOR EACH ROW EXECUTE FUNCTION tca_block_update();

ALTER TABLE tenants ADD COLUMN IF NOT EXISTS contract_language VARCHAR(5);
ALTER TABLE tenants ADD COLUMN IF NOT EXISTS data_region       VARCHAR(20) NOT NULL DEFAULT 'eu';
ALTER TABLE tenants ADD COLUMN IF NOT EXISTS company_address   VARCHAR(255);

INSERT INTO legal_documents (doc_type, version, language, country, title, body_sha256, effective_from, status)
VALUES
 ('country_schedule','1.4','en','IE','SaaS Platform and AI Services Agreement — Ireland (Schedule)','pending-legal-review',CURRENT_DATE,'draft'),
 ('country_schedule','1.4','es','ES','Contrato SaaS — España (Anexo)','pending-legal-review',CURRENT_DATE,'draft'),
 ('country_schedule','1.4','fr','BE','Contrat SaaS — Belgique (Avenant)','pending-legal-review',CURRENT_DATE,'draft'),
 ('country_schedule','1.4','nl','BE','Overeenkomst SaaS — België (Bijlage)','pending-legal-review',CURRENT_DATE,'draft'),
 ('country_schedule','1.4','fr','FR','Contrat SaaS — France (Avenant)','pending-legal-review',CURRENT_DATE,'draft'),
 ('country_schedule','1.4','de','DE','SaaS-Vertrag — Deutschland (Anhang)','pending-legal-review',CURRENT_DATE,'draft'),
 ('country_schedule','1.4','de','AT','SaaS-Vertrag — Österreich (Anhang)','pending-legal-review',CURRENT_DATE,'draft')
ON CONFLICT DO NOTHING;

COMMIT;
