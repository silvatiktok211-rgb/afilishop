import { createFileRoute } from "@tanstack/react-router";

export const Route = createFileRoute("/api/public/secondary-review")({
  server: { handlers: { POST: async ({ request }) => {
    const { handleSecondaryReview } = await import("@/lib/srv/secondary-review-gateway.server");
    return handleSecondaryReview(request);
  } } },
});
