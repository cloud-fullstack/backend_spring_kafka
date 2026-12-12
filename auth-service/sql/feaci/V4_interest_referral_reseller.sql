-- Prima di VITE_PARTNER_APPLICATIONS_API=true.
-- interest: REFERRAL | RESELLER | BOTH (i vecchi CUSTOM/ZONE/CODE restano ammessi sulle righe già presenti).

ALTER TABLE resellers DROP CONSTRAINT IF EXISTS resellers_interest_check;
ALTER TABLE resellers ADD CONSTRAINT resellers_interest_check
  CHECK (interest IN ('REFERRAL', 'RESELLER', 'BOTH', 'CUSTOM', 'ZONE', 'CODE'));
