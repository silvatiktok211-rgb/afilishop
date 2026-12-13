-- Gift sends: preserve the four-argument API and the existing balance trigger.
CREATE TABLE public.live_gift_requests (
  sender_id uuid NOT NULL,
  request_id uuid NOT NULL,
  live_id uuid NOT NULL,
  gift_id uuid NOT NULL,
  quantity integer NOT NULL CHECK (quantity BETWEEN 1 AND 99),
  unit_cost integer NOT NULL CHECK (unit_cost >= 0),
  send_id uuid NOT NULL UNIQUE,
  legacy boolean NOT NULL,
  created_at timestamptz NOT NULL DEFAULT clock_timestamp(),
  PRIMARY KEY(sender_id, request_id)
);
--> statement-breakpoint
ALTER TABLE public.live_gift_requests ENABLE ROW LEVEL SECURITY;
--> statement-breakpoint
REVOKE ALL ON public.live_gift_requests FROM PUBLIC, anon, authenticated;
--> statement-breakpoint
CREATE INDEX live_gift_recent ON public.live_gift_requests(sender_id, created_at DESC);
--> statement-breakpoint
REVOKE INSERT, UPDATE, DELETE ON public.live_gift_sends FROM PUBLIC, anon, authenticated;
--> statement-breakpoint
DROP POLICY IF EXISTS "Authenticated can send gifts" ON public.live_gift_sends;
--> statement-breakpoint
CREATE POLICY gift_present_viewers ON public.live_gift_sends FOR SELECT TO authenticated USING (
  public.account_is_active(auth.uid()) AND public.progressive_age_read_allowed()
  AND EXISTS (SELECT 1 FROM public.live_viewers v JOIN public.lives l ON l.id=v.live_id
    WHERE v.live_id=live_gift_sends.live_id AND v.user_id=auth.uid()
      AND l.is_live AND l.ended_at IS NULL AND l.started_at > now()-interval '4 hours'
      AND live_gift_sends.created_at >= v.joined_at)
);
--> statement-breakpoint
CREATE OR REPLACE FUNCTION public.send_live_gift_guarded(
 _user_id uuid, _live_id uuid, _gift_id uuid, _quantity integer,
 _request_id uuid DEFAULT NULL, _expected_price integer DEFAULT NULL
) RETURNS jsonb LANGUAGE plpgsql SECURITY DEFINER SET search_path = '' AS $$
DECLARE
  prev public.live_gift_requests%ROWTYPE;
  host uuid;
  price integer;
  qty_cost bigint;
  bal bigint;
  event_id uuid := gen_random_uuid();
BEGIN
  IF _user_id IS NULL OR _live_id IS NULL OR _gift_id IS NULL OR
     _quantity IS NULL OR _quantity NOT BETWEEN 1 AND 99 THEN
    RETURN jsonb_build_object('ok',false,'error','invalid_request');
  END IF;
  IF public.account_is_active(_user_id) IS NOT TRUE OR
     (age_guard.enabled() AND age_guard.allowed(_user_id,true) IS NOT TRUE) THEN
    RETURN jsonb_build_object('ok',false,'error','gift_access_denied');
  END IF;
  PERFORM pg_advisory_xact_lock(hashtext('points|' || _user_id::text)::bigint);
  IF _request_id IS NOT NULL THEN
    SELECT * INTO prev FROM public.live_gift_requests
      WHERE sender_id=_user_id AND request_id=_request_id;
  ELSE
    -- Old clients have no key. Suppress exact double taps within a short interval.
    SELECT * INTO prev FROM public.live_gift_requests WHERE sender_id=_user_id AND legacy
      AND live_id=_live_id AND gift_id=_gift_id AND quantity=_quantity
      AND created_at > clock_timestamp()-interval '5 seconds' ORDER BY created_at DESC LIMIT 1;
  END IF;
  IF prev.send_id IS NOT NULL THEN
    IF (prev.live_id,prev.gift_id,prev.quantity) IS DISTINCT FROM (_live_id,_gift_id,_quantity)
      OR (_expected_price IS NOT NULL AND prev.unit_cost<>_expected_price) THEN
      RETURN jsonb_build_object('ok',false,'error','gift_request_conflict');
    END IF;
    RETURN jsonb_build_object('ok',true,'replayed',true,'sendId',prev.send_id,'cost',prev.unit_cost::bigint*prev.quantity);
  END IF;
  SELECT host_id INTO host FROM public.lives WHERE id=_live_id AND is_live
    AND ended_at IS NULL AND started_at > now()-interval '4 hours' FOR SHARE;
  IF NOT FOUND THEN RETURN jsonb_build_object('ok',false,'error','live_not_active'); END IF;
  IF host=_user_id THEN RETURN jsonb_build_object('ok',false,'error','gift_self'); END IF;
  PERFORM 1 FROM public.live_viewers WHERE live_id=_live_id AND user_id=_user_id FOR SHARE;
  IF NOT FOUND THEN RETURN jsonb_build_object('ok',false,'error','gift_not_joined'); END IF;
  SELECT cost_points INTO price FROM public.live_gifts WHERE id=_gift_id AND is_active FOR SHARE;
  IF price IS NULL OR price<0 THEN RETURN jsonb_build_object('ok',false,'error','gift_unavailable'); END IF;
  IF _expected_price IS NOT NULL AND price<>_expected_price THEN
    RETURN jsonb_build_object('ok',false,'error','gift_price_changed');
  END IF;
  qty_cost := price::bigint*_quantity;
  IF qty_cost>0 THEN
    SELECT balance INTO bal FROM public.user_points WHERE user_id=_user_id FOR UPDATE;
    IF coalesce(bal,0)<qty_cost THEN
      RETURN jsonb_build_object('ok',false,'error','insufficient_points','balance',coalesce(bal,0),'required',qty_cost);
    END IF;
    INSERT INTO public.point_transactions(user_id,delta,reason,ref_id)
      VALUES (_user_id,-qty_cost::integer,'live_gift',_live_id);
    IF (SELECT balance FROM public.user_points WHERE user_id=_user_id) IS DISTINCT FROM bal-qty_cost THEN
      RAISE EXCEPTION 'gift_balance_mismatch';
    END IF;
  END IF;
  INSERT INTO public.live_gift_sends(id,live_id,sender_id,gift_id,quantity)
    VALUES(event_id,_live_id,_user_id,_gift_id,_quantity);
  INSERT INTO public.live_gift_requests(sender_id,request_id,live_id,gift_id,quantity,unit_cost,send_id,legacy)
    VALUES(_user_id,coalesce(_request_id,gen_random_uuid()),_live_id,_gift_id,_quantity,price,event_id,_request_id IS NULL);
  RETURN jsonb_build_object('ok',true,'cost',qty_cost,'sendId',event_id,'replayed',false);
END;
$$;
--> statement-breakpoint
REVOKE ALL ON FUNCTION public.send_live_gift_guarded(uuid,uuid,uuid,integer,uuid,integer) FROM PUBLIC, anon, authenticated;
--> statement-breakpoint
GRANT EXECUTE ON FUNCTION public.send_live_gift_guarded(uuid,uuid,uuid,integer,uuid,integer) TO service_role;
--> statement-breakpoint
NOTIFY pgrst, 'reload schema';
