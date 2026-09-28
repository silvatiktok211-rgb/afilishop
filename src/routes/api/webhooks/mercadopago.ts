import { createFileRoute } from "@tanstack/react-router";
import { reconcilePayment, verifyWebhook } from "@/lib/srv/native-commerce.server";

export const Route = createFileRoute("/api/webhooks/mercadopago")({ server: { handlers: {
  POST: async ({ request }) => {
    const url = new URL(request.url);
    const dataId = url.searchParams.get("data.id") || "";
    if (!/^\d{1,30}$/.test(dataId) || !verifyWebhook(request, dataId))
      return new Response("unauthorized", { status: 401 });
    const event = await request.json().catch(() => null) as { type?: string; data?: { id?: string } } | null;
    if (event?.type !== "payment" || String(event.data?.id) !== dataId)
      return Response.json({ ok: true, ignored: true });
    try { await reconcilePayment(dataId); return Response.json({ ok: true }); }
    catch (error) { console.error("[mp webhook]", error); return Response.json({ ok: false }, { status: 503 }); }
  },
} } });
