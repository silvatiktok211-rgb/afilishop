-- Análise de empresas com documentos privados.
-- Fluxo: usuário envia documentos -> solicita análise -> ADM revisa documentos
-- -> aprova/nega -> aprovação libera apenas a etapa de pagamento.

CREATE TABLE IF NOT EXISTS public.commercial_account_documents (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  user_id uuid NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
  kind text NOT NULL CHECK (kind IN ('responsible_id','activity_proof','address_proof')),
  storage_path text NOT NULL,
  file_name text NOT NULL,
  content_type text NOT NULL CHECK (
    content_type IN ('image/jpeg','image/png','image/webp','application/pdf')
  ),
  size_bytes bigint NOT NULL CHECK (size_bytes > 0 AND size_bytes <= 10485760),
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now(),
  UNIQUE (user_id, kind),
  UNIQUE (storage_path)
);

CREATE INDEX IF NOT EXISTS commercial_account_documents_user_idx
  ON public.commercial_account_documents(user_id, created_at ASC);

ALTER TABLE public.commercial_account_documents ENABLE ROW LEVEL SECURITY;

GRANT SELECT, INSERT, UPDATE, DELETE
ON public.commercial_account_documents
TO authenticated;

GRANT ALL
ON public.commercial_account_documents
TO service_role;

DROP TRIGGER IF EXISTS trg_commercial_account_documents_updated_at
  ON public.commercial_account_documents;
CREATE TRIGGER trg_commercial_account_documents_updated_at
  BEFORE UPDATE ON public.commercial_account_documents
  FOR EACH ROW EXECUTE FUNCTION public.update_updated_at_column();

DROP POLICY IF EXISTS "commercial_documents_read_own_or_admin"
  ON public.commercial_account_documents;
CREATE POLICY "commercial_documents_read_own_or_admin"
  ON public.commercial_account_documents
  FOR SELECT TO authenticated
  USING (
    user_id = auth.uid()
    OR public.has_role(auth.uid(), 'admin'::public.app_role)
  );

DROP POLICY IF EXISTS "commercial_documents_insert_own_before_approval"
  ON public.commercial_account_documents;
CREATE POLICY "commercial_documents_insert_own_before_approval"
  ON public.commercial_account_documents
  FOR INSERT TO authenticated
  WITH CHECK (
    user_id = auth.uid()
    AND NOT EXISTS (
      SELECT 1
      FROM public.commercial_accounts ca
      WHERE ca.user_id = auth.uid()
        AND ca.status = 'approved'
    )
  );

DROP POLICY IF EXISTS "commercial_documents_update_own_before_approval"
  ON public.commercial_account_documents;
CREATE POLICY "commercial_documents_update_own_before_approval"
  ON public.commercial_account_documents
  FOR UPDATE TO authenticated
  USING (
    user_id = auth.uid()
    AND NOT EXISTS (
      SELECT 1
      FROM public.commercial_accounts ca
      WHERE ca.user_id = auth.uid()
        AND ca.status = 'approved'
    )
  )
  WITH CHECK (
    user_id = auth.uid()
    AND NOT EXISTS (
      SELECT 1
      FROM public.commercial_accounts ca
      WHERE ca.user_id = auth.uid()
        AND ca.status = 'approved'
    )
  );

DROP POLICY IF EXISTS "commercial_documents_delete_own_before_approval"
  ON public.commercial_account_documents;
CREATE POLICY "commercial_documents_delete_own_before_approval"
  ON public.commercial_account_documents
  FOR DELETE TO authenticated
  USING (
    user_id = auth.uid()
    AND NOT EXISTS (
      SELECT 1
      FROM public.commercial_accounts ca
      WHERE ca.user_id = auth.uid()
        AND ca.status = 'approved'
    )
  );

DROP POLICY IF EXISTS "commercial_documents_admin_all"
  ON public.commercial_account_documents;
CREATE POLICY "commercial_documents_admin_all"
  ON public.commercial_account_documents
  FOR ALL TO authenticated
  USING (public.has_role(auth.uid(), 'admin'::public.app_role))
  WITH CHECK (public.has_role(auth.uid(), 'admin'::public.app_role));

