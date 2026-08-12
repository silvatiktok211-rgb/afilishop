-- Retenção do histórico usado para diversidade do Assistente VIP.
-- Mantém a janela recente útil e evita crescimento ilimitado por usuário.

CREATE OR REPLACE FUNCTION public.prune_vip_ai_search_history(
  _user_id uuid,
  _retention_days integer DEFAULT 30,
  _max_rows integer DEFAULT 300
)
RETURNS void
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
  IF _user_id IS NULL OR _retention_days < 1 OR _max_rows < 1 THEN
    RAISE EXCEPTION 'Parâmetros de retenção inválidos';
  END IF;

  DELETE FROM public.vip_ai_search_history
   WHERE user_id = _user_id
     AND shown_at < now() - make_interval(days => _retention_days);

  WITH overflow AS (
    SELECT id
      FROM public.vip_ai_search_history
     WHERE user_id = _user_id
     ORDER BY shown_at DESC, id DESC
     OFFSET _max_rows
  )
  DELETE FROM public.vip_ai_search_history history
   USING overflow
   WHERE history.id = overflow.id;
END;
$$;

REVOKE ALL ON FUNCTION public.prune_vip_ai_search_history(uuid, integer, integer) FROM PUBLIC;
GRANT EXECUTE ON FUNCTION public.prune_vip_ai_search_history(uuid, integer, integer) TO service_role;
