-- Fluxo completo da Conta Comercial:
-- usuário envia -> ADM analisa -> aprovado -> Google Play -> acesso comercial.
-- O app nunca autoaprova nem ativa pagamento sem validação server-side.

ALTER TABLE public.commercial_accounts
  ADD COLUMN IF NOT EXISTS billing_status text NOT NULL DEFAULT 'inactive'
    CHECK (billing_status IN ('inactive','active','past_due','cancelled','expired')),
  ADD COLUMN IF NOT EXISTS billing_expires_at timestamptz,
  ADD COLUMN IF NOT EXISTS billing_provider text
    CHECK (billing_provider IS NULL OR billing_provider IN ('google_play','manual')),
  ADD COLUMN IF NOT EXISTS review_note text;

ALTER TABLE public.commercial_ad_transactions
  ADD COLUMN IF NOT EXISTS purchase_token text,
  ADD COLUMN IF NOT EXISTS period_end timestamptz,
  ADD COLUMN IF NOT EXISTS auto_renewing boolean,
  ADD COLUMN IF NOT EXISTS raw jsonb NOT NULL DEFAULT '{}'::jsonb;

CREATE UNIQUE INDEX IF NOT EXISTS commercial_ad_transactions_purchase_token_uidx
  ON public.commercial_ad_transactions(purchase_token)
  WHERE purchase_token IS NOT NULL;

CREATE INDEX IF NOT EXISTS commercial_accounts_review_queue_idx
  ON public.commercial_accounts(status, created_at DESC);

-- O usuário não grava status/approved_at/billing_status diretamente.
-- Toda solicitação passa por esta RPC, que sempre força status pending.
CREATE OR REPLACE FUNCTION public.submit_commercial_account(
  _account_type text,
  _company_name text,
  _cnpj text DEFAULT NULL,
  _website text DEFAULT NULL,
  _segment text DEFAULT NULL
)
RETURNS public.commercial_accounts
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
  actor uuid := auth.uid();
  current_status text;
  result public.commercial_accounts%ROWTYPE;
BEGIN
  IF actor IS NULL THEN
    RAISE EXCEPTION 'commercial_unauthorized';
  END IF;

  IF trim(coalesce(_company_name, '')) = '' THEN
    RAISE EXCEPTION 'commercial_company_name_required';
  END IF;

  IF trim(coalesce(_segment, '')) = '' THEN
    RAISE EXCEPTION 'commercial_segment_required';
  END IF;

  IF length(trim(_company_name)) > 120
     OR length(trim(coalesce(_segment, ''))) > 80
     OR length(trim(coalesce(_website, ''))) > 300
     OR length(regexp_replace(coalesce(_cnpj, ''), '[^0-9]', '', 'g')) > 14 THEN
    RAISE EXCEPTION 'commercial_invalid_payload';
  END IF;

  SELECT status
    INTO current_status
    FROM public.commercial_accounts
   WHERE user_id = actor
   FOR UPDATE;

  IF current_status = 'approved' THEN
    RAISE EXCEPTION 'commercial_already_approved';
  END IF;

  INSERT INTO public.commercial_accounts (
    user_id,
    account_type,
    company_name,
    cnpj,
    website,
    segment,
    status,
    review_note,
    approved_at,
    approved_by
  )
  VALUES (
    actor,
    left(trim(coalesce(_account_type, 'Empresa / Loja')), 40),
    left(trim(_company_name), 120),
    nullif(left(regexp_replace(coalesce(_cnpj, ''), '[^0-9]', '', 'g'), 14), ''),
    nullif(left(trim(coalesce(_website, '')), 300), ''),
    left(trim(_segment), 80),
    'pending',
    NULL,
    NULL,
    NULL
  )
  ON CONFLICT (user_id) DO UPDATE
  SET
    account_type = EXCLUDED.account_type,
    company_name = EXCLUDED.company_name,
    cnpj = EXCLUDED.cnpj,
    website = EXCLUDED.website,
    segment = EXCLUDED.segment,
    status = 'pending',
    review_note = NULL,
    approved_at = NULL,
    approved_by = NULL,
    updated_at = now()
  WHERE public.commercial_accounts.status IN ('pending','rejected','suspended')
  RETURNING * INTO result;

  IF result.user_id IS NULL THEN
    RAISE EXCEPTION 'commercial_request_not_editable';
  END IF;

  RETURN result;
END;
$$;

REVOKE ALL ON FUNCTION public.submit_commercial_account(text,text,text,text,text)
FROM PUBLIC, anon;
GRANT EXECUTE ON FUNCTION public.submit_commercial_account(text,text,text,text,text)
TO authenticated, service_role;

COMMENT ON FUNCTION public.submit_commercial_account(text,text,text,text,text)
IS 'Envia/reenvia pedido comercial e força revisão administrativa antes de qualquer pagamento.';

-- Usuário autenticado pode ler apenas a própria solicitação.
DROP POLICY IF EXISTS "commercial_accounts_read_own_or_admin"
  ON public.commercial_accounts;
CREATE POLICY "commercial_accounts_read_own_or_admin"
  ON public.commercial_accounts
  FOR SELECT TO authenticated
  USING (
    user_id = auth.uid()
    OR public.has_role(auth.uid(), 'admin'::public.app_role)
  );

-- Escritas comuns permanecem exclusivas ao ADM; usuário envia somente pela RPC.
DROP POLICY IF EXISTS "commercial_accounts_admin_all"
  ON public.commercial_accounts;
CREATE POLICY "commercial_accounts_admin_all"
  ON public.commercial_accounts
  FOR ALL TO authenticated
  USING (public.has_role(auth.uid(), 'admin'::public.app_role))
  WITH CHECK (public.has_role(auth.uid(), 'admin'::public.app_role));
