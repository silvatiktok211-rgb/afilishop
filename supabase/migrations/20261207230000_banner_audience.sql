create table public.banner_audience (
    banner_id uuid not null references public.banners(id) on delete cascade,
    media_key text not null,
    viewer_key text not null,
    primary key (banner_id, media_key, viewer_key)
);
alter table public.banner_audience enable row level security;
revoke all on public.banner_audience from public, anon, authenticated;

create function public.banner_audience_count(banner_id uuid, media text, guest uuid, record_view boolean)
returns bigint language plpgsql security definer set search_path = '' as $$
declare
    asset text;
    viewer text;
begin
    select b.media_url into asset from public.banners b
    where b.id = $1 and b.type = 'video' and b.is_active
      and (b.media_url = $2 or (left(b.media_url, 1) = '/' and right($2, length(b.media_url)) = b.media_url));
    if asset is null then return null; end if;
    viewer := coalesce('u:' || auth.uid()::text, 'g:' || guest::text);
    if record_view and viewer is not null then
        insert into public.banner_audience values ($1, md5(asset), viewer) on conflict do nothing;
    end if;
    return (select count(*) from public.banner_audience a where a.banner_id = $1 and a.media_key = md5(asset));
end;
$$;
revoke all on function public.banner_audience_count(uuid,text,uuid,boolean) from public;
grant execute on function public.banner_audience_count(uuid,text,uuid,boolean) to anon, authenticated;
