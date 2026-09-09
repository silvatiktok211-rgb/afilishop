"""Reproduce selective like failures using the real notification and RLS SQL."""
import os
from pathlib import Path
import subprocess
import uuid

ROOT = Path(__file__).resolve().parents[2]
ACTOR, OWNER, NO_PROFILE = (str(uuid.UUID(int=i)) for i in (100, 101, 102))
OWN, OTHER, SECOND = (str(uuid.UUID(int=i)) for i in (1, 2, 3))


def migration(prefix):
    files = list((ROOT / "supabase/migrations").glob(prefix + "*.sql"))
    assert len(files) == 1, files
    return files[0].read_text()


def sql(statement, error=None):
    result = subprocess.run(
        ["psql", "-X", "-A", "-t", "-q", "-v", "ON_ERROR_STOP=1", "-v", "VERBOSITY=verbose"],
        input="SET statement_timeout = '10s';\n" + statement,
        text=True, capture_output=True, timeout=20,
    )
    if error:
        assert result.returncode and error in result.stderr, result.stderr
    else:
        assert result.returncode == 0, result.stderr
    return result.stdout.strip()


def as_user(statement, actor=ACTOR, error=None):
    return sql(f"SET ROLE authenticated; SET request.jwt.claim.sub = '{actor}';\n" + statement, error)


def main():
    if os.environ.get("PGHOST") not in {"localhost", "127.0.0.1"} or os.environ.get("PGDATABASE") != "afilishop_notification_test":
        raise SystemExit("Use only the isolated afilishop_notification_test database on localhost")
    sql("""
        CREATE ROLE anon;
        CREATE ROLE authenticated;
        CREATE ROLE service_role;
        CREATE SCHEMA auth;
        CREATE FUNCTION auth.uid() RETURNS uuid LANGUAGE sql STABLE AS
          $$ SELECT nullif(current_setting('request.jwt.claim.sub', true), '')::uuid $$;
        GRANT USAGE ON SCHEMA auth TO authenticated, anon;
        CREATE TABLE public.profiles (id uuid PRIMARY KEY, display_name text);
        CREATE TABLE public.social_videos (
          id uuid PRIMARY KEY, user_id uuid NOT NULL, likes_count integer DEFAULT 0,
          saves_count integer DEFAULT 0, updated_at timestamptz DEFAULT now()
        );
        CREATE TYPE public.notification_type AS ENUM ('admin', 'video_like', 'video_comment', 'video_reply', 'video_save');
    """)
    notifications = migration("20260506174855")
    sql("CREATE TABLE public.notifications (" + notifications.split("CREATE TABLE public.notifications (")[1].split("CREATE INDEX idx_notifications_user")[0])
    sql("ALTER TABLE public.notifications ADD COLUMN link text, ADD COLUMN group_key text, ADD COLUMN count integer NOT NULL DEFAULT 1;")
    social = migration("20260529000522")
    sql(social.split("-- 3) VIDEO LIKES")[1].split("-- 4) VIDEO COMMENTS")[0])
    sql(social.split("-- 5) COUNTER TRIGGERS")[1].split("CREATE OR REPLACE FUNCTION public.update_video_comments_count")[0])
    sql(migration("20260905011234"))
    sql(migration("20260821155000"))
    sql(migration("20260906231717"))
    sql("CREATE TRIGGER trg_notify_on_video_like AFTER INSERT ON public.video_likes FOR EACH ROW EXECUTE FUNCTION public.notify_on_video_like();")
    sql(f"""
        INSERT INTO public.profiles VALUES ('{ACTOR}', 'Creator A'), ('{OWNER}', 'Creator B');
        INSERT INTO public.social_videos (id, user_id) VALUES ('{OWN}', '{ACTOR}'), ('{OTHER}', '{OWNER}'), ('{SECOND}', '{OWNER}');
    """)
    as_user(f"INSERT INTO public.video_likes (video_id, user_id) VALUES ('{OWN}', '{ACTOR}');")
    as_user(f"INSERT INTO public.video_likes (video_id, user_id) VALUES ('{OTHER}', '{ACTOR}');", error="42703")
    assert sql(f"SELECT likes_count FROM public.social_videos WHERE id = '{OTHER}';") == "0"
    print("REPRODUCED: self-like succeeds; other creator like rolls back with undefined notification column (42703)")

    fix = migration("20260909180000")
    sql(fix)
    for table in ("video_likes", "video_saves"):
        for video in (OTHER, SECOND):
            as_user(f"INSERT INTO public.{table} (video_id, user_id) VALUES ('{video}', '{ACTOR}');")
    assert sql(f"SELECT likes_count, saves_count FROM public.social_videos WHERE id = '{OTHER}';") == "1|1"
    assert sql("SELECT count FROM public.notifications WHERE type = 'video_like';") == "2"
    assert sql("SELECT count FROM public.notifications WHERE type = 'video_save';") == "2"
    print("PASS: likes and saves persist on two other-creator videos; real grouped notifications are inserted and updated")

    as_user(f"INSERT INTO public.video_likes (video_id, user_id) VALUES ('{OTHER}', '{ACTOR}') ON CONFLICT (video_id, user_id) DO NOTHING;")
    assert sql(f"SELECT likes_count FROM public.social_videos WHERE id = '{OTHER}';") == "1"
    as_user(f"DELETE FROM public.video_likes WHERE video_id = '{OTHER}' AND user_id = '{ACTOR}';")
    assert sql(f"SELECT likes_count FROM public.social_videos WHERE id = '{OTHER}';") == "0"
    as_user(f"INSERT INTO public.video_likes (video_id, user_id) VALUES ('{OTHER}', '{ACTOR}');")
    assert sql(f"SELECT likes_count FROM public.social_videos WHERE id = '{OTHER}';") == "1"
    print("PASS: duplicate retry, unlike and relike keep durable membership and counts")

    as_user(f"INSERT INTO public.video_likes (video_id, user_id) VALUES ('{OTHER}', '{NO_PROFILE}');", actor=NO_PROFILE)
    assert sql(f"SELECT likes_count FROM public.social_videos WHERE id = '{OTHER}';") == "2"
    print("PASS: notification foreign-key failure cannot roll back the like")
    for table in ("video_likes", "video_saves"):
        sql(f"SET ROLE anon; INSERT INTO public.{table} (video_id, user_id) VALUES ('{OTHER}', '{OWNER}');", error="42501")
        as_user(f"INSERT INTO public.{table} (video_id, user_id) VALUES ('{OTHER}', '{OWNER}');", error="42501")
        as_user(f"DELETE FROM public.{table} WHERE video_id = '{OTHER}' AND user_id = '{ACTOR}';", actor=OWNER)
        assert sql(f"SELECT count(*) FROM public.{table} WHERE video_id = '{OTHER}' AND user_id = '{ACTOR}';") == "1"
    print("PASS: anonymous writes and impersonation remain blocked; other users cannot remove the actor's interactions")
    sql(fix)
    assert sql(f"SELECT likes_count FROM public.social_videos WHERE id = '{OTHER}';") == "2"
    print("PASS: migration can be reapplied without losing likes or notifications")


if __name__ == "__main__":
    main()
