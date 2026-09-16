import { createFileRoute } from "@tanstack/react-router";
import { timingSafeEqual } from "crypto";

type ExpiredStory = {
  id: string;
  media_path: string;
};

type PurgeFailure = {
  id?: string;
  media_path?: string;
  stage: "list" | "storage" | "database";
  error: string;
};

const BATCH_SIZE = 200;
const MAX_BATCHES = 5;
const CONCURRENCY = 10;

function secretsMatch(provided: string | null, expected: string | undefined) {
  if (!provided || !expected) return false;

  const providedBytes = Buffer.from(provided);
  const expectedBytes = Buffer.from(expected);
  return providedBytes.length === expectedBytes.length
    && timingSafeEqual(providedBytes, expectedBytes);
}

export const Route = createFileRoute("/api/public/hooks/purge-chat-stories")({
  server: {
    handlers: {
      POST: async ({ request }) => {
        if (!secretsMatch(request.headers.get("x-cron-secret"), process.env["STORY_CRON_SECRET"])) {
          return Response.json(
            { ok: false, removed: 0, failed: 0, failures: [] },
            { status: 401 },
          );
        }

        const { supabaseAdmin } = await import("@/integrations/supabase/client.server");
        const failures: PurgeFailure[] = [];
        const attempted = new Set<string>();
        let removed = 0;

        for (let batch = 0; batch < MAX_BATCHES; batch += 1) {
          const { data, error } = await supabaseAdmin.rpc("expired_chat_story_paths", {
            _limit: BATCH_SIZE,
          });

          if (error) {
            failures.push({ stage: "list", error: error.message });
            break;
          }

          const stories = ((data ?? []) as ExpiredStory[]).filter(
            (story) => !attempted.has(story.id),
          );
          if (stories.length === 0) break;

          for (const story of stories) attempted.add(story.id);

          for (let start = 0; start < stories.length; start += CONCURRENCY) {
            const group = stories.slice(start, start + CONCURRENCY);
            const results = await Promise.all(
              group.map(async (story) => {
                const { error: storageError } = await supabaseAdmin.storage
                  .from("chat-stories")
                  .remove([story.media_path]);

                if (storageError) {
                  return {
                    failure: {
                      id: story.id,
                      media_path: story.media_path,
                      stage: "storage" as const,
                      error: storageError.message,
                    },
                  };
                }

                const { error: deleteError } = await supabaseAdmin
                  .from("chat_stories")
                  .delete()
                  .eq("id", story.id);

                if (deleteError) {
                  return {
                    failure: {
                      id: story.id,
                      media_path: story.media_path,
                      stage: "database" as const,
                      error: deleteError.message,
                    },
                  };
                }

                return { removed: true };
              }),
            );

            for (const result of results) {
              if (result.removed) removed += 1;
              if (result.failure) failures.push(result.failure);
            }
          }

          if ((data ?? []).length < BATCH_SIZE) break;
        }

        return Response.json({
          ok: failures.length === 0,
          removed,
          failed: failures.length,
          failures,
        });
      },
    },
  },
});