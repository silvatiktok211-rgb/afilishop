import { createFileRoute } from "@tanstack/react-router";
import { handleGiftPublisherRequest } from "@/lib/srv/gift-publisher.server";

export const Route = createFileRoute("/api/public/gifts/v1/$")({
  server: {
    handlers: {
      GET: async ({ request }) => dispatch(request),
      POST: async ({ request }) => dispatch(request),
      PATCH: async ({ request }) => dispatch(request),
    },
  },
});

async function dispatch(request: Request) {
  const { supabaseAdmin } = await import("@/integrations/supabase/client.server");
  const { createGiftPublisherStore } = await import("@/lib/srv/gift-publisher-store.server");
  return handleGiftPublisherRequest(
    request,
    process.env,
    createGiftPublisherStore(supabaseAdmin),
    fetch,
  );
}
