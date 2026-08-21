REVOKE ALL ON FUNCTION public.vip_get_my_ai_usage() FROM anon;
REVOKE ALL ON FUNCTION public.vip_consume_my_ai_search() FROM anon;
REVOKE ALL ON FUNCTION public.vip_publish_my_product(uuid, text, jsonb, uuid) FROM anon;
REVOKE ALL ON FUNCTION public.vip_delete_my_product(integer) FROM anon;
