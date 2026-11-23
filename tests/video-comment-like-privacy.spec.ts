import test from 'node:test';
import assert from 'node:assert/strict';
import {readFile} from 'node:fs/promises';
import {PGlite} from '@electric-sql/pglite';

test('comment-like records are private while existing age restrictions remain effective', async (t) => {
  const db = new PGlite();
  const a = '00000000-0000-4000-8000-000000000001';
  const b = '00000000-0000-4000-8000-000000000002';
  try {
    await db.exec(`
      CREATE ROLE anon; CREATE ROLE authenticated; CREATE ROLE service_role BYPASSRLS;
      CREATE SCHEMA auth;
      CREATE FUNCTION auth.uid() RETURNS uuid LANGUAGE sql STABLE AS $$
        SELECT nullif(current_setting('request.jwt.claim.sub',true),'')::uuid
      $$;
      GRANT USAGE ON SCHEMA auth TO anon,authenticated;
      GRANT EXECUTE ON FUNCTION auth.uid() TO anon,authenticated;
      CREATE TABLE public.video_comment_likes (comment_id uuid, user_id uuid, created_at timestamptz DEFAULT now());
      GRANT SELECT ON public.video_comment_likes TO anon,authenticated,service_role;
      ALTER TABLE public.video_comment_likes ENABLE ROW LEVEL SECURITY;
      CREATE POLICY public_comment_likes ON public.video_comment_likes FOR SELECT TO public USING(true);
      CREATE POLICY progressive_age_read ON public.video_comment_likes AS RESTRICTIVE FOR SELECT TO authenticated
        USING(current_setting('test.age_read_allowed',true) = 'true');
      INSERT INTO public.video_comment_likes (comment_id,user_id) VALUES
        ('00000000-0000-4000-8000-000000000003','${a}'),
        ('00000000-0000-4000-8000-000000000003','${b}');
    `);
    await db.exec(await readFile(new URL('../drizzle/migrations/0006_restrict_video_comment_like_reads_to_owner.sql', import.meta.url), 'utf8'));
    const readAs = async (role: 'anon' | 'authenticated' | 'service_role', userId: string, permitted = true) => {
      await db.exec('RESET ROLE');
      await db.query("SELECT set_config('request.jwt.claim.sub',$1,false),set_config('test.age_read_allowed',$2,false)", [userId, String(permitted)]);
      await db.exec(`SET ROLE ${role}`);
      return (await db.query<{user_id: string}>('SELECT user_id FROM public.video_comment_likes ORDER BY user_id')).rows;
    };
    await t.test('signed-out visitors cannot list individual likes', async () => {
      assert.deepEqual(await readAs('anon', ''), []);
    });
    await t.test('first account reads only its own like', async () => {
      assert.deepEqual(await readAs('authenticated', a), [{user_id: a}]);
    });
    await t.test('second account reads only its own like', async () => {
      assert.deepEqual(await readAs('authenticated', b), [{user_id: b}]);
    });
    await t.test('existing age denial still hides the owners like', async () => {
      assert.deepEqual(await readAs('authenticated', a, false), []);
    });
    await t.test('privileged aggregate functions retain access to both preserved records', async () => {
      assert.deepEqual(await readAs('service_role', ''), [{user_id: a}, {user_id: b}]);
    });
  } finally {
    await db.close();
  }
});