"""Read-only column checks against the already configured public backend. No rows requested."""
import json
from pathlib import Path
from urllib.error import HTTPError
from urllib.parse import urlencode
from urllib.request import Request, urlopen

root = Path(__file__).resolve().parents[2]
values = {}
for line in (root / ".env").read_text().splitlines():
    if "=" in line and not line.lstrip().startswith("#"):
        key, value = line.split("=", 1)
        values[key.strip()] = value.strip().strip("\"'")
url = values.get("SUPABASE_URL") or values.get("VITE_SUPABASE_URL")
key = next((values.get(k) for k in ("SUPABASE_ANON_KEY", "SUPABASE_PUBLISHABLE_KEY", "VITE_SUPABASE_PUBLISHABLE_KEY") if values.get(k)), None)
if url != "https://mdfmqslxlpwjczleyfjn.supabase.co" or not key:
    raise SystemExit("Expected existing AfiliShop public configuration")
for table, column in [("notifications", "read_at"), ("notifications", "is_read"), ("notifications", "read"), ("social_videos", "id,likes_count,saves_count")]:
    request = Request(url + "/rest/v1/" + table + "?" + urlencode({"select": column, "limit": "0"}), headers={"apikey": key, "Authorization": "Bearer " + key})
    try:
        with urlopen(request, timeout=15) as response:
            status, body = response.status, response.read()
    except HTTPError as error:
        status, body = error.code, error.read()
    payload = json.loads(body)
    code = payload.get("code") if isinstance(payload, dict) else None
    print("SCHEMA_CHECK", table, column, "HTTP", status, "code", code)
