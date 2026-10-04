"""Read public social/profile APIs for native UI capture; never writes backend data."""
import json
from pathlib import Path
import urllib.request
import urllib.parse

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

def page(owner, followers, query="", offset=0):
    return request("rpc/social_users_get", {
        "_user_id": owner, "_followers": followers, "_query": query, "_offset": offset,
    })

profiles = request("profiles_public?select=id,display_name&limit=30&order=display_name.asc.nullslast")
best = None
for profile in profiles:
    users = page(profile["id"], True)
    if users and (best is None or len(users) > len(best[1])):
        best = (profile, users)
    if len(users) >= 8:
        break
assert best is not None, "No public follower list available for a real-data screenshot"
owner, followers = best
following = []
for offset in range(0, 300, 30):
    batch = page(owner["id"], False, offset=offset)
    following.extend(batch)
    if len(batch) < 30:
        break
else:
    raise AssertionError("The public following list exceeded the capture limit")
followed = {user["id"] for user in following}
follower_ids = {user["id"] for user in followers}
for user in followers + following:
    # Render the owner's publicly visible graph, rather than an invented relationship.
    user["following"] = user["id"] in followed
    user["mutual"] = user["id"] in followed and user["id"] in follower_ids
named = next(user for user in followers if user.get("display_name"))
query = named["display_name"][:5]
filtered = page(owner["id"], True, query=query)
assert filtered and all(query.lower() in user.get("display_name", "").lower() for user in filtered)
if len(followers) == 30:
    page(owner["id"], True, offset=30)
target = Path("android-native/source/app/src/androidTest/assets/public_social_snapshot.json")
target.parent.mkdir(parents=True, exist_ok=True)
target.write_text(json.dumps({"ownerId": owner["id"], "followers": followers, "following": following},
    ensure_ascii=False), encoding="utf-8")
print("PASS: public existing-backend users, both tabs, search and pagination; no writes")
print("CAPTURE_PUBLIC_USERS", len(followers), len(following))
