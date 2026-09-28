import { createFileRoute } from "@tanstack/react-router";
import { authenticatedUser, jsonHeaders, startSellerOAuth } from "@/lib/srv/native-commerce.server";

export const Route = createFileRoute("/api/mercadopago/connect")({ server: { handlers: {
  POST: async ({ request }) => {
    const user = await authenticatedUser(request);
    if (!user) return Response.json({ error: "unauthorized" }, { status: 401, headers: jsonHeaders });
    try { return Response.json({ authorizationUrl: await startSellerOAuth(user.id) }, { headers: jsonHeaders }); }
    catch (error) { console.error("[mp OAuth]", error); return Response.json({ error: "oauth_unavailable" }, { status: 503, headers: jsonHeaders }); }
  },
} } });
