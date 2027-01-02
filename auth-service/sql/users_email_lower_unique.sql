-- Closes the existsByEmail / insert race on parallel OTP verify.
-- Already in omero_db_setup.sql as ux_users_email_lower. Confirm on telemaco_db:
--   \d users
CREATE UNIQUE INDEX IF NOT EXISTS ux_users_email_lower ON users (lower(email));
