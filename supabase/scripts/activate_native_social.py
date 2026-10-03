"""Apply only the reviewed 1.4.24 contracts to the existing AfiliShop project."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import sys
import urllib.error
import urllib.request

PROJECT_REF = "mdfmqslxlpwjczleyfjn"
ROOT = Path(__file__).resolve().parents[2]
MIGRATIONS = {
    "20261003180000_native_social_interactions_and_moderation.sql": "7669256df9997ca648e270ca1bbed8e6611520ea79238299a00511d821afa29e",
    "20261003181000_profile_frame_xp_and_activity.sql": "d46dc8e62ac2485e30a7e17407afc78fa95d5f8a6255584ca0b70200df169014",
    "20261003182000_active_and_balanced_notifications.sql": "788fab8116dfd1cde4e4ff2f24a3ac2adfcf4e7753ba9a63ed5c8b0d019e3758",
}
REQUIRED_COLUMNS = {
    "profiles": {"id", "status", "is_banned", "last_seen_at", "created_at"},
    "social_videos": {"id", "user_id", "description", "is_active", "created_at"},
    "products": {"id", "created_by", "title", "category_id", "created_at"},
    "ml_products": {"id", "user_id", "availability"},
    "messages": {"id", "conversation_id", "sender_id", "content", "read_at", "delivered_at", "edited_at", "deleted_at"},
    "conversations": {"id", "user_a", "user_b", "unread_a", "unread_b", "status"},
    "video_comments": {"id", "user_id", "video_id", "content", "created_at"},
    "product_comments": {"id", "user_id", "content"},
    "notifications": {"id", "user_id", "title", "body", "type", "link", "product_id", "read_at", "created_at", "is_system_protected"},
    "notification_user_states": {"notification_id", "user_id", "read_at", "dismissed_at"},
    "notification_preferences": {"user_id", "allow_promo", "allow_price_alerts"},
    "user_follows": {"follower_id", "following_id", "created_at"},
    "user_roles": {"user_id", "role"},
    "user_reports": {"id", "reported_user_id", "reason", "status", "created_at"},
    "point_transactions": {"id", "user_id", "delta", "reason", "created_at"},
    "product_views": {"user_id", "product_id", "viewed_at"},
    "favorites": {"user_id", "product_id"},
    "video_likes": {"user_id", "video_id"},
    "video_saves": {"user_id", "video_id"},
    "video_view_events": {"user_id", "video_id"},
    "stores": {"slug", "is_active"},
}


def reviewed_migrations():
    result = []
    for filename, expected_sha in MIGRATIONS.items():
        raw = (ROOT / "supabase" / "migrations" / filename).read_bytes()
        if hashlib.sha256(raw).hexdigest() != expected_sha:
            raise RuntimeError(f"Migration changed after review: {filename}")
        text = raw.decode("utf-8").strip()
        if not text.startswith("BEGIN;") or not text.endswith("COMMIT;"):
            raise RuntimeError(f"Unexpected transaction format: {filename}")
        body = text[len("BEGIN;"):-len("COMMIT;")].strip()
        version, name = filename[:-4].split("_", 1)
        result.append((version, name, body))
    return result


def deployment_sql():
    parts = ["""BEGIN;
SET LOCAL lock_timeout = '10s';
SET LOCAL statement_timeout = '120s';
SELECT pg_advisory_xact_lock(hashtextextended('afilishop:native-social:1.4.24', 0));
CREATE SCHEMA IF NOT EXISTS supabase_migrations;
CREATE TABLE IF NOT EXISTS supabase_migrations.schema_migrations (
  version text PRIMARY KEY, statements text[], name text
);
ALTER TABLE supabase_migrations.schema_migrations ADD COLUMN IF NOT EXISTS statements text[];
ALTER TABLE supabase_migrations.schema_migrations ADD COLUMN IF NOT EXISTS name text;
"""]
    for index, (version, name, body) in enumerate(reviewed_migrations()):
        delimiter = f"$native_social_source_{index}$"
        if delimiter in body:
            raise RuntimeError("SQL delimiter collision")
        literal = delimiter + body + delimiter
        parts.append(f"""DO $native_social_apply$
BEGIN
  IF EXISTS (SELECT 1 FROM supabase_migrations.schema_migrations WHERE version = '{version}') THEN
    IF NOT EXISTS (
      SELECT 1 FROM supabase_migrations.schema_migrations
      WHERE version = '{version}' AND statements = ARRAY[{literal}]
    ) THEN RAISE EXCEPTION 'Existing migration {version} differs from reviewed source'; END IF;
  ELSE
    EXECUTE {literal};
    INSERT INTO supabase_migrations.schema_migrations(version, name, statements)
      VALUES ('{version}', '{name}', ARRAY[{literal}]);
  END IF;
