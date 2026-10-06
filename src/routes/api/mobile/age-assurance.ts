import { createHash } from "node:crypto";
import { createClient } from "@supabase/supabase-js";
import { createFileRoute } from "@tanstack/react-router";
import { z } from "zod";
import { supabaseAdmin } from "@/integrations/supabase/client.server";
import { verifyPlayIntegrityToken } from "@/lib/srv/google-play.server";

const payloadSchema = z.object({
  status: z.enum(["shared", "not_shared", "verification_required"]),
  installId: z.string().min(1).max(512).nullable().optional(),
  ageLower: z.number().int().min(0).max(125).nullable().optional(),
  ageUpper: z.number().int().min(0).max(125).nullable().optional(),
  ageRangeSource: z.number().int().nullable().optional(),
  integrityToken: z.string().min(20).max(32768).nullable().optional(),
});

const headers = {
  "Cache-Control": "no-store",
  "X-Content-Type-Options": "nosniff",
};

function createUserClient(accessToken: string) {
  const url = process.env.SUPABASE_URL || process.env.VITE_SUPABASE_URL;
  const key =
    process.env.SUPABASE_PUBLISHABLE_KEY ||
    process.env.SUPABASE_ANON_KEY ||
    process.env.VITE_SUPABASE_PUBLISHABLE_KEY;
  if (!url || !key) throw new Error("Supabase público não configurado.");
  return createClient(url, key, {
    global: { headers: { Authorization: `Bearer ${accessToken}` } },
    auth: {
      persistSession: false,
      autoRefreshToken: false,
      detectSessionInUrl: false,
    },
  });
}

function canonicalPayload(input: z.infer<typeof payloadSchema>) {
  return [
    "v1",
    input.status.toLowerCase(),
    input.installId ?? "",
    input.ageLower?.toString() ?? "",
    input.ageUpper?.toString() ?? "",
    input.ageRangeSource?.toString() ?? "",
  ].join("|");
}

function requestHash(input: z.infer<typeof payloadSchema>) {
  return createHash("sha256").update(canonicalPayload(input), "utf8").digest("base64url");
}

export const Route = createFileRoute("/api/mobile/age-assurance")({
  server: {
    handlers: {
      POST: async ({ request }) => {
        const authorization = request.headers.get("authorization") || "";
        const accessToken = authorization.startsWith("Bearer ")
          ? authorization.slice(7).trim()
          : "";
        if (!accessToken) {
          return Response.json(
            { ok: false, status: "age_unverified", message: "Sessão inválida." },
            { status: 401, headers },
          );
        }

        let raw: unknown;
        try {
          raw = await request.json();
        } catch {
          return Response.json(
            { ok: false, status: "age_unverified", message: "Resposta de idade inválida." },
            { status: 400, headers },
          );
        }
        const parsed = payloadSchema.safeParse(raw);
        if (!parsed.success) {
          return Response.json(
            { ok: false, status: "age_unverified", message: "Resposta de idade inválida." },
            { status: 400, headers },
          );
        }

        const signal = parsed.data;
        if (
          signal.ageLower != null &&
          signal.ageUpper != null &&
          signal.ageLower > signal.ageUpper
        ) {
          return Response.json(
            { ok: false, status: "age_unverified", message: "Faixa etária inválida." },
            { status: 400, headers },
          );
        }

        try {
          const supabase = createUserClient(accessToken);
          const { data: userData, error: userError } = await supabase.auth.getUser(accessToken);
          if (userError || !userData.user) {
            return Response.json(
              { ok: false, status: "age_unverified", message: "Sessão inválida." },
              { status: 401, headers },
            );
          }

          // Only SHARED can potentially grant 18+ access. It therefore requires
          // a Play Integrity token bound to these exact signal values.
          if (signal.status === "shared") {
            if (!signal.integrityToken) {
              return Response.json(
                {
                  ok: false,
                  status: "age_unverified",
                  message: "Não foi possível confirmar a versão segura do aplicativo.",
                },
                { status: 400, headers },
              );
            }
            await verifyPlayIntegrityToken(signal.integrityToken, requestHash(signal));
          }

          const { data: status, error } = await (supabaseAdmin as any).rpc(
            "apply_play_age_assurance",
            {
              _user_id: userData.user.id,
              _play_status: signal.status,
              _age_lower: signal.status === "shared" ? signal.ageLower ?? null : null,
              _age_upper: signal.status === "shared" ? signal.ageUpper ?? null : null,
              _age_range_source:
                signal.status === "shared" && signal.ageRangeSource != null
                  ? String(signal.ageRangeSource)
                  : null,
              // AfiliShop does not persist the Play install identifier.
              _install_id_hash: null,
            },
          );
          if (error) {
            console.error("[age-assurance] apply failed", error.code || "rpc_error");
            return Response.json(
              {
                ok: false,
                status: "age_unverified",
                message: "Não foi possível confirmar sua idade agora.",
              },
              { status: 503, headers },
            );
          }

          const normalized = typeof status === "string" ? status : "age_unverified";
          const { data: assurance } = await (supabaseAdmin as any)
            .from("account_age_assurance")
            .select("age_band")
            .eq("user_id", userData.user.id)
            .maybeSingle();
          const ageBand =
            typeof assurance?.age_band === "string" ? assurance.age_band : "unknown";

          const message =
            normalized === "verified_18_plus"
              ? "Idade confirmada. Recursos sociais liberados."
              : ageBand === "under_13"
                ? "Esta conta está na faixa de idade abaixo de 13 anos e não pode usar os recursos sociais."
                : ageBand === "teen_13_17"
                  ? "Os recursos sociais do AfiliShop estão disponíveis apenas para pessoas com 18 anos ou mais."
                  : normalized === "verification_required"
                    ? "Confirme sua idade pelo Google Play para continuar."
                    : "Precisamos confirmar sua idade antes de liberar os recursos sociais do AfiliShop.";

          return Response.json(
            { ok: true, status: normalized, ageBand, message },
            { headers },
          );
        } catch (error) {
          console.error(
            "[age-assurance] verification failed",
            error instanceof Error ? error.message : "unknown_error",
          );
          return Response.json(
            {
              ok: false,
              status: "age_unverified",
              message: "Não foi possível confirmar sua idade agora.",
            },
            { status: 400, headers },
          );
        }
      },
    },
  },
});
