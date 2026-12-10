import { createFileRoute } from "@tanstack/react-router";

export const Route = createFileRoute("/api/public/secondary-review")({
  server: { handlers: { POST: async ({ request }) => {
    const { handleSecondaryReview, createGatewayFetch } = await import("@/lib/srv/secondary-review-gateway.server");
    const { createClient } = await import("@supabase/supabase-js");
    return handleSecondaryReview(request, process.env, (url,key) =>
      createClient(url,key,{
        auth:{persistSession:false,autoRefreshToken:false,detectSessionInUrl:false},
        db:{retry:false},
        global:{fetch:createGatewayFetch(url,key)},
      }) as unknown as import("@/lib/srv/secondary-review-gateway.server").GatewayDbClient, true
    );
  } } },
});
