"""Exercise the production counter migrations in an isolated PostgreSQL database."""

from concurrent.futures import ThreadPoolExecutor
import os
from pathlib import Path
import subprocess
import uuid

ROOT = Path(__file__).resolve().parents[2]
TABLES = {
    "video_likes": "likes_count",
    "video_comments": "comments_count",
    "video_saves": "saves_count",
    "video_shares": "shares_count",
    "video_view_events": "views_count",
}
VIDEO = str(uuid.UUID(int=1))


def sql(statement):
    completed = subprocess.run(
        ["psql", "-X", "-A", "-t", "-q", "-v", "ON_ERROR_STOP=1"],
        input="SET statement_timeout = '15s';\n" + statement,
        text=True,
        capture_output=True,
        timeout=30,
    )
    if completed.returncode:
        raise AssertionError(completed.stderr)
    return completed.stdout.strip()


def verify_count(table, expected):
    column = TABLES[table]
    actual = sql(
        f"select {column}, (select count(*) from public.{table} "
        f"where video_id = '{VIDEO}') from public.social_videos where id = '{VIDEO}';"
    )
    assert actual == f"{expected}|{expected}", (table, actual, expected)


def main():
    # This script creates fixtures, so it deliberately refuses a production target.
    if os.environ.get("PGHOST") not in {"localhost", "127.0.0.1"}:
        raise SystemExit("Use the local PostgreSQL test service")
    if os.environ.get("PGDATABASE") != "afilishop_engagement_test":
        raise SystemExit("PGDATABASE must be afilishop_engagement_test")

    sql("""
        create role anon;
        create role authenticated;
        create table public.social_videos (
            id uuid primary key,
            likes_count integer default 999,
            comments_count integer default 999,
            saves_count integer default 999,
            shares_count integer default 999,
            views_count integer default 999,
            updated_at timestamptz default now()
        );
    """)
    for table in TABLES:
        sql(f"""
            create table public.{table} (
                video_id uuid references public.social_videos(id) on delete cascade,
                user_id uuid not null,
                primary key (video_id, user_id)
            );
        """)
    sql(f"insert into public.social_videos (id) values ('{VIDEO}');")

    # Use the actual first migration's counter function and trigger definitions.
    # Notifications/auth/RLS are outside this deliberately narrow database fixture.
    previous = (ROOT / "supabase/migrations/20260909123000_stabilize_video_engagement.sql").read_text()
    sql(previous.split("-- A notification must never roll back")[0] + "\ncommit;")
    migration = (ROOT / "supabase/migrations/20260909160000_serialize_video_engagement_counts.sql").read_text()
    sql(migration)
    for table in TABLES:
        verify_count(table, 0)
    print("PASS: migration repairs stale counters")

    for table in TABLES:
        def insert(index):
            actor = uuid.UUID(int=100 + index)
            sql(f"""
                begin;
                insert into public.{table} (video_id, user_id) values ('{VIDEO}', '{actor}');
                select pg_sleep(0.15);
                commit;
            """)

        with ThreadPoolExecutor(max_workers=8) as pool:
            list(pool.map(insert, range(8)))
        verify_count(table, 8)

        sql(f"begin; insert into public.{table} values ('{VIDEO}', '{uuid.UUID(int=999)}'); rollback;")
        verify_count(table, 8)

        def delete(index):
            actor = uuid.UUID(int=100 + index)
            sql(f"""
                begin;
                delete from public.{table} where video_id = '{VIDEO}' and user_id = '{actor}';
                select pg_sleep(0.15);
                commit;
            """)

        with ThreadPoolExecutor(max_workers=8) as pool:
            list(pool.map(delete, range(8)))
        verify_count(table, 0)
        print(f"PASS: {table} concurrent inserts/deletes and rollback")

    sql(migration)
    for table in TABLES:
        verify_count(table, 0)
        sql(f"insert into public.{table} values ('{VIDEO}', '{uuid.UUID(int=100)}');")
    sql(f"delete from public.social_videos where id = '{VIDEO}';")
    for table in TABLES:
        assert sql(f"select count(*) from public.{table};") == "0"
    print("PASS: migration rerun and cascading video deletion")


if __name__ == "__main__":
    main()
