-- Hide sensitive profile columns (phone, cep, fcm_token) from client roles.
-- Owners still read phone/cep via get_my_private_profile() RPC.
-- fcm_token is written/read server-side via the service role.
REVOKE SELECT (phone, cep, fcm_token) ON public.profiles FROM authenticated;
REVOKE SELECT (phone, cep, fcm_token) ON public.profiles FROM anon;