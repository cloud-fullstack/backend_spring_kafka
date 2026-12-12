-- Indirizzo legale del partner (segnaposto {{reseller_address}}).
-- Da applicare a mano su feaci. Idempotente.
BEGIN;
SET ROLE partner_app;
ALTER TABLE resellers ADD COLUMN IF NOT EXISTS address text;
COMMIT;
