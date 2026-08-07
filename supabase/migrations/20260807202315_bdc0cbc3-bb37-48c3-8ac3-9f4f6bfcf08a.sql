CREATE TABLE public.video_metric_goals (
  video_id uuid PRIMARY KEY REFERENCES public.social_videos(id) ON DELETE CASCADE,
  owner_id uuid NOT NULL,
  target_views integer NOT NULL DEFAULT 0,
  target_likes integer NOT NULL DEFAULT 0,
  target_shares integer NOT NULL DEFAULT 0,
  start_views integer NOT NULL DEFAULT 0,
  start_likes integer NOT NULL DEFAULT 0,
  start_shares integer NOT NULL DEFAULT 0,
  duration_minutes integer NOT NULL DEFAULT 60,
  started_at timestamptz NOT NULL DEFAULT now(),
  is_active boolean NOT NULL DEFAULT true,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now()
);

GRANT SELECT, INSERT, UPDATE, DELETE ON public.video_metric_goals TO authenticated;
GRANT ALL ON public.video_metric_goals TO service_role;

ALTER TABLE public.video_metric_goals ENABLE ROW LEVEL SECURITY;

CREATE POLICY "Admins manage own video goals"
ON public.video_metric_goals FOR ALL
TO authenticated
USING (public.has_role(auth.uid(), 'admin'::public.app_role) AND owner_id = auth.uid())
WITH CHECK (public.has_role(auth.uid(), 'admin'::public.app_role) AND owner_id = auth.uid());

CREATE TRIGGER trg_video_metric_goals_updated
BEFORE UPDATE ON public.video_metric_goals
FOR EACH ROW EXECUTE FUNCTION public.update_updated_at_column();

CREATE OR REPLACE FUNCTION public.set_video_metric_goal(
  _video_id uuid,
  _target_views integer,
  _target_likes integer,
  _target_shares integer,
  _duration_minutes integer
) RETURNS void
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path TO 'public'
AS $$
DECLARE
  me uuid := auth.uid();
  v public.social_videos%ROWTYPE;
BEGIN
  IF me IS NULL THEN RAISE EXCEPTION 'Não autenticado'; END IF;
  IF NOT public.has_role(me, 'admin'::public.app_role) THEN
    RAISE EXCEPTION 'Somente administradores podem programar métricas';
  END IF;

  SELECT * INTO v FROM public.social_videos WHERE id = _video_id;
  IF v.id IS NULL THEN RAISE EXCEPTION 'Vídeo não encontrado'; END IF;
  IF v.user_id <> me THEN RAISE EXCEPTION 'Você só pode programar seus próprios vídeos'; END IF;

  INSERT INTO public.video_metric_goals AS g (
    video_id, owner_id, target_views, target_likes, target_shares,
    start_views, start_likes, start_shares, duration_minutes, started_at, is_active
  ) VALUES (
    _video_id, me,
    GREATEST(COALESCE(_target_views,0),0),
    GREATEST(COALESCE(_target_likes,0),0),
    GREATEST(COALESCE(_target_shares,0),0),
    COALESCE(v.views_count,0), COALESCE(v.likes_count,0), COALESCE(v.shares_count,0),
    GREATEST(COALESCE(_duration_minutes,60),1),
    now(), true
  )
  ON CONFLICT (video_id) DO UPDATE SET
    target_views = EXCLUDED.target_views,
    target_likes = EXCLUDED.target_likes,
    target_shares = EXCLUDED.target_shares,
    start_views = EXCLUDED.start_views,
    start_likes = EXCLUDED.start_likes,
    start_shares = EXCLUDED.start_shares,
    duration_minutes = EXCLUDED.duration_minutes,
    started_at = now(),
    is_active = true;
END;
$$;

CREATE OR REPLACE FUNCTION public.tick_video_auto_metrics()
RETURNS integer
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path TO 'public'
AS $$
DECLARE
  g public.video_metric_goals%ROWTYPE;
  p numeric;
  curve numeric;
  jitter numeric;
  nv integer; nl integer; ns integer;
  touched integer := 0;
BEGIN
  FOR g IN SELECT * FROM public.video_metric_goals WHERE is_active LOOP
    p := LEAST(EXTRACT(EPOCH FROM (now() - g.started_at)) / (g.duration_minutes * 60.0), 1.0);
    curve := power(p, 1.6);
    jitter := 1 + ((random() - 0.5) * 0.12);

    nv := LEAST(g.target_views,  GREATEST(g.start_views,  round(g.start_views  + (g.target_views  - g.start_views)  * curve * jitter)::int));
    nl := LEAST(g.target_likes,  GREATEST(g.start_likes,  round(g.start_likes  + (g.target_likes  - g.start_likes)  * curve * jitter)::int));
    ns := LEAST(g.target_shares, GREATEST(g.start_shares, round(g.start_shares + (g.target_shares - g.start_shares) * curve * jitter)::int));

    UPDATE public.social_videos
       SET views_count  = GREATEST(COALESCE(views_count,0),  nv),
           likes_count  = GREATEST(COALESCE(likes_count,0),  nl),
           shares_count = GREATEST(COALESCE(shares_count,0), ns),
           updated_at = now()
     WHERE id = g.video_id;

    IF p >= 1.0 THEN
      UPDATE public.video_metric_goals SET is_active = false WHERE video_id = g.video_id;
    END IF;

    touched := touched + 1;
  END LOOP;

  RETURN touched;
END;
$$;

GRANT EXECUTE ON FUNCTION public.tick_video_auto_metrics() TO anon, authenticated;
GRANT EXECUTE ON FUNCTION public.set_video_metric_goal(uuid, integer, integer, integer, integer) TO authenticated;