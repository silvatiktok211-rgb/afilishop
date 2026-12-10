import { createServerFn } from "@tanstack/react-start";
import { withSupabaseAuth } from "@/integrations/supabase/auth-client-middleware";

export const testVideoCopyScan = createServerFn({ method: "POST" })
  .middleware([withSupabaseAuth])
  .handler(async ({ context }) => {
    // Match the existing admin dashboard's authoritative role check.
    const { data: role, error } = await context.supabase
      .from("user_roles")
      .select("role")
      .eq("user_id", context.userId)
      .eq("role", "admin")
      .maybeSingle();
    if (error || role?.role !== "admin") throw new Error("Acesso exclusivo para administradores.");

    const { data: profile, error: profileError } = await context.supabase
      .from("profiles").select("status,is_banned").eq("id", context.userId).maybeSingle();
    if (profileError || !profile || profile.status !== "active" || profile.is_banned !== false) {
      throw new Error("Conta sem autorização para realizar o teste.");
    }

    // No inputs, URLs or hashes from the browser. A single queued job per click.
    // No public feed, moderation or publishing changes.
    try {
      const { runOneStagedVideoScan } = await import("./video-copy-db.server");
      return { status: await runOneStagedVideoScan() };
    } catch {
      throw new Error("Não foi possível executar o teste. Confira as permissões e a fila no banco.");
    }
  });
