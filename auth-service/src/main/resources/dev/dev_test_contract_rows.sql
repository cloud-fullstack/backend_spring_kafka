-- DEV ONLY. telemaco_db is SHARED with PROD.
-- Insert as status=draft. DirectContractQuery reads drafts ONLY if
-- legal.direct-contract.include-draft=true (LEGAL_DIRECT_CONTRACT_INCLUDE_DRAFT).
-- That flag MUST stay false on PROD. Prefer a DB copy / separate schema.
--
-- If you must test on this shared DB anyway: short window, then the DELETE
-- below. Check no real tenant registered in between:
--   SELECT tenant_id, body_sha256, created_at FROM tenant_contract_acceptances
--    WHERE legal_document_id IN (SELECT id FROM legal_documents WHERE reviewed_by='DEV-TEST');
--
-- Columns (stop if body_markdown is missing):
-- SELECT column_name FROM information_schema.columns
--  WHERE table_name='legal_documents'
--    AND column_name IN ('id','doc_type','version','language','country','status',
--                        'body_markdown','body_sha256','title','effective_from');
--
-- Hash must equal SHA-256 of body_markdown (utf-8).

BEGIN;

INSERT INTO legal_documents (doc_type, version, language, country, title, body_markdown, body_sha256, effective_from, status, reviewed_by)
VALUES (
  'direct_master','1.4','it',NULL,
  '[DEV TEST] Contratto diretto - Master',
  'TESTO DI PROVA SOLO PER DEV - NON E'' IL CONTRATTO. Sostituire con il testo approvato prima della pubblicazione.',
  '410d8c76b0ca38912ac4ac363b795ab551ce21d0e7369ce01ccc3d6345c12c3a',
  CURRENT_DATE, 'draft', 'DEV-TEST'
);

INSERT INTO legal_documents (doc_type, version, language, country, title, body_markdown, body_sha256, effective_from, status, reviewed_by)
VALUES (
  'country_schedule','1.4','it','IT',
  '[DEV TEST] Scheda Italia',
  'TESTO DI PROVA SOLO PER DEV - NON E'' IL CONTRATTO. Sostituire con il testo approvato prima della pubblicazione.',
  '410d8c76b0ca38912ac4ac363b795ab551ce21d0e7369ce01ccc3d6345c12c3a',
  CURRENT_DATE, 'draft', 'DEV-TEST'
);

SELECT doc_type, version, language, country, status, reviewed_by
  FROM legal_documents
 WHERE reviewed_by = 'DEV-TEST';

COMMIT;

-- After tests (PROD code never reads draft unless the flag is on):
-- DELETE FROM tenant_contract_acceptances WHERE legal_document_id IN
--   (SELECT id FROM legal_documents WHERE reviewed_by='DEV-TEST');
-- DELETE FROM legal_documents WHERE reviewed_by='DEV-TEST';
