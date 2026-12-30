-- Overlay runtime: GET /api/billing/plans usa PublicPlanCatalog (pricing.json).
-- Live (2026-12-30): price + quote già 29/59/149/349 in DB. stripe_price_id ancora
-- 29/45/99/219: il checkout addebita quelli finché non si crea i 3 Price e si
-- esegue stripe_price_ids.sql. Non aprire le vendite prima. Restart non serve
-- per questo SQL; per pricing.json: ConfigMap + rollout.
-- ATTENZIONE: telemaco_db è PROD. Non rilanciare se già applicato a mano.

UPDATE subscription_plans SET price = 29.00, features = COALESCE(features, '{}'::jsonb) || '{
  "status":"available","text_chat":true,"voice_replies":true,"analytics":false,"catalog":true,
  "messages_month":1500,"chat_conversations":429,"voip":false,"voice_minutes":60,
  "concurrent_calls":0,"phone_numbers":0,"phone_coming_soon":false,"extra_minute_cents":null
}'::jsonb WHERE code = 'bronze';

UPDATE subscription_plans SET price = 59.00, features = COALESCE(features, '{}'::jsonb) || '{
  "status":"available","text_chat":true,"voice_replies":true,"analytics":true,"catalog":true,
  "messages_month":5000,"chat_conversations":1429,"voip":false,"voice_minutes":180,
  "concurrent_calls":0,"phone_numbers":0,"phone_coming_soon":false,"extra_minute_cents":null
}'::jsonb WHERE code = 'silver';

UPDATE subscription_plans SET price = 149.00, features = COALESCE(features, '{}'::jsonb) || '{
  "status":"available","text_chat":true,"voice_replies":true,"analytics":true,"catalog":true,
  "messages_month":12000,"chat_conversations":3429,"voip":true,"voice_minutes":600,
  "concurrent_calls":1,"phone_numbers":1,"phone_coming_soon":true,"extra_minute_cents":12
}'::jsonb WHERE code = 'gold';

UPDATE subscription_plans SET price = 349.00, features = COALESCE(features, '{}'::jsonb) || '{
  "status":"available","text_chat":true,"voice_replies":true,"analytics":true,"catalog":true,
  "messages_month":25000,"chat_conversations":7143,"voip":true,"voice_minutes":1800,
  "concurrent_calls":3,"phone_numbers":3,"phone_coming_soon":true,"extra_minute_cents":10
}'::jsonb WHERE code = 'platinum';
