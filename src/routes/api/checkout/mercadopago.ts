import { createFileRoute } from "@tanstack/react-router";
import { z } from "zod";
import { authenticatedUser, createCheckout, jsonHeaders } from "@/lib/srv/native-commerce.server";

export const Route = createFileRoute("/api/checkout/mercadopago")({ server: { handlers: {
  POST: async ({ request }) => {
    const user = await authenticatedUser(request);
    if (!user) return Response.json({ error: "unauthorized" }, { status: 401, headers: jsonHeaders });
    const body = await request.json().catch(() => null);
    const result = z.object({ planId: z.string().uuid() }).safeParse(body);
    if (!result.success) return Response.json({ error: "invalid_plan" }, { status: 400, headers: jsonHeaders });
    try { return Response.json(await createCheckout(user.id, result.data.planId), { headers: jsonHeaders }); }
    catch (error) { console.error("[checkout]", error); return Response.json({ error: "checkout_unavailable" }, { status: 503, headers: jsonHeaders }); }
  },
} } });
