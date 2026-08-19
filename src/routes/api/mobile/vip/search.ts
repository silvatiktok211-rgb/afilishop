import { createFileRoute } from "@tanstack/react-router";

export const Route = createFileRoute("/api/mobile/vip/search")({
  server: {
    handlers: {
      POST: async ({ request }) => {
        const authorization = request.headers.get("authorization") || "";
        if (!authorization.startsWith("Bearer ")) {
          return Response.json({ ok: false, error: "unauthorized" }, { status: 401 });
        }

        let payload: { query?: string; expand?: boolean };
        try {
          payload = (await request.json()) as typeof payload;
        } catch {
          return Response.json({ ok: false, error: "bad_json" }, { status: 400 });
        }

        const query = String(payload.query || "").trim().slice(0, 250);
        if (query.length < 2) {
          return Response.json(
            { ok: false, error: "invalid_query", message: "Informe pelo menos 2 caracteres." },
            { status: 400 },
          );
        }

        try {
          const { assistantSearch } = await import("@/lib/srv/assistant-search-price.functions");
          const result = await assistantSearch({
            data: { query, expand: Boolean(payload.expand) },
          });
          return Response.json(result);
        } catch (error) {
          const message = error instanceof Error ? error.message : "vip_search_failed";
          const unauthorized = /unauthorized/i.test(message);
          return Response.json(
            { ok: false, error: unauthorized ? "unauthorized" : "vip_search_failed", message },
            { status: unauthorized ? 401 : 500 },
          );
        }
      },
    },
  },
});
