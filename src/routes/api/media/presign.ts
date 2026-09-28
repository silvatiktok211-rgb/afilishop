import { createFileRoute } from "@tanstack/react-router";
import { z } from "zod";
import { authenticatedUser, jsonHeaders } from "@/lib/srv/native-commerce.server";
import { signDownload, signUpload } from "@/lib/srv/r2.server";

const input = z.discriminatedUnion("operation", [
  z.object({ operation: z.literal("upload"), contentType: z.enum(["image/png", "image/jpeg", "image/webp", "image/gif", "video/mp4"]) }),
  z.object({ operation: z.literal("download"), key: z.string().max(200) }),
]);

export const Route = createFileRoute("/api/media/presign")({ server: { handlers: {
  POST: async ({ request }) => {
    const user = await authenticatedUser(request);
    if (!user) return Response.json({ error: "unauthorized" }, { status: 401, headers: jsonHeaders });
    const parsed = input.safeParse(await request.json().catch(() => null));
    if (!parsed.success) return Response.json({ error: "invalid_request" }, { status: 400, headers: jsonHeaders });
    try {
      return Response.json(parsed.data.operation === "upload"
        ? await signUpload(user.id, parsed.data.contentType)
        : await signDownload(user.id, parsed.data.key), { headers: jsonHeaders });
    } catch (error) {
      console.error("[media presign]", error);
      return Response.json({ error: "media_unavailable" }, { status: 503, headers: jsonHeaders });
    }
  },
} } });
