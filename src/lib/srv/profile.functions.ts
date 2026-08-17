import { createServerFn } from "@tanstack/react-start";
import { z } from "zod";
import { withSupabaseAuth } from "@/integrations/supabase/auth-client-middleware";

function isValidAvatarUrl(value: string) {
  if (!value) return true;
  try {
    const url = new URL(value);
    return url.protocol === "https:" || url.protocol === "http:";
  } catch {
    return false;
  }
}

const profileInput = z
  .object({
    display_name: z.string().trim().min(2).max(50).optional(),
    avatar_url: z
      .string()
      .trim()
      .max(2048)
      .refine(isValidAvatarUrl, "URL da foto inválida")
      .optional(),
    bio: z.string().trim().max(160).optional(),
  })
  .refine(
    (value) => Object.values(value).some((field) => field !== undefined),
    {
      message: "Nenhuma alteração enviada",
    },
  );

export const updateProfile = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .inputValidator((data: unknown) => profileInput.parse(data))
  .handler(async ({ data, context }) => {
    const { supabase, userId } = context;
    const changes: {
      display_name?: string;
      avatar_url?: string | null;
      bio?: string | null;
      updated_at: string;
    } = { updated_at: new Date().toISOString() };

    if (data.display_name !== undefined)
      changes.display_name = data.display_name;
    if (data.avatar_url !== undefined)
      changes.avatar_url = data.avatar_url || null;
    if (data.bio !== undefined) changes.bio = data.bio || null;

    const { error } = await supabase
      .from("profiles")
      .update(changes)
      .eq("id", userId);
    if (error) throw new Error(error.message);

    return { ok: true };
  });
