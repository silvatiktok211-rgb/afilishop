import { createClient } from "@supabase/supabase-js";
import { createFileRoute } from "@tanstack/react-router";

type AgeSignalBody = {
  status?: string;
  installId?: string | null;
  ageLower?: number | null;
  ageUpper?: number | null;
  ageRangeSource?: number | null;
};

function publicClient(accessToken: string) {
  const url = process.env.SUPABASE_URL || process.env.VITE_SUPABASE_URL;
  const key =
    process.env.SUPABASE_PUBLISHABLE_KEY ||
    process.env.SUPABASE_ANON_KEY ||
    process.env.VITE_SUPABASE_PUBLISHABLE_KEY;
  if (!url || !key) throw new Error("Supabase público não configurado.");
  return createClient(url, key, {
    global: { headers: { Authorization: `Bearer ${accessToken}` } },
    auth: { persistSession: false, autoRefreshToken: false, detectSessionInUrl: false },
  });
}

function adminClient() {
  const url = process.env.SUPABASE_URL;
  const key = process.env.SUPABASE_SERVICE_ROLE_KEY;
  if (!url || !key) throw new Error("Backend de verificação não configurado.");
  return createClient(url, key, {
    auth: { persistSession: false, autoRefreshToken: false, detectSessionInUrl: false },
  });
}

function boundedAge(value: unknown): number | null {
  if (typeof value !== "number" || !Number.isInteger(value) || value < 0 || value > 125) return null;
  return value;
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
          return Response.json({ ok: false, status: "age_unverified", message: "Sessão inválida." }, { status: 401 });
        }

        try {
          const viewer = publicClient(accessToken);
          const { data: userData, error: userError } = await viewer.auth.getUser(accessToken);
          const user = userData.user;
          if (userError || !user) {
            return Response.json({ ok: false, status: "age_unverified", message: "Sessão inválida." }, { status: 401 });
          }

          const body = (await request.json()) as AgeSignalBody;
          const playStatus = String(body.status || "").toLowerCase();
          if (!["shared", "not_shared", "verification_required"].includes(playStatus)) {
            return Response.json(
              { ok: false, status: "age_unverified", message: "Resposta de idade inválida." },
              { status: 400 },
            );
          }

          const ageLower = playStatus === "shared" ? boundedAge(body.ageLower) : null;
          const ageUpper = playStatus === "shared" ? boundedAge(body.ageUpper) : null;
          if (ageLower != null && ageUpper != null && ageLower > ageUpper) {
            return Response.json(
              { ok: false, status: "age_unverified", message: "Faixa etária inválida." },
              { status: 400 },
            );
          }

          const admin = adminClient();
          const { data, error } = await admin.rpc("apply_play_age_assurance", {
            _user_id: user.id,
            _play_status: playStatus,
            _age_lower: ageLower,
            _age_upper: ageUpper,
            _age_range_source: body.ageRangeSource == null ? null : String(body.ageRangeSource),
            // Deliberately do not persist the raw Play install ID.
            _install_id_hash: null,
          });

          if (error) {
            console.error("[age-assurance] rpc failed", error.code || error.message);
            return Response.json(
              { ok: false, status: "age_unverified", message: "Não foi possível confirmar sua idade agora." },
              { status: 503 },
            );
          }

          const status = typeof data === "string" ? data : "age_unverified";
          return Response.json(
            {
              ok: true,
              status,
              message:
                status === "verified_18_plus"
                  ? "Idade confirmada."
                  : status === "restricted_under_18"
                    ? "Os recursos sociais do AfiliShop estão disponíveis apenas para pessoas com 18 anos ou mais."
                    : status === "verification_required"
                      ? "Confirme sua idade pelo Google Play para continuar."
                      : "Precisamos confirmar sua idade antes de liberar os recursos sociais do AfiliShop.",
            },
            { headers: { "Cache-Control": "no-store" } },
          );
        } catch (error) {
          console.error("[age-assurance] failed", error instanceof Error ? error.name : "unknown_error");
          return Response.json(
            { ok: false, status: "age_unverified", message: "Não foi possível confirmar sua idade agora." },
            { status: 503 },
          );
        }
      },
    },
  },
});
