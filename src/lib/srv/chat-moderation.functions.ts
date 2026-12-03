import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";
import { withSupabaseAuth } from "@/integrations/supabase/auth-client-middleware";

const SendInput = z.object({
  conversationId: z.string().uuid(),
  content: z.string().trim().min(1).max(4000),
  replyToId: z.string().uuid().nullable().default(null),
});

/** Classifies before INSERT, so harmful text never reaches the recipient. */
export const sendModeratedChatMessage = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((d: unknown) => SendInput.parse(d))
  .handler(async ({ data, context }) => {
    const { supabaseAdmin } = await import("@/integrations/supabase/client.server");
    const { sendModeratedMessage } = await import("./ai-moderation.server");
    return sendModeratedMessage({
      userDb: context.supabase,
      db: supabaseAdmin,
      userId: context.userId,
      conversationId: data.conversationId,
      content: data.content,
      replyToId: data.replyToId,
    });
  });