-- Bucket privado: nenhum documento empresarial fica público.
INSERT INTO storage.buckets (
  id,
  name,
  public,
  file_size_limit,
  allowed_mime_types
)
VALUES (
  'commercial-documents',
  'commercial-documents',
  false,
  10485760,
  ARRAY['image/jpeg','image/png','image/webp','application/pdf']::text[]
)
ON CONFLICT (id) DO UPDATE
SET
  public = false,
  file_size_limit = EXCLUDED.file_size_limit,
  allowed_mime_types = EXCLUDED.allowed_mime_types;

DROP POLICY IF EXISTS "commercial_storage_read_own_or_admin"
  ON storage.objects;
CREATE POLICY "commercial_storage_read_own_or_admin"
  ON storage.objects
  FOR SELECT TO authenticated
  USING (
    bucket_id = 'commercial-documents'
    AND (
      (storage.foldername(name))[1] = auth.uid()::text
      OR public.has_role(auth.uid(), 'admin'::public.app_role)
    )
  );

DROP POLICY IF EXISTS "commercial_storage_insert_own_before_approval"
  ON storage.objects;
CREATE POLICY "commercial_storage_insert_own_before_approval"
  ON storage.objects
  FOR INSERT TO authenticated
  WITH CHECK (
    bucket_id = 'commercial-documents'
    AND (storage.foldername(name))[1] = auth.uid()::text
    AND NOT EXISTS (
      SELECT 1
      FROM public.commercial_accounts ca
      WHERE ca.user_id = auth.uid()
        AND ca.status = 'approved'
    )
  );

DROP POLICY IF EXISTS "commercial_storage_update_own_before_approval"
  ON storage.objects;
CREATE POLICY "commercial_storage_update_own_before_approval"
  ON storage.objects
  FOR UPDATE TO authenticated
  USING (
    bucket_id = 'commercial-documents'
    AND (storage.foldername(name))[1] = auth.uid()::text
    AND NOT EXISTS (
      SELECT 1
      FROM public.commercial_accounts ca
      WHERE ca.user_id = auth.uid()
        AND ca.status = 'approved'
    )
  )
  WITH CHECK (
    bucket_id = 'commercial-documents'
    AND (storage.foldername(name))[1] = auth.uid()::text
  );

DROP POLICY IF EXISTS "commercial_storage_delete_own_before_approval"
  ON storage.objects;
CREATE POLICY "commercial_storage_delete_own_before_approval"
  ON storage.objects
  FOR DELETE TO authenticated
  USING (
    bucket_id = 'commercial-documents'
    AND (storage.foldername(name))[1] = auth.uid()::text
    AND NOT EXISTS (
      SELECT 1
      FROM public.commercial_accounts ca
      WHERE ca.user_id = auth.uid()
        AND ca.status = 'approved'
    )
  );

DROP POLICY IF EXISTS "commercial_storage_admin_all"
  ON storage.objects;
CREATE POLICY "commercial_storage_admin_all"
  ON storage.objects
  FOR ALL TO authenticated
  USING (
    bucket_id = 'commercial-documents'
    AND public.has_role(auth.uid(), 'admin'::public.app_role)
  )
  WITH CHECK (
    bucket_id = 'commercial-documents'
    AND public.has_role(auth.uid(), 'admin'::public.app_role)
  );

-- Reforça o envio: sem os dois documentos obrigatórios, o pedido não entra
-- na fila de análise. O usuário nunca escolhe status/aprovação.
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

  IF NOT EXISTS (
    SELECT 1
    FROM public.commercial_account_documents
    WHERE user_id = actor
      AND kind = 'responsible_id'
  ) OR NOT EXISTS (
    SELECT 1
    FROM public.commercial_account_documents
    WHERE user_id = actor
      AND kind = 'activity_proof'
  ) THEN
    RAISE EXCEPTION 'commercial_required_documents_missing';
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
    approved_by,
    billing_status,
    billing_expires_at,
    billing_provider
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
    NULL,
    'inactive',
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
    billing_status = 'inactive',
    billing_expires_at = NULL,
    billing_provider = NULL,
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
IS 'Envia pedido comercial para análise administrativa somente após anexar os documentos obrigatórios.';
