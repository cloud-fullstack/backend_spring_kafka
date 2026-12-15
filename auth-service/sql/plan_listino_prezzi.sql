-- Overlay runtime: GET /api/billing/plans usa PublicPlanCatalog (29/69/149/349, messaggi+voce).
-- Questo file allinea solo features in DB (usage e altri lettori).
-- NON tocca price né stripe_price_id.
-- ATTENZIONE: telemaco_db è PROD. Applicare a mano dopo review, non in automatico.

UPDATE subscription_plans SET features = COALESCE(features, '{}'::jsonb) || '{
  "status":"available","text_chat":true,"voice_replies":true,"analytics":false,"catalog":true,
  "messages_month":1500,"chat_conversations":429,"voip":false,"voice_minutes":150,
  "concurrent_calls":0,"phone_numbers":0,"phone_coming_soon":false,"extra_minute_cents":null
}'::jsonb WHERE code = 'bronze';

UPDATE subscription_plans SET features = COALESCE(features, '{}'::jsonb) || '{
  "status":"available","text_chat":true,"voice_replies":true,"analytics":true,"catalog":true,
  "messages_month":6000,"chat_conversations":1714,"voip":false,"voice_minutes":800,
  "concurrent_calls":0,"phone_numbers":0,"phone_coming_soon":false,"extra_minute_cents":null
}'::jsonb WHERE code = 'silver';

UPDATE subscription_plans SET features = COALESCE(features, '{}'::jsonb) || '{
  "status":"available","text_chat":true,"voice_replies":true,"analytics":true,"catalog":true,
  "messages_month":20000,"chat_conversations":5714,"voip":true,"voice_minutes":3000,
  "concurrent_calls":1,"phone_numbers":1,"phone_coming_soon":true,"extra_minute_cents":12
}'::jsonb WHERE code = 'gold';

UPDATE subscription_plans SET features = COALESCE(features, '{}'::jsonb) || '{
  "status":"available","text_chat":true,"voice_replies":true,"analytics":true,"catalog":true,
  "messages_month":-1,"chat_conversations":0,"voip":true,"voice_minutes":-1,
  "concurrent_calls":3,"phone_numbers":3,"phone_coming_soon":true,"extra_minute_cents":10
}'::jsonb WHERE code = 'platinum';
