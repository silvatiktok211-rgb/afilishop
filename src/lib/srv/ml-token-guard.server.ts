import { createClient } from "@supabase/supabase-js";
import type { Database } from "@/integrations/supabase/types";

/**
 * O proxy SQL da IA VIP (vip_ml_proxy_request) usa o access_token salvo em
 * ml_integration. Quando esse token expira, TODAS as chamadas à API do
 * Mercado Livre voltam 401 e a IA parece "burra" (não acha por nome e não
 * traz preço). Este guardião renova o token sob demanda, antes de qualquer
 * busca do VIP, sem depender do cron externo.
 */

let lastCheck = 0;
let inFlight: Promise<void> | null = null;

function admin() {
  return createClient<Database>(process.env.SUPABASE_URL!, process.env.SUPABASE_SERVICE_ROLE_KEY!, {
    auth: { persistSession: false, autoRefreshToken: false },
  });
}

async function run(force: boolean) {
  const db = admin();
  const { data } = await db
    .from("ml_integration")
    .select("access_token,expires_at,refresh_token,status")
    .order("updated_at", { ascending: false })
    .limit(1)
    .maybeSingle();

  const row = data as any;
  if (!row?.refresh_token) return;

  const expMs = row.expires_at ? new Date(row.expires_at).getTime() : 0;
  let stale = !row.access_token || expMs <= Date.now() + 10 * 60_000;

  // O ML pode invalidar um token antes do expires_at (rotação/reconexão).
  // Nesse caso a data ainda parece válida, mas toda chamada volta 401.
  if (!force && !stale && row.access_token) {
    try {
      const probe = await fetch("https://api.mercadolibre.com/users/me", {
        headers: { Authorization: `Bearer ${row.access_token}` },
        signal: AbortSignal.timeout(8000),
      });
      if (probe.status === 401) stale = true;
    } catch {
      /* rede instável: mantém o token atual */
    }
  }

  if (!force && !stale) return;

  const { refreshAccessTokenInternal } = await import("@/lib/srv/ml-oauth.functions");
  await refreshAccessTokenInternal();
}

export async function ensureMLTokenFresh(force = false): Promise<void> {
  if (inFlight) return inFlight;
  if (!force && Date.now() - lastCheck < 60_000) return;
  lastCheck = Date.now();
  inFlight = run(force)
    .catch(() => undefined)
    .finally(() => {
      inFlight = null;
    });
  return inFlight;
}

