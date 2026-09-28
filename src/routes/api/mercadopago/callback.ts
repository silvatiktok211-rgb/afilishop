import { createFileRoute } from "@tanstack/react-router";
import { finishSellerOAuth, required } from "@/lib/srv/native-commerce.server";

export const Route = createFileRoute("/api/mercadopago/callback")({ server: { handlers: {
  GET: async ({ request }) => {
    const url = new URL(request.url);
    try {
      await finishSellerOAuth(url.searchParams.get("code") || "", url.searchParams.get("state") || "");
      return Response.redirect(new URL("/conta?mp=connected", required("APP_BASE_URL")), 303);
    } catch (error) {
      console.error("[mp OAuth callback]", error);
      return Response.redirect(new URL("/conta?mp=error", required("APP_BASE_URL")), 303);
    }
  },
} } });