END;
$native_social_apply$;
""")
    parts.append("COMMIT;\n")
    return "\n".join(parts)


def query(token, statement, read_only=True):
    request = urllib.request.Request(
        f"https://api.supabase.com/v1/projects/{PROJECT_REF}/database/query",
        data=json.dumps({"query": statement, "read_only": read_only}).encode(),
        headers={"Authorization": f"Bearer {token}", "Content-Type": "application/json"},
        method="POST",
    )
    try:
        with urllib.request.urlopen(request, timeout=180) as response:
            payload = response.read()
    except urllib.error.HTTPError as error:
        message = error.read().decode("utf-8", "replace").replace(token, "[redacted]")
        raise RuntimeError(f"Supabase API HTTP {error.code}: {message[:800]}") from None
    except (urllib.error.URLError, TimeoutError) as error:
        # The atomic, tracked transaction can be safely checked on the next run.
        raise RuntimeError("Supabase API connection failed; verify migration history before retrying") from error
    parsed = json.loads(payload) if payload else []
    if not read_only:
        if isinstance(parsed, dict) and parsed.get("error"):
            raise RuntimeError("Supabase reported a SQL error while applying the reviewed transaction")
        # Write queries can return null or multiple command results. The
        # read-only migration history check below confirms the actual outcome.
        return []
    if isinstance(parsed, list):
        return parsed
    if isinstance(parsed, dict) and isinstance(parsed.get("result"), list):
        return parsed["result"]
    raise RuntimeError("Unexpected response from Supabase SQL API")


def activate():
    token = os.environ.get("SUPABASE_ACCESS_TOKEN", "").strip()
    if not token:
        raise RuntimeError("Configure SUPABASE_ACCESS_TOKEN in GitHub Actions Secrets with access to the existing AfiliShop project")
    migrations = reviewed_migrations()
    columns = query(token, """SELECT table_name, column_name FROM information_schema.columns
      WHERE table_schema = 'public'""")
    actual = {}
    for row in columns:
        actual.setdefault(row["table_name"], set()).add(row["column_name"])
    missing = [f"{table}.{column}" for table, required in REQUIRED_COLUMNS.items()
               for column in sorted(required - actual.get(table, set()))]
    if missing:
        raise RuntimeError("Connected database lacks required baseline columns: " + ", ".join(missing))
    guards = query(token, """SELECT
      to_regprocedure('public.has_role(uuid,public.app_role)') IS NOT NULL AS roles_ready,
      to_regprocedure('auth.uid()') IS NOT NULL AS auth_ready,
      to_regprocedure('public.is_blocked_between(uuid,uuid)') IS NOT NULL AS blocks_ready,
      EXISTS (SELECT 1 FROM pg_catalog.pg_trigger WHERE NOT tgisinternal
        AND tgrelid = 'public.messages'::regclass
        AND tgfoid = to_regprocedure('public.enforce_message_receipt_only_updates()')) AS receipts_ready""")
    if len(guards) != 1 or not all(guards[0].values()):
        raise RuntimeError("Existing authentication, roles or private-message guards are missing")
    print("PASS: administrative access and connected schema compatible; applying three reviewed migrations atomically")
    query(token, deployment_sql(), read_only=False)
    versions = ",".join("'" + version + "'" for version, _, _ in migrations)
    history = query(token, f"SELECT version, md5(statements[1]) AS digest FROM supabase_migrations.schema_migrations WHERE version IN ({versions})")
    actual_digests = {row["version"]: row["digest"] for row in history}
    for version, _, body in migrations:
        if actual_digests.get(version) != hashlib.md5(body.encode()).hexdigest():
            raise RuntimeError(f"Migration {version} not confirmed in connected database")
    smoke = query(token, """SELECT
      (SELECT count(*) FROM profile_frames_private.catalog) AS frame_count,
      (SELECT count(*) FROM public.profile_frames_get(ARRAY[]::uuid[])) AS frame_contract,
      (SELECT count(*) FROM public.social_users_get('00000000-0000-0000-0000-000000000000',true,'',0)) AS users_contract,
      (SELECT count(*) FROM public.active_notifications_get()) AS notifications_contract,
      public.notification_route_is_valid('/home', NULL) AS valid_route""")
    if len(smoke) != 1 or smoke[0]["frame_count"] != 20 or not smoke[0]["valid_route"]:
        raise RuntimeError("Connected database smoke check failed")
    print("PASS: all three migrations confirmed; frame, follower and active-notification contracts respond")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--emit-sql", action="store_true", help="Generate the atomic reviewed bundle without credentials or network")
    args = parser.parse_args()
    try:
        if args.emit_sql:
            sys.stdout.write(deployment_sql())
        else:
            activate()
    except RuntimeError as error:
        print(str(error), file=sys.stderr)
        sys.exit(1)
