-- Admins podem apagar qualquer comentário de produto
DROP POLICY IF EXISTS "Admins can delete any comment" ON public.product_comments;
CREATE POLICY "Admins can delete any comment"
ON public.product_comments FOR DELETE
TO authenticated
USING (public.has_role(auth.uid(), 'admin'::public.app_role));

-- Atualização em tempo real da camada social do produto
ALTER TABLE public.product_comments REPLICA IDENTITY FULL;
ALTER TABLE public.product_photos REPLICA IDENTITY FULL;
ALTER TABLE public.product_ratings REPLICA IDENTITY FULL;

DO $$
BEGIN
  BEGIN ALTER PUBLICATION supabase_realtime ADD TABLE public.product_comments; EXCEPTION WHEN duplicate_object THEN NULL; END;
  BEGIN ALTER PUBLICATION supabase_realtime ADD TABLE public.product_photos; EXCEPTION WHEN duplicate_object THEN NULL; END;
  BEGIN ALTER PUBLICATION supabase_realtime ADD TABLE public.product_ratings; EXCEPTION WHEN duplicate_object THEN NULL; END;
END $$;