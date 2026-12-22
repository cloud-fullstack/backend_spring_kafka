-- Waitlist: 12 mesi + unique su lower(email), plan_code.
-- Database = SPRING_DATASOURCE_URL: in cluster telemaco_db (DEV e PROD condivisi).
--
-- Prima: pg_dump -Fc telemaco_db > telemaco_db_$(date +%F)-pre-waitlist.dump
-- Poi i lead (se la tabella non c'è ancora):
--   psql -d telemaco_db -v app_role=NOME -v ON_ERROR_STOP=1 -f signup_contact_requests.sql
-- Duplicati (maiuscole diverse): se restituisce righe, uniscile a mano prima dell'indice.
--   SELECT lower(email), plan_code, COUNT(*) FROM plan_waitlist
--   GROUP BY 1, 2 HAVING COUNT(*) > 1;
-- Ruolo: username di database-credentials. Deve coincidere con Spring e backend-llm
-- (altrimenti ripetere i GRANT per ciascun ruolo). Non versionare il nome.
--   psql -d telemaco_db -v app_role=NOME -v ON_ERROR_STOP=1 -f plan_waitlist_erase_unique.sql

BEGIN;

ALTER TABLE plan_waitlist ADD COLUMN IF NOT EXISTS erase_after TIMESTAMPTZ;
UPDATE plan_waitlist
   SET erase_after = created_at + INTERVAL '12 months'
 WHERE erase_after IS NULL;
ALTER TABLE plan_waitlist ALTER COLUMN erase_after SET DEFAULT (now() + INTERVAL '12 months');

CREATE UNIQUE INDEX IF NOT EXISTS plan_waitlist_email_plan_lower
    ON plan_waitlist (lower(email), plan_code);

GRANT SELECT, INSERT, DELETE ON TABLE plan_waitlist TO :"app_role";
GRANT SELECT, INSERT, DELETE ON TABLE signup_contact_requests TO :"app_role";

COMMIT;
