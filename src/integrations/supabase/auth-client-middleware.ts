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
  .client(async ({ next }) => {
    const { data } = await supabase.auth.getSession();
    const token = data.session?.access_token;
    return next({
      headers: token ? { Authorization: `Bearer ${token}` } : {},
    });
  });
