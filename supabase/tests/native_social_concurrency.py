"""Exercise cross-device races against the isolated native_social fixture only."""
from concurrent.futures import ThreadPoolExecutor
from threading import Barrier
import subprocess


def sql(statement: str) -> str:
    return subprocess.run(
        ["psql", "-X", "-qAt", "-v", "ON_ERROR_STOP=1", "-c", statement],
        check=True, capture_output=True, text=True, timeout=30,
    ).stdout.strip()


assert sql("SELECT current_database()") == "native_social_test", "Isolated test database required"
sql("""
INSERT INTO public.social_videos(id,user_id) VALUES
 ('10000000-0000-0000-0000-000000000002','00000000-0000-0000-0000-000000000003');
INSERT INTO public.video_comments(id,video_id,user_id,content) VALUES
 ('20000000-0000-0000-0000-000000000002','10000000-0000-0000-0000-000000000002',
  '00000000-0000-0000-0000-000000000003','Concurrent reactions');
INSERT INTO public.product_views(user_id,product_id) VALUES
 ('00000000-0000-0000-0000-000000000004','50000000-0000-0000-0000-000000000001');
""")


def race(operation):
    barrier = Barrier(8)

    def invoke(index):
        barrier.wait(timeout=10)
        return operation(index)

    with ThreadPoolExecutor(max_workers=8) as pool:
        return list(pool.map(invoke, range(8)))


def react(index):
    viewer = "00000000-0000-0000-0000-00000000000" + str(1 + index % 2)
    return sql(f"""
SET ROLE authenticated;
SELECT set_config('request.jwt.claim.sub','{viewer}',false);
SELECT * FROM public.set_social_like('video','20000000-0000-0000-0000-000000000002',true);
""")


race(react)
assert sql("SELECT likes_count FROM public.video_comments WHERE id = '20000000-0000-0000-0000-000000000002'") == "2"
assert sql("SELECT count(*) FROM public.video_comment_likes WHERE comment_id = '20000000-0000-0000-0000-000000000002'") == "2"


def recommend(_index):
    return sql("""
SET ROLE authenticated;
SELECT set_config('request.jwt.claim.sub','00000000-0000-0000-0000-000000000004',false);
SELECT public.refresh_smart_notifications();
""").splitlines()[-1]


results = race(recommend)
assert results.count("t") == 1, results
assert sql("SELECT count(*) FROM notifications_private.recommendations WHERE user_id = '00000000-0000-0000-0000-000000000004'") == "1"
print("PASS: eight concurrent sessions preserve exact like totals and generate only one recommendation")
