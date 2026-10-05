"""Isolated first-visit race test. Never run against the shared application database."""
import concurrent.futures
import os
import subprocess

assert os.environ.get("PGDATABASE") == "native_social_test", "Requires the isolated PostgreSQL fixture"
owner = "48883d13-bb16-4682-a38c-59f3fb75642e"
viewer = "90000000-0000-0000-0000-000000000091"
def sql(value):
    return subprocess.check_output(["psql", "-X", "-v", "ON_ERROR_STOP=1", "-Atc", value], text=True).strip()

try:
    sql(f"""
    INSERT INTO public.profiles(id,display_name) VALUES ('{owner}','Castiel race'),('{viewer}','Cover race viewer');
    INSERT INTO public.user_roles(user_id,role) VALUES ('{owner}','admin');
    INSERT INTO public.profile_covers(user_id,object_path,duration_ms,audio_enabled)
      VALUES ('{owner}','{owner}/90000000-0000-0000-0000-000000000092.mp4',5735,true);
    """)
    query = f"""
      SET ROLE authenticated;
      SELECT set_config('request.jwt.claim.sub','{viewer}',false);
      SELECT public.claim_profile_cover_audio('{owner}');
    """
    with concurrent.futures.ThreadPoolExecutor(max_workers=8) as pool:
        results = list(pool.map(lambda _: sql(query).splitlines()[-1], range(8)))
    assert results.count("t") == 1 and results.count("f") == 7, results
    assert sql(f"SELECT count(*) FROM public.profile_cover_audio_visits WHERE viewer_id='{viewer}'") == "1"
    print("PASS: eight concurrent visits granted audio exactly once")
finally:
    sql(f"DELETE FROM public.user_roles WHERE user_id='{owner}'; DELETE FROM public.profiles WHERE id IN ('{owner}','{viewer}'); DELETE FROM public.profile_cover_object_cleanup WHERE user_id IN ('{owner}','{viewer}');")
