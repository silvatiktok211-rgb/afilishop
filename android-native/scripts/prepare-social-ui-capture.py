"""Read public profiles for Android capture; relationships are UI-test fixtures only."""
import json
from pathlib import Path
import urllib.request

settings = {}
for line in Path(".env").read_text().splitlines():
    if "=" in line and not line.lstrip().startswith("#"):
        name, value = line.split("=", 1)
        settings[name.strip()] = value.strip().strip('"').strip("'")
base = settings.get("VITE_SUPABASE_URL", "").rstrip("/")
assert base == "https://mdfmqslxlpwjczleyfjn.supabase.co"
key = next(settings[name] for name in (
    "VITE_SUPABASE_PUBLISHABLE_KEY", "VITE_SUPABASE_ANON_KEY", "SUPABASE_ANON_KEY"
) if settings.get(name))

def request(path, body=None):
    data = None if body is None else json.dumps(body).encode()
    req = urllib.request.Request(base + "/rest/v1/" + path, data=data,
        headers={"apikey": key, "Content-Type": "application/json"})
    with urllib.request.urlopen(req, timeout=20) as response:
        assert response.status == 200
        return json.load(response)

profiles = request("profiles_public?select=id,display_name,avatar_url,bio,verification_type&limit=30&order=display_name.asc.nullslast")
named = [row for row in profiles if row.get("display_name")]
assert len(named) >= 3, "No public profiles available for the Android capture"
owner = named[-1]
users = sorted(named[:-1], key=lambda row: not bool(row.get("avatar_url")))[:14]
# These values exist only in androidTest assets. They never enter the production APK
# and do not claim to describe private relationships in the public database.
for index, user in enumerate(users):
    user["following"] = index % 2 == 0
    user["mutual"] = user["following"] and index % 3 == 0
following = [row for row in users if row["following"]]
# Probe the unchanged RPC using only the permitted anonymous role. An empty result
# is expected when public access does not include the relationship graph.
for followers in (True, False):
    for query, offset in (("", 0), (users[0]["display_name"][:5], 0), ("", 30)):
        result = request("rpc/social_users_get", {
            "_user_id": owner["id"], "_followers": followers, "_query": query, "_offset": offset,
        })
        assert isinstance(result, list)
target = Path("android-native/source/app/src/androidTest/assets/public_social_snapshot.json")
target.parent.mkdir(parents=True, exist_ok=True)
target.write_text(json.dumps({
    "ownerId": owner["id"], "followers": users, "following": following,
    "relationshipStatesAreTestFixtures": True,
    "source": "Existing public profiles; relationships are UI-test fixtures, no database writes",
}, ensure_ascii=False), encoding="utf-8")
print("PASS: existing public profiles and read-only RPC probes; no writes or permission changes")
print("CAPTURE_PUBLIC_PROFILES", len(users), "RELATIONSHIPS_ARE_TEST_FIXTURES")
