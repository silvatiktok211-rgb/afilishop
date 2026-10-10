import { createMiddleware } from "@tanstack/react-start";
import { supabase } from "./client";
import { requireSupabaseAuth } from "./auth-middleware";

/**
 * Combined middleware: on the client, attaches the current Supabase access
 * token as an Authorization header; on the server, validates it via
 * `requireSupabaseAuth`. Use this on every authenticated server function.
 */
export const withSupabaseAuth = createMiddleware({ type: "function" })
  .middleware([requireSupabaseAuth])
  .server(async ({next,context}) => {
    const {data,error} = await (context.supabase as any).rpc("progressive_age_snapshot");
    if (error) {
      if (process.env.PROGRESSIVE_AGE_REQUIRED === "true" || !["PGRST202","42883"].includes(error.code)) {
        throw new Error("Não foi possível confirmar o acesso desta conta.");
      }
    } else if (process.env.PROGRESSIVE_AGE_REQUIRED === "true" && !data?.enabled) {
      throw new Error("O acesso por idade está temporariamente indisponível.");
    } else if (data?.enabled && (data.user_id!==context.userId || data.read_allowed!==true)) {
      throw new Error("Informe uma data de nascimento válida ou solicite revisão da decisão de idade.");
    }
    return next();
  })
  .client(async ({ next }) => {
    const { data } = await supabase.auth.getSession();
    const token = data.session?.access_token;
    return next({
      headers: token ? { Authorization: `Bearer ${token}` } : {},
    });
  });

