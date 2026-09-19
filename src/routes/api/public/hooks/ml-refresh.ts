import { createFileRoute } from '@tanstack/react-router'
import { timingSafeEqual } from "crypto";
import { refreshAccessTokenInternal } from "@/lib/srv/ml-oauth.functions";

function secretsMatch(provided: string | null | undefined, expected: string | undefined) {
  if (!provided || !expected) return false;
  const providedBytes = Buffer.from(provided);
  const expectedBytes = Buffer.from(expected);
  return providedBytes.length === expectedBytes.length
    && timingSafeEqual(providedBytes, expectedBytes);
}

// Endpoint de cron protegido por segredo compartilhado. A renovação em si é
// centralizada no cliente OAuth para evitar competição pelo refresh token.
export const Route = createFileRoute("/api/public/hooks/ml-refresh")({
  server: {
    handlers: {
      POST: async ({ request }) => {
        const expected = process.env.CRON_SECRET;
        const provided = request.headers.get("authorization")?.replace(/^Bearer\s+/i, "")
          ?? request.headers.get("x-cron-secret");
        if (!secretsMatch(provided, expected)) {
          return new Response("Unauthorized", { status: 401 });
        }

        try {
          const result = await refreshAccessTokenInternal();
          if (!result.ok) {
            return Response.json({ ok: false, error: "refresh_failed" }, { status: 200 });
          }
          return Response.json({ ok: true });
        } catch {
          return Response.json({ ok: false, error: "internal" }, { status: 500 });
        }
      },
    },
  },
});
